# AirQuickApp

English | [日本語](README.ja.md)

![AirQuickApp](docs/images/header-expressive.png)

[![Download on the App Store](https://tools.applemediaservices.com/api/badges/download-on-the-app-store/black/en-us)](https://apps.apple.com/app/airquickapp/id6831516280)

AirQuickApp is a Quick Share compatible app for non-jailbroken iPhone and iPad: send and receive files, photos and videos with Android devices running Quick Share. The UI is Compose Multiplatform + Material 3 Expressive; transport, file handling and sounds are Swift, sharing the transport core with the [AirQuick](https://github.com/yyyywaiwai/AirQuickTweak) jailbreak tweak.

You can pick a nearby device or [share by QR code](#share-by-qr-code). This is not an official Google app and does not support Google account integration.

| Item | Value |
|---|---|
| App name | AirQuickApp ([App Store](https://apps.apple.com/app/airquickapp/id6831516280)) |
| Bundle ID | `com.yyyywaiwai.AirQuickApp` |
| iOS | 16.0 or later |
| Version | 1.0.0 (build 14) |
| Devices | arm64; arm64 Simulator only (no x86_64 Simulator) |
| Languages | English (default), Japanese, Simplified Chinese, Polish. Follows the iOS language; no in-app switch |
| Appearance | Light/dark follows iOS |

## Screenshots

<img src="docs/images/en-US.jpg" alt="Sending, receiving and managing downloads in AirQuickApp on iPhone and iPad" width="660">

## How it works

AirQuickApp finds nearby devices over Bluetooth Low Energy (BLE) and Bonjour. When a transfer needs Wi-Fi, the main app prefers these routes:

1. **Same LAN**: both devices can already reach each other on the local network.
2. **Wi-Fi Aware**: compatible devices connect directly, without a shared LAN or a hotspot.
3. **Android transfer Wi-Fi**: the Apple device joins a temporary network created by Android.

Wi-Fi Aware requires a compatible iPhone or iPad running iOS or iPadOS 26.4 or later and an Android implementation of Quick Share that can publish a Wi-Fi Aware R4 service. [Android reports R4 pairing support separately from basic Wi-Fi Aware support](https://developer.android.com/reference/android/net/wifi/aware/Characteristics#isAwarePairingSupported()). Quick Share negotiates the actual route.

**Small transfers stay on BLE if the LAN is unavailable.** In the main app, this applies in both directions to a single text or URL of up to 4 KiB (UTF-8), or a single file of up to 64 KiB outside a folder. No pairing or network change is requested.

When receiving larger items, the app waits for you to accept before requesting a Wi-Fi upgrade. Decline the network prompt once and it won’t appear again for that transfer. Android may continue sending over the slower BLE link. The app removes the temporary network configuration after use. If Auto-Join is off for your usual network, you may need to select it again in Settings.

### The parts

```mermaid
flowchart TB
    subgraph APP["AirQuickApp"]
        UI["Screen<br/>Compose UI in Kotlin (shared/)"]
        BRIDGE["AppBridge<br/>JSON messages: commands down, events up"]
        HOST["Swift host (iosApp/)<br/>file and photo pickers, saving to Photos, sounds, background task"]
        TRANSPORT["AirQuickTransport"]
        CORE["AirQuickCore<br/>shared Quick Share transport"]
        SDK["Google Nearby Connections SDK"]
        UI <--> BRIDGE
        BRIDGE <--> HOST
        HOST --> TRANSPORT
        TRANSPORT --> CORE
        CORE --> SDK
    end
    subgraph EXT["Share extension"]
        EXTUI["Opened from the share sheet of another app<br/>send screen only, same Compose UI and AppBridge"]
        EXTTR["The same AirQuickTransport, AirQuickCore and SDK code<br/>no entitlement for joining a Wi-Fi network"]
        EXTUI <--> EXTTR
    end
    ANDROID["Quick Share on the Android device"]
    SDK <-->|"Bluetooth LE"| ANDROID
    SDK <-->|"Same LAN"| ANDROID
    SDK <-->|"Wi-Fi Aware R4"| ANDROID
    SDK <-->|"Android transfer Wi-Fi"| ANDROID
    EXTTR <-->|"Bluetooth LE and same LAN only"| ANDROID
```

The screen is written in Kotlin with Compose Multiplatform (`shared/`). It does not call iOS itself: it exchanges JSON messages with the Swift side through `AppBridge`. Commands such as "start discovery" or "send these files to this device" go to Swift, and events such as "devices found" or "transfer progress" come back.

The Swift host (`iosApp/`) does what needs iOS APIs: the file and photo pickers, saving to the photo library, sounds, and asking iOS for background time. Its `AirQuickTransport` turns the transfer commands into calls to [AirQuickCore](https://github.com/yyyywaiwai/AirQuickCore), the transport core shared with the AirQuick tweak. AirQuickCore drives Google's Nearby Connections SDK. The main app's `AirQuickAware` handles Wi-Fi Aware pairing and connection.

The share extension is a second entry point into the same code. It is a separate app extension target (`iosApp/project.yml`) that iOS starts from the share sheet of another app. It shows only the send screen and is built from the same `AirQuickTransport`, AirQuickCore and SDK sources. Only the main app is signed with `com.apple.developer.networking.HotspotConfiguration`. To send from the share sheet, the two devices must be able to reach each other over the same LAN.

We tested a share extension signed with that entitlement on an iPad Air M2 (iPadOS 27.0.1) sending to a Xiaomi 14 (Android 16). No prompt appeared to join Android’s `DIRECT-` network, and `applyConfiguration` returned `NEHotspotConfigurationErrorDomain` code 11. Over a shared LAN, the same 12 MiB file arrived with a matching SHA-256 hash.

### One transfer, step by step

The diagram shows sending to Android without a QR code. When receiving, Android initiates the connection and announces the items. If a hotspot is used, Android always creates it and the iPhone or iPad joins it.

```mermaid
sequenceDiagram
    participant I as iPhone or iPad (AirQuickApp, sender)
    participant A as Android device (Quick Share, receiver)
    Note over I,A: Find (either source is enough)
    A-->>I: BLE advertisement with device information
    A-->>I: Bonjour (mDNS) answer with device information and the LAN service
    Note over I,A: Connect
    I->>A: Connection request, over the LAN if the address is known, otherwise over BLE
    I->>A: Key exchange (UKEY2)
    A->>I: Key exchange (UKEY2)
    Note over I,A: Both devices can now show the same 4-digit confirmation code
    opt No LAN and not a small transfer (main app only)
        alt Android selects Wi-Fi Aware R4
            A-->>I: Publish the service
            I->>A: Pair if needed and connect directly
        else Android selects a hotspot
            A-->>I: Pass the network name and password
            I->>A: Join the transfer Wi-Fi after iOS confirmation
        end
        Note over I,A: No fixed order between this block and the code check below
    end
    Note over I,A: Agree
    I->>A: What will be sent: names and sizes
    Note over A: The receiver compares<br/>the codes and accepts
    A->>I: Accepted
    Note over I,A: Transfer
    I->>A: File data over the selected connection
    Note over I,A: Both devices show the result
```

1. The app lists a device when it receives a valid public device name over BLE or Bonjour (mDNS on the same LAN). If the endpoint ID and device information match on both paths, the device appears once and stays listed as long as either path remains available.
2. To connect, the app first waits up to 3 seconds for that LAN address. If the address is known and the LAN connection succeeds, the whole transfer runs over the LAN. If the LAN connection fails, the main app can try BLE if it also found the device there. The share sheet uses BLE only for discovery: if its first LAN connection fails before a session starts, it retries over LAN once instead of sending the file over BLE.
3. The two devices run UKEY2, the key exchange Quick Share uses: each side sends a public key, and both arrive at the same secret without sending the secret itself. Each device then computes the 4-digit confirmation code from the result.
4. For larger transfers over BLE, the app negotiates a faster link with Quick Share. For Wi-Fi Aware, Android publishes the service and the app connects to a [paired device](https://developer.apple.com/documentation/WiFiAware/Connecting-paired-devices) selected by the user. For a hotspot, iOS asks whether to join the temporary network. Pairing or joining is separate from accepting the transfer. If a connection fails, whether another route is offered depends on the other device.
5. The sender announces what it will send. The receiver checks the confirmation code and accepts or declines.
6. After the receiver accepts, the file data is sent, and both devices show the result.

### Which path is used

The chart shows sending files from an iPhone or iPad without a QR code. When receiving, the Android device starts the connection. Android is the Wi-Fi Aware publisher in either direction.

```mermaid
flowchart TD
    START(["Look for a device to send to"])
    FOUND{"Valid public device name received over BLE or Bonjour?"}
    NOLIST["The device is not listed"]
    BLE{"Is a BLE route available?"}
    LAN{"Matching LAN address found and LAN connection succeeds (share sheet: one retry)?"}
    SAMELAN(["Transfer over the same LAN"])
    WHERE{"Sending from the app or from the share sheet?"}
    SHARE["Share sheet: the transfer Wi-Fi is not available. Open the app and send from there"]
    SMALL{"One file up to 64 KiB, not in a folder?"}
    DIRECT(["Transfer over BLE"])
    BLECONN{"Did Quick Share select Wi-Fi Aware R4?"}
    AWARE(["Transfer directly over Wi-Fi Aware with the paired device"])
    AP["The Android device creates a transfer Wi-Fi network"]
    PROMPT{"iOS asks to join the network. Confirmed within 30 seconds?"}
    HOTSPOT(["Transfer over the Android transfer Wi-Fi"])
    STOP(["The attempt ends"])
    START --> FOUND
    FOUND -->|"No"| NOLIST
    FOUND -->|"Yes, device selected"| LAN
    LAN -->|"Yes"| SAMELAN
    LAN -->|"No"| WHERE
    WHERE -->|"Share sheet"| SHARE
    WHERE -->|"App"| BLE
    BLE -->|"Yes"| SMALL
    SMALL -->|"Yes"| DIRECT
    SMALL -->|"No"| BLECONN
    BLE -->|"No"| STOP
    BLECONN -->|"Yes"| AWARE
    BLECONN -->|"No, hotspot selected"| AP
    AP --> PROMPT
    PROMPT -->|"Yes"| HOTSPOT
    PROMPT -->|"No"| STOP
```

Having the same network name (SSID) is not treated as being on the same LAN. What counts is whether the LAN address is resolved and the LAN connection succeeds. For the same reason, two devices on the same LAN can still end up on the Android transfer Wi-Fi when the LAN address is not resolved in time.

| | Same LAN | Wi-Fi Aware R4 | Android transfer Wi-Fi |
|---|---|---|---|
| What it needs | LAN with device-to-device traffic and multicast | Support on both devices and in Quick Share | Wi-Fi on both devices |
| Extra iOS confirmation | None | Pairing if needed | Join the network |
| Where it is available | App and share sheet | App only | App only |

### Confirmation code

Unless you pair by QR code, both devices show a 4-digit confirmation code before the transfer. Each device computes it on its own from the result of the UKEY2 key exchange, so two devices that exchanged keys with each other show the same code. If the other device shows a different code, the request on your screen did not come from that device: decline it. The code tells you which device is on the other end. It says nothing about how the file data is protected on the way.

### In the background

Starting a send and accepting a receive both have to happen while the app is open. After that the transfer continues in the background only for as long as iOS lets the app run. When a transfer starts, the app asks iOS for that time in two ways: a background task (`UIApplication.beginBackgroundTask`), which gives a limited amount of time, and, on iOS 26 or later, a continued-processing task (`BGContinuedProcessingTask`), for which iOS shows a progress display that also lets you stop the transfer. If iOS ends the time before the transfer is done, the app cancels what is still in progress and shows it as failed. New devices and new receive requests are not discovered in the background. [Background transfers](#background-transfers) describes the same behaviour from the user's side.

### Where received files go

When you receive a single folder, the app preserves its name and subfolders under `Documents/Received/`. If a folder with that name already exists, the app adds a number, for example `Album (1)`, rather than overwriting it. Photos and videos inside the folder stay there.

For other transfers, the app creates a new folder per transfer. By default, it adds individually received photos and videos to the photo library and removes the app's copy only after a successful import. Files that stay in the app are available in **Downloads** and in the Files app.

## Usage

### Pick a nearby device

1. Turn on Bluetooth and Wi-Fi on both devices, and allow the app to use Bluetooth and the local network.
2. On the receiving device, open **Receive**. For Android Quick Share, make the device discoverable to others.
3. On the sending device, open **Send** → **Select files** or **Select from Photos**, pick the items, then pick the destination device. For text, choose **Enter text**, type or paste it, tap **OK**, then pick the device.
4. Compare the confirmation codes on both devices. If they match, tap **Accept** on the receiver.
5. If iOS asks you to pair or join a temporary network, check the other device and follow the prompt. This can happen before step 4 when sending from the app. Received files open from Photos, the app's **Downloads**, or the Files app, depending on the destination.

Folders can also be picked from **Select files**. A folder sends up to 1,024 files (4 GiB total) across all subfolders. Hidden files and empty folders are skipped. Folders containing symbolic links are rejected.

On first launch the app shows a one-page introduction: how it works, how to connect, and the share-sheet limitation. The "?" button in the top bar shows how the app works and what it requires.

### Start receiving directly

- **Home Screen**: touch and hold AirQuickApp and choose **Receive**.
- **Control Center** (iOS or iPadOS 18 or later): add **Receive with AirQuickApp**.
- **NFC tag**: on a compatible iPhone, register a tag in **Shortcuts → Automation → NFC**. Add **Open AirQuickApp Screen** and choose **Receive**. If the action isn't listed, use **Open URLs** with `airquickapp://receive`. You don't need to write the URL to the tag.

These open the full app ready to receive. They don't start an always-on background receiver or accept anything automatically. [App Clips don't support Bonjour](https://developer.apple.com/documentation/appclip/choosing-the-right-functionality-for-your-app-clip), so reception uses the full app.

### Share by QR code

For best results, use the same Wi-Fi network on both devices. To send from the share sheet, both devices must be able to communicate over the same LAN.

- **Send to Android:** Choose what to send in **Send** or open AirQuickApp from the share sheet. Tap the QR icon at the top right. After the recipient scans the code, check the device name and tap it to send.
- **Receive in the app:** Tap the QR icon under **Receive**. Scan the code or tap **Choose from Photos**. No Safari extension is required.

#### Receive with the Camera app

First, go to **Settings → Apps → Safari → Extensions**, enable **AirQuickApp QR** and allow access to `quickshare.google`. On iOS 16 or 17, start at **Settings → Safari**.

Scan the Android code with Camera and open the link in Safari. Tap **Open in AirQuickApp** at the bottom, even if Google says you can’t receive files.

Tap **Start receiving** in AirQuickApp. If Android asks for a recipient, have the sender choose this device.

There’s no 4-digit code to compare. Review the request and tap **Accept** to start the transfer. If pairing times out after 2 minutes, scan a new code.

### Sending from other apps

Select text in another app and choose **Share → AirQuickApp** to send it as Quick Share text, not as a file. Send one text selection (up to 4 MiB in UTF-8) at a time, separately from files. Sharing files, images and videos still supports up to 1,024 items.

The share extension cannot use the Android transfer Wi-Fi, so sending from the share sheet works only when both devices can communicate over the same LAN. When they cannot, for example without a shared network or on a network with client isolation, open AirQuickApp and send from there. [Which path is used](#which-path-is-used) explains why.

### Photos and videos

**Select from Photos** opens the standard iOS photo picker; only the items you pick are copied into the app, and no photo library read permission is requested. Limits: 1,024 items / 4 GiB total, keeping 64 MiB free. Individually received photos and videos go to the photo library by default (add-only permission) or stay in the app — see the **Save photos and videos to** setting. Items that could not be saved stay in Downloads.

### Background transfers

Start sending or accept a receive request while the app is open, and the transfer continues in the background while iOS allows. On iOS 26 and later, a system task shows progress and lets you stop the transfer; earlier versions get limited background time. New devices and receive requests are not discovered in the background.

### Settings

**Settings** offers the device name (1–100 UTF-8 bytes, no control characters; used for Quick Share advertisement), the save destination for received photos and videos, and open-source **Licenses**. The **Downloads** screen lists files saved in the app; the **Logs** screen can filter and export app logs.

## Limitations

- The LAN path needs device-to-device traffic and multicast to be allowed on the network.
- Sending from the share sheet works only when both devices can communicate over the same LAN, because the share extension cannot use the Android transfer Wi-Fi. Outside a shared LAN, open the app and send from there.
- Discovery and transfer can fail depending on the Android device's Quick Share implementation and settings.
- No always-on background reception and no resume after the app is force-quit.
- We verified transfers in both directions over a shared LAN and BLE, and reception over a temporary Android hotspot, on an iPad Air M2 (iPadOS 27.0.1) and a Xiaomi 14 (Android 16). The Xiaomi we tested didn't support Wi-Fi Aware R4 pairing, so these devices didn't use R4. We haven't verified R4 transfers, iOS 16, or large or long transfers on real hardware.

## Install

Download AirQuickApp from the [App Store](https://apps.apple.com/app/airquickapp/id6831516280).

### Build from source

Build the app with Xcode and sign it with your own Apple Developer team. Enable App Groups on both App IDs and assign `group.com.yyyywaiwai.AirQuickApp` to both. Enable Hotspot Configuration and [Wi-Fi Aware](https://developer.apple.com/documentation/wifiaware/adopting-wi-fi-aware) (Subscribe) only on the main app’s App ID.

The project files carry the author's identifiers. With a different Apple team you must edit:

- `iosApp/project.yml` — set `DEVELOPMENT_TEAM` and `PRODUCT_BUNDLE_IDENTIFIER` for all targets. Append `.ShareExtension`, `.Controls`, and `.Safari` to the main app’s bundle ID for the respective extensions.
- `iosApp/AirQuickApp/AirQuickApp.entitlements` and `iosApp/AirQuickShareExtension/AirQuickShareExtension.entitlements` — the App Group `group.com.yyyywaiwai.AirQuickApp` → an App Group registered under your account.
- `AirQuickCore/Sources/AirQuickCore/EndpointInfo.swift` — `AQAppGroupIdentifier` → the same App Group. The app and the share extension share their settings through it. This file is in the `AirQuickCore` submodule.

The permitted background-task identifier follows `PRODUCT_BUNDLE_IDENTIFIER`, and the remaining `com.yyyywaiwai.AirQuickApp` strings in the Swift sources are log labels.

## Build

Prerequisites: Xcode 26.4 or later, XcodeGen, JDK 21 (`JAVA_HOME`; falls back to a JDK 21 registered with macOS, else Android Studio's bundled JBR), and network access for Gradle/Kotlin, SwiftPM and the pinned Google Nearby source.

```sh
git clone --recursive https://github.com/yyyywaiwai/AirQuickApp.git
cd AirQuickApp
./scripts/generate-project.sh
```

Then open `iosApp/AirQuickApp.xcodeproj`, choose the `AirQuickApp` scheme and an iPhone, iPad or arm64 Simulator, and build. The Compose `Shared.framework` is built automatically during the Xcode build.

CLI build for the Simulator:

```sh
./scripts/build.sh
```

Device build (extra arguments are passed to `xcodebuild`):

```sh
DESTINATION='generic/platform=iOS' ./scripts/build.sh \
  DEVELOPMENT_TEAM=YOUR_TEAM_ID 'CODE_SIGN_IDENTITY=Apple Development' \
  CODE_SIGN_STYLE=Automatic -allowProvisioningUpdates \
  -derivedDataPath .build/airquick-app/DerivedData
```

## Tests

```sh
./scripts/test.sh          # host tests; the thumbnail test needs ffmpeg
./AirQuickCore/scripts/test.sh   # transport core tests
```

## Related repositories

- [AirQuickCore](https://github.com/yyyywaiwai/AirQuickCore) — the shared Quick Share transport core (used here as the `AirQuickCore` submodule).
- [AirQuickTweak](https://github.com/yyyywaiwai/AirQuickTweak) — the same transport inside the stock AirDrop UI for jailbroken iOS.
- [AirQuick-research](https://github.com/yyyywaiwai/AirQuick-research) — research notes and device validation reports.

## License

Original work in AirQuickApp is licensed under the [GNU Affero General Public License v3.0 (AGPL-3.0-only)](LICENSE). Third-party code and assets retain their respective licenses.

AirQuickCore adapts QR pairing from [QSProbe](https://github.com/jpgjm/QSProbe) by jpgjm ([GPL-3.0-only](https://github.com/yyyywaiwai/AirQuickApp/issues/6#issuecomment-7561176166)). QSProbe credits [Bada](https://github.com/kyujin-cho/Bada) (GPL-3.0-or-later) for its QR sender and endpoint code.

The in-app Settings → Licenses screen shows the AirQuick project license and the dependency notices, and [THIRD_PARTY_NOTICES.md](https://github.com/yyyywaiwai/AirQuickCore/blob/main/THIRD_PARTY_NOTICES.md) covers the transport core. Quick Share and AirDrop are trademarks of their respective owners; this project is not affiliated with Google or Apple.
