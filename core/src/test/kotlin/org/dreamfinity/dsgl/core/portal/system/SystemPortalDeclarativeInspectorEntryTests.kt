package org.dreamfinity.dsgl.core.portal.system

import org.dreamfinity.dsgl.core.inspector.InspectorController
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SystemPortalDeclarativeInspectorEntryTests {
    private val previousFlag: String? = System.getProperty(FLAG)

    @AfterTest
    fun restoreFlag() {
        if (previousFlag == null) System.clearProperty(FLAG) else System.setProperty(FLAG, previousFlag)
    }

    @Test
    fun `declarative inspector is reported active only when the flag is on and the inspector is active`() {
        System.setProperty(FLAG, "true")
        val controller = InspectorController()
        val host = SystemPortalHost(controller)

        assertFalse(host.isDeclarativeInspectorActive())
        controller.toggle()
        assertTrue(host.isDeclarativeInspectorActive())
    }

    @Test
    fun `the imperative inspector path is never reported as declarative`() {
        System.setProperty(FLAG, "false")
        val controller = InspectorController()
        val host = SystemPortalHost(controller)
        controller.toggle()

        assertFalse(host.isDeclarativeInspectorActive())
    }

    @Test
    fun `declarative inspector consumes points inside its panel and lets points outside fall through`() {
        System.setProperty(FLAG, "true")
        val controller = InspectorController()
        val host = SystemPortalHost(controller)
        controller.toggle()
        host.onInputFrame(VIEWPORT_W, VIEWPORT_H)
        host.syncFrame(
            inspectedRoot = null,
            inspectedLayoutRevision = 0L,
            cursorX = 0,
            cursorY = 0,
            inspectorPointerCaptured = false,
        )

        assertTrue(host.declarativeInspectorContainsPoint(INSIDE_X, INSIDE_Y))
        assertFalse(host.declarativeInspectorContainsPoint(OUTSIDE_X, OUTSIDE_Y))
    }

    private companion object {
        private const val FLAG: String = "dsgl.inspector.declarative"

        private const val VIEWPORT_W: Int = 800
        private const val VIEWPORT_H: Int = 600
        private const val INSIDE_X: Int = 100
        private const val INSIDE_Y: Int = 100
        private const val OUTSIDE_X: Int = 790
        private const val OUTSIDE_Y: Int = 590
    }
}
