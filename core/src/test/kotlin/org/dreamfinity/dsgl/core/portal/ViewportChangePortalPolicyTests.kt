package org.dreamfinity.dsgl.core.portal

import org.dreamfinity.dsgl.core.colorpicker.ColorPickerPopupRequest
import org.dreamfinity.dsgl.core.colorpicker.ColorPickerState
import org.dreamfinity.dsgl.core.colorpicker.RgbaColor
import org.dreamfinity.dsgl.core.components.modal.ModalSpec
import org.dreamfinity.dsgl.core.components.modal.internal.ModalPortalSessionStore
import org.dreamfinity.dsgl.core.components.modal.modalPortal
import org.dreamfinity.dsgl.core.contextmenu.contextMenu
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dsl.text
import org.dreamfinity.dsgl.core.dsl.ui
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.select.SelectEntry
import org.dreamfinity.dsgl.core.select.SelectOpenRequest
import org.dreamfinity.dsgl.core.select.selectModel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A window resize or fullscreen toggle closes only the Application-portal entries that are transient popups - those
 * that dismiss on Escape or an outside press, placed against the layout the resize just changed - and keeps panes: the
 * floating window, which has no dismiss policy, and the colour picker, which opts out. A kept pane stays inside the new
 * viewport.
 */
class ViewportChangePortalPolicyTests {
    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @AfterTest
    fun cleanup() {
        DomainPortalServices.applicationContextMenuEngine.closeAll()
        DomainPortalServices.applicationColorPickerEngine.closeAll()
        DomainPortalServices.closeAllSelects()
    }

    @Test
    fun `only a popup that dismisses on escape or an outside press closes on a viewport change`() {
        fun state(dismiss: PortalDismissPolicy, viewport: PortalViewportChangePolicy) =
            PortalEntryState(
                id = PortalEntryId("tests.viewport.policy"),
                ownerToken = this,
                surface = ScreenDomainSurfaces.ApplicationPortal,
                order = PortalEntryOrder(0),
                dismissPolicy = dismiss,
                viewportChangePolicy = viewport,
            )

        assertTrue(state(PortalDismissPolicy.EscapeOrOutsidePointerDown, PortalViewportChangePolicy.ByDismissPolicy).closesOnViewportChange())
        assertFalse(state(PortalDismissPolicy.None, PortalViewportChangePolicy.ByDismissPolicy).closesOnViewportChange())
        assertFalse(state(PortalDismissPolicy.EscapeOrOutsidePointerDown, PortalViewportChangePolicy.Keep).closesOnViewportChange())
        assertFalse(state(PortalDismissPolicy.None, PortalViewportChangePolicy.Keep).closesOnViewportChange())
        assertTrue(state(PortalDismissPolicy.OutsidePointerDown, PortalViewportChangePolicy.ByDismissPolicy).closesOnViewportChange())
        assertFalse(state(PortalDismissPolicy.OutsidePointerDown, PortalViewportChangePolicy.Keep).closesOnViewportChange())
    }

    @Test
    fun `a viewport change closes an open context menu and select`() {
        val host = ApplicationPortalHost()
        host.onInputFrame(640, 360)
        DomainPortalServices.applicationContextMenuEngine.openAtCursor(contextMenu(id = "tests.viewport.menu") { item("Run") {} }, x = 24, y = 24)
        DomainPortalServices.openSelect(selectRequest("tests.viewport.select"))
        host.syncPortalFrame(ctx, 640, 360, 1f, 0, 0)
        assertTrue(host.hasOpenContextMenuPortal(), "seed: the menu is open")
        assertTrue(host.hasOpenSelectPortal(), "seed: the select is open")

        host.closeFloatingPortalsOnViewportChange()

        assertFalse(host.hasOpenContextMenuPortal(), "the menu is placed against the old layout")
        assertFalse(host.hasOpenSelectPortal(), "and so is the select")
    }

    @Test
    fun `a viewport change keeps an open colour picker inside the new viewport`() {
        val host = ApplicationPortalHost()
        val owner = "tests.viewport.picker"
        host.onInputFrame(1280, 720)
        // The picker engine is process-wide and places a new popup against the last viewport it saw.
        DomainPortalServices.applicationColorPickerEngine.onFrame(1280, 720)
        DomainPortalServices.applicationColorPickerEngine.open(pickerRequest(owner, anchor = Rect(1200, 40, 24, 18)))
        host.syncPortalFrame(ctx, 1280, 720, 1f, 0, 0)
        val before = DomainPortalServices.applicationColorPickerEngine.debugPanelRect(owner) ?: error("picker missing")
        assertTrue(before.x + before.width > 640, "seed: the picker sits outside the smaller window")

        host.closeFloatingPortalsOnViewportChange()
        host.onInputFrame(640, 480)
        host.syncPortalFrame(ctx, 640, 480, 1f, 0, 0)

        assertTrue(host.hasOpenColorPickerPortal(), "the picker is a pane, and stays open")
        val after = DomainPortalServices.applicationColorPickerEngine.debugPanelRect(owner) ?: error("picker missing")
        assertTrue(after.x >= 0 && after.x + after.width <= 640, "and is kept inside the window: $after")
        assertTrue(after.y >= 0 && after.y + after.height <= 480, "vertically too: $after")
    }

    @Test
    fun `an open modal is not closed by a viewport change`() {
        val tree =
            ui {
                modalPortal(modals = listOf(ModalSpec(key = "tests.viewport.modal") { _ -> text("Hello") }), key = MODAL_PORTAL) {}
            }
        val host = ApplicationPortalHost()
        try {
            tree.render(ctx, 640, 360)
            host.render(ctx, 640, 360)
            val state =
                host.modalPortal.debugEntryStates
                    .single()
            assertEquals(PortalDismissPolicy.OutsidePointerDown, state.dismissPolicy, "seed: a backdrop modal dismisses on an outside press")

            host.closeFloatingPortalsOnViewportChange()
            host.render(ctx, 320, 180)

            assertFalse(state.closesOnViewportChange(), "the application closes a modal, not a resize")
            assertTrue(host.hasActiveModalPortal())
        } finally {
            EventBus.run {
                tree.clearRefs()
                tree.root.clearListenersDeep()
            }
            host.clearRefs()
            ModalPortalSessionStore.forgetPortal(MODAL_PORTAL)
        }
    }

    @Test
    fun `a viewport change keeps the floating window open`() {
        val host = ApplicationPortalHost()
        host.onInputFrame(1280, 720)
        host.toggleFloatingWindowDemo(anchorX = 160, anchorY = 120)
        host.render(ctx, 1280, 720)

        host.closeFloatingPortalsOnViewportChange()
        host.render(ctx, 1280, 720)

        assertTrue(host.isFloatingWindowDemoOpen())
        assertTrue(
            host.floatingWindowPortal
                .debugState()
                .active,
        )
    }

    @Test
    fun `a floating window left outside a smaller viewport is pulled back inside and stays there`() {
        val host = ApplicationPortalHost()
        host.onInputFrame(1280, 720)
        host.toggleFloatingWindowDemo(anchorX = 1280, anchorY = 720)
        host.render(ctx, 1280, 720)
        val far = floatingPanelRect(host)
        assertTrue(far.x + far.width > 640 && far.y + far.height > 360, "seed: the window sits outside 640x360: $far")

        host.onInputFrame(640, 360)
        host.render(ctx, 640, 360)
        val clamped = floatingPanelRect(host)

        assertTrue(clamped.x >= 0 && clamped.x + clamped.width <= 640, "pulled inside horizontally: $clamped")
        assertTrue(clamped.y >= 0 && clamped.y + clamped.height <= 360, "and vertically: $clamped")
        assertEquals(far.width to far.height, clamped.width to clamped.height, "without being resized")

        host.onInputFrame(1280, 720)
        host.render(ctx, 1280, 720)
        assertEquals(clamped, floatingPanelRect(host), "the clamped position is kept, not the old one")
    }

    @Test
    fun `a floating window inside a smaller viewport stays exactly where it was`() {
        val host = ApplicationPortalHost()
        host.onInputFrame(1280, 720)
        host.toggleFloatingWindowDemo(anchorX = 160, anchorY = 120)
        host.render(ctx, 1280, 720)
        val before = floatingPanelRect(host)

        host.onInputFrame(640, 360)
        host.render(ctx, 640, 360)

        assertEquals(before, floatingPanelRect(host))
    }

    private companion object {
        const val MODAL_PORTAL: String = "tests.viewport.modal.portal"
    }

    private fun floatingPanelRect(host: ApplicationPortalHost): Rect =
        host.floatingWindowPortal
            .debugNode()
            .panelRect() ?: error("panel missing")

    private fun selectRequest(owner: Any): SelectOpenRequest {
        val entries = listOf(SelectEntry.Option("a", labelProvider = { "Alpha" }))
        val model = selectModel(id = "tests.viewport.select.model") { option("a", "Alpha") }
        return SelectOpenRequest(
            owner = owner,
            modelToken = model.token,
            entries = entries,
            selectedId = null,
            anchorRect = Rect(24, 24, 100, 18),
            closeOnSelect = true,
            onSelect = null,
            ownerDomain = ScreenDomainId.Application,
        )
    }

    private fun pickerRequest(owner: Any, anchor: Rect): ColorPickerPopupRequest =
        ColorPickerPopupRequest(
            owner = owner,
            ownerDomain = ScreenDomainId.Application,
            anchorRect = anchor,
            state = ColorPickerState(color = RgbaColor.WHITE, closeOnSelect = false),
        )
}
