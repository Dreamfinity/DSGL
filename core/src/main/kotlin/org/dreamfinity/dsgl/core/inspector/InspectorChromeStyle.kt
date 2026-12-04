package org.dreamfinity.dsgl.core.inspector

import org.dreamfinity.dsgl.core.portal.panel.FloatingPanelStyle

internal fun inspectorFloatingPanelStyle(): FloatingPanelStyle =
    FloatingPanelStyle(
        headerHeight = 52,
        panelPadding = 6,
        resizeHandleSize = 8,
        panelBackgroundColor = 0xE0141820.toInt(),
        panelBorderColor = 0xCC425062.toInt(),
        panelShadowColor = 0x7A0C1118,
        headerBackgroundColor = 0x222D3846,
        headerBorderColor = 0x553F4A57,
        closeButtonBackgroundColor = 0x3346596E,
        closeButtonBorderColor = 0x775E738C,
        textColor = 0xFFE6EDF6.toInt(),
        fontSize = 24,
        closeGlyph = "-",
    )
