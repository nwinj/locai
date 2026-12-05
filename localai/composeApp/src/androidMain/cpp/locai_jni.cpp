#include <jni.h>
#include <string>
#include "locai_llama_core.h"

extern "C" {

JNIEXPORT void JNICALL
Java_com_locai_app_platform_AndroidLlamaNativeBridge_nativeInit(
    JNIEnv *env,
    jobject /*thiz*/,
    jstring nativeLibDir
) {
    const char *path = env->GetStringUTFChars(nativeLibDir, nullptr);
    locai_core_init(path, true);
    env->ReleaseStringUTFChars(nativeLibDir, path);
}

JNIEXPORT jint JNICALL
Java_com_locai_app_platform_AndroidLlamaNativeBridge_nativeLoad(
    JNIEnv *env,
    jobject /*thiz*/,
    jstring jmodel_path
) {
    const char *path = env->GetStringUTFChars(jmodel_path, nullptr);
    const int res = locai_core_load(path, 0);
    env->ReleaseStringUTFChars(jmodel_path, path);
    return res;
}

JNIEXPORT jint JNICALL
Java_com_locai_app_platform_AndroidLlamaNativeBridge_nativePrepare(
    JNIEnv * /*env*/,
    jobject /*thiz*/,
    jint n_ctx,
    jfloat temperature,
    jint n_threads
) {
    return locai_core_prepare(n_ctx, temperature, n_threads);
}

JNIEXPORT jstring JNICALL
Java_com_locai_app_platform_AndroidLlamaNativeBridge_nativeSystemInfo(
    JNIEnv *env,
    jobject /*thiz*/
) {
    return env->NewStringUTF(locai_core_system_info());
}

JNIEXPORT jint JNICALL
Java_com_locai_app_platform_AndroidLlamaNativeBridge_nativeProcessSystemPrompt(
    JNIEnv *env,
    jobject /*thiz*/,
    jstring jsystem_prompt
) {
    const char *prompt = env->GetStringUTFChars(jsystem_prompt, nullptr);
    const int res = locai_core_process_system_prompt(prompt);
    env->ReleaseStringUTFChars(jsystem_prompt, prompt);
    return res;
}

JNIEXPORT jint JNICALL
Java_com_locai_app_platform_AndroidLlamaNativeBridge_nativeProcessUserPrompt(
    JNIEnv *env,
    jobject /*thiz*/,
    jstring juser_prompt,
    jint n_predict
) {
    const char *prompt = env->GetStringUTFChars(juser_prompt, nullptr);
    const int res = locai_core_process_user_prompt(prompt, n_predict);
    env->ReleaseStringUTFChars(juser_prompt, prompt);
    return res;
}

JNIEXPORT jstring JNICALL
Java_com_locai_app_platform_AndroidLlamaNativeBridge_nativeGenerateNextToken(
    JNIEnv *env,
    jobject /*thiz*/
) {
    char buf[1024];
    const int status = locai_core_generate_next_token(buf, sizeof(buf));
    if (status <= 0) {
        return nullptr;
    }
    return env->NewStringUTF(buf);
}

JNIEXPORT void JNICALL
Java_com_locai_app_platform_AndroidLlamaNativeBridge_nativeResetConversation(
    JNIEnv * /*env*/,
    jobject /*thiz*/
) {
    locai_core_reset_conversation();
}

JNIEXPORT void JNICALL
Java_com_locai_app_platform_AndroidLlamaNativeBridge_nativeUnload(
    JNIEnv * /*env*/,
    jobject /*thiz*/
) {
    locai_core_unload();
}

JNIEXPORT void JNICALL
Java_com_locai_app_platform_AndroidLlamaNativeBridge_nativeShutdown(
    JNIEnv * /*env*/,
    jobject /*thiz*/
) {
    locai_core_shutdown();
}

} // extern "C"
