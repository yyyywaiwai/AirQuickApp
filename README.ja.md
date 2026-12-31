# AirQuickApp

[English](README.md) | 日本語

[AirQuick 製品サイト](https://airquick.yyyywaiwai.com/) · [サポート](https://airquick.yyyywaiwai.com/support/) · [プライバシーポリシー](https://airquick.yyyywaiwai.com/privacy/)

**Android 標準の Quick Share** と iPhone・iPad の AirQuickApp で、ファイル、フォルダ、写真、動画、テキストを送受信できます。Android 側にアプリを追加する必要はありません。iPhone や iPad の脱獄も不要です。

<img src="docs/images/header-expressive.png" alt="AirQuickApp" width="520">

[![App Storeからダウンロード](https://tools.applemediaservices.com/api/badges/download-on-the-app-store/black/ja-jp)](https://apps.apple.com/jp/app/airquickapp/id6831516280)

[Android に送る](#android-に送る) · [Android から受け取る](#android-から受け取る) · [保存先](#受信したファイルの保存先) · [QR コード](#qr-コードで共有) · [共有シート](#ほかのアプリから送信) · [困ったときは](#困ったときは)

## インストール

[App Store](https://apps.apple.com/jp/app/airquickapp/id6831516280) からダウンロードできます。対象は iOS 16.0 以降の iPhone と iPad です。

初回は接続方法や共有シートの制限を説明する画面が開きます。画面上部の「?」をタップすると、アプリの仕組みや利用条件を確認できます。

AirQuickApp は Google の公式アプリではありません。Google アカウントとの連携には対応していません。

<a name="近くの端末を一覧から選ぶ"></a>

## 使い方

2 台を近づけ、両方の端末で Bluetooth と Wi-Fi をオンにします。iPhone や iPad では AirQuickApp に Bluetooth とローカルネットワークへのアクセスを許可します。

2 台が同じ Wi-Fi で通信できないときは、Android が転送用に作る一時的な Wi-Fi を使います。転送を続けるには、iOS の確認画面でそのネットワークへの参加を許可します。ネットワークへの参加と受信の承認は別の操作です。確認コードを見比べる前に参加を求められることもあります。

### Android に送る

1. Android で Quick Share を開き、公開範囲を「すべての人」にします。「すべてのユーザーに対し 10 分間」と表示される場合もあります。
2. AirQuickApp の「送信」で「ファイルを選択」または「写真・動画を選択」をタップし、送りたい項目を選びます。文章を送るには「テキストを入力」を開き、文章を入力するか貼り付けてから「OK」をタップします。
3. 一覧から送信先の Android 端末を選びます。
4. 両方の画面で 4 桁の確認コードが一致することを確かめ、Android 側で受信を承認します。

### Android から受け取る

1. iPhone や iPad で AirQuickApp の「受信」を開いたままにします。
2. Android で送りたい項目を選び、Quick Share で送信先の iPhone または iPad を選びます。
3. 両方の画面で 4 桁の確認コードが一致し、内容に間違いがなければ、AirQuickApp で「承認する」をタップします。コードが違うときや心当たりのない相手からのリクエストには「承認しない」を選んでください。

### 受信したファイルの保存先

| 受け取ったもの | 開く場所 |
|---|---|
| 書類などのファイル | AirQuickApp の「ダウンロード」または「ファイル」アプリ |
| 個別に受け取った写真・動画 | 初期設定では「写真」アプリ。保存できなかったものは「ダウンロード」 |
| フォルダ | 「ダウンロード」または「ファイル」アプリ。中の写真や動画もフォルダに残ります |

<a name="写真動画"></a>

AirQuickApp の「設定」→「写真・動画の保存先」で「アプリ内」を選ぶと、写真や動画を「ダウンロード」に残せます。「写真」アプリへの保存に必要なのは、写真の追加権限だけです。AirQuickApp は「写真」に保存できた項目だけ、アプリ内のコピーを削除します。

フォルダを 1 つ受け取ったときの保存先は `Documents/Received/` です。元の名前と階層を保ち、同名のフォルダがあれば上書きせずに `Album (1)` のように連番を付けます。それ以外の転送では受信のたびに新しいフォルダを作ります。

### QR コードで共有

両方の端末を同じ Wi-Fi に接続することをおすすめします。4 桁の確認コードの照合は不要ですが、受信側で内容を確認して承認する必要があります。2 分以内にペアリングできなければ、新しいコードを読み取ってください。

- Android に送るときは、「送信」で内容を選ぶか、[共有シート](#ほかのアプリから送信)から AirQuickApp を開き、右上の QR アイコンをタップします。相手がコードを読み取ったら、送信先の端末名を確かめてタップします。
- Android から受け取るときは、「受信」の QR アイコンをタップして相手のコードを読み取ります。画像で受け取ったコードは「写真から選択」で開けます。アプリ内で読み取る場合、Safari の拡張機能は不要です。

#### 標準カメラで受け取る

1. 初回は「設定」→「アプリ」→「Safari」→「機能拡張」で「AirQuickApp QR」を有効にし、`quickshare.google` へのアクセスを許可します。iOS 16 / 17 では「設定」→「Safari」から進みます。
2. 「カメラ」で Android の QR コードを読み取り、リンクを Safari で開きます。「この送信者からファイルを受信できません」と表示されても、ページ下部の「AirQuickApp で開く」をタップできます。
3. AirQuickApp で「受信を開始」をタップします。Android に送信先が表示されたら、この端末を選んでもらいます。
4. 受信する内容を確かめて「承認する」をタップします。

### ほかのアプリから送信

「写真」などで送りたい項目を選び、「共有」→「AirQuickApp」をタップします。ファイルや写真、動画は合わせて 1,024 件までです。選んだ文章はファイルではなく Quick Share のテキストとして送れます。

共有シートから送れるのは、**両方の端末が同じ Wi-Fi（LAN）で互いに通信できるときだけ**です。QR コードを使う場合も同じです。別々のネットワークにいるときや、ゲスト用 Wi-Fi で端末同士の通信が制限されているときは、AirQuickApp 本体の「送信」から送ってください。

<a name="制限"></a>

## 送れる内容と上限

| 内容 | 1 回に送れる量 |
|---|---|
| ファイル・写真・動画 | サブフォルダの中身も含めて最大 1,024 件、合計 4 GiB まで。端末に 64 MiB の空き容量を残します |
| テキスト | 1 件、UTF-8 で最大 4 MiB。ファイルとは別に送ります |

「ファイルを選択」ではフォルダも選べます。隠しファイルと空のフォルダは送りません。シンボリックリンクを含むフォルダは選択できません。

「写真・動画を選択」をタップすると、iOS 標準の写真ピッカーで選んだ項目だけをアプリ内にコピーします。写真ライブラリの読み取り権限は求めません。

## 設定

「設定」では Quick Share で相手に表示する「デバイス名」と写真・動画の保存先を変更できます。デバイス名は 1〜100 バイト（UTF-8）で、制御文字は使えません。「ログ」画面では記録を絞り込んでエクスポートできます。

表示言語は英語（既定）、日本語、簡体字中国語、ポーランド語です。言語とライト／ダークモードは iOS の設定に従います。アプリ内で言語を切り替える機能はありません。

## 困ったときは

### 送信先が見つからない

受信側で Quick Share または AirQuickApp の「受信」を開き、両方の端末で Bluetooth と Wi-Fi がオンになっているか確かめてください。Android 端末の機種や Quick Share の設定によっては、端末の検出や転送ができない場合があります。

同じ Wi-Fi に接続していても、端末間の通信やマルチキャストが制限されていると、そのネットワークを使えません。アプリ本体では Android の転送用 Wi-Fi を使えます。iOS の参加確認を断った場合や、応答しないまま 30 秒たった場合は接続を中止します。

### バックグラウンド転送

送信を始めるときと受信を承認するときは、アプリを開いてください。その後は iOS が許可する間だけバックグラウンドでも転送が続きます。

iOS 26 以降ではシステムの進捗表示から転送を停止できます。それ以前の iOS では実行時間が限られます。

バックグラウンドでは新しい端末や受信リクエストを探しません。アプリを強制終了すると転送は止まり、自動では再開しません。

### 実機での確認状況

iOS 16 での動作と、大容量・長時間の転送は実機では未検証です。以前のビルドでは iPad Air M2 と Xiaomi 14（Android 16）で検証しました。

## スクリーンショット

<img src="docs/images/ja.jpg" alt="iPhone と iPad での AirQuickApp の送信・受信・ダウンロード一覧画面" width="660">

## 開発者向け情報

<details>
<summary>アプリの構成、通信経路、バックグラウンド処理</summary>

### 仕組み

画面は Compose Multiplatform と Material 3 Expressive、通信・ファイル操作・効果音は Swift で実装しています。

AirQuickApp は Bluetooth または同じ LAN 上で相手の端末を見つけ、データを Wi-Fi で送ります。BLE（Bluetooth Low Energy。近くの機器に存在を知らせるための省電力の Bluetooth）は共通のネットワークがなくても使えるため、端末の探索と、ほかに手段がないときの接続の開始に使います。Wi-Fi のほうが速いので、ファイルのデータは次の 2 つの Wi-Fi 経路のどちらかで送ります。

- 同じ LAN は、両方の端末がすでに接続していて、互いに通信できるローカルネットワークです。
- Android の転送用 Wi-Fi は、共通のネットワークで通信できないときに Android 端末が転送のために作る、一時的な Wi-Fi ネットワークです。

アプリは同じ LAN を優先し、LAN で接続できない場合だけ Android の転送用 Wi-Fi を使います。Wi-Fi Aware は使いません。Android の転送用 Wi-Fi でファイルを送る場合は、Wi-Fi への切り替えが完了してからファイル本体を送ります。相手の発見や転送の準備には引き続き BLE を使います。

#### アプリの構成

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
    SDK <-->|"Android の転送用 Wi-Fi"| ANDROID
    EXTTR <-->|"Bluetooth LE と同じ LAN のみ"| ANDROID
```

画面は Kotlin の Compose Multiplatform で書いています（`shared/`）。画面から iOS を直接呼び出すことはなく、`AppBridge` を通じて Swift 側と JSON メッセージをやり取りします。「探索を始める」「このファイルをこの端末へ送る」といった操作を Swift 側へ送り、「端末が見つかった」や「転送の進み具合」といったイベントを受け取ります。

Swift ホスト（`iosApp/`）は iOS の API が必要な処理を受け持ちます。対象はファイルと写真の選択、写真ライブラリへの保存、効果音、バックグラウンド実行時間の要求です。その中の `AirQuickTransport` が転送の操作を [AirQuickCore](https://github.com/yyyywaiwai/AirQuickCore) の呼び出しに変換します。AirQuickCore は脱獄 tweak の AirQuick と共通の通信コアで、Google の Nearby Connections SDK を動かします。この SDK が扱う通信は、BLE、Wi-Fi LAN、Wi-Fi ホットスポット（Android の転送用 Wi-Fi）の 3 つです。

共有拡張はアプリ本体とは別のターゲット（`iosApp/project.yml`）で、ほかのアプリの共有シートから起動します。送信画面だけを表示し、`AirQuickTransport`、AirQuickCore、SDK はアプリ本体と同じソースからビルドします。Android の転送用 Wi-Fi に参加する権限（`com.apple.developer.networking.HotspotConfiguration`）を持つのはアプリ本体だけです。共有シートから送るには、両端末が同じ LAN 上で通信できる必要があります。

共有拡張にもこの権限を付けて、iPad Air M2（iPadOS 27.0.1）から Xiaomi 14（Android 16）への送信を試しました。Android が作った転送用 Wi-Fi（`DIRECT-` で始まるネットワーク）への参加確認は表示されず、`applyConfiguration` の結果は `NEHotspotConfigurationErrorDomain` のエラー 11 でした。同じ LAN では、共有シートから送った 12 MiB のファイルが届き、送信元と受信先の SHA-256 が一致しました。

#### 1 回の転送の流れ

図は QR コードを使わずにアプリから Android 端末へ送信する場合です。受信では役割が入れ替わり、Android 端末が接続を始めて送るファイルを知らせ、利用者がアプリで承認します。どちらの向きでも、転送用 Wi-Fi を作るのは Android 端末で、参加するのは iPhone / iPad です。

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
    opt 同じ LAN を使えない場合（アプリのみ）
        A-->>I: Android が転送用 Wi-Fi を作り、名前とパスワードを渡す
        Note over I: iOS が Wi-Fi ネットワークへの<br/>参加を確認する
        I->>A: 接続を転送用 Wi-Fi へ切り替える
        Note over I,A: この部分と、下の確認コードの照合との順序は決まっていない
    end
    Note over I,A: 合意する
    I->>A: 送る内容（名前とサイズ）
    Note over A: 受信側が確認コードを<br/>照合して承認する
    A->>I: 承認
    Note over I,A: 転送する
    I->>A: Wi-Fi でファイルのデータを送る
    Note over I,A: 両方の端末に結果が表示される
```

1. アプリは BLE と Bonjour（同じ LAN 上で端末を探す仕組み）を併用します。どちらかで有効な公開端末名を取得できれば、送信先の一覧に表示します。端末 ID と端末情報が両方の経路で一致する場合は、一覧に 1 台だけ表示します。片方の経路が途切れても、もう片方が残っていれば表示を続けます。
2. 接続するとき、アプリはまず LAN のアドレスが分かるまで最大 3 秒待ちます。アドレスが分かり、LAN での接続に成功すれば、転送は最後まで LAN を使います。LAN で接続できず、BLE でも相手が見つかっている場合は、本体アプリが BLE で接続を試みます。共有シートは BLE を探索にだけ使います。最初の LAN 接続がセッション開始前に失敗した場合、共有シートはファイルを BLE に流さず、LAN で一度だけ再試行します。
3. 両方の端末が UKEY2 を実行します。UKEY2 は Quick Share が使う鍵交換の仕組みです。互いに公開鍵を送り、秘密の値そのものは送らずに同じ秘密の値を得ます。各端末はその結果から 4 桁の確認コードを計算します。
4. BLE で接続した場合、アプリは Android 端末に転送用 Wi-Fi を要求します。Android 端末は転送用 Wi-Fi を作り、その名前とパスワードを接続中の経路で渡します。アプリが iOS に参加を依頼すると、接続はそのネットワークへ移ります。この速い経路への移行を、Quick Share では帯域の切り替え（bandwidth upgrade）と呼びます。

   公開 API でネットワークに参加するため、iOS が独自にネットワークへの参加確認を表示します。この確認は接続の途中で表示されることがあり、確認コードの照合や転送の承認とは別の操作です。どちらが先になるかは決まっていません。
5. 送信側が送る内容を知らせます。受信側は確認コードを照合し、承認するか拒否します。
6. 受信側が承認するとファイルのデータが送られ、両方の端末に結果が表示されます。

#### 経路の選択

図は QR コードを使わずに iPhone / iPad から送信する場合です。受信では Android 端末が接続を始めますが、使う経路は同じ 2 つです。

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
    BLECONN["BLE で接続する"]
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
    BLE -->|"はい"| BLECONN
    BLE -->|"いいえ"| STOP
    BLECONN --> AP
    AP --> PROMPT
    PROMPT -->|"はい"| HOTSPOT
    PROMPT -->|"いいえ"| STOP
```

ネットワーク名（SSID）が同じというだけでは、同じ LAN とは判断しません。LAN のアドレスが分かり、LAN での接続に成功するかどうかで決まります。そのため、同じ LAN につないでいても、期限内に LAN のアドレスが分からなければ Android の転送用 Wi-Fi を使うことがあります。

| | 同じ LAN | Android の転送用 Wi-Fi |
|---|---|---|
| 必要なもの | 両方の端末が同じネットワークにつながっていて、そのネットワークが端末間通信とマルチキャストを許可していること | 両方の端末で Wi-Fi がオンになっていること。共通のネットワークは不要です |
| iOS の追加の確認 | なし | ネットワークへの参加確認 |
| 使える場所 | アプリと共有シート | アプリのみ |
| 接続できない原因 | 多くのゲスト用 Wi-Fi にあるクライアント分離、または期限内に LAN のアドレスが分からないこと | 参加確認を拒否したとき、または応答しないまま 30 秒たって試行が終了したとき |

#### 確認コード

QR コードを使わない場合は、転送の前に両方の端末に 4 桁の確認コードが表示されます。各端末は UKEY2 の鍵交換の結果からそれぞれ確認コードを計算するため、互いに鍵を交換した 2 台には同じコードが表示されます。相手の端末のコードが違う場合、画面に出ている要求はその端末から届いたものではないので、拒否してください。確認コードで分かるのは、どの端末と接続しているかです。ファイルのデータが途中でどう保護されるかは、確認コードからは分かりません。

#### バックグラウンドでの動作

送信の開始と受信の承認は、どちらもアプリを開いた状態で操作する必要があります。その後は iOS がアプリの実行を許す間だけ、バックグラウンドで転送を続けます。

転送を始めるとき、アプリが iOS に実行時間を求める方法は 2 つです。1 つは background task（`UIApplication.beginBackgroundTask`）で、得られる時間は限られます。もう 1 つは iOS 26 以降で使う continued-processing task（`BGContinuedProcessingTask`）です。この方法では iOS が進捗を表示し、その表示から転送を停止できます。

転送が終わる前に iOS が実行時間を打ち切ると、アプリは進行中の転送をキャンセルし、失敗として表示します。バックグラウンドでは新しい端末や新しい受信リクエストを探しません。利用者から見た動作は[バックグラウンド転送](#バックグラウンド転送)にまとめています。

</details>

<details>
<summary>プロジェクトの設定、署名、ビルド、テスト</summary>

| 項目 | 設定 |
|---|---|
| Bundle ID | `com.yyyywaiwai.AirQuickApp` |
| iOS | 16.0 以降 |
| バージョン | 1.3.0（build 15） |
| 対象 | arm64、arm64 Simulator のみ（x86_64 Simulator は対象外） |

### ソースからビルドする場合

Xcode でビルドし、自分の Apple Developer team で署名してインストールします。App Groups はアプリ本体と共有拡張の両方の App ID で有効にし、どちらにも `group.com.yyyywaiwai.AirQuickApp` を割り当てます。Hotspot Configuration を有効にするのは本体の App ID だけです。

プロジェクトには作者の識別子が入っています。別の team で署名する場合、次のファイルを編集します。

- `iosApp/project.yml`：各ターゲットの `DEVELOPMENT_TEAM` と `PRODUCT_BUNDLE_IDENTIFIER` を変更します。拡張機能の Bundle ID は本体の ID にそれぞれ `.ShareExtension`、`.Controls`、`.Safari` を付けます。
- `iosApp/AirQuickApp/AirQuickApp.entitlements` と `iosApp/AirQuickShareExtension/AirQuickShareExtension.entitlements`：App Group の `group.com.yyyywaiwai.AirQuickApp` を自分のアカウントで登録した App Group に変えます。
- `AirQuickCore/Sources/AirQuickCore/EndpointInfo.swift`：`AQAppGroupIdentifier` を同じ App Group に変えます。アプリと共有拡張はこの App Group を通じて設定を共有します。このファイルは `AirQuickCore` submodule の中にあります。

background task の識別子は `PRODUCT_BUNDLE_IDENTIFIER` に従います。Swift ソースに残る `com.yyyywaiwai.AirQuickApp` はログの表示名です。

### ビルド

必要なもの: Xcode、XcodeGen、JDK 21、Gradle / Kotlin / SwiftPM と固定した Google Nearby ソースを取得できるネットワーク。JDK 21 は `JAVA_HOME` を使い、省略時は macOS に登録された JDK 21、なければ Android Studio 同梱の JBR を使います。

```sh
git clone --recursive https://github.com/yyyywaiwai/AirQuickApp.git
cd AirQuickApp
./scripts/generate-project.sh
```

`iosApp/AirQuickApp.xcodeproj` を開き、scheme に `AirQuickApp`、実行先に iPhone・iPad または arm64 Simulator を選んでビルドします。Compose の `Shared.framework` は Xcode のビルド中に自動生成されます。

コマンドラインから Simulator 向けにビルドするには、次のコマンドを実行します。

```sh
./scripts/build.sh
```

実機向けにビルドする場合、追加の引数は `xcodebuild` に渡されます。

```sh
DESTINATION='generic/platform=iOS' ./scripts/build.sh \
  DEVELOPMENT_TEAM=YOUR_TEAM_ID 'CODE_SIGN_IDENTITY=Apple Development' \
  CODE_SIGN_STYLE=Automatic -allowProvisioningUpdates \
  -derivedDataPath .build/airquick-app/DerivedData
```

### テスト

```sh
./scripts/test.sh                # ホスト試験。サムネイル試験には ffmpeg が必要
./AirQuickCore/scripts/test.sh   # 通信コアの試験
```

</details>

## 関連リポジトリ

- [AirQuickCore](https://github.com/yyyywaiwai/AirQuickCore)：共通の Quick Share 通信コア（このリポジトリでは `AirQuickCore` submodule として使用）。
- [AirQuickTweak](https://github.com/yyyywaiwai/AirQuickTweak)：同じ通信コアを純正 AirDrop UI に組み込む、脱獄環境向け tweak。
- [AirQuick-research](https://github.com/yyyywaiwai/AirQuick-research)：調査メモと実機検証の記録。

## ライセンス

AirQuickApp の独自部分には [GNU Affero General Public License v3.0（AGPL-3.0-only）](LICENSE) が適用されます。第三者のコードや素材には、それぞれのライセンスが適用されます。

AirQuickCore の QR ペアリングには、jpgjm 氏の [QSProbe](https://github.com/jpgjm/QSProbe)（[GPL-3.0-only](https://github.com/yyyywaiwai/AirQuickApp/issues/6#issuecomment-7561176166)）のコードを改変して使っています。QSProbe の QR 送信とエンドポイント情報の処理は [Bada](https://github.com/kyujin-cho/Bada)（GPL-3.0-or-later）がもとになっています。

アプリ内の「設定」→「ライセンス」で、AirQuick のライセンス本文と依存ライブラリの通知を読めます。通信コアについては [THIRD_PARTY_NOTICES.md](https://github.com/yyyywaiwai/AirQuickCore/blob/main/THIRD_PARTY_NOTICES.md) を参照してください。Quick Share と AirDrop はそれぞれの所有者の商標であり、このプロジェクトは Google および Apple とは無関係です。
