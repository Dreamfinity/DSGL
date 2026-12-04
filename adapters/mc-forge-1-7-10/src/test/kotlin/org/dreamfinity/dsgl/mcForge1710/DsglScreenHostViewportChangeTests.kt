package org.dreamfinity.dsgl.mcForge1710

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.colorpicker.ColorPickerPopupRequest
import org.dreamfinity.dsgl.core.colorpicker.ColorPickerState
import org.dreamfinity.dsgl.core.colorpicker.RgbaColor
import org.dreamfinity.dsgl.core.contextmenu.contextMenu
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dsl.ui
import org.dreamfinity.dsgl.core.host.Viewport
import org.dreamfinity.dsgl.core.portal.DomainPortalServices
import org.dreamfinity.dsgl.core.portal.hasOpenColorPickerPortal
import org.dreamfinity.dsgl.core.portal.hasOpenContextMenuPortal
import org.dreamfinity.dsgl.core.portal.isFloatingWindowDemoOpen
import org.dreamfinity.dsgl.core.portal.toggleFloatingWindowDemo
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The screen's own resize step: every re-init and every change of window size applies the new viewport, which must
 * close only the popups placed against the old layout and keep the panes a user arranged.
 */
class DsglScreenHostViewportChangeTests {
    private val window =
        object : DsglWindow() {
            var resizes: Int = 0

            override fun render(): DomTree = ui { }

            override fun onResize(width: Int, height: Int) {
                resizes += 1
            }
        }
    private val host = object : DsglScreenHost(window) {}

    @AfterTest
    fun cleanup() {
        DomainPortalServices.applicationContextMenuEngine.closeAll()
        DomainPortalServices.applicationColorPickerEngine.closeAll()
        host.debugApplicationPortalHostForTests().clearRefs()
    }

    @Test
    fun `applying a new viewport keeps the colour picker and floating window and closes the context menu`() {
        host.window = window
        val portal = host.debugApplicationPortalHostForTests()
        portal.onInputFrame(1280, 720)
        portal.toggleFloatingWindowDemo(anchorX = 160, anchorY = 120)
        DomainPortalServices.applicationContextMenuEngine.openAtCursor(contextMenu(id = "tests.host.viewport.menu") { item("Run") {} }, x = 24, y = 24)
        DomainPortalServices.applicationColorPickerEngine.open(
            ColorPickerPopupRequest(
                owner = "tests.host.viewport.picker",
                anchorRect = Rect(32, 36, 24, 18),
                state = ColorPickerState(color = RgbaColor.WHITE, closeOnSelect = false),
            ),
        )

        host.debugApplyViewportForTests(Viewport(width = 640, height = 360), force = true)

        assertFalse(portal.hasOpenContextMenuPortal(), "a popup placed against the old layout closes")
        assertTrue(portal.hasOpenColorPickerPortal(), "the colour picker stays")
        assertTrue(portal.isFloatingWindowDemoOpen(), "and so does the floating window")
        assertEquals(1, window.resizes, "the window hears about the new size")
    }
}
