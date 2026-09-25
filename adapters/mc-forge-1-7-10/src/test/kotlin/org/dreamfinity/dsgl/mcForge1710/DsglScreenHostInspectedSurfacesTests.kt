package org.dreamfinity.dsgl.mcForge1710

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.debug.DomainSurfaceDebugState
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurfaces
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Which surfaces the host hands the inspector, besides the application root.
 *
 * A surface is offered only while it is laid out - render- or input-enabled - because the inspector highlights and
 * hit-tests with its node bounds, and a surface that does neither keeps stale ones.
 */
class DsglScreenHostInspectedSurfacesTests {
    @After
    fun cleanup() {
        DomainSurfaceDebugState.resetAll()
    }

    @Test
    fun `the application portal is offered for inspection, and nothing else yet`() {
        // The System portal and the Debug surfaces are deliberately left out until the inspector can read them
        // correctly - their styling is isolated and their input runs before the inspector's pick.
        assertEquals(listOf(ScreenDomainSurfaces.ApplicationPortal), createHost().inspectedSurfaces().map { it.surface })
    }

    @Test
    fun `a surface that still takes input stays inspectable with rendering off`() {
        DomainSurfaceDebugState.applicationPortalRenderEnabled = false

        assertEquals(listOf(ScreenDomainSurfaces.ApplicationPortal), createHost().inspectedSurfaces().map { it.surface })
    }

    @Test
    fun `a surface that neither renders nor takes input is not offered`() {
        DomainSurfaceDebugState.applicationPortalRenderEnabled = false
        DomainSurfaceDebugState.applicationPortalInputEnabled = false

        assertEquals(emptyList<Any>(), createHost().inspectedSurfaces())
    }

    private fun createHost(): DsglScreenHost {
        val tree = DomTree(ContainerNode(key = "root"))
        return object : DsglScreenHost(
            object : DsglWindow() {
                override fun render(): DomTree = tree
            },
        ) {}
    }
}
