package org.dreamfinity.dsgl.mcForge1710.demo.sections.positionedlayout

import org.dreamfinity.dsgl.core.dsl.*
import org.dreamfinity.dsgl.core.style.*

/** The ten slider/toggle values the controls panel owns; grouped so a reset is one assignment. */
internal data class PositionedControlsState(
    val modeIndex: Long,
    val useLeft: Boolean,
    val useTop: Boolean,
    val left: Long,
    val top: Long,
    val right: Long,
    val bottom: Long,
    val zBlue: Long,
    val zGreen: Long,
    val zRed: Long,
)

/** Every click counter this section shows; grouped for the same reason. */
internal data class PositionedClickCounts(
    val blue: Int = 0,
    val green: Int = 0,
    val red: Int = 0,
    val tieFirst: Int = 0,
    val tieSecond: Int = 0,
    val mixedStatic: Int = 0,
    val mixedPositioned: Int = 0,
    val scroll: Int = 0,
    val stickyTop: Int = 0,
    val stickyCombined: Int = 0,
)

/** Values resolved once per render from [PositionedControlsState] plus the viewport width. */
internal data class PositionedGeometry(
    val modeIndex: Int,
    val demoMode: PositionMode,
    val useLeft: Boolean,
    val useTop: Boolean,
    val leftOffset: Int,
    val topOffset: Int,
    val rightOffset: Int,
    val bottomOffset: Int,
    val zBlue: Int,
    val zGreen: Int,
    val zRed: Int,
    val rootAnchoredLeft: Int,
    val rootAnchoredTop: Int,
    val fixedBaseLeft: Int,
    val fixedBaseTop: Int,
)

/**
 * The three things every demo card needs. [onBump] takes an updater rather than a counter name so the section keeps
 * one callback instead of ten, and the entry function keeps no branching.
 */
internal data class PositionedActions(
    val onHover: (String) -> Unit,
    val onClick: (String) -> Unit,
    val onBump: ((PositionedClickCounts) -> PositionedClickCounts) -> Unit,
)

internal data class PositionedControlsProps(
    val modeIndex: Int,
    val demoMode: PositionMode,
    val useLeft: Boolean,
    val useTop: Boolean,
    val leftOffset: Int,
    val rightOffset: Int,
    val topOffset: Int,
    val bottomOffset: Int,
    val zBlue: Int,
    val zGreen: Int,
    val zRed: Int,
    val lastHover: String,
    val lastClick: String,
    val onModeCycle: () -> Unit,
    val onToggleUseLeft: () -> Unit,
    val onToggleUseTop: () -> Unit,
    val onSetLeft: (Long) -> Unit,
    val onSetRight: (Long) -> Unit,
    val onSetTop: (Long) -> Unit,
    val onSetBottom: (Long) -> Unit,
    val onSetZBlue: (Long) -> Unit,
    val onSetZGreen: (Long) -> Unit,
    val onSetZRed: (Long) -> Unit,
    val onReset: () -> Unit,
)
