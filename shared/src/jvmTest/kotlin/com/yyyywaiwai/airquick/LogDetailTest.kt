package com.yyyywaiwai.airquick

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LogDetailTest {
    private lateinit var originalLocale: Locale
    @BeforeTest fun useEnglish() { originalLocale = Locale.getDefault(); Locale.setDefault(Locale.forLanguageTag("en")) }
    @AfterTest fun restoreLocale() { Locale.setDefault(originalLocale) }

    @Test
    fun tappingALogRowOpensItsSelectableDetailButScrollingDoesNot() {
        if (System.getProperty("os.name") != "Mac OS X" || System.getProperty("os.arch") != "aarch64") return
        val bridge = AppBridge()
        val entries = (0 until 60).joinToString(",") { """{"time":${1700000000000L + it},"timeText":"23:10:${10 + it % 50}.000","level":"default","category":"test","message":"entry message $it"}""" }
        bridge.onCommand = { if (it.contains("\"loadLogs\"")) bridge.update("""{"type":"logs","entries":[$entries]}""") }
        val scene = ImageComposeScene(390, 844, density = Density(1f)) { AirQuickApp(bridge) }
        try {
            var frame = 0L
            fun render() { repeat(3) { frame += 1_000_000_000L; scene.render(frame) } }
            fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.allNodes() }
            fun row(message: String) = nodes().first { node -> node.texts().any { it == message } && node.config.getOrNull(SemanticsActions.OnClick) != null }
            fun dialogOpen() = nodes().any { "Close" in it.labels() }
            render()
            val logsTab = nodes().first { "Logs" in it.labels() }.boundsInWindow.center
            scene.sendPointerEvent(PointerEventType.Press, logsTab)
            scene.sendPointerEvent(PointerEventType.Release, logsTab)
            render()

            // Rows are single accessibility elements that still expose an activation action.
            val newest = row("entry message 59")
            assertNotNull(newest.config.getOrNull(SemanticsActions.OnClick))
            assertTrue(newest.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "entry message 59" })

            val point = newest.boundsInWindow.center
            scene.sendPointerEvent(PointerEventType.Press, point)
            scene.sendPointerEvent(PointerEventType.Release, point)
            render()
            assertTrue(dialogOpen(), "a tap must open the entry detail")
            assertTrue(nodes().count { node -> node.texts().any { it == "entry message 59" } } >= 2, "the dialog repeats the message")
            val close = nodes().first { "Close" in it.labels() }.boundsInWindow.center
            scene.sendPointerEvent(PointerEventType.Press, close)
            scene.sendPointerEvent(PointerEventType.Release, close)
            render()
            assertFalse(dialogOpen())

            // A drag that scrolls the list must not count as a tap on the row under the finger.
            val start = row("entry message 55").boundsInWindow.center
            scene.sendPointerEvent(PointerEventType.Press, start, type = PointerType.Touch)
            for (step in 1..15) {
                frame += 16_000_000L
                scene.sendPointerEvent(PointerEventType.Move, start - Offset(0f, step * 30f), type = PointerType.Touch)
                scene.render(frame)
            }
            scene.sendPointerEvent(PointerEventType.Release, start - Offset(0f, 450f), type = PointerType.Touch)
            render()
            assertFalse(dialogOpen(), "scrolling must not open a log entry")
            assertTrue(nodes().none { node -> node.texts().any { it == "entry message 59" } }, "the list must have scrolled")
        } finally { scene.close() }
    }
}

private fun SemanticsNode.allNodes(): List<SemanticsNode> = listOf(this) + children.flatMap { it.allNodes() }
private fun SemanticsNode.texts(): List<String> = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
private fun SemanticsNode.labels(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
        config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
