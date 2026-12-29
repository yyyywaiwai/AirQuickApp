#!/usr/bin/env python3
"""Build the pinned Nearby Aware TCP client in the app, without its generic picker."""
from pathlib import Path
import sys

source = Path(sys.argv[1]) / 'internal/platform/implementation/apple/Mediums/Aware/WiFiAwareMedium.swift'
text = source.read_text()
# The host picks a specific paired peer. Don't compile the SDK's unfiltered UI or fallback.
text = text[:text.index('// MARK: - AwareManager (Objective-C Bridge)')].rstrip() + '\n'
text = text.replace('import DeviceDiscoveryUI  // Private\n', '')
text = text.replace('ConnectionManager', 'AwareConnectionManager')
# Don't enumerate unrelated paired devices for diagnostics on the failure path.
start = text.index('@available(iOS 26.0, *)\nfunc logPairedDevices()')
text = text[:start] + text[text.index('/// Remembers which', start):]
start = text.index('            // A cached pairing record')
text = text[:start] + text[text.index('            wrapper.signalClosed(', start):]

# Match the SDK's send-side high water mark on the single TCP receive loop.
text = text.replace('  func appendIncomingData(_ data: Data) {', '''  private var resumeReceiver: CheckedContinuation<Void, Never>?

  func appendIncomingData(_ data: Data) async {
    if !isClosed && buffer.count >= maxQueueBytes {
      await withCheckedContinuation { resumeReceiver = $0 }
    }
    guard !isClosed else { return }''')
text = text.replace('    buffer.removeFirst(bytesToRead)', '''    buffer.removeFirst(bytesToRead)
    if buffer.count <= lowWaterQueueBytes {
      resumeReceiver?.resume()
      resumeReceiver = nil
    }''')
text = text.replace('    readyContinuation?.resume(\n      throwing: NSError(', '''    resumeReceiver?.resume()
    resumeReceiver = nil
    readyContinuation?.resume(
      throwing: NSError(''')
text = text.replace('fatalError("Concurrent reads not supported on this wrapper")', 'return nil')
assert text.count('resumeReceiver?.resume()') == 3

# Browse only the device the user picked, including after a cached pairing.
text = text.replace('peerDevice: WAPairedDevice? = nil', 'peerDevice: WAPairedDevice')
start = text.index('    let devices: WASubscriberBrowser.Devices')
end = text.index('    let subscriber: WASubscriberBrowser', start)
text = text[:start] + '''    try Task.checkCancellation()
    let devices: WASubscriberBrowser.Devices = .selected([peerDevice])
''' + text[end:]
text = text.replace('if let waEndpoint = resolvedWAEndpoint {',
                    'if let waEndpoint = resolvedWAEndpoint, waEndpoint.device.id == peerDevice.id {')
assert 'waEndpoint.device.id == peerDevice.id' in text and '.allPairedDevices' not in text[text.index('  func browse('):]

# The app requires the public NWEndpoint.wifiAware(port:) API for a negotiated port.
start = text.index('  private func extractUnderlyingNWEndpoint(')
end = text.index('  func setupConnection(', start)
text = text[:start] + text[end:]
start = text.index('    var targetEndpoint: WAEndpoint')
end = text.index('    let connection = NetworkConnection(', start)
text = text[:start] + '''    var targetEndpoint = endpoint
    if port != 0 {
      guard #available(iOS 26.4, *), let value = UInt16(exactly: port),
        let port = NWEndpoint.Port(rawValue: value),
        let remote = nwEndpoint?.wifiAware(port: port),
        remote.device.id == endpoint.device.id else { throw NWError.posix(.EINVAL) }
      targetEndpoint = remote
    }

''' + text[end:]
source.write_text(text)
