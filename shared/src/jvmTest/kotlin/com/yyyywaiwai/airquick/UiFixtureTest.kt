package com.yyyywaiwai.airquick

import androidx.compose.runtime.*
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.LocalSystemTheme
import androidx.compose.ui.SystemTheme
import androidx.compose.ui.ImageComposeScene
import javax.imageio.ImageIO
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import java.io.File
import java.io.ByteArrayOutputStream
import java.awt.image.BufferedImage
import java.util.Base64
import java.util.Locale
import kotlin.test.BeforeTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals

// shortcut: Compose 1.12.2 exposes only this deprecated test override; replace when a supported theme test API exists.
@Suppress("DEPRECATION")
@OptIn(InternalComposeUiApi::class)
class UiFixtureTest {
    private lateinit var originalLocale: Locale
    @BeforeTest fun useJapanese() { originalLocale = Locale.getDefault(); Locale.setDefault(Locale.JAPAN) }
    @AfterTest fun restoreLocale() { Locale.setDefault(originalLocale) }

    @Test
    fun followsSystemThemeChangesAndKeepsPickerActions() {
        if (System.getProperty("os.name") != "Mac OS X" || System.getProperty("os.arch") != "aarch64") return
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        var dark by mutableStateOf(false)
        val scene = ImageComposeScene(390, 844, density = Density(1f)) {
            CompositionLocalProvider(LocalSystemTheme provides if (dark) SystemTheme.Dark else SystemTheme.Light) { AirQuickApp(bridge) }
        }
        try {
            var frame = 0L
            fun render() { repeat(3) { frame += 1_000_000_000L; scene.render(frame) } }
            fun tap(label: String) {
                val node = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }.first { label in it.labels() }
                scene.sendPointerEvent(PointerEventType.Press, node.boundsInWindow.center)
                scene.sendPointerEvent(PointerEventType.Release, node.boundsInWindow.center)
                render()
            }
            render()
            tap("送信")
            for (theme in listOf(false, true, false)) {
                dark = theme
                render()
                val bytes = scene.render(frame).encodeToData()!!.bytes
                val image = ImageIO.read(bytes.inputStream())
                assertEquals(if (theme) 0xFF121318.toInt() else 0xFFF2F0F5.toInt(), image.getRGB(0, 100), "system theme must update the existing screen")
                tap("ファイルを選択")
                assertTrue(commands.last().contains("selectFiles"))
                tap("写真・動画を選択")
                assertTrue(commands.last().contains("selectPhotos"))
            }
            bridge.update("""{"type":"selection","files":[{"name":"Album/","url":"file:///Album/","fileCount":4},{"name":"single.txt","url":"file:///single.txt"}]}""")
            render()
            assertTrue(scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }.any { "5 個のファイル" in it.labels() })
        } finally { scene.close() }
    }

    @Test
    fun qrSendShowsOnlyMatchedPeersAndNeedsTapFromAppAndShareSheet() {
        val image = BufferedImage(512, 512, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            color = java.awt.Color.WHITE
            fillRect(128, 128, 256, 256)
            dispose()
        }
        val encoded = ByteArrayOutputStream().use {
            ImageIO.write(image, "png", it)
            Base64.getEncoder().encodeToString(it.toByteArray())
        }
        for (share in listOf(false, true)) {
            val bridge = AppBridge()
            val commands = mutableListOf<String>()
            bridge.onCommand = { commands += it }
            val scene = ImageComposeScene(375, 667, density = Density(1f)) {
                if (share) AirQuickShareScreen(bridge) {} else AirQuickApp(bridge)
            }
            try {
                var frame = 0L
                fun render() { repeat(4) { frame += 1_000_000_000L; scene.render(frame) } }
                fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }
                fun tap(label: String) {
                    val point = nodes().first { label in it.labels() }.boundsInWindow.center
                    scene.sendPointerEvent(PointerEventType.Press, point)
                    scene.sendPointerEvent(PointerEventType.Release, point)
                    render()
                }
                render()
                if (!share) tap("送信")
                assertTrue(nodes().none { "QR コードを表示" in it.labels() })
                bridge.selectText("fixture")
                bridge.update("""{"type":"devices","devices":[{"id":"unrelated","name":"Other"}]}""")
                render()
                val action = nodes().first { "QR コードを表示" in it.labels() }
                assertTrue(action.boundsInWindow.left > 375f * 0.7f)
                assertTrue(action.boundsInWindow.width in 48f..64f)
                tap("QR コードを表示")
                assertEquals("""{"action":"startQRSend"}""", commands.last())
                bridge.update("""{"type":"qr","mode":"send","image":"$encoded"}""")
                render()
                assertTrue(nodes().none { "Other に送信" in it.labels() })
                assertTrue(nodes().none { "iPhone / iPad" in it.labels() || "Android" in it.labels() })
                assertEquals(1, commands.count { "startQRSend" in it })
                val code = nodes().single { "QR コードで共有" in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
                assertTrue(code.boundsInWindow.width >= 200f && code.boundsInWindow.height >= 200f)
                bridge.update("""{"type":"devices","devices":[{"id":"qr","name":"Pixel"}]}""")
                render()
                assertTrue(bridge.transfers.isEmpty())
                tap("Pixel に送信")
                assertTrue(commands.last().contains("\"qr\":true"))
                assertTrue(commands.last().contains("\"deviceId\":\"qr\""))
                assertTrue(nodes().none { "QR コードで共有" in it.labels() })
            } finally { scene.close() }
        }
    }

    @Test
    fun cameraLinkNavigatesButWaitsForConfirmation() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands.add(it) }
        val scene = ImageComposeScene(390, 844, density = Density(1f)) { AirQuickApp(bridge) }
        try {
            var frame = 0L
            fun render() { repeat(4) { frame += 1_000_000_000L; scene.render(frame) } }
            fun tap(label: String) {
                val point = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }.first { label in it.labels() }.boundsInWindow.center
                scene.sendPointerEvent(PointerEventType.Press, point)
                scene.sendPointerEvent(PointerEventType.Release, point)
                render()
            }
            render()
            tap("送信")
            bridge.update("""{"type":"qrLink","id":"first"}""")
            render()
            assertTrue(commands.last().contains("startReceiving"))
            assertTrue(commands.none { "resolveQRLink" in it })
            tap("キャンセル")
            assertTrue(commands.last().contains(""""accept":false"""))
            bridge.update("""{"type":"status","receiving":true}""")
            bridge.update("""{"type":"qrLink","id":"current"}""")
            render()
            bridge.resolveQRLink("first", true)
            assertEquals("current", bridge.qrLinkId)
            tap("受信を開始")
            assertTrue(commands.last().contains(""""accept":true"""))
            assertTrue(commands.last().contains(""""id":"current""""))
            assertTrue(bridge.transfers.isEmpty())
            assertTrue(commands.none { "respond" in it })
        } finally { scene.close() }
    }

    @Test
    fun scannerSupportsCameraFallbackPhotoAndCloseInBothOrientations() {
        val output = File("../.build/issue-6-qr/scanner").apply { mkdirs() }
        for (dark in listOf(false, true)) for ((width, height) in listOf(375 to 667, 667 to 375, 820 to 1180, 1180 to 820)) {
            val state = QrScannerState()
            var photos = 0
            var closed = false
            val scene = ImageComposeScene(width, height, density = Density(1f)) {
                CompositionLocalProvider(LocalSystemTheme provides if (dark) SystemTheme.Dark else SystemTheme.Light) {
                    QrScannerScreen(state, { closed = true }, { photos++ }) {}
                }
            }
            try {
                var frame = 0L
                fun render() { repeat(3) { frame += 1_000_000_000L; scene.render(frame) } }
                fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }
                fun tap(label: String) {
                    val bounds = nodes().first { label in it.labels() }.boundsInWindow
                    assertTrue(bounds.height > 0 && bounds.top >= 0 && bounds.bottom <= height.toFloat())
                    scene.sendPointerEvent(PointerEventType.Press, bounds.center)
                    scene.sendPointerEvent(PointerEventType.Release, bounds.center)
                    render()
                }
                render()
                val theme = if (dark) "dark" else "light"
                File(output, "$theme-$width.png").writeBytes(scene.render(frame).encodeToData()!!.bytes)
                tap("写真から選択")
                assertEquals(1, photos)
                state.cameraUnavailable = true
                render()
                assertTrue(nodes().any { n -> n.labels().any { "カメラを使用できません" in it } })
                File(output, "$theme-$width-fallback.png").writeBytes(scene.render(frame).encodeToData()!!.bytes)
                tap("写真から選択")
                assertEquals(2, photos)
                state.loading = true
                render()
                tap("写真から選択")
                assertEquals(2, photos)
                tap("閉じる")
                assertTrue(closed)
            } finally { scene.close() }
        }
    }

    @Test
    fun qrScanWaitCancelsOnTabSwitchAndConsentSkipsOnlyPin() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands += it }
        val scene = ImageComposeScene(390, 844, density = Density(1f)) { AirQuickApp(bridge) }
        try {
            var frame = 0L
            fun render() { repeat(4) { frame += 1_000_000_000L; scene.render(frame) } }
            fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }
            fun tap(label: String) {
                val point = nodes().first { label in it.labels() }.boundsInWindow.center
                scene.sendPointerEvent(PointerEventType.Press, point)
                scene.sendPointerEvent(PointerEventType.Release, point)
                render()
            }
            render()
            val scan = nodes().first { "QR コードを読み取る" in it.labels() }
            assertTrue(scan.boundsInWindow.left > 390f * 0.7f)
            tap("QR コードを読み取る")
            assertEquals("""{"action":"scanQR"}""", commands.last())
            bridge.update("""{"type":"qr","mode":"receive"}""")
            render()
            assertTrue(nodes().any { "キャンセル" in it.labels() })
            tap("送信")
            assertTrue(commands.indexOf("""{"action":"stopQR"}""") in 0 until commands.indexOf("""{"action":"startDiscovery"}"""))
            tap("受信")
            tap("QR コードを読み取る")
            bridge.update("""{"type":"qr","mode":"receive"}""")
            render()
            bridge.update("""{"type":"qr","mode":"off"}""")
            bridge.update("""{"type":"transfer","id":"qr","direction":"incoming","state":"consent","pin":""}""")
            render()
            assertTrue(nodes().none { node -> node.labels().any { "確認コード" in it } })
            assertTrue(nodes().any { "承認しない" in it.labels() })
            assertTrue(commands.none { it.contains("respond") })
            tap("承認する")
            assertTrue(commands.last().contains("\"accept\":true"))
        } finally { scene.close() }
    }

    @Test
    fun tapSameDeviceAgainAfterItDeclines() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands += it }
        bridge.update("""{"type":"devices","devices":[{"id":"peer","name":"Pixel"}]}""")
        bridge.update("""{"type":"selection","files":[{"name":"fixture.bin","url":"file:///fixture.bin","size":1024}]}""")
        val scene = ImageComposeScene(390, 844, density = Density(1f)) { AirQuickApp(bridge) }
        try {
            var frame = 0L
            fun render(count: Int) { repeat(count) { frame += 16_666_667L; scene.render(frame) } }
            fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }
            fun tap(label: String) {
                val point = nodes().first { label in it.labels() }.boundsInWindow.center
                scene.sendPointerEvent(PointerEventType.Press, point)
                scene.sendPointerEvent(PointerEventType.Release, point)
            }

            render(60)
            tap("送信")
            render(60)
            tap("Pixel")
            render(60)
            val first = bridge.transfers.single()
            bridge.update("""{"type":"transfer","id":"${first.id}","state":"waiting","pin":"1234"}""")
            render(60)
            bridge.update("""{"type":"transfer","id":"${first.id}","state":"cancelled"}""")
            render(60)
            assertTrue(nodes().any { "キャンセルしました" in it.labels() })
            tap("Pixel")
            render(60)
            val retry = bridge.transfers.single()
            assertTrue(retry.id != first.id)
            assertEquals("connecting", retry.state)
            assertEquals(first.files, retry.files)
            assertEquals(2, commands.count { it.contains("\"action\":\"send\"") })
        } finally { scene.close() }
    }

    @Test
    fun enterTextAndSendWithoutSelectingAFile() {
        val bridge = AppBridge()
        val commands = mutableListOf<String>()
        bridge.onCommand = { commands += it }
        bridge.update("""{"type":"devices","devices":[{"id":"peer","name":"Pixel"}]}""")
        val scene = ImageComposeScene(390, 844, density = Density(1f)) { AirQuickApp(bridge) }
        try {
            var frame = 0L
            fun render() { repeat(4) { frame += 1_000_000_000L; scene.render(frame) } }
            fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }
            fun click(label: String) {
                val action = nodes().firstNotNullOf { node -> node.config.getOrNull(SemanticsActions.OnClick)?.action?.takeIf { label in node.labels() } }
                assertTrue(action())
                render()
            }
            render()
            click("送信")
            click("テキストを入力")
            val editor = nodes().firstNotNullOf { it.config.getOrNull(SemanticsActions.SetText)?.action }
            assertTrue(editor(AnnotatedString("メモ📝")))
            render()
            click("OK")
            assertTrue(nodes().any { "メモ📝" in it.labels() })
            click("Pixel")
            assertTrue(commands.last().contains("\"text\":\"メモ📝\""))
        } finally { scene.close() }
    }

    @Test
    fun pickersStackInOneColumnAcrossLocales() {
        if (System.getProperty("os.name") != "Mac OS X" || System.getProperty("os.arch") != "aarch64") return
        val output = File("../../.build/airquick-app/picker-icons-20261107/fixtures").absoluteFile
        for ((tag, labels) in mapOf(
            "ja" to listOf("送信", "写真・動画を選択", "ファイルを選択", "テキストを入力"),
            "en" to listOf("Send", "Select from Photos", "Select files", "Enter text"),
            "zh-Hans" to listOf("发送", "选择照片和视频", "选择文件", "输入文本"),
        )) {
            Locale.setDefault(Locale.forLanguageTag(tag))
            for (dark in listOf(false, true)) for ((width, height) in listOf(375 to 812, 390 to 844, 820 to 1180)) {
                val bridge = AppBridge()
                val commands = mutableListOf<String>()
                bridge.onCommand = { commands.add(it) }
                val scene = ImageComposeScene(width, height, density = Density(1f)) {
                    CompositionLocalProvider(LocalSystemTheme provides if (dark) SystemTheme.Dark else SystemTheme.Light) { AirQuickApp(bridge) }
                }
                try {
                    var frame = 0L
                    fun render() { repeat(3) { frame += 1_000_000_000L; scene.render(frame) } }
                    fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }
                    fun tap(node: SemanticsNode) {
                        scene.sendPointerEvent(PointerEventType.Press, node.boundsInWindow.center)
                        scene.sendPointerEvent(PointerEventType.Release, node.boundsInWindow.center)
                        render()
                    }
                    render()
                    tap(nodes().first { labels[0] in it.labels() })
                    val bytes = scene.render(frame).encodeToData()!!.bytes
                    val file = File(output, "$tag/${if (dark) "dark" else "light"}-${width}dp.png")
                    check(file.parentFile.mkdirs() || file.parentFile.isDirectory)
                    file.writeBytes(bytes)
                    val photos = nodes().first { labels[1] in it.labels() && it.config.getOrNull(SemanticsProperties.Role) == Role.Button }
                    val files = nodes().first { labels[2] in it.labels() && it.config.getOrNull(SemanticsProperties.Role) == Role.Button }
                    val text = nodes().first { labels[3] in it.labels() && it.config.getOrNull(SemanticsProperties.Role) == Role.Button }
                    for (button in listOf(files, text)) {
                        assertEquals(photos.boundsInWindow.left, button.boundsInWindow.left, "$tag/$width: pickers must share one column")
                        assertEquals(photos.boundsInWindow.width, button.boundsInWindow.width, "$tag/$width: button widths must match")
                        assertEquals(photos.boundsInWindow.height, button.boundsInWindow.height, "$tag/$width: button heights must match")
                    }
                    assertTrue(photos.boundsInWindow.bottom < files.boundsInWindow.top && files.boundsInWindow.bottom < text.boundsInWindow.top,
                        "$tag/$width: photos, files and text must be stacked in that order")
                    assertTrue(photos.boundsInWindow.left >= 0 && photos.boundsInWindow.right <= width, "$tag/$width: buttons must fit the screen")
                    for (label in labels.drop(1)) {
                        val node = nodes().first { label in it.labels() && it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }
                        val layouts = mutableListOf<TextLayoutResult>()
                        assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                        val layout = layouts.single()
                        assertEquals(1, layout.lineCount, "$tag/$width: $label must not wrap")
                        assertTrue(!layout.isLineEllipsized(0) && layout.getLineRight(0) <= layout.size.width + 1f,
                            "$tag/$width: $label must be fully visible")
                    }
                    val image = ImageIO.read(bytes.inputStream())
                    for ((label, button) in listOf(labels[1] to photos, labels[2] to files)) {
                        val bounds = button.boundsInWindow
                        // The icon sits just before the centered label.
                        val textLeft = nodes().first { label in it.labels() && it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }.boundsInWindow.left.toInt()
                        var iconPixels = 0
                        val foreground = if (dark) 0xFF292B5C.toInt() else 0xFFFFFFFF.toInt()
                        for (x in textLeft - 26 until textLeft - 8) {
                            for (y in bounds.center.y.toInt() - 9 until bounds.center.y.toInt() + 9) {
                                val pixel = image.getRGB(x, y)
                                if ((0..16 step 8).all { shift -> kotlin.math.abs((pixel shr shift and 255) - (foreground shr shift and 255)) < 64 }) iconPixels++
                            }
                        }
                        assertTrue(iconPixels > 8, "$tag/$width: $label must have a visible leading icon (bounds=$bounds, pixels=$iconPixels)")
                    }
                    for (node in listOf(photos, files)) {
                        val bounds = node.boundsInWindow
                        assertEquals(if (dark) 0xFFC1C1FF.toInt() else 0xFF57598E.toInt(),
                            image.getRGB(bounds.center.x.toInt(), (bounds.bottom - 6).toInt()), "$tag/$width: both buttons must use the same filled primary style")
                    }
                    tap(photos); assertTrue(commands.last().contains("selectPhotos"))
                    tap(files); assertTrue(commands.last().contains("selectFiles"))
                    tap(text); assertTrue(nodes().any { it.config.getOrNull(SemanticsActions.SetText) != null }, "$tag/$width: text button must open the editor")
                } finally { scene.close() }
            }
        }
    }

    @Test
    fun renderSettingsAndLicenseNavigation() {
        if (System.getProperty("os.name") != "Mac OS X" || System.getProperty("os.arch") != "aarch64") return
        val output = File("../../.build/airquick-app/appearance-20261107/fixtures/ja").absoluteFile
        check(output.mkdirs() || output.isDirectory)
        for (dark in listOf(false, true)) for ((width, height) in listOf(390 to 844, 820 to 1180)) {
            val bridge = AppBridge()
            val commands = mutableListOf<String>()
            bridge.onCommand = { commands.add(it) }
            bridge.update("""{"type":"status","deviceName":"Fixture phone","deviceType":1,"mediaSaveDestination":"photos","appVersion":"0.1.3","appBuild":"7"}""")
            val scene = ImageComposeScene(width, height, density = Density(1f)) {
                CompositionLocalProvider(LocalSystemTheme provides if (dark) SystemTheme.Dark else SystemTheme.Light) { AirQuickApp(bridge) }
            }
            try {
                var frame = 0L
                fun render() { frame += 1_000_000_000L; scene.render(frame) }
                fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }
                fun tap(label: String) {
                    val node = nodes().first { label in it.labels() }
                    val position = node.boundsInWindow.center
                    scene.sendPointerEvent(PointerEventType.Press, position)
                    scene.sendPointerEvent(PointerEventType.Release, position)
                    repeat(3) { render() }
                }
                render()
                assertTrue(nodes().any { "AirQuickApp" in it.labels() })
                assertTrue(nodes().none { "Quick Share" in it.labels() })
                assertTrue(nodes().none { "戻る" in it.labels() }, "home must not offer back")
                tap("その他のオプション")
                tap("設定")
                assertTrue(nodes().any { "写真・動画の保存先" in it.labels() })
                assertTrue(nodes().any { it.labels().any { label -> label.contains("写真へのアクセス許可は不要") } })
                assertTrue(nodes().any { it.labels().any { label -> label.contains("0.1.3（ビルド 7）") } })
                File(output, "${if (dark) "dark" else "light"}-${width}dp-settings.png").writeBytes(scene.render(frame).encodeToData()!!.bytes)
                tap("GitHub")
                assertTrue(commands.contains("""{"action":"openURL","url":"https://github.com/yyyywaiwai/AirQuickApp"}"""))
                tap("アプリ内")
                assertTrue(commands.any { it.contains("setMediaSaveDestination") && it.contains("app") })
                tap("ライセンス")
                assertTrue(nodes().any { "GNU Affero General Public License v3.0 (AGPL-3.0-only)" in it.labels() })
                tap("AirQuick")
                assertTrue(nodes().any { it.labels().any { label -> label.contains("GNU AFFERO GENERAL PUBLIC LICENSE") } })
                tap("AirQuick")
                tap("QSProbe / Bada")
                assertTrue(nodes().any { node -> node.labels().any {
                    it.contains("https://github.com/jpgjm/QSProbe") && it.contains("GNU GENERAL PUBLIC LICENSE")
                } })
                tap("QSProbe / Bada")
                assertTrue(nodes().any { "Compose Multiplatform / Material 3" in it.labels() })
                assertTrue(nodes().any { "戻る" in it.labels() })
                File(output, "${if (dark) "dark" else "light"}-${width}dp-licenses.png").writeBytes(scene.render(frame).encodeToData()!!.bytes)
                assertTrue(nodes().none { it.labels().any { label -> label.contains("TERMS AND CONDITIONS FOR USE") } })
                tap("Compose Multiplatform / Material 3")
                assertTrue(nodes().any { it.labels().any { label -> label.contains("TERMS AND CONDITIONS FOR USE") } })
                File(output, "${if (dark) "dark" else "light"}-${width}dp-license-expanded.png").writeBytes(scene.render(frame).encodeToData()!!.bytes)
                tap("Compose Multiplatform / Material 3")
                assertTrue(nodes().none { it.labels().any { label -> label.contains("TERMS AND CONDITIONS FOR USE") } })
                tap("Kotlin / Kotlin Native runtime")
                tap("Compose Multiplatform / Material 3")
                assertTrue(nodes().count { it.labels().any { label -> label.contains("TERMS AND CONDITIONS FOR USE") } } == 1)
            } finally { scene.close() }
        }
    }

    @Test
    fun renderSyntheticTransferStates() {
        if (System.getProperty("os.name") != "Mac OS X" || System.getProperty("os.arch") != "aarch64") return
        val output = File("../../.build/airquick-app/appearance-20261107/fixtures/ja").absoluteFile
        check(output.mkdirs() || output.isDirectory)
        val file = """{"name":"fixture.bin","url":"file:///fixture.bin","size":16777216}"""
        for (dark in listOf(false, true)) for ((width, height) in listOf(390 to 844, 820 to 1180)) {
            for (direction in listOf("incoming", "outgoing")) {
                val states = if (direction == "incoming") listOf("consent", "receiving", "saving", "finished", "finished-photo", "finished-mixed", "finished-denied", "finished-cleanup", "failed")
                    else listOf("waiting", "sending", "finished", "failed")
                for (fixture in states) {
                    val state = fixture.substringBefore('-')
                    val bridge = AppBridge()
                    val commands = mutableListOf<String>()
                    bridge.onCommand = { commands.add(it) }
                    bridge.update("""{"type":"status","deviceName":"Fixture iPad","receiving":true}""")
                    val id = if (direction == "outgoing") {
                        bridge.update("""{"type":"selection","files":[$file]}""")
                        val peer = Peer("fixture-peer", "Fixture phone")
                        bridge.update("""{"type":"devices","devices":[{"id":"fixture-peer","name":"Fixture phone"}]}""")
                        bridge.send(peer)
                        bridge.transfers.single().id
                    } else "fixture-incoming"
                    val photoResult = when (fixture) {
                        "finished-mixed" -> ", \"photoSavedCount\":1, \"photoFailedCount\":1, \"photoSaveError\":\"photo_save_failed\""
                        "finished-denied" -> ", \"photoSavedCount\":0, \"photoFailedCount\":1, \"photoSaveError\":\"photo_permission_denied\""
                        "finished-photo" -> ", \"photoSavedCount\":1, \"photoCleanupFailedCount\":0"
                        "finished-cleanup" -> ", \"photoSavedCount\":1, \"photoCleanupFailedCount\":1"
                        else -> ""
                    }
                    val files = when (fixture) {
                        "finished-mixed" -> """{"name":"fixture.jpg","size":1024},{"name":"fixture.mov","size":2048},$file"""
                        "saving", "finished-denied", "finished-photo", "finished-cleanup" -> """{"name":"fixture.jpg","size":1024}"""
                        else -> file
                    }
                    val urls = if (fixture == "finished-mixed" || fixture == "finished-cleanup") """"file:///fixture.jpg"""" else ""
                    bridge.update("""{"type":"transfer","id":"$id","direction":"$direction","state":"$state","deviceName":"Fixture phone","pin":"1234","progress":0.42,"files":[$files],"urls":[$urls]$photoResult}""")
                    check(bridge.transfers.single().state == state)
                    val scene = ImageComposeScene(width, height, density = Density(1f)) {
                        CompositionLocalProvider(LocalSystemTheme provides if (dark) SystemTheme.Dark else SystemTheme.Light) { AirQuickApp(bridge) }
                    }
                    try {
                        scene.render(0)
                        if (direction == "outgoing") {
                            val point = Offset(width * 0.5f, height - 40f)
                            scene.sendPointerEvent(PointerEventType.Press, point)
                            scene.sendPointerEvent(PointerEventType.Release, point)
                        }
                        // Advance deterministically past the tab transition, then freeze the frame.
                        for (second in 1L..3L) scene.render(second * 1_000_000_000L)
                        repeat(3) { scene.render(3_000_000_000L) }
                        if (direction == "outgoing") assertTrue(commands.any { it.contains("startDiscovery") }, "send tab was not selected")
                        if (fixture == "saving" || fixture == "receiving") {
                            val text = scene.semanticsOwners.flatMap { it.rootSemanticsNode.texts() }
                            if (fixture == "saving") {
                                assertTrue(text.any { it.contains("写真に保存しています") })
                                assertTrue(text.none { it == "キャンセル" }, "photo saving must not offer cancellation")
                            } else assertTrue(text.any { it == "キャンセル" })
                        }
                        if (fixture in setOf("finished-photo", "finished-mixed", "finished-cleanup")) {
                            val text = scene.semanticsOwners.flatMap { it.rootSemanticsNode.texts() }
                            assertTrue(text.none { it.contains("件保存しました") || it.contains("件削除しました") })
                            assertTrue(text.any { it == "ダウンロードを表示" } == (fixture != "finished-photo"))
                            if (fixture == "finished-cleanup") assertTrue(text.any { it.contains("削除できませんでした") })
                        }
                        val data = scene.render(3_000_000_000L).encodeToData() ?: error("PNG encoding failed")
                        val bytes = data.bytes
                        assertTrue(bytes.size > 1_000, "rendered fixture must not be empty")
                        File(output, "${if (dark) "dark" else "light"}-${width}dp-$direction-$fixture.png").writeBytes(bytes)
                    } finally {
                        scene.close()
                    }
                }
            }
        }
    }

    @Test
    fun logsTabRendersThreeTabsControlsFilteringAndActionsAcrossLocales() {
        if (System.getProperty("os.name") != "Mac OS X" || System.getProperty("os.arch") != "aarch64") return
        val output = File("../../.build/airquick-app/logs-tab-20261114/fixtures").absoluteFile
        for ((tag, labels) in mapOf(
            "ja" to listOf("ログ", "更新", "エクスポート", "AirQuick", "エラー", "すべて", "クリア", "ログはまだありません"),
            "en" to listOf("Logs", "Refresh", "Export", "AirQuick", "Errors", "All", "Clear", "No logs recorded yet"),
            "zh-Hans" to listOf("日志", "刷新", "导出", "AirQuick", "错误", "全部", "清除", "暂无日志"),
        )) {
            Locale.setDefault(Locale.forLanguageTag(tag))
            for (dark in listOf(false, true)) for ((width, height) in listOf(375 to 812, 390 to 844, 820 to 1180)) {
                val bridge = AppBridge()
                val commands = mutableListOf<String>()
                bridge.onCommand = { command ->
                    commands.add(command)
                    if (command.contains("\"loadLogs\"")) {
                        bridge.update("""{"type":"logs","entries":[{"time":1700000000123,"timeText":"23:10:00.123","level":"default","category":"UIKit","message":"system ui event"},{"time":1700000001456,"timeText":"23:10:01.456","level":"notice","category":"dev.airquick.core/p2p","message":"AirQuick: p2p phase phase=3"},{"time":1700000002789,"timeText":"23:10:02.789","level":"error","category":"com.yyyywaiwai.AirQuickApp/photos","message":"AirQuickApp: photo_import success=0 error_domain=PHPhotos error_code=1"}]}""")
                    }
                }
                val scene = ImageComposeScene(width, height, density = Density(1f)) {
                    CompositionLocalProvider(LocalSystemTheme provides if (dark) SystemTheme.Dark else SystemTheme.Light) { AirQuickApp(bridge) }
                }
                try {
                    var frame = 0L
                    fun render() { repeat(3) { frame += 1_000_000_000L; scene.render(frame) } }
                    fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }
                    fun tap(node: SemanticsNode) {
                        scene.sendPointerEvent(PointerEventType.Press, node.boundsInWindow.center)
                        scene.sendPointerEvent(PointerEventType.Release, node.boundsInWindow.center)
                        render()
                    }
                    render()
                    tap(nodes().first { labels[0] in it.labels() })
                    assertTrue(commands.any { it.contains("\"stopReceiving\"") })
                    assertTrue(commands.any { it.contains("\"stopDiscovery\"") })
                    assertTrue(commands.any { it.contains("\"loadLogs\"") })
                    assertTrue(nodes().any { it.texts().any { t -> t.contains("AirQuick: p2p phase phase=3") } })
                    assertTrue(nodes().any { it.texts().any { t -> t.contains("system ui event") } })
                    val bytes = scene.render(frame).encodeToData()!!.bytes
                    val file = File(output, "$tag/${if (dark) "dark" else "light"}-${width}dp-logs.png")
                    check(file.parentFile.mkdirs() || file.parentFile.isDirectory)
                    file.writeBytes(bytes)

                    val refresh = nodes().first { labels[1] in it.labels() && it.config.getOrNull(SemanticsProperties.Role) == Role.Button }
                    val export = nodes().first { labels[2] in it.labels() && it.config.getOrNull(SemanticsProperties.Role) == Role.Button }
                    val clear = nodes().first { labels[6] in it.labels() && it.config.getOrNull(SemanticsProperties.Role) == Role.Button }
                    assertEquals(refresh.boundsInWindow.top, export.boundsInWindow.top, "$tag/$width: Refresh and Export must share one row")
                    assertTrue(refresh.boundsInWindow.left >= 0 && export.boundsInWindow.right <= width, "$tag/$width: action buttons must fit screen")
                    assertTrue(clear.boundsInWindow.left >= 0 && clear.boundsInWindow.right <= width, "$tag/$width: Clear button must fit screen")
                    for (label in listOf(labels[1], labels[2], labels[6])) {
                        val node = nodes().first { label in it.labels() && it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }
                        val layouts = mutableListOf<TextLayoutResult>()
                        assertTrue(node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                        val layout = layouts.single()
                        assertEquals(1, layout.lineCount, "$tag/$width: $label must not wrap")
                        assertTrue(!layout.isLineEllipsized(0) && layout.getLineRight(0) <= layout.size.width + 1f, "$tag/$width: $label must not clip")
                    }

                    tap(nodes().first { labels[4] in it.labels() })
                    assertTrue(nodes().none { it.texts().any { t -> t.contains("system ui event") } })
                    assertTrue(nodes().any { it.texts().any { t -> t.contains("photo_import success=0") } })
                    tap(nodes().first { labels[3] in it.labels() })
                    assertTrue(nodes().any { it.texts().any { t -> t.contains("AirQuick: p2p phase phase=3") } })
                    tap(nodes().first { labels[5] in it.labels() })
                    assertTrue(nodes().any { it.texts().any { t -> t.contains("system ui event") } })

                    val before = commands.size
                    tap(clear)
                    assertTrue(commands.drop(before).any { it.contains("\"clearLogs\"") })
                    assertTrue(nodes().none { it.texts().any { t -> t.contains("system ui event") } })
                    assertTrue(nodes().any { it.texts().any { t -> t == labels[7] } })

                    val beforeRefresh = commands.size
                    tap(refresh)
                    assertTrue(commands.drop(beforeRefresh).any { it.contains("\"loadLogs\"") })
                    assertTrue(nodes().any { it.texts().any { t -> t.contains("AirQuick: p2p phase phase=3") } })
                    tap(export)
                    assertTrue(commands.last().contains("\"exportLogs\""))
                } finally { scene.close() }
            }
        }
    }

    @Test
    fun shareScreenReusesSendUiWithoutNavigationOrPickers() {
        if (System.getProperty("os.name") != "Mac OS X" || System.getProperty("os.arch") != "aarch64") return
        val originalLocale = Locale.getDefault()
        try {
            val cases = mapOf(
                "ja" to Triple("閉じる", "準備しています…", "選択中のファイル"),
                "en" to Triple("Close", "Preparing…", "Selected files"),
                "zh-Hans" to Triple("关闭", "正在准备…", "已选文件"),
            )
            for ((tag, expected) in cases) {
                Locale.setDefault(Locale.forLanguageTag(tag))
                val (closeLabel, preparingLabel, selectedLabel) = expected
                val bridge = AppBridge()
                val commands = mutableListOf<String>()
                var closed = 0
                bridge.onCommand = { commands.add(it) }
                bridge.update("""{"type":"status","deviceName":"Share iPhone","deviceType":1}""")
                bridge.update("""{"type":"sharePreparation","preparing":true}""")
                val scene = ImageComposeScene(390, 844, density = Density(1f)) {
                    CompositionLocalProvider(LocalSystemTheme provides SystemTheme.Light) {
                        AirQuickShareScreen(bridge) { closed += 1 }
                    }
                }
                try {
                    var frame = 0L
                    fun render() { repeat(3) { frame += 1_000_000_000L; scene.render(frame) } }
                    fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }
                    fun tap(node: SemanticsNode) {
                        scene.sendPointerEvent(PointerEventType.Press, node.boundsInWindow.center)
                        scene.sendPointerEvent(PointerEventType.Release, node.boundsInWindow.center)
                        render()
                    }
                    render()
                    assertTrue(commands.none { it.contains("\"startDiscovery\"") }, "the native share controller owns discovery")
                    assertTrue(nodes().any { it.labels().any { text -> "LAN" in text || "局域网" in text } })
                    assertTrue(commands.none { it.contains("\"startReceiving\"") || it.contains("\"listDownloads\"") })
                    assertTrue(nodes().any { preparingLabel in it.labels() })
                    assertTrue(nodes().none { it.labels().any { label -> label in setOf("Logs", "ログ", "日志", "Receive", "受信", "接收", "Select files", "ファイルを選択", "选择文件") } })

                    bridge.update("""{"type":"selection","files":[{"name":"SharedReport.pdf","url":"file:///SharedReport.pdf","size":1024}]}""")
                    bridge.update("""{"type":"devices","devices":[{"id":"peer-1","name":"Pixel 9","type":1}]}""")
                    render()
                    render()
                    assertTrue(nodes().any { selectedLabel in it.labels() })
                    assertTrue(nodes().none { it.labels().any { label -> label in setOf("Clear selection", "選択を解除", "取消选择") } })

                    tap(nodes().first { "Pixel 9" in it.labels() })
                    assertTrue(commands.last().contains("file:///SharedReport.pdf"))
                    val fileTransfer = bridge.transfers.single()
                    bridge.update("""{"type":"transfer","id":"${fileTransfer.id}","state":"finished"}""")

                    bridge.selectText("📝 share fixture")
                    render()
                    assertTrue(nodes().any { "📝 share fixture" in it.labels() })
                    tap(nodes().first { "Pixel 9" in it.labels() })
                    assertTrue(commands.any { it.contains("\"text\":\"📝 share fixture\"") && it.contains("\"peer-1\"") })

                    tap(nodes().first { closeLabel in it.labels() })
                    assertEquals(1, closed)
                } finally { scene.close() }
            }
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun downloadsScreenSupportsShareSingleDeleteAndDeleteAllAcrossLocales() {
        if (System.getProperty("os.name") != "Mac OS X" || System.getProperty("os.arch") != "aarch64") return
        val output = File("../../.build/airquick-app/downloads-delete/fixtures").absoluteFile
        data class Labels(
            val openDownloads: String,
            val deletePhoto: String,
            val deleteConfirm: String,
            val cancel: String,
            val deleteAll: String,
            val noDownloads: String,
        )
        val cases = mapOf(
            "ja" to Labels("ダウンロード", "photo.jpg を削除", "削除", "キャンセル", "すべて削除", "アプリ内に保存したファイルはありません"),
            "en" to Labels("Quick Share downloads", "Delete photo.jpg", "Delete", "Cancel", "Delete all", "No files saved in the app"),
            "zh-Hans" to Labels("Quick Share 下载", "删除 photo.jpg", "删除", "取消", "全部删除", "应用内没有已保存的文件"),
        )
        for ((tag, labels) in cases) {
            Locale.setDefault(Locale.forLanguageTag(tag))
            for (dark in listOf(false, true)) for ((width, height) in listOf(375 to 812, 390 to 844, 820 to 1180)) {
                val bridge = AppBridge()
                val commands = mutableListOf<String>()
                var stored = listOf(
                    """{"name":"photo.jpg","url":"file:///Received/1/photo.jpg","size":2048}""",
                    """{"name":"report.pdf","url":"file:///Received/2/report.pdf","size":16384}""",
                )
                fun emitHistory() { bridge.update("""{"type":"history","files":[${stored.joinToString(",")}]}""") }
                bridge.onCommand = { command ->
                    commands.add(command)
                    when {
                        command.contains("\"listDownloads\"") -> emitHistory()
                        command.contains("\"deleteDownload\"") -> {
                            stored = stored.filterNot { command.contains("photo.jpg") && it.contains("photo.jpg") }
                            emitHistory()
                        }
                        command.contains("\"deleteAllDownloads\"") -> {
                            stored = emptyList()
                            emitHistory()
                        }
                    }
                }
                val scene = ImageComposeScene(width, height, density = Density(1f)) {
                    CompositionLocalProvider(LocalSystemTheme provides if (dark) SystemTheme.Dark else SystemTheme.Light) { AirQuickApp(bridge) }
                }
                try {
                    var frame = 0L
                    fun render() { repeat(3) { frame += 1_000_000_000L; scene.render(frame) } }
                    fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.nodes() }
                    fun tap(node: SemanticsNode) {
                        scene.sendPointerEvent(PointerEventType.Press, node.boundsInWindow.center)
                        scene.sendPointerEvent(PointerEventType.Release, node.boundsInWindow.center)
                        render()
                    }
                    render()
                    tap(nodes().first { labels.openDownloads in it.labels() })
                    assertTrue(nodes().any { "photo.jpg" in it.labels() })
                    assertTrue(nodes().any { "report.pdf" in it.labels() })
                    val deleteAllButton = nodes().first { labels.deleteAll in it.labels() && it.config.getOrNull(SemanticsProperties.Role) == Role.Button }
                    assertTrue(deleteAllButton.boundsInWindow.left >= 0 && deleteAllButton.boundsInWindow.right <= width, "$tag/$width: Delete all button must fit screen")
                    val deleteAllText = nodes().first { labels.deleteAll in it.labels() && it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }
                    val layouts = mutableListOf<TextLayoutResult>()
                    assertTrue(deleteAllText.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                    assertEquals(1, layouts.single().lineCount, "$tag/$width: Delete all must not wrap")

                    val file = File(output, "$tag/${if (dark) "dark" else "light"}-${width}dp-downloads.png")
                    check(file.parentFile.mkdirs() || file.parentFile.isDirectory)
                    file.writeBytes(scene.render(frame).encodeToData()!!.bytes)

                    // Tapping the file row shares it without opening delete confirmation.
                    tap(nodes().first { "photo.jpg" in it.labels() })
                    assertTrue(commands.last().contains("\"shareFile\"") && commands.last().contains("photo.jpg"))

                    // Tapping the delete icon opens confirmation; cancel does not delete.
                    val beforeCancel = commands.size
                    tap(nodes().first { labels.deletePhoto in it.labels() })
                    tap(nodes().first { labels.cancel in it.labels() && it.config.getOrNull(SemanticsProperties.Role) == Role.Button })
                    assertTrue(commands.drop(beforeCancel).none { it.contains("\"deleteDownload\"") })
                    assertTrue(nodes().any { "photo.jpg" in it.labels() })

                    // Confirming delete removes the item.
                    tap(nodes().first { labels.deletePhoto in it.labels() })
                    tap(nodes().first { labels.deleteConfirm in it.labels() && it.config.getOrNull(SemanticsProperties.Role) == Role.Button })
                    assertTrue(commands.any { it.contains("\"deleteDownload\"") && it.contains("photo.jpg") })
                    assertTrue(nodes().none { "photo.jpg" in it.labels() })
                    assertTrue(nodes().any { "report.pdf" in it.labels() })

                    // Confirming delete all clears remaining items and shows the empty state.
                    tap(nodes().first { labels.deleteAll in it.labels() && it.config.getOrNull(SemanticsProperties.Role) == Role.Button })
                    val confirmDeleteAll = nodes().last { labels.deleteAll in it.labels() && it.config.getOrNull(SemanticsProperties.Role) == Role.Button }
                    tap(confirmDeleteAll)
                    assertTrue(commands.any { it.contains("\"deleteAllDownloads\"") })
                    assertTrue(nodes().none { "report.pdf" in it.labels() })
                    assertTrue(nodes().any { labels.noDownloads in it.labels() })
                    assertTrue(nodes().none { labels.deleteAll in it.labels() })
                } finally { scene.close() }
            }
        }
    }
}

private fun SemanticsNode.texts(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + children.flatMap { it.texts() }

private fun SemanticsNode.nodes(): List<SemanticsNode> = listOf(this) + children.flatMap { it.nodes() }

private fun SemanticsNode.labels(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
        config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
