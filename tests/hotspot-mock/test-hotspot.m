#import <Foundation/Foundation.h>
#import <NetworkExtension/NetworkExtension.h>
#import "internal/platform/implementation/apple/Mediums/Hotspot/GNCHotspotMedium.h"
#import "internal/platform/implementation/apple/Mediums/WiFiCommon/GNCNWFramework.h"
#import "internal/platform/implementation/apple/Mediums/WiFiCommon/GNCIPv4Address.h"
#include <stdlib.h>
#include <stdatomic.h>
#define CHECK(x) do { if (!(x)) { fprintf(stderr, "FAIL line %d: %s\n", __LINE__, #x); exit(1); } } while(0)
NSString *const NEHotspotConfigurationErrorDomain = @"mock";
static void (^preflight)(NSArray *);
static void (^apply)(NSError *);
static int applies, removals;
static BOOL joinOnceSeen;
static NSInteger lifeTimeSeen;
static NSMutableArray<NSString *> *removedSSIDs;
static NSString *const ownedSSIDKey = @"AirQuickApp.transferHotspotSSID";
static dispatch_semaphore_t preflightEvent, applyEvent;
static atomic_bool forceTimeout = false;
static int connectCalls, connectFailCount;
static dispatch_semaphore_t connectEntered;
static void (^onConnectAttempt)(dispatch_source_t cancelSource);
// Production passes a 30s deadline; this mock waits for either the genuine
// completion signal or a deterministic test-triggered timeout. A generous
// watchdog is only a diagnostic for a stuck test, not the timeout under test.
long AQHotspotTestWait(dispatch_semaphore_t semaphore, dispatch_time_t deadline) {
  (void)deadline;
  for (int i = 0; i < 3000; ++i) {
    if (atomic_exchange(&forceTimeout, false)) return 1;
    if (dispatch_semaphore_wait(semaphore, dispatch_time(DISPATCH_TIME_NOW, 10 * NSEC_PER_MSEC)) == 0) return 0;
  }
  fprintf(stderr, "FAIL test wait watchdog\n"); exit(1);
}
static void expireAttempt(void) { atomic_store(&forceTimeout, true); }
@implementation NEHotspotConfiguration
- (instancetype)initWithSSID:(NSString *)s passphrase:(NSString *)p isWEP:(BOOL)w { return [super init]; }
@end
@implementation NEHotspotConfigurationManager
+ (instancetype)sharedManager { static id m; static dispatch_once_t once; dispatch_once(&once, ^{m=[self new];}); return m; }
- (void)getConfiguredSSIDsWithCompletionHandler:(void (^)(NSArray<NSString *> *))handler { preflight = [handler copy]; dispatch_semaphore_signal(preflightEvent); }
- (void)applyConfiguration:(NEHotspotConfiguration *)config completionHandler:(void (^)(NSError *))handler { applies++; joinOnceSeen=config.joinOnce; lifeTimeSeen=config.lifeTimeInDays.integerValue; apply=[handler copy]; dispatch_semaphore_signal(applyEvent); }
- (void)removeConfigurationForSSID:(NSString *)ssid { @synchronized(NEHotspotConfigurationManager.class) { removals++; [removedSSIDs addObject:ssid]; } }
@end
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wincomplete-implementation"
#pragma clang diagnostic ignored "-Wobjc-designated-initializers"
@implementation GNCNWFramework
- (instancetype)initWithPeerToPeer:(BOOL)p { return [super init]; }
- (GNCNWFrameworkSocket *)connectToHost:(GNCIPv4Address *)host port:(NSInteger)port cancelSource:(dispatch_source_t)c queue:(dispatch_queue_t)q error:(NSError **)e {
  connectCalls++;
  if (onConnectAttempt) onConnectAttempt(c);
  if (connectEntered) dispatch_semaphore_signal(connectEntered);
  if (connectFailCount > 0) {
    connectFailCount--;
    if (e) *e = [NSError errorWithDomain:@"mock" code:65 userInfo:nil];
    return nil;
  }
  return (id)self;
}
@end
#pragma clang diagnostic pop
static void waitEventImpl(dispatch_semaphore_t s, const char *name, int line) {
  if (dispatch_semaphore_wait(s, dispatch_time(DISPATCH_TIME_NOW, 15LL * NSEC_PER_SEC)) != 0) {
    fprintf(stderr, "FAIL waiting for %s at line %d\n", name, line); exit(1);
  }
}
#define waitEvent(s) waitEventImpl((s), #s, __LINE__)
static int removeCount(void) { @synchronized(NEHotspotConfigurationManager.class) { return removals; } }
static void completePre(NSArray *array) { dispatch_sync(dispatch_get_main_queue(), ^{ void (^f)(NSArray *)=preflight; preflight=nil; CHECK(f); f(array); }); }
static void completeApply(NSError *e) { dispatch_sync(dispatch_get_main_queue(), ^{ void (^f)(NSError *)=apply; apply=nil; CHECK(f); f(e); }); }
static dispatch_semaphore_t start(GNCHotspotMedium *m, BOOL *result) {
 dispatch_semaphore_t done=dispatch_semaphore_create(0);
 dispatch_async(dispatch_get_global_queue(QOS_CLASS_DEFAULT, 0), ^{ *result=[m connectToWifiNetworkWithSSID:@"fixture" password:@"password"]; dispatch_semaphore_signal(done); }); return done;
}
extern bool AQHotspotHelperAvailable(void);
extern bool AQHotspotPrepareJoin(uint64_t epoch);
int main(int argc, const char **argv) { @autoreleasepool {
 if (argc > 1 && strcmp(argv[1], "--extension") == 0) {
   CHECK(!AQHotspotHelperAvailable());
   puts("hotspot unavailable to share extension: PASS");
   return 0;
 }
 CHECK(AQHotspotHelperAvailable());
 preflightEvent=dispatch_semaphore_create(0); applyEvent=dispatch_semaphore_create(0);
 removedSSIDs=[NSMutableArray new];
 [NSUserDefaults.standardUserDefaults setObject:@"previous-transfer" forKey:ownedSSIDKey];
 // dispatch_main() on macOS need not execute main-queue blocks on the initial
 // NSThread; test the thread guard here before handing control to libdispatch.
 GNCHotspotMedium *mainMedium=[[GNCHotspotMedium alloc] init];
 CHECK(removeCount()==1 && [removedSSIDs isEqual:@[@"previous-transfer"]]);
 CHECK([NSUserDefaults.standardUserDefaults objectForKey:ownedSSIDKey]==nil);
 removals=0; [removedSSIDs removeAllObjects];
 CHECK(![mainMedium connectToWifiNetworkWithSSID:@"fixture" password:@"password"]);
 dispatch_async(dispatch_get_global_queue(QOS_CLASS_DEFAULT, 0), ^{
  GNCHotspotMedium *m=[[GNCHotspotMedium alloc] init]; GNCHotspotMedium *second=[[GNCHotspotMedium alloc] init]; BOOL result=NO;
  CHECK(![m connectToWifiNetworkWithSSID:@"" password:@"password"]);
  CHECK(![m connectToWifiNetworkWithSSID:@"fixture" password:@"short"]);
  dispatch_semaphore_t done=start(m,&result); waitEvent(preflightEvent); completePre(@[@"fixture"]); waitEvent(done); CHECK(!result); CHECK(applies==0 && removeCount()==0);
  done=start(m,&result); waitEvent(preflightEvent); completePre(nil); waitEvent(applyEvent); CHECK(!joinOnceSeen && lifeTimeSeen==1); completeApply(nil); waitEvent(done); CHECK(result); CHECK([[NSUserDefaults.standardUserDefaults objectForKey:ownedSSIDKey] isEqual:@"fixture"]); CHECK(![second connectToWifiNetworkWithSSID:@"other" password:@"password"]); [second disconnectToWifiNetworkWithSSID:@"fixture"]; [m disconnectToWifiNetworkWithSSID:@"other"]; CHECK(removeCount()==0); CHECK([[NSUserDefaults.standardUserDefaults objectForKey:ownedSSIDKey] isEqual:@"fixture"]); CHECK(![second connectToWifiNetworkWithSSID:@"other" password:@"password"]); [m disconnectToWifiNetworkWithSSID:@"fixture"]; CHECK(removeCount()==1); CHECK([NSUserDefaults.standardUserDefaults objectForKey:ownedSSIDKey]==nil);
  done=start(m,&result); waitEvent(preflightEvent); completePre(@[]); waitEvent(applyEvent); completeApply([NSError errorWithDomain:NEHotspotConfigurationErrorDomain code:NEHotspotConfigurationErrorAlreadyAssociated userInfo:nil]); waitEvent(done); CHECK(result); CHECK(![second connectToWifiNetworkWithSSID:@"other" password:@"password"]); [m disconnectToWifiNetworkWithSSID:@"fixture"]; CHECK(removeCount()==1);
  done=start(m,&result); waitEvent(preflightEvent); completePre(@[]); waitEvent(applyEvent); expireAttempt(); waitEvent(done); CHECK(!result); CHECK(![second connectToWifiNetworkWithSSID:@"other" password:@"password"]); CHECK(removeCount()==1); completeApply(nil); CHECK(removeCount()==2);
  done=start(m,&result); waitEvent(preflightEvent); expireAttempt(); waitEvent(done); CHECK(!result); completePre(@[]); CHECK(applies==3);
  done=start(m,&result); waitEvent(preflightEvent); completePre(@[]); waitEvent(applyEvent); [m disconnectToWifiNetworkWithSSID:@"fixture"]; waitEvent(done); CHECK(!result); completeApply(nil); CHECK(removeCount()==3);
  done=start(m,&result); waitEvent(preflightEvent); completePre(@[]); waitEvent(applyEvent); completeApply([NSError errorWithDomain:@"other" code:1 userInfo:nil]); waitEvent(done); CHECK(!result && removeCount()==3);
  // Releasing the successful owner also releases its global lease and only
  // its own installed configuration; another owner may subsequently start.
  __weak GNCHotspotMedium *weakTemporary;
  @autoreleasepool {
    GNCHotspotMedium *temporary=[[GNCHotspotMedium alloc] init];
    weakTemporary=temporary;
    done=start(temporary,&result); waitEvent(preflightEvent); completePre(@[]); waitEvent(applyEvent); completeApply(nil); waitEvent(done); CHECK(result);
    CHECK(![second connectToWifiNetworkWithSSID:@"other" password:@"password"]);
    temporary=nil;
  }
  for (int i=0; i<100 && weakTemporary != nil; i++) [NSThread sleepForTimeInterval:0.01];
  CHECK(weakTemporary == nil && removeCount()==4);
  done=start(second,&result); waitEvent(preflightEvent); completePre(@[@"fixture"]); waitEvent(done); CHECK(!result);
  CHECK([NSUserDefaults.standardUserDefaults objectForKey:ownedSSIDKey]==nil);
  CHECK(([removedSSIDs isEqual:@[@"fixture", @"fixture", @"fixture", @"fixture"]]));
  CHECK([m connectToHost:(GNCIPv4Address *)[NSObject new] port:123 cancelSource:nil error:nil] != nil);

  // Post-join transient connect failures (e.g. association/DHCP settling) retry inside grace window.
  connectCalls = 0; connectFailCount = 2;
  done=start(m,&result); waitEvent(preflightEvent); completePre(@[]); waitEvent(applyEvent); completeApply(nil); waitEvent(done); CHECK(result);
  NSError *connectErr = nil;
  CHECK([m connectToHost:(GNCIPv4Address *)[NSObject new] port:123 cancelSource:nil error:&connectErr] != nil);
  CHECK(connectCalls == 3);
  [m disconnectToWifiNetworkWithSSID:@"fixture"];

  // Active grace retries abort promptly when cancelSource triggers.
  connectCalls = 0; connectFailCount = 100; connectEntered = dispatch_semaphore_create(0);
  dispatch_source_t cancelSrc = dispatch_source_create(DISPATCH_SOURCE_TYPE_DATA_ADD, 0, 0, dispatch_get_global_queue(QOS_CLASS_DEFAULT, 0));
  dispatch_resume(cancelSrc);
  done=start(m,&result); waitEvent(preflightEvent); completePre(@[]); waitEvent(applyEvent); completeApply(nil); waitEvent(done); CHECK(result);
  __block GNCNWFrameworkSocket *cancelledSock = (id)[NSObject new];
  dispatch_semaphore_t connectDone = dispatch_semaphore_create(0);
  dispatch_async(dispatch_get_global_queue(QOS_CLASS_DEFAULT, 0), ^{
    cancelledSock = [m connectToHost:(GNCIPv4Address *)[NSObject new] port:123 cancelSource:cancelSrc error:nil];
    dispatch_semaphore_signal(connectDone);
  });
  waitEvent(connectEntered);
  dispatch_source_merge_data(cancelSrc, 1);
  waitEvent(connectDone);
  CHECK(cancelledSock == nil && connectCalls < 10);
  [m disconnectToWifiNetworkWithSSID:@"fixture"];
  connectEntered = nil; connectFailCount = 0;

  // Persistent failures exhaust the post-join grace window and propagate error.
  done=start(m,&result); waitEvent(preflightEvent); completePre(@[]); waitEvent(applyEvent); completeApply(nil); waitEvent(done); CHECK(result);
  connectCalls = 0; connectFailCount = 1000; connectErr = nil;
  CHECK([m connectToHost:(GNCIPv4Address *)[NSObject new] port:123 cancelSource:nil error:&connectErr] == nil);
  CHECK(connectCalls >= 2 && connectErr != nil && connectErr.code == 65);
  [m disconnectToWifiNetworkWithSSID:@"fixture"];
  connectFailCount = 0;

  CHECK(!AQHotspotPrepareJoin(0) && AQHotspotPrepareJoin(41));
  done=start(m,&result); waitEvent(preflightEvent); completePre(@[]); waitEvent(applyEvent);
  completeApply([NSError errorWithDomain:@"other" code:NEHotspotConfigurationErrorUserDenied userInfo:nil]);
  waitEvent(done); CHECK(!result && AQHotspotPrepareJoin(41));
  done=start(m,&result); waitEvent(preflightEvent); completePre(@[]); waitEvent(applyEvent);
  completeApply([NSError errorWithDomain:NEHotspotConfigurationErrorDomain code:NEHotspotConfigurationErrorUserDenied userInfo:nil]);
  waitEvent(done); CHECK(!result && !AQHotspotPrepareJoin(41) && AQHotspotPrepareJoin(42));
  puts("hotspot mock PASS"); fflush(stdout); exit(0);
 }); dispatch_main();
} }
