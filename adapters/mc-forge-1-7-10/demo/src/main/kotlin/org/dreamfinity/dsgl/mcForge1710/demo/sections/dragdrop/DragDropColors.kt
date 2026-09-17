package org.dreamfinity.dsgl.mcForge1710.demo.sections.dragdrop

internal const val HIGHLIGHT_DELTA = 22
internal const val DRAGGING_EXTRA_DELTA = 8
internal const val ACCENT_LIGHTEN_DELTA = 12

/** Surface fills that are not derived from an item's own colour. */
internal const val LANE_HIGHLIGHT_FILL = 0x2A9EC4E3
internal const val LANE_IDLE_BORDER = 0x44405058
internal const val DRAG_PLACEHOLDER_FILL = 0x44333F4D
internal const val ITEM_STACK_BORDER = 0x553A4452
internal const val ITEM_STACK_BACKGROUND = 0x2219222B

/** Vertical gap opened above or below a card to show where a reorder drop would land. */
internal const val INSERTION_GAP_PX = 24

/** Smoothing model for the drag preview: starting factor, step per button press, and upper bound. */
internal const val DEFAULT_SMOOTHING = 26.0
internal const val SMOOTHING_STEP = 4.0
internal const val SMOOTHING_MAX = 96.0

/** Log every nth drag tick, so a continuous drag does not flood the event log. */
internal const val DRAG_LOG_TICK_INTERVAL = 5

/** Cards rendered inside a drop box before collapsing the rest into a "+N" label. */
internal const val BOX_VISIBLE_CARDS = 5

private const val CHANNEL_MASK = 0xFF
private const val ALPHA_SHIFT = 24
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val CHANNEL_MAX = 255

internal fun itemBaseColor(itemId: String): Int =
    when (itemId) {
        "apple" -> 0xFF355841.toInt()
        "bread" -> 0xFF68543A.toInt()
        "carrot" -> 0xFF6A4A2B.toInt()
        "diamond" -> 0xFF315A70.toInt()
        else -> 0xFF3C4B5A.toInt()
    }

internal fun itemAccentColor(itemId: String): Int =
    when (itemId) {
        "apple" -> 0xFF7BCEA0.toInt()
        "bread" -> 0xFFE7BE79.toInt()
        "carrot" -> 0xFFFFB46E.toInt()
        "diamond" -> 0xFF8ED2FF.toInt()
        else -> 0xFF9BB0C4.toInt()
    }

internal fun lighten(color: Int, delta: Int): Int {
    val a = (color ushr ALPHA_SHIFT) and CHANNEL_MASK
    val r = ((color ushr RED_SHIFT) and CHANNEL_MASK) + delta
    val g = ((color ushr GREEN_SHIFT) and CHANNEL_MASK) + delta
    val b = (color and CHANNEL_MASK) + delta
    return (a shl ALPHA_SHIFT) or
        ((r.coerceAtMost(CHANNEL_MAX)) shl RED_SHIFT) or
        ((g.coerceAtMost(CHANNEL_MAX)) shl GREEN_SHIFT) or
        b.coerceAtMost(CHANNEL_MAX)
}
