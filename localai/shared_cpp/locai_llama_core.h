#pragma once

#include <stdbool.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/**
 * Shared pure-C interface wrapping llama.cpp (v1.1.1) for both Android JNI and iOS ObjC++/Swift.
 */
void locai_core_init(const char *backend_dir, bool use_android_log);
int  locai_core_load(const char *model_path, int n_gpu_layers);
int  locai_core_prepare(int requested_n_ctx, float temperature, int requested_threads);
const char *locai_core_system_info(void);
int  locai_core_process_system_prompt(const char *system_prompt);
int  locai_core_process_user_prompt(const char *user_prompt, int n_predict);
/**
 * Generates the next valid UTF-8 piece.
 * Returns:
 *   1 if a piece was written to out_buf (out_buf may be empty string while buffering multi-byte UTF-8),
 *   0 if end-of-generation (EOG or token budget reached),
 *  -1 on error.
 */
int  locai_core_generate_next_token(char *out_buf, int out_buf_size);
void locai_core_reset_conversation(void);
void locai_core_unload(void);
void locai_core_shutdown(void);

#ifdef __cplusplus
}
#endif
