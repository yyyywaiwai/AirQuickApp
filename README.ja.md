# AirQuickApp

[English](README.md) | 日本語

![AirQuickApp](docs/images/header-expressive.png)

[![App Storeからダウンロード](https://tools.applemediaservices.com/api/badges/download-on-the-app-store/black/ja-jp)](https://apps.apple.com/jp/app/airquickapp/id6831516280)

AirQuickApp は、未脱獄の iPhone / iPad 向け Quick Share 互換アプリです。Android の Quick Share とファイルや写真・動画を送受信できます。画面は Compose Multiplatform + Material 3 Expressive、通信・ファイル操作・効果音は Swift で実装し、脱獄 tweak の [AirQuick](https://github.com/yyyywaiwai/AirQuickTweak) と同じ通信コアを使っています。

近くの端末を一覧から選ぶほか、[QR コードで共有](#qr-コードで共有)することもできます。このアプリは Google の公式アプリではありません。Google アカウントとの連携には対応していません。

| 項目 | 設定 |
|---|---|
| アプリ名 | AirQuickApp ([App Store](https://apps.apple.com/jp/app/airquickapp/id6831516280)) |
| Bundle ID | `com.yyyywaiwai.AirQuickApp` |
| iOS | 16.0 以降 |
| バージョン | 1.0.0（build 14） |
| 対象 | arm64、arm64 Simulator のみ（x86_64 Simulator は対象外） |
| 表示言語 | 英語（既定）、日本語、簡体字中国語、ポーランド語。iOS の言語設定に従い、アプリ独自の切り替えはありません |
| 外観 | iOS のライト／ダークモードに追従 |

## スクリーンショット

<img src="docs/images/ja.jpg" alt="iPhone と iPad での AirQuickApp の送信・受信・ダウンロード一覧画面" width="660">

## 仕組み

AirQuickApp は Bluetooth Low Energy（BLE）と Bonjour で近くの端末を探します。Wi-Fi が必要な転送では、アプリ本体が次の順で接続先を探します。

1. **同じ LAN**：両端末がすでに接続しているネットワークで直接通信します。
2. **Wi-Fi Aware**：共通の LAN がなくても、対応端末同士で直接通信できます。Android が一時的な Wi-Fi を作る必要はありません。
3. **Android の転送用 Wi-Fi**：Android が作る一時的なネットワークに参加します。

Wi-Fi Aware を使うには、対応する iPhone／iPad（iOS／iPadOS 26.4 以降）と、Wi-Fi Aware R4 で接続先を公開できる Android の Quick Share が必要です。[Android の Wi-Fi Aware 対応だけでは、R4 のペアリングに対応しているとは限りません](https://developer.android.com/reference/android/net/wifi/aware/Characteristics#isAwarePairingSupported())。実際の経路は Quick Share との交渉で決まります。

**少量のデータなら、同じ LAN が使えなくても BLE のまま送受信できます。** 対象は、テキストか URL を 1 件（UTF-8 で 4 KiB 以下）、またはフォルダを含まないファイルを 1 個（64 KiB 以下）です。アプリ本体では、いずれもペアリングや Wi-Fi の切り替えを求めません。

それ以外のデータを受信するときは、受信を承認してから Wi-Fi への切り替えを試みます。転送用 Wi-Fi への参加を一度断ると、同じ転送では再び参加を求めません。Android が低速な BLE で送信を続ける場合もあります。アプリは転送用 Wi-Fi の設定を使用後に削除します。元のネットワークで「自動接続」がオフの場合は、設定アプリで接続先を選び直してください。

### アプリの構成

```mermaid
flowchart TB
    subgraph APP["AirQuickApp"]
        UI["画面<br/>Kotlin の Compose UI（shared/）"]
        BRIDGE["AppBridge<br/>JSON メッセージで操作とイベントをやり取りする"]
        HOST["Swift ホスト（iosApp/）<br/>ファイルと写真の選択、「写真」への保存、効果音、バックグラウンドタスク"]
        TRANSPORT["AirQuickTransport"]
        CORE["AirQuickCore<br/>共通の Quick Share 通信コア"]
        SDK["Google Nearby Connections SDK"]
        UI <--> BRIDGE
        BRIDGE <--> HOST
        HOST --> TRANSPORT
        TRANSPORT --> CORE
        CORE --> SDK
    end
    subgraph EXT["共有拡張"]
        EXTUI["ほかのアプリの共有シートから開く<br/>送信画面のみ。Compose UI と AppBridge は同じ"]
        EXTTR["AirQuickTransport、AirQuickCore、SDK も同じコード<br/>Wi-Fi ネットワークに参加するための entitlement はない"]
        EXTUI <--> EXTTR
    end
    ANDROID["Android 端末の Quick Share"]
    SDK <-->|"Bluetooth LE"| ANDROID
    SDK <-->|"同じ LAN"| ANDROID
    SDK <-->|"Wi-Fi Aware R4"| ANDROID
    SDK <-->|"Android の転送用 Wi-Fi"| ANDROID
    EXTTR <-->|"Bluetooth LE と同じ LAN のみ"| ANDROID
```

画面は Kotlin の Compose Multiplatform で書いています（`shared/`）。画面から iOS を直接呼び出すことはなく、`AppBridge` を通じて Swift 側と JSON メッセージをやり取りします。「探索を始める」「このファイルをこの端末へ送る」といった操作を Swift 側へ送り、「端末が見つかった」「転送の進み具合」といったイベントを受け取ります。

Swift ホスト（`iosApp/`）は iOS の API が必要な処理を受け持ちます。ファイルと写真の選択、写真ライブラリへの保存、効果音、バックグラウンド実行時間の要求です。その中の `AirQuickTransport` が転送の操作を [AirQuickCore](https://github.com/yyyywaiwai/AirQuickCore) の呼び出しに変えます。AirQuickCore は脱獄 tweak の AirQuick と共通の通信コアで、Google の Nearby Connections SDK を動かします。Wi-Fi Aware のペアリングと接続はアプリ本体の `AirQuickAware` が担当します。

共有拡張はアプリ本体とは別のターゲット（`iosApp/project.yml`）で、ほかのアプリの共有シートから起動します。送信画面だけを表示し、`AirQuickTransport`、AirQuickCore、SDK はアプリ本体と同じソースからビルドします。Android の転送用 Wi-Fi に参加する権限（`com.apple.developer.networking.HotspotConfiguration`）を持つのはアプリ本体だけです。共有シートから送るには、両端末が同じ LAN 上で通信できる必要があります。

共有拡張にもこの権限を付けて、iPad Air M2（iPadOS 27.0.1）から Xiaomi 14（Android 16）への送信を試しました。Android が作った転送用 Wi-Fi（`DIRECT-` で始まるネットワーク）への参加確認は表示されず、`applyConfiguration` は `NEHotspotConfigurationErrorDomain` のエラー 11 を返しました。同じ LAN では、共有シートから送った 12 MiB のファイルが届き、送信元と受信先の SHA-256 が一致しました。

### 1 回の転送の流れ

図は QR コードを使わずにアプリから Android 端末へ送信する場合です。受信では Android が接続を始めて送る内容を知らせます。転送用 Wi-Fi を使う場合は、どちらの向きでも Android がネットワークを作り、iPhone／iPad が参加します。

```mermaid
sequenceDiagram
    participant I as iPhone / iPad（AirQuickApp、送信側）
    participant A as Android 端末（Quick Share、受信側）
    Note over I,A: 探す（どちらか一方でも可）
    A-->>I: BLE の広告で端末情報を伝える
    A-->>I: Bonjour（mDNS）で端末情報と LAN 上の接続先を伝える
    Note over I,A: つなぐ
    I->>A: 接続要求（アドレスが分かれば LAN、分からなければ BLE）
    I->>A: 鍵交換（UKEY2）
    A->>I: 鍵交換（UKEY2）
    Note over I,A: 両方の端末が同じ 4 桁の確認コードを表示できるようになる
    opt 同じ LAN を使えず、少量の転送にも該当しない場合（アプリ本体のみ）
        alt Android が Wi-Fi Aware R4 を選択
            A-->>I: 接続先を公開する
            I->>A: 必要ならペアリングし、直接接続する
        else Android が転送用 Wi-Fi を選択
            A-->>I: Android がネットワーク名とパスワードを渡す
            I->>A: iOS で参加を許可し、転送用 Wi-Fi に切り替える
        end
        Note over I,A: この部分と、下の確認コードの照合との順序は決まっていない
    end
    Note over I,A: 合意する
    I->>A: 送る内容（名前とサイズ）
    Note over A: 受信側が確認コードを<br/>照合して承認する
    A->>I: 承認
    Note over I,A: 転送する
    I->>A: 選んだ経路でファイルのデータを送る
    Note over I,A: 両方の端末に結果が表示される
```

1. アプリは BLE と Bonjour（同じ LAN 上で端末を探す仕組み）を併用します。どちらかで有効な公開端末名を取得できれば、送信先の一覧に表示します。端末 ID と端末情報が両方の経路で一致すれば、一覧には 1 台だけ表示し、片方の経路が途切れても、もう片方が残っていれば表示を続けます。
2. 接続するとき、アプリはまず LAN のアドレスが分かるまで最大 3 秒待ちます。アドレスが分かり、LAN での接続に成功すれば、転送は最後まで LAN を使います。LAN で接続できず、BLE でも相手が見つかっている場合は、本体アプリが BLE で接続を試みます。共有シートは BLE を探索にだけ使います。セッション開始前に最初の LAN 接続に失敗した場合は、ファイルを BLE に流さず、LAN で一度だけ再試行します。
3. 両方の端末が UKEY2 を実行します。UKEY2 は Quick Share が使う鍵交換で、互いに公開鍵を送り、秘密の値そのものは送らずに同じ秘密の値を得ます。各端末はその結果から 4 桁の確認コードを計算します。
4. BLE で接続した場合、少量の転送を除き、Quick Share と通信してより速い経路への切り替えを試みます。Wi-Fi Aware では Android が接続先を公開し、アプリが [Apple のペアリング機能](https://developer.apple.com/documentation/WiFiAware/Connecting-paired-devices)で選んだ端末に接続します。転送用 Wi-Fi の場合は iOS がネットワークへの参加を確認します。どちらも転送の承認とは別の操作です。接続に失敗したときに別の経路で再試行するかどうかは相手の Quick Share によります。
5. 送信側が送る内容を知らせます。受信側は確認コードを照合し、承認するか拒否します。
6. 受信側が承認するとファイルのデータが送られ、両方の端末に結果が表示されます。

### 経路の選択

図は QR コードを使わずに iPhone / iPad からファイルを送信する場合です。受信時は Android が接続を始めます。どちらの向きでも Wi-Fi Aware の接続先を公開するのは Android です。

```mermaid
flowchart TD
    START(["送信先の端末を探す"])
    FOUND{"BLE または Bonjour で有効な公開端末名を取得できたか"}
    NOLIST["一覧に表示されない"]
    BLE{"BLE でも相手が見つかっているか"}
    LAN{"相手の LAN アドレスが分かり、LAN での接続に成功したか（共有シートは再試行 1 回）"}
    SAMELAN(["同じ LAN で転送"])
    WHERE{"アプリからの送信か、共有シートからの送信か"}
    SHARE["共有シートでは転送用 Wi-Fi を使えない。アプリを開いて送信する"]
    SMALL{"フォルダを含まず、64 KiB 以下のファイル 1 個だけか"}
    DIRECT(["BLE のまま転送"])
    BLECONN{"Quick Share が Wi-Fi Aware R4 を選んだか"}
    AWARE(["ペアリング済みの端末と Wi-Fi Aware で転送"])
    AP["Android 端末が転送用 Wi-Fi ネットワークを作る"]
    PROMPT{"iOS がネットワークへの参加を確認する。30 秒以内に参加を許可したか"}
    HOTSPOT(["Android の転送用 Wi-Fi で転送"])
    STOP(["試行を終了する"])
    START --> FOUND
    FOUND -->|"いいえ"| NOLIST
    FOUND -->|"はい、送信先に選択"| LAN
    LAN -->|"はい"| SAMELAN
    LAN -->|"いいえ"| WHERE
    WHERE -->|"共有シート"| SHARE
    WHERE -->|"アプリ"| BLE
    BLE -->|"はい"| SMALL
    SMALL -->|"はい"| DIRECT
    SMALL -->|"いいえ"| BLECONN
    BLE -->|"いいえ"| STOP
    BLECONN -->|"はい"| AWARE
    BLECONN -->|"いいえ、転送用 Wi-Fi を選択"| AP
    AP --> PROMPT
    PROMPT -->|"はい"| HOTSPOT
    PROMPT -->|"いいえ"| STOP
```

ネットワーク名（SSID）が同じというだけでは、同じ LAN にいるとは扱いません。LAN のアドレスが分かり、LAN での接続に成功するかどうかで決まります。そのため、同じ LAN につないでいても、期限内に LAN のアドレスが分からなければ Android の転送用 Wi-Fi を使うことがあります。

| | 同じ LAN | Wi-Fi Aware R4 | Android の転送用 Wi-Fi |
|---|---|---|---|
| 必要なもの | 端末間通信とマルチキャストが可能な LAN | 両端末と Quick Share の対応 | 両端末の Wi-Fi がオン |
| iOS の追加の確認 | なし | 必要に応じてペアリング | ネットワークへの参加確認 |
| 使える場所 | アプリと共有シート | アプリのみ | アプリのみ |

### 確認コード

QR コードを使わない場合は、転送の前に両方の端末に 4 桁の確認コードが表示されます。各端末は UKEY2 の鍵交換の結果からそれぞれ確認コードを計算するため、互いに鍵を交換した 2 台には同じコードが表示されます。相手の端末のコードが違う場合、画面に出ている要求はその端末から届いたものではないので、拒否してください。確認コードで分かるのは、どの端末と接続しているかです。ファイルのデータが途中でどう保護されるかは、確認コードからは分かりません。

### バックグラウンドでの動作

送信の開始と受信の承認は、どちらもアプリを開いた状態で操作する必要があります。その後は iOS がアプリの実行を許す間だけ、バックグラウンドで転送を続けます。転送を始めるとき、アプリが iOS に実行時間を求める方法は 2 つです。1 つは background task（`UIApplication.beginBackgroundTask`）で、得られる時間は限られます。もう 1 つは iOS 26 以降で使う continued-processing task（`BGContinuedProcessingTask`）です。こちらは iOS が進捗を表示し、その表示から転送を停止できます。転送が終わる前に iOS が実行時間を打ち切ると、アプリは進行中の転送をキャンセルし、失敗として表示します。バックグラウンドでは新しい端末や新しい受信リクエストを探しません。利用者から見た動作は[バックグラウンド転送](#バックグラウンド転送)にまとめています。

### 受信したファイルの保存先

フォルダを 1 つ受信すると、アプリは送信元のフォルダ名と階層を保ったまま `Documents/Received/` に保存します。同名のフォルダがある場合は、上書きせずに `Album (1)` のように連番を付けます。フォルダ内の写真や動画もそのまま残ります。

それ以外の転送では、受信するたびに新しいフォルダを作ります。個別に受信した写真や動画は、既定では写真ライブラリに追加し、追加できたものだけアプリ内のコピーを削除します。アプリに残ったファイルは「ダウンロード」画面と「ファイル」アプリの両方から開けます。

## 使い方

### 近くの端末を一覧から選ぶ

1. 両方の端末で Bluetooth と Wi-Fi をオンにし、このアプリの Bluetooth とローカルネットワークへのアクセスを許可します。
2. 受信する端末で「受信」を開きます。Android の Quick Share を使う場合は、相手から見つけられるようにします。
3. 送信する端末で「送信」→「ファイルを選択」または「写真・動画を選択」を開き、送信する項目を選んでから送信先を選びます。文章を送るには「テキストを入力」で入力または貼り付け、「OK」を押して送信先を選びます。
4. 両端末の確認コードが一致したら、受信側で「承認する」を押します。
5. ペアリングまたは転送用 Wi-Fi への参加を求められたら、相手の端末を確認して画面の案内に従います。アプリから送る場合は、手順 4 より先に表示されることもあります。受信後のファイルは、保存先に応じて「写真」、アプリの「ダウンロード」、ファイルアプリから開けます。

「ファイルを選択」ではフォルダも選べます。フォルダは、サブフォルダを含めて最大 1,024 ファイル、合計 4 GiB まで送れます。隠しファイルと空のフォルダは送信されません。シンボリックリンクを含むフォルダは選択できません。

初めて起動したときは、仕組み、接続のしかた、共有シートの制限を 1 ページで説明する画面を表示します。上部のバーの「?」ボタンを押すと、アプリの仕組みと動作に必要な条件が表示されます。

### 受信待機をすぐに始める

- **ホーム画面**：AirQuickApp のアイコンを長押しして「受信」を選びます。
- **コントロールセンター**（iOS／iPadOS 18 以降）：「AirQuickApp で受信」を追加します。
- **NFC タグ**：対応する iPhone では「ショートカット」→「オートメーション」→「NFC」でタグを登録し、「AirQuickApp の画面を開く」の「画面」に「受信」を指定します。アクションが見つからない場合は「URLを開く」に `airquickapp://receive` を指定します。タグに URL を書き込む必要はありません。

いずれもアプリ本体を開いて待ち受けます。バックグラウンドで常に待ち受けたり、受信を自動承認したりはしません。[App Clip では Bonjour を使えない](https://developer.apple.com/documentation/appclip/choosing-the-right-functionality-for-your-app-clip)ため、受信にはアプリ本体が必要です。

### QR コードで共有

両方の端末を同じ Wi-Fi に接続することをおすすめします。共有シートから送るには、両端末が同じ LAN で通信できる必要があります。

- **Android に送る**：「送信」で内容を選ぶか、共有シートから AirQuickApp を開きます。右上の QR アイコンをタップします。相手が読み取ったら、端末名を確認してタップします。
- **アプリで受け取る**：「受信」の QR アイコンをタップし、相手のコードを読み取ります。「写真から選択」も使えます。Safari の拡張機能は不要です。

#### 標準カメラで受け取る

初回は「設定」→「アプリ」→「Safari」→「機能拡張」で「AirQuickApp QR」を有効にし、`quickshare.google` へのアクセスを許可します。iOS 16 / 17 では「設定」→「Safari」から進みます。

「カメラ」で Android のコードを読み取り、リンクを Safari で開きます。「この送信者からファイルを受信できません」と表示されても、ページ下部の「AirQuickApp で開く」をタップできます。

AirQuickApp で「受信を開始」をタップします。Android に送信先が表示されたら、この端末を選んでもらいます。

4 桁の確認コードは不要ですが、受信には承認が必要です。内容を確認して「承認する」をタップします。2 分以内にペアリングできなければ、新しいコードを読み取ってください。

### ほかのアプリから送信

ほかのアプリで文章を選択し、「共有」→「AirQuickApp」を選ぶと、ファイルではなく Quick Share のテキストとして送れます。テキストは 1 回につき 1 件（UTF-8 で最大 4 MiB）で、ファイルとは別に送ります。ファイル・画像・動画は、これまでどおり最大 1,024 件をまとめて送れます。

共有拡張は Android の転送用 Wi-Fi を使えないため、共有シートから送信できるのは、両方の端末が同じ LAN で通信できる場合だけです。共通のネットワークがない場合や、クライアント分離のあるネットワークにいる場合など、同じ LAN で通信できないときは、AirQuickApp を開いて送信してください。理由は[経路の選択](#経路の選択)で説明しています。

### 写真・動画

「写真・動画を選択」は iOS 標準の写真ピッカーを開き、選んだ項目だけをアプリ内にコピーします。写真ライブラリの読み取り権限は要求しません。上限は 1,024 件・合計 4 GiB で、64 MiB の空き容量を残します。個別に受信した写真・動画は既定では写真ライブラリへ保存します（追加のみの権限）。「写真・動画の保存先」設定でアプリ内に残すこともできます。保存できなかった項目はダウンロードに残ります。

### バックグラウンド転送

送信の開始や受信の承認はアプリを開いた状態で行い、その後は iOS が許可する間、バックグラウンドでも転送を続けます。iOS 26 以降ではシステムの進捗表示から転送を停止できます。それ以前の iOS では実行時間が限られます。バックグラウンドでは新しい端末や受信リクエストを探しません。

### 設定

「設定」ではデバイス名（制御文字を除く UTF-8 の 1〜100 バイト。Quick Share の広告名に使います）、写真・動画の保存先、「ライセンス」を変更・確認できます。「ダウンロード」画面はアプリ内に保存したファイルの一覧、「ログ」画面はログの絞り込みとエクスポートができます。

## 制限

- LAN 経路は、ネットワーク上で端末間通信とマルチキャストが許可されている必要があります。
- 共有拡張は Android の転送用 Wi-Fi を使えないため、共有シートから送信できるのは、両方の端末が同じ LAN で通信できる場合だけです。同じ LAN で通信できないときは、アプリを開いて送信してください。
- Android 側の Quick Share の実装・設定によっては発見や転送ができない場合があります。
- バックグラウンドでの常時受信待機と、アプリの強制終了後の継続・自動再開は対象外です。
- iPad Air M2（iPadOS 27.0.1）と Xiaomi 14（Android 16）で、同じ LAN と BLE での双方向転送、転送用 Wi-Fi での受信を確認しました。検証した Xiaomi 14 は Wi-Fi Aware R4 のペアリングに対応していないため、この組み合わせでは R4 は選ばれませんでした。R4 での実機転送、iOS 16 の実機、大容量・長時間の転送は未検証です。

## インストール

AirQuickApp は [App Store](https://apps.apple.com/jp/app/airquickapp/id6831516280) からダウンロードできます。

### ソースからビルドする場合

Xcode でビルドし、自分の Apple Developer team で署名してインストールします。App Groups はアプリ本体と共有拡張の両方の App ID で有効にし、どちらにも `group.com.yyyywaiwai.AirQuickApp` を割り当てます。Hotspot Configuration と [Wi-Fi Aware](https://developer.apple.com/documentation/wifiaware/adopting-wi-fi-aware)（Subscribe）を有効にするのは本体の App ID だけです。

プロジェクトには作者の識別子が入っています。別の team で署名する場合、次のファイルを編集します。

- `iosApp/project.yml` — 各ターゲットの `DEVELOPMENT_TEAM` と `PRODUCT_BUNDLE_IDENTIFIER` を変更します。拡張機能の Bundle ID は本体の ID にそれぞれ `.ShareExtension`、`.Controls`、`.Safari` を付けます。
- `iosApp/AirQuickApp/AirQuickApp.entitlements` と `iosApp/AirQuickShareExtension/AirQuickShareExtension.entitlements` — App Group の `group.com.yyyywaiwai.AirQuickApp` を自分のアカウントで登録した App Group に変えます。
- `AirQuickCore/Sources/AirQuickCore/EndpointInfo.swift` — `AQAppGroupIdentifier` を同じ App Group に変えます。アプリと共有拡張はこの App Group を通じて設定を共有します。このファイルは `AirQuickCore` submodule の中にあります。

background task の識別子は `PRODUCT_BUNDLE_IDENTIFIER` に従います。Swift ソースに残る `com.yyyywaiwai.AirQuickApp` はログの表示名です。

## ビルド

必要なもの: Xcode 26.4 以降、XcodeGen、JDK 21（`JAVA_HOME`。省略時は macOS に登録された JDK 21、なければ Android Studio 同梱の JBR）、Gradle / Kotlin / SwiftPM と固定した Google Nearby ソースを取得できるネットワーク。

```sh
git clone --recursive https://github.com/yyyywaiwai/AirQuickApp.git
cd AirQuickApp
./scripts/generate-project.sh
```

`iosApp/AirQuickApp.xcodeproj` を開き、scheme に `AirQuickApp`、実行先に iPhone・iPad または arm64 Simulator を選んでビルドします。Compose の `Shared.framework` は Xcode のビルド中に自動生成されます。

CLI からの Simulator 向けビルド:

```sh
./scripts/build.sh
```

実機向けビルド（追加の引数は `xcodebuild` に渡されます）:

```sh
DESTINATION='generic/platform=iOS' ./scripts/build.sh \
  DEVELOPMENT_TEAM=YOUR_TEAM_ID 'CODE_SIGN_IDENTITY=Apple Development' \
  CODE_SIGN_STYLE=Automatic -allowProvisioningUpdates \
  -derivedDataPath .build/airquick-app/DerivedData
```

## テスト

```sh
./scripts/test.sh                # ホスト試験。サムネイル試験には ffmpeg が必要
./AirQuickCore/scripts/test.sh   # 通信コアの試験
```

## 関連リポジトリ

- [AirQuickCore](https://github.com/yyyywaiwai/AirQuickCore) — 共通の Quick Share 通信コア（このリポジトリでは `AirQuickCore` submodule として使用）。
- [AirQuickTweak](https://github.com/yyyywaiwai/AirQuickTweak) — 同じ通信コアを純正 AirDrop UI に組み込む、脱獄環境向け tweak。
- [AirQuick-research](https://github.com/yyyywaiwai/AirQuick-research) — 調査メモと実機検証の記録。

## ライセンス

AirQuickApp の独自部分には [GNU Affero General Public License v3.0（AGPL-3.0-only）](LICENSE) が適用されます。第三者のコードや素材には、それぞれのライセンスが適用されます。

AirQuickCore の QR ペアリングには、jpgjm 氏の [QSProbe](https://github.com/jpgjm/QSProbe)（[GPL-3.0-only](https://github.com/yyyywaiwai/AirQuickApp/issues/6#issuecomment-7561176166)）のコードを改変して使っています。QSProbe の QR 送信とエンドポイント情報の処理は [Bada](https://github.com/kyujin-cho/Bada)（GPL-3.0-or-later）がもとになっています。

アプリ内の「設定」→「ライセンス」で、AirQuick のライセンス本文と依存ライブラリの通知を読めます。通信コアについては [THIRD_PARTY_NOTICES.md](https://github.com/yyyywaiwai/AirQuickCore/blob/main/THIRD_PARTY_NOTICES.md) を参照してください。Quick Share と AirDrop はそれぞれの所有者の商標であり、このプロジェクトは Google および Apple とは無関係です。
