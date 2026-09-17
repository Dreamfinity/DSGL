package org.dreamfinity.dsgl.mcForge1710.demo.sections.contextmenu

import org.dreamfinity.dsgl.core.contextmenu.ContextMenuStyle

internal const val TILE_WIDTH = 86
internal const val TILE_ICON_SIZE = 30
internal const val TILE_GHOST_SIZE = 30

/** Extra vertical room under the icon so a one-line entry name always fits inside the tile. */
internal const val TILE_LABEL_HEIGHT = 18

/** Scrim painted over the drag ghost so it reads as a preview instead of a second tile. */
internal const val TILE_GHOST_SCRIM = 0x66000000

internal const val ICON_FOLDER = "file://demo/folder.png"
internal const val ICON_DOCUMENT = "file://demo/document.png"
internal const val CONTEXT_MENU_ROOT_ID = "fs.root"
internal const val CONTEXT_MENU_DOUBLE_CLICK_MS = 320L

/** Panel chrome for the application context-menu engine while this section is on screen. */
internal fun demoContextMenuStyle(): ContextMenuStyle =
    ContextMenuStyle(
        panelPaddingX = 4,
        panelPaddingY = 4,
        rowPaddingX = 6,
        rowPaddingY = 2,
        rowGap = 1,
        iconColumnMinWidth = 13,
        minPanelWidth = 158,
        panelBackgroundColor = 0xFF212833.toInt(),
        panelBorderColor = 0xFF5F7387.toInt(),
        panelShadowColor = 0x7C0E1520,
        itemHoverBackgroundColor = 0xFF33506B.toInt(),
        itemSelectedBackgroundColor = 0xFF2A4155.toInt(),
        itemTextColor = 0xFFF1F6FC.toInt(),
        disabledTextColor = 0xFF8D98A4.toInt(),
        hintTextColor = 0xFFC5D2E1.toInt(),
        separatorColor = 0xFF4C6074.toInt(),
        checkMarkColor = 0xFF8BD59D.toInt(),
        submenuArrowColor = 0xFFC9D7E6.toInt(),
    )
