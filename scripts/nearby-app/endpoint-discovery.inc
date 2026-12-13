// AirQuickApp: a route is usable only with a complete Quick Share advertisement.
namespace {

// Keep the wire bounds in sync with AirQuickCore's EndpointInfo. The SDK also
// delivers short, nameless BLE advertisements. They are not identity updates.
const char* AQDiscoveryRejection(const ByteArray& info) {
  if (info.size() <= 17) return "short_info";
  if (info.size() > 131) return "oversize_info";
  const auto* bytes = reinterpret_cast<const UInt8*>(info.data());
  if ((bytes[0] >> 5) > 1) return "version";
  const bool hidden = (bytes[0] & 0x10) != 0;
  size_t offset = 17;
  if (!hidden) {
    const size_t length = bytes[offset++];
    if (!length) return "empty_name";
    if (length > info.size() - offset) return "truncated_name";
    CFStringRef name = CFStringCreateWithBytes(kCFAllocatorDefault, bytes + offset,
                                               length, kCFStringEncodingUTF8, false);
    if (!name) return "invalid_utf8";
    const auto spaces = CFCharacterSetGetPredefined(kCFCharacterSetWhitespaceAndNewline);
    bool visible = false;
    bool control = false;
    for (CFIndex i = 0; i < CFStringGetLength(name); ++i) {
      UniChar ch = CFStringGetCharacterAtIndex(name, i);
      control |= ch < 32 || (ch >= 127 && ch <= 159);
      visible |= !CFCharacterSetIsCharacterMember(spaces, ch);
    }
    CFRelease(name);
    if (control || !visible) return "invalid_name";
    offset += length;
  }
  bool encrypted_qr = false;
  while (offset < info.size()) {
    if (info.size() - offset < 2) return "truncated_tlv";
    const auto type = bytes[offset++];
    const auto length = bytes[offset++];
    if (length > info.size() - offset) return "truncated_tlv";
    // A hidden QR name needs a nonce, ciphertext and tag. Only the Swift
    // QR session can authenticate it; it never becomes a public name.
    encrypted_qr |= type == 1 && length > 12 + 16;
    offset += length;
  }
  return hidden && !encrypted_qr ? "hidden" : nullptr;
}

void AQDiscoveryLog(Medium medium, const ByteArray& info, const char* action) {
  const int type = info.size() >= 17 ? (static_cast<UInt8>(info.data()[0]) >> 1) & 7 : -1;
  os_log(OS_LOG_DEFAULT, "AQDiscovery: via=%{public}s bytes=%{public}zu type=%{public}d action=%{public}s",
         medium == Medium::WIFI_LAN ? "lan" : "ble", info.size(), type, action);
}

}  // namespace

void BasePcpHandler::OnEndpointFound(
    ClientProxy* client, std::shared_ptr<DiscoveredEndpoint> endpoint) {
  const auto medium = endpoint->medium;
  if (medium != Medium::BLE && medium != Medium::WIFI_LAN) return;
  const auto& id = endpoint->endpoint_id;
  const auto& info = endpoint->endpoint_info;
  // The four-byte ID crosses the NSString bridge. Reject embedded NULs and
  // non-printable bytes instead of letting invalid IDs alias another peer.
  if (id.size() != 4 || !std::all_of(id.begin(), id.end(), [](unsigned char c) {
        return c >= 0x21 && c <= 0x7e;
      })) {
    AQDiscoveryLog(medium, info, "invalid_id");
    return;
  }
  if (const char* reason = AQDiscoveryRejection(info)) {
    AQDiscoveryLog(medium, info, reason);
    return;
  }

  MutexLock lock(&discovered_endpoint_mutex_);
  auto range = discovered_endpoints_.equal_range(id);
  const bool hidden = (info.data()[0] & 0x10) != 0;
  bool publish = range.first == range.second;
  // One identity per ID: the SDK tries every cached route when connecting.
  // Never route a request to a different advertisement on an ID match alone.
  for (auto it = range.first; it != range.second; ++it) {
    const auto& known = it->second;
    if (known->service_id != endpoint->service_id) {
      AQDiscoveryLog(medium, info, "service_conflict");
      return;
    }
    if (known->endpoint_info != info) {
      // A full BLE identity takes precedence over conflicting Bonjour data.
      // Bonjour TXT changes deliver lost(old) before found(new).
      if (medium != known->medium && (medium == Medium::WIFI_LAN || hidden)) {
        AQDiscoveryLog(medium, info, "identity_conflict");
        return;
      }
      publish = true;
    } else if (known->medium == medium) {
      StopEndpointLostByMediumAlarm(id, medium);
      AQDiscoveryLog(medium, info, "duplicate");
      return;
    }
  }
  if (publish && range.first != range.second) {
    AQDiscoveryLog(medium, info, "replace_identity");
    client->OnEndpointLost(endpoint->service_id, id);
    discovered_endpoints_.erase(id);
  }
  discovered_endpoints_.emplace(id, endpoint);
  StopEndpointLostByMediumAlarm(id, medium);
  if (publish) {
    AQDiscoveryLog(medium, info, hidden ? "qr_only" : "publish");
    client->OnEndpointFound(endpoint->service_id, id, info, medium);
  } else {
    AQDiscoveryLog(medium, info, "merge");
  }
}

void BasePcpHandler::OnEndpointLost(
    ClientProxy* client, const BasePcpHandler::DiscoveredEndpoint& endpoint) {
  MutexLock lock(&discovered_endpoint_mutex_);
  auto range = discovered_endpoints_.equal_range(endpoint.endpoint_id);
  for (auto it = range.first; it != range.second; ++it) {
    const auto& known = it->second;
    if (known->medium != endpoint.medium) continue;
    if (known->service_id != endpoint.service_id ||
        known->endpoint_info != endpoint.endpoint_info) {
      AQDiscoveryLog(endpoint.medium, endpoint.endpoint_info, "stale_loss");
      return;
    }
    const bool last = discovered_endpoints_.count(endpoint.endpoint_id) == 1;
    AQDiscoveryLog(endpoint.medium, endpoint.endpoint_info, last ? "remove" : "keep_other");
    if (last) client->OnEndpointLost(endpoint.service_id, endpoint.endpoint_id);
    discovered_endpoints_.erase(it);
    return;
  }
}

void BasePcpHandler::OnInstantLost(ClientProxy* client,
                                   const std::string& endpoint_id,
                                   const ByteArray& endpoint_info) {
  // Called by BlePeripheralInstantLostHandler. This is not a Bonjour removal.
  for (auto* endpoint : GetDiscoveredEndpoints(endpoint_id)) {
    if (endpoint->medium == Medium::BLE && endpoint->endpoint_info == endpoint_info) {
      OnEndpointLost(client, *endpoint);
      return;
    }
  }
}
