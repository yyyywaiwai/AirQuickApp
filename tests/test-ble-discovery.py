#!/usr/bin/env python3
"""Run the app's patched Nearby callbacks against stub client and route storage."""
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
relative = 'connections/implementation/base_pcp_handler.cc'
source = root / 'AirQuickCore/.build/nearby-sdk-product' / relative
patch = root / 'scripts/nearby-app/patch-ble-discovery.py'
with tempfile.TemporaryDirectory() as tmp:
    tree = Path(tmp)
    path = tree / relative
    path.parent.mkdir(parents=True)
    path.write_text(source.read_text())
    apply = ['python3', str(patch), str(tree)]
    subprocess.run(apply, check=True)
    text = path.read_text()
    methods = text[text.index('// AirQuickApp: a route'):text.index('Status BasePcpHandler::UpdateAdvertisingOptions(')]
    prefix = r'''
#include <CoreFoundation/CFCharacterSet.h>
#include <CoreFoundation/CFString.h>
#include <algorithm>
#include <cassert>
#include <map>
#include <memory>
#include <string>
#include <vector>
using ByteArray = std::string;
enum class Medium { BLE, WIFI_LAN, OTHER };
static std::string action;
#define os_log(log,fmt,medium,bytes,type,result) (::action = result)
struct MutexLock { explicit MutexLock(int*) {} };
struct ClientProxy {
  int found=0, lost=0;
  std::map<std::string, ByteArray> active;
  void OnEndpointFound(const std::string&, const std::string& id, const ByteArray& info, Medium) {
    assert(active.emplace(id, info).second); ++found;
  }
  void OnEndpointLost(const std::string&, const std::string& id) {
    assert(active.erase(id)==1); ++lost;
  }
};
struct BasePcpHandler {
  struct DiscoveredEndpoint { std::string endpoint_id, endpoint_info, service_id; Medium medium; };
  int discovered_endpoint_mutex_ = 0;
  std::multimap<std::string, std::shared_ptr<DiscoveredEndpoint>> discovered_endpoints_;
  void StopEndpointLostByMediumAlarm(const std::string&, Medium) {}
  std::vector<DiscoveredEndpoint*> GetDiscoveredEndpoints(const std::string& id) {
    std::vector<DiscoveredEndpoint*> result;
    for (auto& [key, route] : discovered_endpoints_)
      if (id == key) result.push_back(route.get());
    return result;
  }
  void OnEndpointFound(ClientProxy*, std::shared_ptr<DiscoveredEndpoint>);
  void OnEndpointLost(ClientProxy*, const DiscoveredEndpoint&);
  void OnInstantLost(ClientProxy*, const std::string&, const ByteArray&);
};
'''
    suffix = r'''
using namespace std::string_literals;
constexpr auto LAN = Medium::WIFI_LAN;
constexpr auto BLE = Medium::BLE;
auto ep(Medium m, const ByteArray& info, std::string id="ABCD", std::string service="service") {
  return std::make_shared<BasePcpHandler::DiscoveredEndpoint>(
      BasePcpHandler::DiscoveredEndpoint{id, info, service, m});
}
ByteArray named(std::string name) {
  // v0, name present, type computer; 16 bytes of salt and metadata key hash.
  return "\x06"s + std::string(16, '\0') + char(name.size()) + name;
}
int main() {
  const auto pc = named("自宅 PC") + "\x03\x02\x00\x01"s;
  const auto changed = named("another");
  const auto fast = std::string(17, '\0');
  const auto hidden = "\x36"s + std::string(16, '\0');
  auto lan = ep(LAN,pc), ble = ep(BLE,pc);
  // Both arrival orders and both loss orders. Never report an intermediate
  // lost event: that would cancel a pending delayed connection in Discoverer.
  for (bool lanFirst : {false,true}) for (bool loseLan : {false,true}) {
    ClientProxy c; BasePcpHandler h;
    auto first = lanFirst ? lan : ble, second = lanFirst ? ble : lan;
    h.OnEndpointFound(&c,first);
    assert(action=="publish" && c.found==1 && c.active.at("ABCD")==pc);
    assert(h.GetDiscoveredEndpoints("ABCD").front()->medium==first->medium);
    h.OnEndpointFound(&c,second);
    assert(action=="merge");
    h.OnEndpointFound(&c,first); h.OnEndpointFound(&c,second);
    assert(action=="duplicate" && c.found==1 && h.discovered_endpoints_.size()==2);
    auto lost = loseLan ? lan : ble, other = loseLan ? ble : lan;
    h.OnEndpointLost(&c,*lost); h.OnEndpointLost(&c,*lost);
    assert(c.lost==0 && h.discovered_endpoints_.size()==1);
    assert(h.GetDiscoveredEndpoints("ABCD").front()->medium==other->medium);
    h.OnEndpointLost(&c,*other);
    assert(c.lost==1 && c.active.empty() && h.discovered_endpoints_.empty());
  }
  {
    ClientProxy c; BasePcpHandler h;
    // Windows repro: short BLE, Bonjour TXT, another short BLE, failed probe,
    // delayed BLE loss. Only the real LAN service removal may hide the PC.
    h.OnEndpointFound(&c,ep(BLE,fast)); h.OnEndpointFound(&c,ep(LAN,""));
    assert(c.found==0 && h.discovered_endpoints_.empty());
    h.OnEndpointFound(&c,lan); h.OnEndpointFound(&c,ep(BLE,fast));
    h.OnEndpointLost(&c,*ep(BLE,fast)); h.OnInstantLost(&c,"ABCD",pc);
    assert(c.found==1 && c.lost==0 && h.discovered_endpoints_.size()==1);
    h.OnEndpointFound(&c,ble);
    h.OnInstantLost(&c,"ABCD",fast); assert(h.discovered_endpoints_.size()==2);
    h.OnInstantLost(&c,"ABCD",pc);
    assert(c.lost==0 && h.discovered_endpoints_.size()==1 && action=="keep_other");
    h.OnEndpointLost(&c,*lan); assert(c.lost==1);
  }
  {
    ClientProxy c; BasePcpHandler h;
    h.OnEndpointFound(&c,ble);
    h.OnEndpointFound(&c,ep(LAN,changed)); assert(action=="identity_conflict");
    h.OnEndpointFound(&c,ep(LAN,pc,"ABCD","different")); assert(action=="service_conflict");
    assert(h.discovered_endpoints_.size()==1 && c.found==1 && c.lost==0);
    h.OnEndpointFound(&c,ep(BLE,changed)); h.OnEndpointLost(&c,*ble);
    assert(action=="stale_loss" && c.active.at("ABCD")==changed);
    assert(c.found==2 && c.lost==1 && h.discovered_endpoints_.size()==1);
    h.OnEndpointFound(&c,ep(LAN,changed,"WXYZ"));
    assert(c.active.size()==2); // Never coalesce two IDs by display name.
  }
  {
    ClientProxy c; BasePcpHandler h;
    h.OnEndpointFound(&c,lan);
    h.OnEndpointFound(&c,ep(LAN,changed));
    h.OnEndpointLost(&c,*lan); assert(action=="stale_loss" && c.active.at("ABCD")==changed);
    h.OnEndpointFound(&c,ble);
    assert(h.discovered_endpoints_.size()==1 && c.active.at("ABCD")==pc);
    h.OnEndpointLost(&c,*ep(LAN,changed)); assert(c.active.size()==1);
  }
  {
    ClientProxy c; BasePcpHandler h;
    auto invalid = [&](ByteArray info, const char* reason) {
      h.OnEndpointFound(&c,ep(LAN,info)); assert(action==reason);
      assert(c.found==0 && h.discovered_endpoints_.empty());
    };
    invalid("", "short_info"); invalid(fast, "short_info");
    invalid(named(""), "empty_name"); invalid(named("\xff"), "invalid_utf8");
    invalid(named(" \xe3\x80\x80"), "invalid_name"); invalid(named("a\0b"s), "invalid_name");
    invalid(fast + "\xff"s, "truncated_name");
    invalid(pc + "\x01"s, "truncated_tlv"); invalid(pc + "\x01\x04x"s, "truncated_tlv");
    invalid(named(std::string(114,'x')), "oversize_info");
    auto unsupported = pc; unsupported[0] = 0x46;
    invalid(unsupported, "version"); invalid(hidden + "\x03\x01\x01"s, "hidden");
    invalid(hidden + "\x01\x10"s + std::string(16, 'x'), "hidden");
    h.OnEndpointFound(&c,ep(LAN,pc,"AB\0D"s)); assert(action=="invalid_id");
    h.OnEndpointFound(&c,ep(LAN,pc,"ABC")); assert(action=="invalid_id");
    h.OnEndpointFound(&c,ep(Medium::OTHER,pc)); assert(c.found==0);
    h.OnEndpointFound(&c,ep(LAN,named(std::string(113,'x')))); assert(c.found==1);
    // Never turn a hidden QR into a public name. Only Swift can decrypt it.
    auto encrypted = hidden + "\x01\x1d"s + std::string(29,'x');
    h.OnEndpointFound(&c,ep(BLE,encrypted));
    assert(action=="identity_conflict" && c.found==1 && c.lost==0);
    h.OnEndpointFound(&c,ep(BLE,encrypted,"QRST"));
    assert(action=="qr_only" && c.active.at("QRST")==encrypted);
  }
}
'''
    cpp = tree / 'test.cc'
    cpp.write_text(prefix + methods + suffix)
    binary = tree / 'test'
    subprocess.run(['clang++', '-std=c++17', str(cpp), '-framework', 'CoreFoundation',
                    '-o', str(binary)], check=True)
    subprocess.run([str(binary)], check=True)
    assert subprocess.run(apply, capture_output=True).returncode != 0
    path.write_text(source.read_text().replace('bool is_range_empty = range.first', 'bool changed = range.first'))
    assert subprocess.run(apply, capture_output=True).returncode != 0
print('BLE/LAN publication, route merging, independent loss, visibility and QR: PASS')
