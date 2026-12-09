package com.yyyywaiwai.airquick

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.yyyywaiwai.airquick.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.pluralStringResource
import java.io.File
import java.util.Locale
import kotlin.test.*

class LocalizationTest {
    private lateinit var originalLocale: Locale
    @BeforeTest fun rememberLocale() { originalLocale = Locale.getDefault() }
    @AfterTest fun restoreLocale() { Locale.setDefault(originalLocale) }

    @Test fun resourcesFollowLocaleAndFallBackToEnglish() {
        for ((tag, expected) in mapOf("en-US" to "Settings", "ja-JP" to "設定", "zh-Hans-CN" to "设置",
            "zh-Hans-SG" to "设置", "zh-CN" to "设置", "fr-FR" to "Settings", "zh-Hant-TW" to "Settings")) {
            Locale.setDefault(Locale.forLanguageTag(tag))
            assertEquals(expected, composeValue { stringResource(Res.string.settings) }, tag)
            assertEquals(Res.allStringResources.size, composeValue { Res.allStringResources.values.map { stringResource(it) }.count { it.isNotBlank() } })
            assertTrue(composeValue { errorMessage("unknown") }.isNotBlank())
            assertTrue(composeValue { errorMessage("permission_denied") }.isNotBlank())
            assertEquals(composeValue { stringResource(Res.string.error_background_expired) }, composeValue { errorMessage("background_expired") })
            assertEquals(composeValue { stringResource(Res.string.error_delete_download) }, composeValue { errorMessage("delete_failed") })
            assertTrue(composeValue { stringResource(Res.string.confirmation_code, "0123") }.contains("0123"))
            for (count in listOf(0, 1, 2, 1024)) {
                val text = composeValue { pluralStringResource(Res.plurals.file_count, count, count) }
                assertTrue(text.contains(count.toString()), "$tag: $text")
                if (tag.startsWith("en")) assertEquals("$count ${if (count == 1) "file" else "files"}", text)
            }
        }
    }

    @Test fun photoMessagesPreserveCountsAndFailureDetails() {
        for (tag in listOf("en", "ja", "zh-Hans")) {
            Locale.setDefault(Locale.forLanguageTag(tag))
            val saving = Transfer("photo", "incoming", "saving", photoSavedCount = 1)
            assertTrue(composeValue { photoSaveMessages(saving) }.isEmpty())
            assertTrue(composeValue { photoSaveMessages(saving.copy(state = "finished")) }.isEmpty())
            val mixed = saving.copy(state = "finished", photoFailedCount = 2, photoSaveError = "photo_permission_denied")
            val messages = composeValue { photoSaveMessages(mixed) }
            assertEquals(2, messages.size)
            assertTrue(messages[0].contains("2"))
            assertEquals(composeValue { stringResource(Res.string.allow_photos) }, messages[1])
            val retained = mixed.copy(photoFailedCount = 0, photoSaveError = "", photoCleanupFailedCount = 1)
            val retainedMessages = composeValue { photoSaveMessages(retained) }
            assertEquals(1, retainedMessages.size)
            assertEquals(composeValue { pluralStringResource(Res.plurals.originals_retained, 1, 1) }, retainedMessages[0])
            assertTrue(composeValue { photoSaveMessages(Transfer("file", "incoming", "finished")) }.isEmpty())
        }
    }

    @Test fun localizedNavigationAndConsentAtPhoneAndTabletSizes() {
        for ((tag, labels) in mapOf(
            "en" to listOf("Receive", "More options", "Settings", "Save photos and videos to", "Back", "Accept", "Confirmation code: 0123", "Nearby device", "Send", "Select photos and videos", "Select files", "Logs", "Refresh", "Export", "Clear"),
            "ja" to listOf("受信", "その他のオプション", "設定", "写真・動画の保存先", "戻る", "承認する", "確認コード：0123", "近くのデバイス", "送信", "写真・動画を選択", "ファイルを選択", "ログ", "更新", "エクスポート", "クリア"),
            "zh-Hans" to listOf("接收", "更多选项", "设置", "照片和视频的保存位置", "返回", "接受", "验证码：0123", "附近的设备", "发送", "选择照片和视频", "选择文件", "日志", "刷新", "导出", "清除"),
        )) {
            Locale.setDefault(Locale.forLanguageTag(tag))
            for ((width, height) in listOf(390 to 844, 820 to 1180)) {
                val bridge = AppBridge()
                val commands = mutableListOf<String>()
                bridge.onCommand = { commands += it }
                bridge.update("""{"type":"status","deviceName":"端末 Device 设备","receiving":true}""")
                val scene = ImageComposeScene(width, height, density = Density(1f)) { AirQuickApp(bridge) }
                try {
                    var frame = 0L
                    fun render() { frame += 1_000_000_000L; scene.render(frame) }
                    fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.allNodes() }
                    fun has(label: String) = nodes().any { label in it.labels() }
                    fun tap(label: String) {
                        val point = nodes().first { label in it.labels() }.boundsInWindow.center
                        scene.sendPointerEvent(PointerEventType.Press, point)
                        scene.sendPointerEvent(PointerEventType.Release, point)
                        repeat(3) { render() }
                    }
                    fun screenshot(name: String) {
                        val file = File("../../.build/airquick-app/localization-20261106/fixtures/$tag/${width}dp-$name.png")
                        file.parentFile.mkdirs()
                        file.writeBytes(scene.render(frame).encodeToData()!!.bytes)
                    }
                    render()
                    assertTrue(has(labels[0]))
                    assertTrue(has("端末 Device 设备"), "User names must not be translated")
                    screenshot("home")
                    tap(labels[1]); tap(labels[2])
                    assertTrue(has(labels[3]))
                    screenshot("settings")
                    tap(labels[4])
                    bridge.update("""{"type":"transfer","id":"incoming","direction":"incoming","state":"consent","pin":"0123","files":[{"name":"写真 photo 图片.jpg","size":42}]}""")
                    repeat(6) { render() }
                    assertTrue(has(labels[5]))
                    assertTrue(has(labels[6]))
                    assertTrue(has(labels[7]))
                    assertTrue(has("写真 photo 图片.jpg"))
                    screenshot("consent")
                    tap(labels[5])
                    assertTrue(commands.any { it.contains("\"accept\":true") })
                    tap(labels[8])
                    assertTrue(has(labels[9]))
                    assertTrue(has(labels[10]))
                    tap(labels[9]); tap(labels[10])
                    assertTrue(commands.any { it.contains("\"selectPhotos\"") })
                    assertTrue(commands.any { it.contains("\"selectFiles\"") })
                    screenshot("send-selection")
                    tap(labels[11])
                    assertTrue(has(labels[12]))
                    assertTrue(has(labels[13]))
                    assertTrue(has(labels[14]))
                    assertTrue(commands.any { it.contains("\"loadLogs\"") })
                    bridge.update("""{"type":"logs","entries":[{"time":1700000001456,"timeText":"23:10:01.456","level":"notice","category":"dev.airquick.core/p2p","message":"AirQuick: p2p phase phase=3"}]}""")
                    render()
                    tap(labels[13])
                    assertTrue(commands.any { it.contains("\"exportLogs\"") })
                    screenshot("logs")
                    tap(labels[14])
                    assertTrue(commands.any { it.contains("\"clearLogs\"") })
                } finally { scene.close() }
            }
        }
    }
}

private fun <T> composeValue(content: @Composable () -> T): T {
    var result: T? = null
    val scene = ImageComposeScene(1, 1, density = Density(1f)) { result = content() }
    try { scene.render(0); return checkNotNull(result) } finally { scene.close() }
}

private fun SemanticsNode.allNodes(): List<SemanticsNode> = listOf(this) + children.flatMap { it.allNodes() }
private fun SemanticsNode.labels(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
        config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
