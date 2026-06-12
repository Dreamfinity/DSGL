package org.dreamfinity.dsgl.core.dom

import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.hooks.DomainHookOwner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Validates the node->component linkage: nodes emitted inside an active hook build are stamped with the
 * owning component instance, reused nodes keep the stamp in sync, and the owner-less path stays unstamped
 * (zero developer-facing contract).
 */
class NodeOwnerComponentTests {
    @Test
    fun `stamps owner component on nodes added inside an active build`() {
        val owner = DomainHookOwner(onInvalidate = {})
        owner.beginRenderBuild()
        try {
            val node = UiScope(ContainerNode(), owner).add(ContainerNode())
            assertNotNull(node.ownerComponent)
            assertEquals(owner.hookRuntime().currentComponentId(), node.ownerComponent)
        } finally {
            owner.endRenderBuild()
        }
    }

    @Test
    fun `stamps child component id inside withComponentInstance`() {
        val owner = DomainHookOwner(onInvalidate = {})
        owner.beginRenderBuild()
        try {
            val rootStamp = UiScope(ContainerNode(), owner).add(ContainerNode()).ownerComponent
            val childStamp =
                owner.hookRuntime().withComponentInstance("Child", key = "k") {
                    UiScope(ContainerNode(), owner).add(ContainerNode()).ownerComponent
                }
            assertNotNull(childStamp)
            assertTrue(childStamp.debugPath().endsWith("Child[key=k]"))
            assertTrue(rootStamp != childStamp)
        } finally {
            owner.endRenderBuild()
        }
    }

    @Test
    fun `owner-less ui path leaves ownerComponent null`() {
        val node = UiScope(ContainerNode(), hookOwner = null).add(ContainerNode())
        assertNull(node.ownerComponent)
    }

    @Test
    fun `currentComponentId returns null outside a render`() {
        val owner = DomainHookOwner(onInvalidate = {})
        assertNull(owner.hookRuntime().currentComponentId())
    }

    @Test
    fun `syncBaseFrom copies ownerComponent to the reused node`() {
        val owner = DomainHookOwner(onInvalidate = {})
        owner.beginRenderBuild()
        val template: ContainerNode =
            try {
                UiScope(ContainerNode(), owner).add(ContainerNode())
            } finally {
                owner.endRenderBuild()
            }

        val retained = ContainerNode()
        assertNull(retained.ownerComponent)
        retained.syncBaseFrom(template)
        assertEquals(template.ownerComponent, retained.ownerComponent)
    }
}
