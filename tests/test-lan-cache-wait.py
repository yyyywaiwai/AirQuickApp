#!/usr/bin/env python3
"""Run the actual patched Swift request, cancellation, loss and stop methods."""
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
source = root / 'AirQuickCore/.build/nearby-sdk-product/connections/swift/NearbyConnections/Sources/Discoverer.swift'
patch = root / 'scripts/nearby-app/patch-lan-cache-wait.py'
with tempfile.TemporaryDirectory() as tmp:
    tree = Path(tmp)
    path = tree / 'connections/swift/NearbyConnections/Sources/Discoverer.swift'
    path.parent.mkdir(parents=True)
    path.write_text(source.read_text())
    subprocess.run(['python3', str(patch), str(tree)], check=True)
    text = path.read_text()
    assert 'mediums.contains(.wifiLAN) ? 3 : 0' in text
    assert subprocess.run(['python3', str(patch), str(tree)], capture_output=True).returncode != 0
    request = text[text.index('  private final class AQRequest'):text.index('  fileprivate func aqConnected')]
    request = request.replace('mediums.contains(.wifiLAN) ? 3 : 0', 'mediums.contains(.wifiLAN) ? 0.12 : 0')
    stop = text[text.index('  public func stopDiscovery('):text.index('  /// Requests a connection to a discovered remote endpoint.')]
    lost = text[text.index('  func lostEndpoint('):text.index('\n}\n\n/// The `DiscovererDelegate`')]
    prefix = r'''
import Foundation
typealias EndpointID = String
enum Medium: Hashable { case bluetooth, ble, webRTC, wifiLAN, wifiAware, wifiHotspot, wifiDirect, awdl }
class GNCConnectionOptions { var autoUpgradeBandwidth = false; var mediums: GNCSupportedMediums? }
struct GNCSupportedMediums { init(bluetooth: Bool, ble: Bool, webRTC: Bool, wifiLAN: Bool, wifiAware: Bool, wifiHotspot: Bool, wifiDirect: Bool, awdl: Bool) {} }
class InternalConnection { var delegate: AQRequestForwarder?; var aqRetainedDelegate: AQRequestForwarder? }
class AQRequestForwarder { init(owner: Discoverer, requestID: UUID) {} }
class ConnectionManager {
 let queue = DispatchQueue(label: "test-discovery")
 func forgetEpoch(_ epoch: UInt64, endpoint: String) {}
}
class Delegate { func discoverer(_ sender: Discoverer, didLose: String) {} }
class GNCCoreAdapter {
 static let shared = GNCCoreAdapter()
 private let lock = NSLock(); private var _calls = 0
 var calls: Int { lock.lock(); defer { lock.unlock() }; return _calls }
 func requestConnection(toEndpoint: String, endpointInfo: Data, options: GNCConnectionOptions, delegate: InternalConnection, completion: @escaping (Error?) -> Void) {
   precondition(options.autoUpgradeBandwidth == (toEndpoint == "file"))
   lock.lock(); _calls += 1; lock.unlock(); completion(nil)
 }
 func aqRejectConnection(endpoint: String, epoch: UInt64, completion: @escaping (Error?) -> Void) { completion(nil) }
 func aqDisconnect(endpoint: String, epoch: UInt64, completion: @escaping (Error?) -> Void) { completion(nil) }
 func stopDiscovery(completionHandler: ((Error?) -> Void)? = nil) { completionHandler?(nil) }
}
class Discoverer {
 let connectionManager = ConnectionManager(); let delegate: Delegate? = Delegate()
'''
    suffix = r'''
}
func wait() { Thread.sleep(forTimeInterval: 0.25) }
func check(_ value: @autoclosure () -> Bool, _ message: String) { precondition(value(), message) }
let d = Discoverer(), core = GNCCoreAdapter.shared
func request(_ id: UUID, _ medium: Set<Medium> = [.ble, .wifiLAN]) {
 d.aqRequestConnection(to: "peer", using: Data(), mediums: medium, requestID: id, onTerminated: { _ in })
}
let a = UUID(); request(a); d.aqCancelRequest(endpoint: "peer", requestID: a); wait(); check(core.calls == 0, "cancel must prevent connection")
let b = UUID(); request(b); d.lostEndpoint("peer"); wait(); check(core.calls == 0, "BLE loss must invalidate the old request")
let c = UUID(); request(c); d.stopDiscovery(); wait(); check(core.calls == 0, "stop must invalidate request")
let other = Discoverer(); let id = UUID()
other.aqRequestConnection(to: "peer", using: Data(), mediums: [.ble, .wifiLAN], requestID: id, onTerminated: { _ in })
Thread.sleep(forTimeInterval: 0.04); check(core.calls == 0, "must wait for LAN hint")
wait(); check(core.calls == 1, "uncancelled request must start")
let third = Discoverer(); let id2 = UUID()
third.aqRequestConnection(to: "peer", using: Data(), mediums: [.ble], requestID: id2, onTerminated: { _ in })
Thread.sleep(forTimeInterval: 0.06); check(core.calls == 2, "BLE-only retry must start without delay")
Discoverer.aqPrefersBLE = { $0 == "short" }
for peer in ["short", "file"] {
 d.aqRequestConnection(to: peer, using: Data(), mediums: [.ble, .wifiHotspot], requestID: UUID(), onTerminated: { _ in })
}
wait(); check(core.calls == 4, "small payload should skip Wi-Fi upgrade without affecting larger sends")
print("LAN wait cancellation, loss, stop, delay, BLE retry and small payloads: PASS")
'''
    swift = tree / 'Test.swift'
    swift.write_text(prefix + request + stop + lost + suffix)
    binary = tree / 'test'
    subprocess.run(['swiftc', str(swift), '-o', str(binary)], check=True)
    subprocess.run([str(binary)], check=True)
