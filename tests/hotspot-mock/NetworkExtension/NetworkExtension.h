#import <Foundation/Foundation.h>
extern NSString *const NEHotspotConfigurationErrorDomain;
typedef NS_ENUM(NSInteger, NEHotspotConfigurationError) { NEHotspotConfigurationErrorUserDenied = 7, NEHotspotConfigurationErrorAlreadyAssociated = 13 };
@interface NEHotspotConfiguration : NSObject
@property(nonatomic) BOOL joinOnce;
@property(nonatomic, copy) NSNumber *lifeTimeInDays;
- (instancetype)initWithSSID:(NSString *)ssid passphrase:(NSString *)passphrase isWEP:(BOOL)isWEP;
@end
@interface NEHotspotConfigurationManager : NSObject
+ (instancetype)sharedManager;
- (void)getConfiguredSSIDsWithCompletionHandler:(void (^)(NSArray<NSString *> *))completion;
- (void)applyConfiguration:(NEHotspotConfiguration *)configuration completionHandler:(void (^)(NSError *))completion;
- (void)removeConfigurationForSSID:(NSString *)ssid;
@end
