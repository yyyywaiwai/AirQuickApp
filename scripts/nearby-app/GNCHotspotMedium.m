// App-only public HotspotConfiguration client. No SSID or credential logging.
#import "internal/platform/implementation/apple/Mediums/Hotspot/GNCHotspotMedium.h"
#import "internal/platform/implementation/apple/Mediums/WiFiCommon/GNCIPv4Address.h"
#import "internal/platform/implementation/apple/Mediums/WiFiCommon/GNCNWFramework.h"
#import <Network/Network.h>
#import <NetworkExtension/NetworkExtension.h>
#import <os/log.h>

#ifndef AQ_HOTSPOT_TIMEOUT_NSEC
#define AQ_HOTSPOT_TIMEOUT_NSEC (30LL * NSEC_PER_SEC)
#endif
#ifndef AQ_HOTSPOT_CONNECT_GRACE_SEC
#define AQ_HOTSPOT_CONNECT_GRACE_SEC 12.0
#endif
#ifndef AQ_HOTSPOT_CONNECT_RETRY_NSEC
#define AQ_HOTSPOT_CONNECT_RETRY_NSEC (400LL * NSEC_PER_MSEC)
#endif
// Production waits for the real deadline. A host fixture may inject a wait
// function to test timeout/late callbacks without scheduling-sensitive sleeps.
#ifndef AQ_HOTSPOT_WAIT
#define AQ_HOTSPOT_WAIT dispatch_semaphore_wait
#endif

// All state below is protected by the process-wide lock. In particular, a
// timed-out OS prompt stays busy until its actual completion handler returns.
@interface AQHotspotAttempt : NSObject
@property(nonatomic, copy) NSString *ssid;
@property(nonatomic, weak) GNCHotspotMedium *owner;
@property(nonatomic, strong) dispatch_semaphore_t done;
@property(nonatomic) uint64_t epoch;
@property(nonatomic) BOOL abandoned;
@property(nonatomic) BOOL finished;
@property(nonatomic) BOOL succeeded;
@end
@implementation AQHotspotAttempt
@end

@interface AQHotspotConnectAttempt : NSObject
@property(nonatomic, strong) dispatch_semaphore_t wake;
@property(nonatomic, strong) dispatch_source_t childCancel;
@property(nonatomic) BOOL cancelled;
@end
@implementation AQHotspotConnectAttempt
@end

static NSLock *AQLock;
static AQHotspotAttempt *AQPending;
static uint64_t AQHotspotEpoch, AQDeclinedEpoch;
// A completed join is also exclusive: another medium must not switch Wi-Fi
// out from under the first transfer. Identity is non-retaining so dealloc can
// release the lease; all fields below are protected by AQLock.
static void *AQActiveOwner;
static NSString *AQActiveSSID;
static NSTimeInterval AQActiveSince;
static dispatch_semaphore_t AQActiveConnectWake;
static NSString *const AQOwnedSSIDKey = @"AirQuickApp.transferHotspotSSID";
static void AQRemoveConfiguration(NSString *ssid) {
  [[NEHotspotConfigurationManager sharedManager] removeConfigurationForSSID:ssid];
  NSUserDefaults *defaults = NSUserDefaults.standardUserDefaults;
  if ([[defaults objectForKey:AQOwnedSSIDKey] isEqual:ssid]) [defaults removeObjectForKey:AQOwnedSSIDKey];
}
static void AQInit(void) {
  static dispatch_once_t once;
  dispatch_once(&once, ^{
    AQLock = [NSLock new];
    // Recover only our successful previous join, before any new lease starts.
    id ssid = [NSUserDefaults.standardUserDefaults objectForKey:AQOwnedSSIDKey];
    if ([ssid isKindOfClass:NSString.class] && [ssid lengthOfBytesUsingEncoding:NSUTF8StringEncoding] <= 32 && [ssid length] > 0) AQRemoveConfiguration(ssid);
    [NSUserDefaults.standardUserDefaults removeObjectForKey:AQOwnedSSIDKey];
  });
}
static BOOL AQValidCredentials(NSString *ssid, NSString *password) {
  if (![ssid isKindOfClass:NSString.class] || ![password isKindOfClass:NSString.class]) return NO;
  NSData *s = [ssid dataUsingEncoding:NSUTF8StringEncoding];
  NSData *p = [password dataUsingEncoding:NSUTF8StringEncoding];
  if (!s || s.length < 1 || s.length > 32 || !p || p.length < 8 || p.length > 63) return NO;
  const unsigned char *sb = s.bytes, *pb = p.bytes;
  for (NSUInteger i = 0; i < s.length; ++i) if (!sb[i]) return NO;
  for (NSUInteger i = 0; i < p.length; ++i) if (pb[i] < 0x20 || pb[i] > 0x7e) return NO;
  return YES;
}
bool AQHotspotHelperAvailable(void) {
  // The Share Extension uses the same SDK but has no Hotspot Configuration entitlement.
  return [NSBundle.mainBundle objectForInfoDictionaryKey:@"NSExtension"] == nil;
}

// Quick Share can publish a fresh SSID after every refusal. The UI decision
// belongs to the current point-to-point transfer, not the network name.
bool AQHotspotPrepareJoin(uint64_t epoch) {
  AQInit();
  [AQLock lock];
  AQHotspotEpoch = epoch;
  bool allowed = epoch && epoch != AQDeclinedEpoch;
  [AQLock unlock];
  return allowed;
}

@implementation GNCHotspotMedium {
  dispatch_queue_t _hotspotQueue;
  GNCNWFramework *_nwFramework;
  NSString *_ownedSSID;  // Access only with AQLock held.
}
- (instancetype)init { return [self initWithQueue:dispatch_get_main_queue()]; }
- (instancetype)initWithQueue:(dispatch_queue_t)queue {
  return [self initWithQueue:queue nwFramework:[[GNCNWFramework alloc] initWithPeerToPeer:NO]];
}
- (instancetype)initWithQueue:(dispatch_queue_t)queue nwFramework:(GNCNWFramework *)nwFramework {
  if ((self = [super init])) { AQInit(); _hotspotQueue = queue; _nwFramework = nwFramework; }
  return self;
}
- (BOOL)connectToWifiNetworkWithSSID:(NSString *)ssid password:(NSString *)password {
  return [self connectToWifiNetworkWithSSID:ssid password:password frequency:0];
}
- (BOOL)connectToWifiNetworkWithSSID:(NSString *)ssid password:(NSString *)password frequency:(NSInteger)frequency {
  (void)frequency;
  // NE callbacks may be delivered on main; never block that queue.
  if ([NSThread isMainThread] || !AQHotspotHelperAvailable() || !AQValidCredentials(ssid, password)) return NO;
  AQHotspotAttempt *op = [AQHotspotAttempt new];
  op.ssid = ssid; op.owner = self; op.done = dispatch_semaphore_create(0);
  [AQLock lock];
  if (AQPending || AQActiveOwner) { [AQLock unlock]; return NO; }
  op.epoch = AQHotspotEpoch;
  AQPending = op;
  [AQLock unlock];
  NEHotspotConfiguration *config = [[NEHotspotConfiguration alloc] initWithSSID:ssid passphrase:password isWEP:NO];
  // joinOnce disconnects after 15 seconds in the background, even with runtime.
  config.joinOnce = NO;
  // shortcut: termination before the success journal relies on this TTL; shorten if the API permits it.
  config.lifeTimeInDays = @1;
  dispatch_async(dispatch_get_main_queue(), ^{
    [[NEHotspotConfigurationManager sharedManager] getConfiguredSSIDsWithCompletionHandler:^(NSArray<NSString *> *configured) {
      [AQLock lock];
      BOOL skip = op.abandoned || !op.owner || [configured containsObject:op.ssid];
      if (skip) {
        op.finished = YES;
        if (AQPending == op) AQPending = nil;
        [AQLock unlock]; dispatch_semaphore_signal(op.done); return;
      }
      [AQLock unlock];
      os_log(OS_LOG_DEFAULT, "AirQuickBWU: hotspot join begin");
      [[NEHotspotConfigurationManager sharedManager] applyConfiguration:config completionHandler:^(NSError *error) {
        [AQLock lock];
        GNCHotspotMedium *owner = op.owner;
        // AlreadyAssociated never establishes ownership, and must never remove
        // another configuration. A newly applied config is ours only on nil.
        BOOL applied = error == nil;
        if (op.epoch && [error.domain isEqualToString:NEHotspotConfigurationErrorDomain] &&
            error.code == NEHotspotConfigurationErrorUserDenied) AQDeclinedEpoch = op.epoch;
        BOOL already = error && [error.domain isEqualToString:NEHotspotConfigurationErrorDomain] && error.code == NEHotspotConfigurationErrorAlreadyAssociated;
        BOOL remove = applied && (op.abandoned || !owner);
        if (applied && !remove) {
          owner->_ownedSSID = op.ssid;
          [NSUserDefaults.standardUserDefaults setObject:op.ssid forKey:AQOwnedSSIDKey];
        }
        op.succeeded = !op.abandoned && owner && (applied || already);
        if (op.succeeded) {
          AQActiveOwner = (__bridge void *)owner;
          AQActiveSSID = op.ssid;
          AQActiveSince = NSDate.date.timeIntervalSinceReferenceDate;
        }
        op.finished = YES;
        // A pending removal must complete before another operation can start.
        [AQLock unlock];
        if (remove) AQRemoveConfiguration(op.ssid);
        [AQLock lock]; if (AQPending == op) AQPending = nil; [AQLock unlock];
        dispatch_semaphore_signal(op.done);
      }];
    }];
  });
  (void)AQ_HOTSPOT_WAIT(op.done, dispatch_time(DISPATCH_TIME_NOW, AQ_HOTSPOT_TIMEOUT_NSEC));
  [AQLock lock];
  if (!op.finished) op.abandoned = YES;
  BOOL finished = op.finished;
  BOOL result = finished && op.succeeded;
  [AQLock unlock];
  os_log(OS_LOG_DEFAULT, "AirQuickBWU: hotspot join end ok=%{public}d completed=%{public}d", result, finished);
  return result;
}
- (void)disconnectToWifiNetworkWithSSID:(NSString *)ssid {
  AQInit();
  [AQLock lock];
  AQHotspotAttempt *op = AQPending;
  if (op.owner == self && [op.ssid isEqualToString:ssid] && !op.finished) {
    op.abandoned = YES;
    dispatch_semaphore_signal(op.done);
  }
  BOOL ownsLease = AQActiveOwner == (__bridge void *)self && [AQActiveSSID isEqualToString:ssid];
  NSString *owned = ownsLease ? _ownedSSID : nil;
  if (owned) {
    // Keep the process guard until removal has been submitted, so a new
    // attempt cannot install a same-name configuration between these steps.
    AQRemoveConfiguration(owned);
    _ownedSSID = nil;
  }
  dispatch_semaphore_t wake = nil;
  if (ownsLease) {
    AQActiveOwner = NULL; AQActiveSSID = nil; AQActiveSince = 0;
    wake = AQActiveConnectWake; AQActiveConnectWake = nil;
  }
  [AQLock unlock];
  if (wake) dispatch_semaphore_signal(wake);
}
- (void)dealloc {
  AQInit(); [AQLock lock];
  if (AQPending.owner == self && !AQPending.finished) AQPending.abandoned = YES;
  NSString *owned = _ownedSSID; _ownedSSID = nil;
  if (owned) AQRemoveConfiguration(owned);
  dispatch_semaphore_t wake = nil;
  if (AQActiveOwner == (__bridge void *)self) {
    AQActiveOwner = NULL; AQActiveSSID = nil; AQActiveSince = 0;
    wake = AQActiveConnectWake; AQActiveConnectWake = nil;
  }
  [AQLock unlock];
  if (wake) dispatch_semaphore_signal(wake);
}
- (NSString *)getCurrentWifiSSID { return nil; }
static void AQCancelHotspotConnectAttempt(AQHotspotConnectAttempt *attempt) {
  if (!attempt) return;
  [AQLock lock];
  attempt.cancelled = YES;
  dispatch_source_t child = attempt.childCancel;
  [AQLock unlock];
  if (child) dispatch_source_merge_data(child, 1);
  dispatch_semaphore_signal(attempt.wake);
}
- (BOOL)isLeaseActiveForSince:(NSTimeInterval)since cancelled:(AQHotspotConnectAttempt *)attempt {
  [AQLock lock];
  BOOL ok = !attempt.cancelled && AQActiveOwner == (__bridge void *)self && AQActiveSince == since;
  [AQLock unlock];
  return ok;
}
- (GNCNWFrameworkSocket *)tryConnectToHost:(GNCIPv4Address *)host
                                      port:(NSInteger)port
                                   attempt:(AQHotspotConnectAttempt *)attempt
                            hasCancelToken:(BOOL)hasCancelToken
                                     since:(NSTimeInterval)since
                                     error:(NSError **)error {
  if (![self isLeaseActiveForSince:since cancelled:attempt]) return nil;
  dispatch_source_t childCancel = nil;
  if (hasCancelToken) {
    childCancel = dispatch_source_create(DISPATCH_SOURCE_TYPE_DATA_ADD, 0, 0, _hotspotQueue ?: dispatch_get_main_queue());
    dispatch_resume(childCancel);
    [AQLock lock];
    if (attempt.cancelled) {
      [AQLock unlock];
      dispatch_source_cancel(childCancel);
      return nil;
    }
    attempt.childCancel = childCancel;
    [AQLock unlock];
  }
  GNCNWFrameworkSocket *socket = [_nwFramework connectToHost:host port:port cancelSource:childCancel queue:_hotspotQueue error:error];
  if (childCancel) {
    [AQLock lock];
    if (attempt.childCancel == childCancel) attempt.childCancel = nil;
    [AQLock unlock];
    dispatch_source_cancel(childCancel);
  }
  return socket;
}
- (GNCNWFrameworkSocket *)connectToHost:(GNCIPv4Address *)host port:(NSInteger)port
                          cancelSource:(dispatch_source_t)cancelSource error:(NSError **)error {
  [AQLock lock];
  BOOL owned = (AQActiveOwner == (__bridge void *)self && AQActiveSince > 0);
  NSTimeInterval since = AQActiveSince;
  [AQLock unlock];
  if (!owned) {
    return [_nwFramework connectToHost:host port:port cancelSource:cancelSource queue:_hotspotQueue error:error];
  }

  AQHotspotConnectAttempt *attempt = [AQHotspotConnectAttempt new];
  attempt.wake = dispatch_semaphore_create(0);
  if (cancelSource) {
    __weak AQHotspotConnectAttempt *weakAttempt = attempt;
    dispatch_source_set_event_handler(cancelSource, ^{ AQCancelHotspotConnectAttempt(weakAttempt); });
    dispatch_source_set_cancel_handler(cancelSource, ^{ AQCancelHotspotConnectAttempt(weakAttempt); });
    if (dispatch_source_testcancel(cancelSource) != 0) AQCancelHotspotConnectAttempt(attempt);
  }

  GNCNWFrameworkSocket *socket = [self tryConnectToHost:host port:port attempt:attempt hasCancelToken:(cancelSource != nil) since:since error:error];
  NSTimeInterval deadline = since + AQ_HOTSPOT_CONNECT_GRACE_SEC;
  if (!socket && [self isLeaseActiveForSince:since cancelled:attempt] && NSDate.date.timeIntervalSinceReferenceDate < deadline) {
    [AQLock lock];
    if (AQActiveOwner == (__bridge void *)self && AQActiveSince == since) AQActiveConnectWake = attempt.wake;
    [AQLock unlock];

    nw_path_monitor_t monitor = nw_path_monitor_create_with_type(nw_interface_type_wifi);
    if (monitor) {
      dispatch_queue_t monitorQueue = dispatch_queue_create("com.airquick.hotspot.path", DISPATCH_QUEUE_SERIAL);
      __block BOOL sawInitial = NO;
      __block nw_path_status_t lastStatus = nw_path_status_invalid;
      __weak AQHotspotConnectAttempt *weakAttempt = attempt;
      nw_path_monitor_set_update_handler(monitor, ^(nw_path_t path) {
        nw_path_status_t status = nw_path_get_status(path);
        BOOL becameSatisfied = sawInitial && lastStatus != nw_path_status_satisfied && status == nw_path_status_satisfied;
        sawInitial = YES;
        lastStatus = status;
        if (becameSatisfied) {
          AQHotspotConnectAttempt *strongAttempt = weakAttempt;
          if (strongAttempt) dispatch_semaphore_signal(strongAttempt.wake);
        }
      });
      nw_path_monitor_set_queue(monitor, monitorQueue);
      nw_path_monitor_start(monitor);
    }

    while (!socket) {
      NSTimeInterval remaining = deadline - NSDate.date.timeIntervalSinceReferenceDate;
      if (remaining <= 0 || ![self isLeaseActiveForSince:since cancelled:attempt]) break;
      int64_t remainingNsec = (int64_t)(remaining * NSEC_PER_SEC);
      int64_t stepNsec = remainingNsec < AQ_HOTSPOT_CONNECT_RETRY_NSEC ? remainingNsec : AQ_HOTSPOT_CONNECT_RETRY_NSEC;
      if (stepNsec > 0) dispatch_semaphore_wait(attempt.wake, dispatch_time(DISPATCH_TIME_NOW, stepNsec));
      if (![self isLeaseActiveForSince:since cancelled:attempt]) break;
      NSError *retryError = nil;
      socket = [self tryConnectToHost:host port:port attempt:attempt hasCancelToken:(cancelSource != nil) since:since error:&retryError];
      if (!socket && retryError && error) *error = retryError;
    }

    if (monitor) nw_path_monitor_cancel(monitor);
    [AQLock lock];
    if (AQActiveConnectWake == attempt.wake) AQActiveConnectWake = nil;
    [AQLock unlock];
  }

  if (cancelSource) {
    dispatch_source_set_event_handler(cancelSource, nil);
    dispatch_source_set_cancel_handler(cancelSource, nil);
  }
  return socket;
}
@end
