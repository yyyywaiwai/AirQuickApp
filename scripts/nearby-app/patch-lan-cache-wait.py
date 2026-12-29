#!/usr/bin/env python3
"""Allow the matching LAN discovery cache time to fill before connecting."""
from pathlib import Path
import sys
path = Path(sys.argv[1]) / 'connections/swift/NearbyConnections/Sources/Discoverer.swift'
text = path.read_text()
def replace(old, new):
    global text
    if text.count(old) != 1:
        raise SystemExit(f'unexpected Discoverer.swift anchor: {old[:90]!r}')
    text = text.replace(old, new, 1)
replace('  public func aqRequestConnection(to endpointID:', '''  // AirQuick calls this on its main connection queue, including on a BLE retry.
  public static var aqPrefersBLE: ((EndpointID) -> Bool)?

  public func aqRequestConnection(to endpointID:''')
replace('let options = GNCConnectionOptions(); options.autoUpgradeBandwidth = mediums.contains(.wifiHotspot)',
        '''let options = GNCConnectionOptions()
      options.autoUpgradeBandwidth = mediums.contains(.wifiHotspot) && Discoverer.aqPrefersBLE?(endpointID) != true''')
replace('''    var cancelled = false
    var epoch: UInt64?''', '''    var cancelled = false
    var started = false
    var epoch: UInt64?''')
replace('''      GNCCoreAdapter.shared.requestConnection(toEndpoint: endpointID, endpointInfo: context, options: options,
                                               delegate: listener) { [weak self] error in
        guard let self = self else { return }
        self.connectionManager.queue.async {
          guard let current = self.aqRequests[endpointID], current.id == requestID else { return }
          NSLog("AirQuickSDK: request result error=%d", error == nil ? 0 : 1)
          completion?(error)
          if error != nil { self.aqFinishRequest(endpointID, requestID) }
        }
      }''', '''      // shortcut: even a cached LAN address waits 3 seconds; use a cache-ready signal if latency matters.
      let delay: TimeInterval = mediums.contains(.wifiLAN) ? 3 : 0
      self.connectionManager.queue.asyncAfter(deadline: .now() + delay) { [weak self] in
        guard let self = self, let current = self.aqRequests[endpointID], current.id == requestID else { return }
        guard !current.cancelled else {
          completion?(NSError(domain: "AirQuickP2P", code: 2))
          self.aqFinishRequest(endpointID, requestID)
          return
        }
        current.started = true
        GNCCoreAdapter.shared.requestConnection(toEndpoint: endpointID, endpointInfo: context, options: options,
                                                 delegate: listener) { [weak self] error in
          guard let self = self else { return }
          self.connectionManager.queue.async {
            guard let current = self.aqRequests[endpointID], current.id == requestID else { return }
            NSLog("AirQuickSDK: request result error=%d", error == nil ? 0 : 1)
            completion?(error)
            if error != nil { self.aqFinishRequest(endpointID, requestID) }
          }
        }
      }''')
replace('''  public func stopDiscovery(completionHandler: ((Error?) -> Void)? = nil) {
    GNCCoreAdapter.shared.stopDiscovery''', '''  public func stopDiscovery(completionHandler: ((Error?) -> Void)? = nil) {
    connectionManager.queue.async { [weak self] in
      guard let self = self else { return }
      for slot in self.aqRequests.values where !slot.started { slot.cancelled = true }
    }
    GNCCoreAdapter.shared.stopDiscovery''')
replace('''  func lostEndpoint(_ endpointID: String) {
    connectionManager.queue.async { [weak self] in
      guard let self = self else { return }
      self.delegate?.discoverer''', '''  func lostEndpoint(_ endpointID: String) {
    connectionManager.queue.async { [weak self] in
      guard let self = self else { return }
      if let slot = self.aqRequests[endpointID], !slot.started { slot.cancelled = true }
      self.delegate?.discoverer''')
path.write_text(text)
