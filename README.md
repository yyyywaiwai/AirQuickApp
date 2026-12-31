# AirQuickApp

English | [日本語](README.ja.md)

[AirQuick product site](https://airquick.yyyywaiwai.com/en/) · [Support](https://airquick.yyyywaiwai.com/en/support/) · [Privacy policy](https://airquick.yyyywaiwai.com/en/privacy/)

Use **Android’s built-in Quick Share** with AirQuickApp on your iPhone or iPad to send and receive files, folders, photos, videos and text. You don’t need to install anything extra on Android or jailbreak your iPhone or iPad.

<img src="docs/images/header-expressive.png" alt="AirQuickApp" width="520">

[![Download on the App Store](https://tools.applemediaservices.com/api/badges/download-on-the-app-store/black/en-us)](https://apps.apple.com/app/airquickapp/id6831516280)

[Send to Android](#send-to-android) · [Receive from Android](#receive-from-android) · [Find your files](#where-received-files-go) · [QR codes](#share-by-qr-code) · [Share sheet](#sending-from-other-apps) · [Troubleshooting](#troubleshooting)

## Install

Download AirQuickApp from the [App Store](https://apps.apple.com/app/airquickapp/id6831516280) on an iPhone or iPad running iOS 16.0 or later.

The first time you open the app, a short guide explains how to connect and when you can use the share sheet. Tap **?** in the top bar for help at any time.

AirQuickApp is not an official Google app and does not support Google account integration.

<a name="pick-a-nearby-device"></a>

## Usage

Bring the devices close together and turn on Bluetooth and Wi-Fi on both. On your iPhone or iPad, allow AirQuickApp to use Bluetooth and the local network.

If the devices can’t reach each other over the same Wi-Fi, Android creates a temporary Wi-Fi network for the transfer. If iOS asks to join that network, allow it to continue the transfer. The prompt is separate from accepting the transfer and can appear before you compare codes.

### Send to Android

1. Open Quick Share on Android and set visibility to **Everyone** or **Everyone for 10 minutes**.
2. In AirQuickApp, open **Send**. Tap **Select files** or **Select from Photos** and choose the items. For text, tap **Enter text**, type or paste your message, then tap **OK**.
3. Choose the Android device from the list.
4. Check that the 4-digit codes on both screens match, then accept the transfer on Android.

### Receive from Android

1. Keep **Receive** open in AirQuickApp on your iPhone or iPad.
2. Select the items on Android, open Quick Share and choose your iPhone or iPad.
3. Compare the 4-digit codes on both screens and review the items. Tap **Accept** in AirQuickApp if everything matches. Tap **Decline** if the codes differ or you don’t recognize the sender.

### Where received files go

| What you received | Where to look |
|---|---|
| Documents and other files | **Downloads** in AirQuickApp or the Files app |
| Individual photos and videos | The Photos app by default. Items that couldn’t be saved stay in **Downloads**. |
| A folder | **Downloads** or the Files app. Photos and videos inside the folder stay there. |

<a name="photos-and-videos"></a>

To keep photos and videos in AirQuickApp, go to **Settings → Save photos and videos to → In the app**. To save them to Photos, allow AirQuickApp to add photos. The app removes its copy only after a successful import.

When you receive a single folder, AirQuickApp keeps its name and subfolders under `Documents/Received/`. If the name is taken, it adds a number, such as `Album (1)`, instead of overwriting the folder. For other transfers, the app creates a new folder per transfer.

### Share by QR code

For best results, connect both devices to the same Wi-Fi. There’s no 4-digit code to compare, but the recipient still needs to review and accept the transfer. If pairing times out after 2 minutes, scan a new code.

- **Send to Android:** Choose what to send in **Send** or open AirQuickApp from the [share sheet](#sending-from-other-apps). Tap the QR icon at the top right. After the recipient scans the code, check the device name and tap it to send.
- **Receive from Android:** Tap the QR icon in **Receive**. Scan the code or tap **Choose from Photos** to use a saved image. You don’t need the Safari extension to scan in AirQuickApp.

#### Receive with the Camera app

1. The first time, go to **Settings → Apps → Safari → Extensions**, enable **AirQuickApp QR** and allow access to `quickshare.google`. On iOS 16 or 17, start at **Settings → Safari**.
2. Scan the Android QR code with Camera and open the link in Safari. Tap **Open in AirQuickApp** at the bottom, even if the page says you can’t receive files.
3. Tap **Start receiving** in AirQuickApp. If Android asks for a recipient, have the sender choose this device.
4. Review the request and tap **Accept**.

### Sending from other apps

In Photos or another app, select the items and tap **Share → AirQuickApp**. You can send up to 1,024 files, photos and videos together. Selected text is sent as Quick Share text rather than as a file.

The share sheet works **only when both devices can reach each other on the same Wi-Fi network (LAN)**, even with a QR code. If the devices are on different networks or guest Wi-Fi blocks communication between them, open **Send** in AirQuickApp instead.

<a name="limitations"></a>

## What you can send

| Content | Limits per transfer |
|---|---|
| Files, photos and videos | Up to 1,024 items and 4 GiB in total, including files in subfolders. The app leaves 64 MiB free on the device. |
| Text | One selection, up to 4 MiB in UTF-8. Send it separately from files. |

To send a folder, use **Select files**. Hidden files and empty folders are skipped. Folders containing symbolic links are rejected.

**Select from Photos** opens the iOS photo picker. Only the items you choose are copied into the app. AirQuickApp doesn’t ask for read access to your photo library.

## Settings

In **Settings**, change the **Device name** shown in Quick Share or choose where to save photos and videos. Device names must be 1–100 UTF-8 bytes with no control characters. In **Logs**, you can filter and export the app’s logs.

AirQuickApp follows the iOS language and light or dark mode. It supports English (default), Japanese, Simplified Chinese and Polish. There’s no in-app language switch.

## Troubleshooting

### The other device isn’t listed

Open Quick Share or **Receive** in AirQuickApp on the receiving device. Check that both devices have Bluetooth and Wi-Fi turned on. Discovery and transfers can fail depending on the Android device’s Quick Share implementation and settings.

Even on the same Wi-Fi, the devices need a network that allows device-to-device traffic and multicast. The main app can use Android’s temporary transfer Wi-Fi instead. If you decline the iOS prompt to join or leave it unanswered for 30 seconds, the connection attempt ends.

### Background transfers

Keep the app open to start sending or accept a transfer. The transfer can then continue in the background for as long as iOS allows. On iOS 26 and later, you can stop it from the system progress display. Earlier versions of iOS allow limited background time.

AirQuickApp doesn’t look for new devices or requests in the background. Force-quitting the app stops the transfer. It won’t resume automatically.

### Device testing

We haven’t tested iOS 16, large files or long transfers on real devices. Earlier builds were tested on an iPad Air M2 with a Xiaomi 14 (Android 16).

## Screenshots

<img src="docs/images/en-US.jpg" alt="Sending, receiving and managing downloads in AirQuickApp on iPhone and iPad" width="660">

## For developers

<details>
<summary>App architecture, network paths and background processing</summary>

### How it works

The UI uses Compose Multiplatform and Material 3 Expressive. Swift handles the transport, files and sounds.

AirQuickApp finds the other device over Bluetooth or the local network and moves the data over Wi-Fi. Bluetooth Low Energy (BLE, the low-power form of Bluetooth that devices use to announce themselves to anything nearby) needs no shared network, so the app uses it to discover devices and, when nothing better is available, to start the connection. Wi-Fi is the faster link, so the file data goes over one of two Wi-Fi paths:

- the same LAN, a local network on which both devices can already reach each other;
- the Android transfer Wi-Fi, a temporary Wi-Fi network that the Android device creates for the transfer when the two devices cannot reach each other over a shared network.

The app prefers the same LAN and uses the Android transfer Wi-Fi only when the LAN connection is not possible. Wi-Fi Aware is not used. When sending files via the Android hotspot, the app waits for the Wi-Fi handoff before sending file data. The initial BLE connection still carries discovery and negotiation.

#### The parts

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
    SDK <-->|"Android transfer Wi-Fi"| ANDROID
    EXTTR <-->|"Bluetooth LE and same LAN only"| ANDROID
```

The screen is written in Kotlin with Compose Multiplatform (`shared/`). It does not call iOS itself: it exchanges JSON messages with the Swift side through `AppBridge`. Commands such as "start discovery" or "send these files to this device" go to Swift, and events such as "devices found" or "transfer progress" come back.

The Swift host (`iosApp/`) does what needs iOS APIs: the file and photo pickers, saving to the photo library, sounds, and asking iOS for background time. Its `AirQuickTransport` turns the transfer commands into calls to [AirQuickCore](https://github.com/yyyywaiwai/AirQuickCore), the transport core shared with the AirQuick tweak. AirQuickCore drives Google's Nearby Connections SDK, and the SDK operates the three links: BLE, Wi-Fi LAN and Wi-Fi hotspot (the Android transfer Wi-Fi).

The share extension is a second entry point into the same code. It is a separate app extension target (`iosApp/project.yml`) that iOS starts from the share sheet of another app. It shows only the send screen and is built from the same `AirQuickTransport`, AirQuickCore and SDK sources. Only the main app is signed with `com.apple.developer.networking.HotspotConfiguration`. To send from the share sheet, the two devices must be able to reach each other over the same LAN.

We tested a share extension signed with that entitlement on an iPad Air M2 (iPadOS 27.0.1) sending to a Xiaomi 14 (Android 16). No prompt appeared to join Android’s `DIRECT-` network, and `applyConfiguration` returned `NEHotspotConfigurationErrorDomain` code 11. Over a shared LAN, the same 12 MiB file arrived with a matching SHA-256 hash.

#### One transfer, step by step

The diagram shows the app sending to an Android device without a QR code. Receiving is the same exchange with the roles swapped: the Android device starts the connection and announces the files, and you accept in the app. In both directions it is the Android device that creates the transfer Wi-Fi and the iPhone or iPad that joins it.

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
    opt The same LAN cannot be used (app only)
        A-->>I: Android creates the transfer Wi-Fi and passes its name and password
        Note over I: iOS asks whether to join<br/>the Wi-Fi network
        I->>A: The connection moves to the transfer Wi-Fi
        Note over I,A: No fixed order between this block and the code check below
    end
    Note over I,A: Agree
    I->>A: What will be sent: names and sizes
    Note over A: The receiver compares<br/>the codes and accepts
    A->>I: Accepted
    Note over I,A: Transfer
    I->>A: File data over Wi-Fi
    Note over I,A: Both devices show the result
```

1. The app lists a device when it receives a valid public device name over BLE or Bonjour (mDNS on the same LAN). If the endpoint ID and device information match on both paths, the device appears once and stays listed as long as either path remains available.
2. To connect, the app first waits up to 3 seconds for that LAN address. If the address is known and the LAN connection succeeds, the whole transfer runs over the LAN. If the LAN connection fails, the main app can try BLE if it also found the device there. The share sheet uses BLE only for discovery: if its first LAN connection fails before a session starts, it retries over LAN once instead of sending the file over BLE.
3. The two devices run UKEY2, the key exchange Quick Share uses: each side sends a public key, and both arrive at the same secret without sending the secret itself. Each device then computes the 4-digit confirmation code from the result.
4. On the BLE route, the app asks the Android device for a transfer Wi-Fi. The Android device creates it and passes its name and password over the existing connection, the app asks iOS to join it, and the connection moves to that network. Quick Share calls this move to a faster link a bandwidth upgrade. Joining a network through the public API makes iOS show its own "join Wi-Fi network" confirmation. That confirmation may appear during the connection. It is a different step from checking the confirmation code and accepting the transfer, and the two have no fixed order.
5. The sender announces what it will send. The receiver checks the confirmation code and accepts or declines.
6. After the receiver accepts, the file data is sent, and both devices show the result.

#### Which path is used

The chart shows sending from the iPhone or iPad without a QR code. When receiving, the Android device starts the connection, and the same two paths are used.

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
    BLECONN["Connect over BLE"]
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
    BLE -->|"Yes"| BLECONN
    BLE -->|"No"| STOP
    BLECONN --> AP
    AP --> PROMPT
    PROMPT -->|"Yes"| HOTSPOT
    PROMPT -->|"No"| STOP
```

Having the same network name (SSID) is not treated as being on the same LAN. What counts is whether the LAN address is resolved and the LAN connection succeeds. For the same reason, two devices on the same LAN can still end up on the Android transfer Wi-Fi when the LAN address is not resolved in time.

| | Same LAN | Android transfer Wi-Fi |
|---|---|---|
| What it needs | Both devices on one network that allows device-to-device traffic and multicast | Wi-Fi turned on on both devices. A shared network is not needed |
| Extra iOS confirmation | None | The "join Wi-Fi network" confirmation |
| Where it is available | The app and the share sheet | The app only |
| What can stop it | Client isolation, as on many guest Wi-Fi networks, or a LAN address that is not resolved in time | The join confirmation is declined, or left unanswered until the attempt ends after 30 seconds |

#### Confirmation code

Unless you pair by QR code, both devices show a 4-digit confirmation code before the transfer. Each device computes it on its own from the result of the UKEY2 key exchange, so two devices that exchanged keys with each other show the same code. If the other device shows a different code, the request on your screen did not come from that device: decline it. The code tells you which device is on the other end. It says nothing about how the file data is protected on the way.

#### In the background

Starting a send and accepting a receive both have to happen while the app is open. After that the transfer continues in the background only for as long as iOS lets the app run. When a transfer starts, the app asks iOS for that time in two ways: a background task (`UIApplication.beginBackgroundTask`), which gives a limited amount of time, and, on iOS 26 or later, a continued-processing task (`BGContinuedProcessingTask`), for which iOS shows a progress display that also lets you stop the transfer. If iOS ends the time before the transfer is done, the app cancels what is still in progress and shows it as failed. New devices and new receive requests are not discovered in the background. [Background transfers](#background-transfers) describes the same behaviour from the user's side.

</details>

<details>
<summary>Project settings, signing, builds and tests</summary>

| Item | Value |
|---|---|
| Bundle ID | `com.yyyywaiwai.AirQuickApp` |
| iOS | 16.0 or later |
| Version | 1.3.0 (build 15) |
| Devices | arm64; arm64 Simulator only (no x86_64 Simulator) |

### Build from source

Build the app with Xcode and sign it with your own Apple Developer team. Enable App Groups on both App IDs and assign `group.com.yyyywaiwai.AirQuickApp` to both. Enable Hotspot Configuration only on the main app’s App ID.

The project files carry the author's identifiers. With a different Apple team you must edit:

- `iosApp/project.yml` — set `DEVELOPMENT_TEAM` and `PRODUCT_BUNDLE_IDENTIFIER` for all targets. Append `.ShareExtension`, `.Controls`, and `.Safari` to the main app’s bundle ID for the respective extensions.
- `iosApp/AirQuickApp/AirQuickApp.entitlements` and `iosApp/AirQuickShareExtension/AirQuickShareExtension.entitlements` — the App Group `group.com.yyyywaiwai.AirQuickApp` → an App Group registered under your account.
- `AirQuickCore/Sources/AirQuickCore/EndpointInfo.swift` — `AQAppGroupIdentifier` → the same App Group. The app and the share extension share their settings through it. This file is in the `AirQuickCore` submodule.

The permitted background-task identifier follows `PRODUCT_BUNDLE_IDENTIFIER`, and the remaining `com.yyyywaiwai.AirQuickApp` strings in the Swift sources are log labels.

### Build

Prerequisites: Xcode, XcodeGen, JDK 21 (`JAVA_HOME`; falls back to a JDK 21 registered with macOS, else Android Studio's bundled JBR), and network access for Gradle/Kotlin, SwiftPM and the pinned Google Nearby source.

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

### Tests

```sh
./scripts/test.sh          # host tests; the thumbnail test needs ffmpeg
./AirQuickCore/scripts/test.sh   # transport core tests
```

</details>

## Related repositories

- [AirQuickCore](https://github.com/yyyywaiwai/AirQuickCore) — the shared Quick Share transport core (used here as the `AirQuickCore` submodule).
- [AirQuickTweak](https://github.com/yyyywaiwai/AirQuickTweak) — the same transport inside the stock AirDrop UI for jailbroken iOS.
- [AirQuick-research](https://github.com/yyyywaiwai/AirQuick-research) — research notes and device validation reports.

## License

Original work in AirQuickApp is licensed under the [GNU Affero General Public License v3.0 (AGPL-3.0-only)](LICENSE). Third-party code and assets retain their respective licenses.

AirQuickCore adapts QR pairing from [QSProbe](https://github.com/jpgjm/QSProbe) by jpgjm ([GPL-3.0-only](https://github.com/yyyywaiwai/AirQuickApp/issues/6#issuecomment-7561176166)). QSProbe credits [Bada](https://github.com/kyujin-cho/Bada) (GPL-3.0-or-later) for its QR sender and endpoint code.

The in-app Settings → Licenses screen shows the AirQuick project license and the dependency notices, and [THIRD_PARTY_NOTICES.md](https://github.com/yyyywaiwai/AirQuickCore/blob/main/THIRD_PARTY_NOTICES.md) covers the transport core. Quick Share and AirDrop are trademarks of their respective owners; this project is not affiliated with Google or Apple.
