package org.dreamfinity.dsgl.mcForge1710.demo.sections.positionedlayout

import org.dreamfinity.dsgl.core.style.*

internal val POSITION_MODE_OPTIONS =
    listOf(
        PositionMode.Static,
        PositionMode.Relative,
        PositionMode.Absolute,
        PositionMode.Fixed,
        PositionMode.Sticky,
    )

internal const val OFFSET_MIN = -72
internal const val OFFSET_MAX = 120
internal const val Z_MIN = -8
internal const val Z_MAX = 12

internal const val CARD_BLUE = 0xFF355E91.toInt()
internal const val CARD_GREEN = 0xFF3E7A56.toInt()
internal const val CARD_RED = 0xFF8A4A44.toInt()

/** Root-space anchoring bounds for the absolute and fixed badges. */
internal const val ROOT_ANCHOR_MIN_LEFT = 112
internal const val FIXED_BADGE_RIGHT_INSET = 236
internal const val FIXED_BADGE_MIN_LEFT = 104

/** Line counts for the scrollable demo surfaces. */
internal const val FILLER_ROWS = 40
internal const val SCROLL_SAMPLE_LINES = 24
internal const val STICKY_TRACK_LINES = 14
internal const val STICKY_SHORT_LINES = 12
internal const val STICKY_LEAD_LINES = 6

internal const val SELECT_SAMPLE_MAX_OPTION = 5

/** Demo stacking ranks, named so each layer's intent is readable at the use site. */
internal const val Z_BEHIND_FLOW = -100
internal const val Z_STICKY = 5
internal const val Z_STICKY_RAISED = 6
internal const val Z_SCROLL_ABSOLUTE = 7
internal const val Z_ROOT_BADGE = 18
internal const val Z_FIXED_BADGE = 28
internal const val Z_ALWAYS_ON_TOP = 999
