#import "LocAiIosBridge.h"
#import <Metal/Metal.h>
#import <TargetConditionals.h>
#import <os/proc.h>
#import <sys/utsname.h>

#include "locai_llama_core.h"

@implementation LocAiObjcBridge

+ (BOOL)initBackend {
    locai_core_init("", false);
    return YES;
}

+ (int32_t)loadModelAtPath:(NSString *)path {
    const char *cPath = [path UTF8String];
    if (!cPath) return 1;
#if TARGET_OS_SIMULATOR
    const int gpuLayers = 0;
#else
    const int gpuLayers = [self hasMetalGpu] ? 99 : 0;
#endif
    return locai_core_load(cPath, gpuLayers);
}

+ (int32_t)prepareContextWithSize:(int32_t)contextSize temperature:(float)temperature threads:(int32_t)threads {
    return locai_core_prepare(contextSize, temperature, threads);
}

+ (NSString *)systemInfo {
    const char *info = locai_core_system_info();
    return info ? [NSString stringWithUTF8String:info] : @"";
}

+ (int32_t)processSystemPrompt:(NSString *)prompt {
    const char *cPrompt = [prompt UTF8String] ?: "";
    return locai_core_process_system_prompt(cPrompt);
}

+ (int32_t)processUserPrompt:(NSString *)prompt nPredict:(int32_t)nPredict {
    const char *cPrompt = [prompt UTF8String] ?: "";
    return locai_core_process_user_prompt(cPrompt, nPredict);
}

+ (nullable NSString *)generateNextToken {
    char buf[1024];
    int status = locai_core_generate_next_token(buf, sizeof(buf));
    if (status <= 0) {
        return nil;
    }
    return [NSString stringWithUTF8String:buf] ?: @"";
}

+ (void)resetConversation {
    locai_core_reset_conversation();
}

+ (void)unloadModel {
    locai_core_unload();
}

+ (void)shutdown {
    locai_core_shutdown();
}

+ (int64_t)availableMemoryBytes {
#if TARGET_OS_SIMULATOR
    return (int64_t)([NSProcessInfo processInfo].physicalMemory * 0.65);
#else
    if (@available(iOS 13.0, *)) {
        size_t avail = os_proc_available_memory();
        return (int64_t)avail;
    }
    return (int64_t)([NSProcessInfo processInfo].physicalMemory * 0.55);
#endif
}

+ (NSString *)machineIdentifier {
    struct utsname systemInfo;
    uname(&systemInfo);
    return [NSString stringWithCString:systemInfo.machine encoding:NSUTF8StringEncoding] ?: @"iPhone";
}

+ (BOOL)hasMetalGpu {
#if TARGET_OS_SIMULATOR
    return NO;
#else
    id<MTLDevice> device = MTLCreateSystemDefaultDevice();
    return device != nil;
#endif
}

+ (BOOL)isSimulator {
#if TARGET_OS_SIMULATOR
    return YES;
#else
    return NO;
#endif
}

@end
