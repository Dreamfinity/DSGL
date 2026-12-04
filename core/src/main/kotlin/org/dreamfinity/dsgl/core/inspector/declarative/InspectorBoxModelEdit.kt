package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.layout.Insets

/**
 * Rebuilds a four-value spacing shorthand ("top right bottom left", in px) from the element's current
 * resolved [insets] with a single [side] replaced by [valuePx]. The declarative inspector edits one side
 * at a time, but the style model exposes only 1-4 value shorthands for `margin`/`padding`/`border-width`
 * (no per-side property), so each per-side edit re-emits the full shorthand.
 */
internal fun spacingShorthandWith(insets: Insets, side: BoxSide, valuePx: Int): String {
    val top = if (side == BoxSide.Top) valuePx else insets.top
    val right = if (side == BoxSide.Right) valuePx else insets.right
    val bottom = if (side == BoxSide.Bottom) valuePx else insets.bottom
    val left = if (side == BoxSide.Left) valuePx else insets.left
    return "${top}px ${right}px ${bottom}px ${left}px"
}
