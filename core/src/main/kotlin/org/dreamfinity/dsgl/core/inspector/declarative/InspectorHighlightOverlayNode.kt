package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.Size
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.inspector.InspectorNodeBoxes
import org.dreamfinity.dsgl.core.render.RenderCommand

/**
 * Selected element box model (full highlight), the hovered element (lighter highlight), and the selected
 * component's owned region ([component], a single union rect used when the Components tab is active).
 */
internal class InspectorHighlightBoxes(
    val selected: InspectorNodeBoxes?,
    val hovered: InspectorNodeBoxes?,
    val component: Rect? = null,
)

/**
 * Full-viewport System-domain node that paints box-model outlines over the application surface.
 * It is a pure paint surface: it tracks the inspected element's live geometry each frame via
 * [highlightProvider] and emits raw render commands, so highlights follow the app as it relayouts.
 * Coordinates are global, so the node's own bounds only need to cover the viewport (never clipped).
 */
internal class InspectorHighlightOverlayNode(
    private val highlightProvider: () -> InspectorHighlightBoxes?,
    key: Any?,
) : DOMNode(key) {
    override val styleType: String = "dsgl-inspector-highlight-overlay"
    private var currentBoxes: InspectorHighlightBoxes? = null
    private var signature: Long = 0L

    override fun measure(ctx: UiMeasureContext): Size = Size(0, 0)

    override fun render(
        ctx: UiMeasureContext,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
    ) {
        bounds = Rect(x, y, width, height)
        val boxes = highlightProvider()
        currentBoxes = boxes
        signature = boxes?.let(::highlightSignature) ?: 0L
    }

    override fun buildRenderCommands(ctx: UiMeasureContext, out: MutableList<RenderCommand>) {
        currentBoxes?.let { emitHighlight(it, out) }
    }

    override fun volatileRenderCommandsSignature(nowMs: Long): Long = signature
}

private fun emitHighlight(boxes: InspectorHighlightBoxes, out: MutableList<RenderCommand>) {
    boxes.selected?.let { emitSelected(it, out) }
    boxes.hovered?.let { emitHovered(it, out) }
    boxes.component?.let { emitComponent(it, out) }
}

private fun emitComponent(rect: Rect, out: MutableList<RenderCommand>) {
    emitFill(out, rect, COMPONENT_FILL)
    emitOutline(out, rect, COMPONENT_OUTLINE)
}

private fun emitSelected(boxes: InspectorNodeBoxes, out: MutableList<RenderCommand>) {
    emitFill(out, boxes.margin, MARGIN_FILL)
    emitFill(out, boxes.padding, PADDING_FILL)
    emitFill(out, boxes.content, CONTENT_FILL)
    emitOutline(out, boxes.margin, MARGIN_OUTLINE)
    emitOutline(out, boxes.border, BORDER_OUTLINE)
    emitOutline(out, boxes.padding, PADDING_OUTLINE)
    emitOutline(out, boxes.content, CONTENT_OUTLINE)
    boxes.parentContent?.let { emitOutline(out, it, PARENT_OUTLINE) }
}

private fun emitHovered(boxes: InspectorNodeBoxes, out: MutableList<RenderCommand>) {
    emitFill(out, boxes.content, HOVER_FILL)
    emitOutline(out, boxes.border, HOVER_OUTLINE)
}

private fun emitFill(out: MutableList<RenderCommand>, rect: Rect, color: Int) {
    if (rect.width <= 0 || rect.height <= 0) return
    out += RenderCommand.DrawRect(rect.x, rect.y, rect.width, rect.height, color)
}

private fun emitOutline(out: MutableList<RenderCommand>, rect: Rect, color: Int) {
    if (rect.width <= 0 || rect.height <= 0) return
    out += RenderCommand.DrawRect(rect.x, rect.y, rect.width, OUTLINE_THICKNESS, color)
    out +=
        RenderCommand.DrawRect(rect.x, rect.y + rect.height - OUTLINE_THICKNESS, rect.width, OUTLINE_THICKNESS, color)
    out += RenderCommand.DrawRect(rect.x, rect.y, OUTLINE_THICKNESS, rect.height, color)
    out +=
        RenderCommand.DrawRect(rect.x + rect.width - OUTLINE_THICKNESS, rect.y, OUTLINE_THICKNESS, rect.height, color)
}

private fun highlightSignature(boxes: InspectorHighlightBoxes): Long {
    var result = 1L
    result = SIGNATURE_PRIME * result + (boxes.selected?.let(::boxesSignature) ?: 0L)
    result = SIGNATURE_PRIME * result + (boxes.hovered?.let(::boxesSignature) ?: 0L)
    result = SIGNATURE_PRIME * result + (boxes.component?.let(::rectSignature) ?: 0L)
    return result
}

private fun boxesSignature(boxes: InspectorNodeBoxes): Long {
    var result = 1L
    result = SIGNATURE_PRIME * result + rectSignature(boxes.margin)
    result = SIGNATURE_PRIME * result + rectSignature(boxes.border)
    result = SIGNATURE_PRIME * result + rectSignature(boxes.padding)
    result = SIGNATURE_PRIME * result + rectSignature(boxes.content)
    result = SIGNATURE_PRIME * result + (boxes.parentContent?.let(::rectSignature) ?: 0L)
    return result
}

private fun rectSignature(rect: Rect): Long {
    var result = 1L
    result = SIGNATURE_PRIME * result + rect.x
    result = SIGNATURE_PRIME * result + rect.y
    result = SIGNATURE_PRIME * result + rect.width
    result = SIGNATURE_PRIME * result + rect.height
    return result
}

private const val SIGNATURE_PRIME: Long = 31L
private const val OUTLINE_THICKNESS: Int = 1
private const val MARGIN_FILL: Int = 0x44F3B33D
private const val PADDING_FILL: Int = 0x4426A69A
private const val CONTENT_FILL: Int = 0x444285F4
private const val MARGIN_OUTLINE: Int = 0x99F3B33D.toInt()
private const val BORDER_OUTLINE: Int = 0xCCFF9800.toInt()
private const val PADDING_OUTLINE: Int = 0x9926A69A.toInt()
private const val CONTENT_OUTLINE: Int = 0x994285F4.toInt()
private const val PARENT_OUTLINE: Int = 0x66FF5252
private const val HOVER_FILL: Int = 0x3A47A0FF
private const val HOVER_OUTLINE: Int = 0xCC47A0FF.toInt()
private const val COMPONENT_FILL: Int = 0x338E7BFF
private const val COMPONENT_OUTLINE: Int = 0xDD8E7BFF.toInt()
