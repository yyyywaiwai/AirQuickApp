#!/usr/bin/env python3
"""Exercise the prepared SDK's R4 offer, role selection and incoming-path guards."""
from pathlib import Path
import plistlib
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
sdk = root / '.build/airquick-app/nearby-sdk-product/connections/implementation'
app = root / 'iosApp/AirQuickApp'
plist = plistlib.loads((app / 'Info.plist').read_bytes())
entitlements = plistlib.loads((app / 'AirQuickApp.entitlements').read_bytes())
assert entitlements['com.apple.developer.wifi-aware'] == ['Subscribe']
assert plist['UIApplicationShortcutItems'][0]['UIApplicationShortcutItemType'] == 'airquick.receive'
service, = plist['WiFiAwareServices']
assert plist['WiFiAwareServices'][service] == {'Subscribable': {}}
assert service in (app / 'AirQuickAware.swift').read_text()
assert service in (sdk / 'mediums/wifi_aware/wifi_aware_bwu_handler.cc').read_text()

pcp = (sdk / 'base_pcp_handler.cc').read_text()
bwu = (sdk / 'bwu_manager.cc').read_text()
prepare = pcp.split('  connection_info.supported_mediums = {Medium::BLE};', 1)[1].split('#endif', 1)[0]
advertise = pcp[pcp.index('  auto conection_info = info;'):pcp.index('  ConnectionsDevice connections_device_frame;')]
select = bwu[bwu.index('      const bool aware ='):bwu.index('\n    }\n  });', bwu.index('      const bool aware ='))]
request = bwu[bwu.index('      std::vector<Medium> request_mediums;'):bwu.index('      if (!channel\n               ->Write(parser::ForBwuPathRequest')]
guard = bwu[bwu.index('  if (client->IsIncomingConnection(endpoint_id)) {\n    auto grant ='):bwu.index('  bool abort_bwu =')]
controller = (sdk / 'offline_service_controller.cc').read_text()
assert 'grant->StartWifiUpgrade()' in controller and 'if (!pending_connection_info.is_incoming &&\n      pending_connection_info.connection_options.auto_upgrade_bandwidth' in pcp

with tempfile.TemporaryDirectory() as tmp:
    test = Path(tmp) / 'aware.cc'
    test.write_text(r'''
#include <algorithm>
#include <cassert>
#include <fcntl.h>
#include <optional>
#include <unistd.h>
#include <vector>
#include "connections/implementation/aq_ingress_policy.h"
using namespace nearby::connections;
std::shared_ptr<AQIngressPolicy> permission;
enum class Medium { BLE, BLE_L2CAP, WIFI_LAN, WIFI_AWARE, WIFI_AWARE_R4, WIFI_HOTSPOT };
using Routes = std::vector<Medium>;
constexpr auto r4 = Medium::WIFI_AWARE_R4, ap = Medium::WIFI_HOTSPOT, ble = Medium::BLE;
struct Role {
  bool subscriber;
  bool hotspot = true;
  void set_support_wifi_hotspot_client(bool b) { hotspot = b; }
  bool support_wifi_aware_subscriber() const { return subscriber; }
  void set_support_wifi_aware_subscriber(bool b) { subscriber = b; }
};
struct Info { std::optional<Role> medium_role; Routes supported_mediums = {ble, ap}; };
struct Media {
  bool helper = true;
  Media& GetWifiHotspot() { return *this; }
  bool IsClientAvailable() { return helper; }
} media, *mediums_ = &media;
Info prepare(bool upgrade) {
  struct { bool auto_upgrade_bandwidth; } connection_options = {upgrade};
  Info connection_info{Role{true}, {ble}};
''' + prepare + r'''
  return connection_info;
}
struct Channel { Medium medium; Medium GetMedium() const { return medium; } } channel;
Info advertise(const Info& info, Channel* endpoint_channel) {
''' + advertise + r'''
  return conection_info;
}
struct OsInfo { enum OS { OTHER, ANDROID } os; OS type() const { return os; } };
struct Caps { bool wifi_aware_r4; bool wifi_hotspot = true; };
struct { Caps allow_upgrade_to; } config_;
struct Client {
  bool incoming, publisher;
  Caps caps;
  std::optional<OsInfo> os;
  bool IsIncomingConnection(int) { return incoming; }
  auto AQIngress(int, int epoch) { return permission && permission->epoch() == epoch ? permission : nullptr; }
  auto GetRemoteOsInfo(int) { return os; }
  Caps GetUpgradeMediums(int) { return caps; }
} remote, *client = &remote;
constexpr int endpoint_id = 1;
bool CanSwitchRoleForMedium(Client*, int, Medium m) { return m == ap || (remote.incoming && remote.publisher); }
#define AQ_BWU_LOG(stage) ((void)0)
Medium initiate() {
#define InitiateBwuForEndpoint(c,e,m,sw) return m
''' + select + r'''
}
Routes offer(Medium channel_medium, Medium proposed_medium, Routes allowed_upgrade_mediums) {
''' + request + r'''
  return request_mediums;
}
struct Path {
  bool valid;
  int tcp;
  bool has_wifi_aware_r4_credentials() const { return valid; }
  const auto& wifi_aware_r4_credentials() const { return *this; }
  int port() const { return tcp; }
};
enum { ignored, rejected, accepted } decision;
Channel* GetChannel(int) { return &channel; }
bool declined = false;
int AQEpoch(int) { return 3; }
bool AQHotspotPrepareJoin(int epoch) { return !declined && epoch == 3; }
void RunUpgradeFailedProtocol(Client*, int, Path) { decision = rejected; }
void incoming(Medium upgrade_medium, Path upgrade_path_info) {
  decision = ignored;
''' + guard + r'''
  decision = accepted;
}
int main(int argc, char** argv) {
  assert(argc == 2);
  const int fd = open(argv[1], O_DIRECTORY | O_RDONLY);
  assert(fd >= 0);
  channel.medium = ble;
  assert(advertise(prepare(true), &channel).supported_mediums == Routes({ble, r4, ap}));
  media.helper = false;
  auto noHotspot = prepare(true);
  assert(advertise(noHotspot, &channel).supported_mediums == Routes({ble, r4}));
  noHotspot.medium_role->subscriber = false;
  assert(advertise(noHotspot, &channel).supported_mediums == Routes({ble}));
  media.helper = true;
  auto shortText = advertise(prepare(false), &channel);
  assert(!shortText.medium_role->hotspot && !shortText.medium_role->subscriber);
  assert(shortText.supported_mediums == Routes({ble}));
  assert(advertise({Role{true}}, &channel).supported_mediums == Routes({ble, r4, ap}));
  assert(advertise({Role{false}}, &channel).supported_mediums == Routes({ble, ap}));
  assert(advertise({}, &channel).supported_mediums == Routes({ble, ap}));
  config_.allow_upgrade_to = {true};
  remote = {true, true, {true}, OsInfo{OsInfo::ANDROID}};
  incoming(ap, {true, 80}); assert(decision == rejected);
  incoming(r4, {true, 0}); assert(decision == rejected);
  auto grant = [&](int epoch, std::vector<AQFileSpec> files) {
    permission = AQIngressPolicy::Create(epoch, fd, argv[1], files);
    assert(permission && !permission->AllowsWifiUpgrade());
    return permission->StartWifiUpgrade();
  };
  assert(!grant(3, {{1, 65536, "small"}}));
  incoming(ap, {true, 80}); assert(decision == rejected);
  assert(!grant(3, {{1, 4096, "text", AQContentKind::kText}}));
  assert(!grant(3, {{1, 4096, "url", AQContentKind::kURL}}));
  assert(grant(3, {{1, 4097, "text", AQContentKind::kText}}));
  assert(grant(3, {{1, 2, "a"}, {2, 1, "b"}}));
  assert(grant(3, {{1, 1, "file", AQContentKind::kFile, "directory"}}));
  assert(grant(2, {{1, 65537, "stale"}}));
  incoming(r4, {true, 0}); assert(decision == rejected);
  assert(grant(3, {{1, 65537, "large"}}));
  assert(!permission->StartWifiUpgrade());
  incoming(r4, {true, 0}); assert(decision == accepted);
  incoming(ap, {true, 80}); assert(decision == accepted);
  permission->Revoke();
  incoming(ap, {true, 80}); assert(decision == rejected);
  close(fd);
  assert(initiate() == r4 && offer(ble, r4, {r4, ap}) == Routes({r4, ap}));
  remote.publisher = false;
  assert(initiate() == ap && offer(ble, ap, {r4, ap}) == Routes({ap}));
  remote.publisher = true;
  remote.caps = {false};
  assert(initiate() == ap);
  remote.incoming = false;
  assert(offer(Medium::BLE_L2CAP, ap, {ap}) == Routes({r4, ap}));
  remote.caps = {false, false};
  incoming(r4, {true, 80}); assert(decision == rejected);
  incoming(ap, {true, 80}); assert(decision == rejected);
  remote.caps = {false, true};
  declined = true;
  incoming(ap, {true, 80}); assert(decision == rejected);
  declined = false;
  incoming(ap, {true, 80}); assert(decision == accepted);
  incoming(r4, {true, 0}); assert(decision == accepted);
  incoming(r4, {true, 65535}); assert(decision == accepted);
  incoming(r4, {true, -1}); assert(decision == rejected);
  incoming(r4, {true, 65536}); assert(decision == rejected);
  incoming(r4, {false, 0}); assert(decision == rejected);
  incoming(Medium::WIFI_AWARE, {true, 0}); assert(decision == rejected);
  remote.os.reset();
  assert(offer(ble, ap, {ap}) == Routes({ap}));
  incoming(r4, {true, 0}); assert(decision == rejected);
  remote.os = OsInfo{OsInfo::ANDROID};
  config_.allow_upgrade_to = {false};
  assert(offer(ble, ap, {ap}) == Routes({ap}));
  incoming(r4, {true, 0}); assert(decision == rejected);
  config_.allow_upgrade_to = {true};
  channel.medium = Medium::WIFI_LAN;
  auto lan = advertise({Role{true}}, &channel);
  assert(!lan.medium_role->subscriber && lan.supported_mediums == Routes({ble, ap}));
  assert(offer(channel.medium, ap, {ap}) == Routes({ap}));
  incoming(r4, {true, 0}); assert(decision == ignored);
  channel.medium = r4;
  incoming(r4, {true, 0}); assert(decision == ignored);
}
''')
    subprocess.run(['clang++', '-std=c++17', '-I', str(sdk.parents[1]), str(test),
                    str(sdk / 'aq_ingress_policy.cc'), '-o', str(test.with_suffix(''))], check=True)
    subprocess.run([str(test.with_suffix('')), tmp], check=True)
    # Exercise the actual socket actor without an iOS radio or a paired device.
    swift = (sdk.parents[1] / 'internal/platform/implementation/apple/Mediums/Aware/WiFiAwareMedium.swift').read_text()
    assert 'logPairedDevices' not in swift and '.selected([peerDevice])' in swift
    actor = swift[swift.index('actor InternalConnectionWrapper'):swift.index('// MARK: - Internal Listener Actor')]
    probe = Path(tmp) / 'pressure.swift'
    probe.write_text('''import Foundation
import os
struct WiFiAwareConnection { func send(_ data: Data) async throws { fatalError() } }
''' + swift[swift.index('struct LocalLogger'):swift.index('/// Builds the error')] + actor + '''
extension InternalConnectionWrapper {
  var paused: Bool { resumeReceiver != nil }
  var reading: Bool { continuation != nil }
}
@main struct Test {
  static func main() async {
    let stream = InternalConnectionWrapper()
    let high = Data(repeating: 7, count: 256 * 1024)
    await stream.appendIncomingData(high)
    let next = Task { await stream.appendIncomingData(Data([1])) }
    while !(await stream.paused) { await Task.yield() }
    let head = await stream.readMaxLength(high.count)
    await next.value
    let tail = await stream.readMaxLength(16)
    precondition(head == high && tail == Data([1]))
    await stream.appendIncomingData(high)
    let pending = Task { await stream.appendIncomingData(Data([2])) }
    while !(await stream.paused) { await Task.yield() }
    await stream.close()
    await pending.value
    let drained = await stream.readMaxLength(high.count + 1)
    let eof = await stream.readMaxLength(1)
    precondition(drained == high && eof == nil)
    let empty = InternalConnectionWrapper()
    let read = Task { await empty.readMaxLength(1) }
    while !(await empty.reading) { await Task.yield() }
    await empty.signalClosed()
    let closed = await read.value
    precondition(closed == nil)
  }
}
''')
    subprocess.run(['swiftc', '-parse-as-library', str(probe), '-o', str(probe.with_suffix(''))], check=True)
    subprocess.run([str(probe.with_suffix(''))], timeout=10, check=True)
print('Wi-Fi Aware R4 negotiation, fallback, socket backpressure and EOF tests passed')
