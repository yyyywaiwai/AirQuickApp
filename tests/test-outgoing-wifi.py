#!/usr/bin/env python3
"""Run the SDK's file-send wait block with a deterministic clock and fake link."""
from pathlib import Path
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[1]
sdk = Path(sys.argv[1]) if len(sys.argv) > 1 else root / '.build/airquick-app/nearby-sdk-product'
source = (sdk / 'connections/implementation/payload_manager.cc').read_text()
section = source.split('  OutgoingInternalPayload* outgoing_payload =', 1)[1]
block = section.split('#if defined(AQ_INGRESS_GATE_EXPERIMENT)', 1)[1].split('#endif', 1)[0]
with tempfile.TemporaryDirectory() as tmp:
    test = Path(tmp) / 'wait.cc'
    test.write_text(r'''
#include <cassert>
#include <cstdint>
#include <string>
#include <vector>

enum class Medium { BLE, BLE_L2CAP, WIFI_LAN, WIFI_HOTSPOT, WIFI_AWARE_R4 };
Medium upgrade_to = Medium::WIFI_HOTSPOT;
struct PayloadTransferFrame {
  struct PayloadHeader { enum Type { FILE, BYTES }; };
};
using Header = PayloadTransferFrame::PayloadHeader;
struct File {
  int size;
  Header::Type type;
  int GetTotalSize() const { return size; }
  Header::Type GetType() const { return type; }
};
struct Pending {
  uint64_t AQEpoch() const { return 7; }
  bool canceled = false;
  bool IsLocallyCanceled() const { return canceled; }
} pending_payload;
struct Client {
  Medium medium;
  bool wifi_hotspot;
  Medium GetConnectedMedium(const std::string&) const { return medium; }
  Client GetUpgradeMediums(const std::string&) const { return *this; }
  uint64_t AQConnectionEpoch(const std::string&) const { return 7; }
} connection;
int now, upgrade_at, cancel_at, errors;
struct SystemClock {
  static int ElapsedRealtime() { return now; }
  static void Sleep(int ms) {
    now += ms;
    if (now == upgrade_at) connection.medium = upgrade_to;
    if (now == cancel_at) pending_payload.canceled = true;
  }
};
namespace absl {
  using Time = int;
  int Seconds(int s) { return s * 1000; }
  int Milliseconds(int ms) { return ms; }
}
struct { bool load() const { return false; } } shutdown_;
enum class OperationResultCode { CONNECTIVITY_GENERIC_WRITING_CHANNEL_IO_ERROR };
enum class PayloadStatus { LOCAL_ERROR };
void HandleFinishedOutgoingPayload(Client*, const std::vector<std::string>&, int, int,
                                   OperationResultCode, PayloadStatus) { ++errors; }

void check(File file, Medium medium, bool hotspot, int upgrade, int cancel,
           int expected_wait, int expected_error = 0) {
  File* outgoing_payload = &file;
  Client* client = &connection;
  connection = {medium, hotspot};
  pending_payload.canceled = false;
  now = errors = 0;
  upgrade_at = upgrade;
  cancel_at = cancel;
  const int next_chunk_offset = 0, payload_header = 0;
  const std::vector<std::string> available_endpoint_ids = {"peer"};
  const int result = [&] {
''' + block + r'''
    return 0;
  }();
  assert(now == expected_wait && errors == expected_error && result == -expected_error);
}
int main() {
  check({2 * 1024 * 1024, Header::FILE}, Medium::BLE_L2CAP, true, 12500, 0, 12500);
  check({1, Header::FILE}, Medium::BLE, true, 0, 150, 150);
  check({1, Header::FILE}, Medium::BLE, true, 0, 0, 60000, 1);
  check({1, Header::FILE}, Medium::BLE, false, 0, 0, 0);
  check({1, Header::FILE}, Medium::WIFI_LAN, true, 0, 0, 0);
  check({1, Header::FILE}, Medium::WIFI_HOTSPOT, true, 0, 0, 0);
  check({0, Header::FILE}, Medium::BLE, true, 0, 0, 0);
  check({1, Header::BYTES}, Medium::BLE, true, 0, 0, 0);
  check({8 * 1024 * 1024, Header::FILE}, Medium::BLE, true, 100, 0, 100);
  upgrade_to = Medium::WIFI_AWARE_R4;
  check({65537, Header::FILE}, Medium::BLE_L2CAP, true, 100, 0, 100);
  check({65537, Header::FILE}, Medium::WIFI_AWARE_R4, true, 0, 0, 0);
}
''')
    binary = Path(tmp) / 'wait'
    subprocess.run(['xcrun', 'clang++', '-std=c++17', '-Wall', '-Wextra', '-Werror',
                    str(test), '-o', str(binary)], check=True)
    subprocess.run([str(binary)], check=True)
print('Outgoing file waits for Hotspot or Aware; cancel, timeout, LAN and BLE-only paths: PASS')
