package com.yyyywaiwai.airquick

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize

/**
 * A tap handler for rows of long lazy lists.
 *
 * `clickable` and `SelectionContainer` run their gestures in a coroutine. When a row that was
 * touched scrolls out of a lazy list, that coroutine is cancelled, and on Kotlin/Native each
 * cancellation unwinds with C++ exceptions that cost about a millisecond per suspend frame on
 * the main thread. This node keeps no coroutine: it reads pointer events directly and reports
 * a tap when one pointer goes down and up inside the bounds without any parent (for example
 * the list's scroll) consuming the gesture. It shows no press indication.
 */
internal fun Modifier.lightTap(onTap: () -> Unit): Modifier =
    this then LightTapElement(onTap) then Modifier.semantics(mergeDescendants = true) {
        role = Role.Button
        onClick { onTap(); true }
    }

private class LightTapElement(val onTap: () -> Unit) : ModifierNodeElement<LightTapNode>() {
    override fun create() = LightTapNode(onTap)
    override fun update(node: LightTapNode) { node.onTap = onTap }
    override fun equals(other: Any?) = other is LightTapElement && other.onTap === onTap
    override fun hashCode() = onTap.hashCode()
}

private class LightTapNode(var onTap: () -> Unit) : Modifier.Node(), PointerInputModifierNode {
    private var pressed: PointerId? = null

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        // The final pass runs after parents, so a scroll that took over the gesture has consumed it.
        if (pass != PointerEventPass.Final) return
        val changes = pointerEvent.changes
        val id = pressed
        if (id == null) {
            val down = changes.singleOrNull()
            if (down != null && down.changedToDown()) pressed = down.id
            return
        }
        val change = changes.firstOrNull { it.id == id }
        if (change == null || changes.size > 1 || change.isConsumed) {
            pressed = null
            return
        }
        if (change.changedToUpIgnoreConsumed()) {
            pressed = null
            val position = change.position
            if (position.x >= 0f && position.y >= 0f && position.x < bounds.width && position.y < bounds.height) {
                change.consume()
                onTap()
            }
        }
    }

    override fun onCancelPointerInput() { pressed = null }
}
