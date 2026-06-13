package org.dreamfinity.dsgl.core.portal.panel

import org.dreamfinity.dsgl.core.dom.layout.Rect
import kotlin.test.Test
import kotlin.test.assertTrue

class FloatingPanelChromeStyleTests {
    @Test
    fun `chrome nodes carry stable system-scope style classes`() {
        val classes =
            newPanel()
                .node()
                .children
                .flatMap { it.styleClasses }
                .toSet()

        assertTrue(
            classes.containsAll(
                setOf(
                    FloatingPanel.CLASS_PANEL,
                    FloatingPanel.CLASS_SHADOW,
                    FloatingPanel.CLASS_HEADER,
                    FloatingPanel.CLASS_TITLE,
                    FloatingPanel.CLASS_CLOSE,
                ),
            ),
        )
    }

    @Test
    fun `title class survives a title change`() {
        val panel = newPanel()

        panel.configure(title = "changed", draggable = true)

        assertTrue(
            panel
                .node()
                .children
                .any { it.styleClasses.contains(FloatingPanel.CLASS_TITLE) },
        )
    }

    private fun newPanel(): FloatingPanel {
        val panel =
            FloatingPanel(
                ownerId = "chrome-owner",
                panelState = FloatingPanelState().apply { updateFromRect(Rect(0, 0, 200, 150)) },
                dragSession = FloatingPanelDragSession(),
            )
        panel.configure(title = "title", draggable = true)
        return panel
    }
}
