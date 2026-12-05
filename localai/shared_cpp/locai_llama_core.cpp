#include "locai_llama_core.h"

#include <algorithm>
#include <cstring>
#include <sstream>
#include <string>
#include <vector>

#if defined(__ANDROID__)
#include <android/log.h>
#include <unistd.h>
#define LOCAI_TAG "LocAI-Native"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOCAI_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOCAI_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOCAI_TAG, __VA_ARGS__)
#else
#include <cstdio>
#include <unistd.h>
#define LOGI(fmt, ...) std::fprintf(stdout, "[LocAI] " fmt "\n", ##__VA_ARGS__)
#define LOGW(fmt, ...) std::fprintf(stderr, "[LocAI WARN] " fmt "\n", ##__VA_ARGS__)
#define LOGE(fmt, ...) std::fprintf(stderr, "[LocAI ERROR] " fmt "\n", ##__VA_ARGS__)
#endif

#include "ggml.h"
#include "llama.h"

namespace {

constexpr int N_THREADS_MIN      = 2;
constexpr int N_THREADS_MAX      = 6;
constexpr int N_THREADS_HEADROOM = 2;
constexpr int OVERFLOW_HEADROOM  = 4;
constexpr int BATCH_SIZE         = 512;

struct ChatMsg {
    std::string role;
    std::string content;
};

llama_model     *g_model   = nullptr;
llama_context   *g_context = nullptr;
llama_batch_ext *g_batch   = nullptr;
llama_sampler   *g_sampler = nullptr;

int g_n_ctx = 2048;

std::vector<ChatMsg> g_chat_msgs;
llama_pos g_system_prompt_pos = 0;
llama_pos g_current_pos       = 0;
llama_pos g_stop_gen_pos      = 0;
std::string g_cached_token_chars;
std::ostringstream g_assistant_ss;
std::string g_sys_info_cache;

void log_callback(enum ggml_log_level level, const char *text, void * /*user*/) {
#if defined(__ANDROID__)
    int prio = ANDROID_LOG_INFO;
    if (level == GGML_LOG_LEVEL_ERROR) prio = ANDROID_LOG_ERROR;
    else if (level == GGML_LOG_LEVEL_WARN) prio = ANDROID_LOG_WARN;
    else if (level == GGML_LOG_LEVEL_DEBUG) prio = ANDROID_LOG_DEBUG;
    __android_log_write(prio, LOCAI_TAG, text);
#else
    if (level == GGML_LOG_LEVEL_ERROR || level == GGML_LOG_LEVEL_WARN) {
        std::fputs(text, stderr);
    }
#endif
}

void reset_short_term_states() {
    g_stop_gen_pos = 0;
    g_cached_token_chars.clear();
    g_assistant_ss.str("");
    g_assistant_ss.clear();
}

void reset_long_term_states(bool clear_kv_cache) {
    g_chat_msgs.clear();
    g_system_prompt_pos = 0;
    g_current_pos = 0;
    if (clear_kv_cache && g_context != nullptr) {
        llama_memory_clear(llama_get_memory(g_context), false);
    }
}

void shift_context() {
    if (g_context == nullptr) return;
    const int n_discard = std::max(1, (g_current_pos - g_system_prompt_pos) / 2);
    LOGI("shift_context: discarding %d tokens", n_discard);
    llama_memory_seq_rm(
        llama_get_memory(g_context),
        0,
        g_system_prompt_pos,
        g_system_prompt_pos + n_discard
    );
    llama_memory_seq_add(
        llama_get_memory(g_context),
        0,
        g_system_prompt_pos + n_discard,
        g_current_pos,
        -n_discard
    );
    g_current_pos -= n_discard;
    g_stop_gen_pos = std::max(g_current_pos, g_stop_gen_pos - n_discard);
}

std::vector<llama_token> tokenize_text(const std::string &text, bool add_special, bool parse_special) {
    if (!g_model) return {};
    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    int n_est = static_cast<int>(text.size()) + 16;
    std::vector<llama_token> tokens(n_est);
    int n = llama_tokenize(vocab, text.c_str(), static_cast<int32_t>(text.size()),
                           tokens.data(), static_cast<int32_t>(tokens.size()),
                           add_special, parse_special);
    if (n < 0) {
        tokens.resize(-n);
        n = llama_tokenize(vocab, text.c_str(), static_cast<int32_t>(text.size()),
                           tokens.data(), static_cast<int32_t>(tokens.size()),
                           add_special, parse_special);
    }
    if (n < 0) return {};
    tokens.resize(n);
    return tokens;
}

std::string token_to_piece(llama_token token) {
    if (!g_model) return "";
    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    char buf[256];
    int n = llama_token_to_piece(vocab, token, buf, sizeof(buf), 0, false);
    if (n < 0) {
        std::string large(-n, '\0');
        int n2 = llama_token_to_piece(vocab, token, large.data(), static_cast<int32_t>(large.size()), 0, false);
        if (n2 > 0) {
            large.resize(n2);
            return large;
        }
        return "";
    }
    return std::string(buf, n);
}

std::string format_chat_delta(const std::string &role, const std::string &content, bool add_ass) {
    const char *tmpl = g_model ? llama_model_chat_template(g_model, nullptr) : nullptr;

    // Build delta formatting using llama_chat_apply_template on previous vs updated history
    std::vector<llama_chat_message> prev_msgs;
    prev_msgs.reserve(g_chat_msgs.size());
    for (const auto &m : g_chat_msgs) {
        prev_msgs.push_back({m.role.c_str(), m.content.c_str()});
    }

    int prev_len = 0;
    if (!prev_msgs.empty() && tmpl != nullptr) {
        prev_len = llama_chat_apply_template(tmpl, prev_msgs.data(), prev_msgs.size(), false, nullptr, 0);
        if (prev_len < 0) prev_len = 0;
    }

    g_chat_msgs.push_back({role, content});

    if (tmpl == nullptr) {
        // Clean ChatML fallback for models lacking embedded template metadata
        if (role == "system") {
            return "<|im_start|>system\n" + content + "<|im_end|>\n";
        } else if (role == "user") {
            return "<|im_start|>user\n" + content + "<|im_end|>\n<|im_start|>assistant\n";
        } else {
            return content + "<|im_end|>\n";
        }
    }

    std::vector<llama_chat_message> all_msgs;
    all_msgs.reserve(g_chat_msgs.size());
    for (const auto &m : g_chat_msgs) {
        all_msgs.push_back({m.role.c_str(), m.content.c_str()});
    }

    int total_len = llama_chat_apply_template(tmpl, all_msgs.data(), all_msgs.size(), add_ass, nullptr, 0);
    if (total_len <= 0) {
        return content;
    }

    std::string full_buf(total_len + 1, '\0');
    int written = llama_chat_apply_template(tmpl, all_msgs.data(), all_msgs.size(), add_ass,
                                            full_buf.data(), static_cast<int32_t>(full_buf.size()));
    if (written <= prev_len) {
        return "";
    }
    full_buf.resize(written);
    return full_buf.substr(prev_len);
}

int decode_tokens_in_batches(const std::vector<llama_token> &tokens, bool compute_last_logit) {
    if (!g_context || !g_batch) return 1;

    for (int i = 0; i < static_cast<int>(tokens.size()); i += BATCH_SIZE) {
        const int cur_batch_size = std::min(static_cast<int>(tokens.size()) - i, BATCH_SIZE);

        if (g_current_pos + cur_batch_size >= g_n_ctx - OVERFLOW_HEADROOM) {
            shift_context();
        }

        llama_batch_ext_clear(g_batch);
        for (int j = 0; j < cur_batch_size; j++) {
            const int32_t idx = llama_batch_ext_add_token(g_batch, 0, tokens[i + j]);
            if (idx < 0) {
                LOGE("llama_batch_ext_add_token failed");
                return 1;
            }
            const llama_pos pos = g_current_pos + j;
            llama_batch_ext_set_pos(g_batch, idx, &pos);
            const bool want_logit = compute_last_logit && (i + j == static_cast<int>(tokens.size()) - 1);
            llama_batch_ext_set_output_logits(g_batch, idx, want_logit);
        }

        const int res = llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, g_batch);
        if (res != 0) {
            LOGE("llama_process failed with code %d", res);
            return 1;
        }
        g_current_pos += cur_batch_size;
    }
    return 0;
}

bool is_valid_utf8(const char *str) {
    if (!str) return true;
    const auto *bytes = reinterpret_cast<const unsigned char *>(str);
    while (*bytes != 0x00) {
        int num = 1;
        if ((*bytes & 0x80) == 0x00) num = 1;
        else if ((*bytes & 0xE0) == 0xC0) num = 2;
        else if ((*bytes & 0xF0) == 0xE0) num = 3;
        else if ((*bytes & 0xF8) == 0xF0) num = 4;
        else return false;

        bytes += 1;
        for (int i = 1; i < num; ++i) {
            if ((*bytes & 0xC0) != 0x80) return false;
            bytes += 1;
        }
    }
    return true;
}

} // namespace

extern "C" {

void locai_core_init(const char *backend_dir, bool use_android_log) {
    if (use_android_log) {
        llama_log_set(log_callback, nullptr);
    }
#if defined(__ANDROID__)
    if (backend_dir != nullptr && backend_dir[0] != '\0') {
        ggml_backend_load_all_from_path(backend_dir);
    }
#else
    (void) backend_dir;
#endif
    llama_backend_init();
    LOGI("LocAI llama_backend_init complete.");
}

int locai_core_load(const char *model_path, int n_gpu_layers) {
    if (g_model != nullptr) {
        locai_core_unload();
    }
    if (model_path == nullptr || model_path[0] == '\0') {
        return 1;
    }

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = n_gpu_layers;

    LOGI("Loading GGUF model from %s (gpu_layers=%d)", model_path, n_gpu_layers);
    llama_model *model = llama_model_load_from_file(model_path, mparams);
    if (!model) {
        LOGE("llama_model_load_from_file failed");
        return 1;
    }
    g_model = model;
    return 0;
}

int locai_core_prepare(int requested_n_ctx, float temperature, int requested_threads) {
    if (!g_model) return 1;

    const long online_cpus = sysconf(_SC_NPROCESSORS_ONLN);
    const int auto_threads = std::max(
        N_THREADS_MIN,
        std::min(N_THREADS_MAX, static_cast<int>(online_cpus) - N_THREADS_HEADROOM)
    );
    const int n_threads = requested_threads > 0
        ? std::clamp(requested_threads, 1, 8)
        : auto_threads;

    const int trained_ctx = llama_model_n_ctx_train(g_model);
    int target_ctx = std::clamp(requested_n_ctx, 512, 8192);
    if (trained_ctx > 0 && target_ctx > trained_ctx) {
        target_ctx = trained_ctx;
    }
    g_n_ctx = target_ctx;

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx           = g_n_ctx;
    cparams.n_batch         = BATCH_SIZE;
    cparams.n_ubatch        = BATCH_SIZE;
    cparams.n_threads       = n_threads;
    cparams.n_threads_batch = n_threads;

    llama_context *ctx = llama_init_from_model(g_model, cparams);
    if (!ctx) {
        LOGE("llama_init_from_model returned null");
        return 2;
    }

    g_context = ctx;
    g_batch   = llama_batch_ext_init(ctx);
    if (!g_batch) {
        llama_free(g_context);
        g_context = nullptr;
        return 3;
    }

    auto sparams = llama_sampler_chain_default_params();
    g_sampler = llama_sampler_chain_init(sparams);

    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    const int32_t n_vocab = llama_vocab_n_tokens(vocab);
    llama_sampler_chain_add(
        g_sampler,
        llama_sampler_init_penalties(n_vocab, 64, 1.1f, 0.0f, 0.0f)
    );
    llama_sampler_chain_add(g_sampler, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(g_sampler, llama_sampler_init_top_p(0.95f, 1));

    const float clamped_temp = std::clamp(temperature, 0.0f, 2.0f);
    if (clamped_temp <= 0.01f) {
        llama_sampler_chain_add(g_sampler, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(g_sampler, llama_sampler_init_temp(clamped_temp));
        llama_sampler_chain_add(g_sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    }

    reset_long_term_states(false);
    reset_short_term_states();
    return 0;
}

const char *locai_core_system_info(void) {
    const char *info = llama_print_system_info();
    g_sys_info_cache = info ? info : "";
    return g_sys_info_cache.c_str();
}

int locai_core_process_system_prompt(const char *system_prompt) {
    if (!g_context || !g_model) return 1;

    reset_long_term_states(true);
    reset_short_term_states();

    if (system_prompt == nullptr || system_prompt[0] == '\0') {
        return 0;
    }

    const std::string formatted = format_chat_delta("system", system_prompt, false);
    const bool add_bos = (g_current_pos == 0);
    auto tokens = tokenize_text(formatted, add_bos, true);

    const int max_tokens = g_n_ctx - OVERFLOW_HEADROOM;
    if (static_cast<int>(tokens.size()) > max_tokens) {
        LOGE("System prompt exceeds context window");
        return 1;
    }

    if (decode_tokens_in_batches(tokens, false) != 0) {
        return 2;
    }

    g_system_prompt_pos = g_current_pos;
    return 0;
}

int locai_core_process_user_prompt(const char *user_prompt, int n_predict) {
    if (!g_context || !g_model) return 1;
    if (user_prompt == nullptr) return 1;

    reset_short_term_states();

    const std::string formatted = format_chat_delta("user", user_prompt, true);
    const bool add_bos = (g_current_pos == 0);
    auto tokens = tokenize_text(formatted, add_bos, true);

    const int max_tokens = g_n_ctx - OVERFLOW_HEADROOM;
    if (static_cast<int>(tokens.size()) > max_tokens) {
        tokens.resize(max_tokens);
    }

    if (decode_tokens_in_batches(tokens, true) != 0) {
        return 2;
    }

    g_stop_gen_pos = g_current_pos + std::max(1, n_predict);
    return 0;
}

int locai_core_generate_next_token(char *out_buf, int out_buf_size) {
    if (!g_context || !g_model || !g_sampler || !g_batch || !out_buf || out_buf_size <= 1) {
        return -1;
    }

    out_buf[0] = '\0';

    if (g_current_pos >= g_n_ctx - OVERFLOW_HEADROOM) {
        shift_context();
    }

    if (g_current_pos >= g_stop_gen_pos) {
        if (!g_assistant_ss.str().empty()) {
            g_chat_msgs.push_back({"assistant", g_assistant_ss.str()});
        }
        return 0;
    }

    const llama_token new_token_id = llama_sampler_sample(g_sampler, g_context, -1);
    llama_sampler_accept(g_sampler, new_token_id);

    llama_batch_ext_clear(g_batch);
    const int32_t idx = llama_batch_ext_add_token(g_batch, 0, new_token_id);
    if (idx < 0) return -1;
    llama_batch_ext_set_pos(g_batch, idx, &g_current_pos);
    llama_batch_ext_set_output_logits(g_batch, idx, true);

    if (llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, g_batch) != 0) {
        LOGE("llama_process failed during token generation");
        return -1;
    }

    g_current_pos++;

    if (llama_vocab_is_eog(llama_model_get_vocab(g_model), new_token_id)) {
        if (!g_assistant_ss.str().empty()) {
            g_chat_msgs.push_back({"assistant", g_assistant_ss.str()});
        }
        return 0;
    }

    g_cached_token_chars += token_to_piece(new_token_id);

    if (is_valid_utf8(g_cached_token_chars.c_str())) {
        const size_t copy_len = std::min(g_cached_token_chars.size(), static_cast<size_t>(out_buf_size - 1));
        std::memcpy(out_buf, g_cached_token_chars.data(), copy_len);
        out_buf[copy_len] = '\0';
        g_assistant_ss << g_cached_token_chars;
        g_cached_token_chars.clear();
    }
    return 1;
}

void locai_core_reset_conversation(void) {
    reset_long_term_states(true);
    reset_short_term_states();
    if (g_sampler != nullptr) {
        llama_sampler_reset(g_sampler);
    }
}

void locai_core_unload(void) {
    reset_long_term_states(false);
    reset_short_term_states();

    if (g_sampler != nullptr) {
        llama_sampler_free(g_sampler);
        g_sampler = nullptr;
    }
    if (g_batch != nullptr) {
        llama_batch_ext_free(g_batch);
        g_batch = nullptr;
    }
    if (g_context != nullptr) {
        llama_free(g_context);
        g_context = nullptr;
    }
    if (g_model != nullptr) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
}

void locai_core_shutdown(void) {
    locai_core_unload();
    llama_backend_free();
}

} // extern "C"
