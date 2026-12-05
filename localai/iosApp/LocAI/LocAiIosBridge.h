#import <Foundation/Foundation.h>

NS_ASSUME_NONNULL_BEGIN

@interface LocAiObjcBridge : NSObject

+ (BOOL)initBackend;
+ (int32_t)loadModelAtPath:(NSString *)path;
+ (int32_t)prepareContextWithSize:(int32_t)contextSize temperature:(float)temperature threads:(int32_t)threads;
+ (NSString *)systemInfo;
+ (int32_t)processSystemPrompt:(NSString *)prompt;
+ (int32_t)processUserPrompt:(NSString *)prompt nPredict:(int32_t)nPredict;
+ (nullable NSString *)generateNextToken;
+ (void)resetConversation;
+ (void)unloadModel;
+ (void)shutdown;

+ (int64_t)availableMemoryBytes;
+ (NSString *)machineIdentifier;
+ (BOOL)hasMetalGpu;
+ (BOOL)isSimulator;

@end

NS_ASSUME_NONNULL_END
