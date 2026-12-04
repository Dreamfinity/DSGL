package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dom.layout.Rect
import org.dreamfinity.dsgl.core.hooks.ComponentInstanceId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class InspectorComponentWiringTests {
    private val rootId = ComponentInstanceId.root(Any())
    private val panelId = rootId.child("Panel", explicitKey = null, positionalIndex = 0)
    private val buttonId = panelId.child("Button", explicitKey = null, positionalIndex = 0)

    @Test
    fun `componentOwnedUnionRect unions the component's own and descendant nodes`() {
        val (root, _) = tree()
        assertEquals(Rect(20, 20, 60, 50), componentOwnedUnionRect(root, panelId))
    }

    @Test
    fun `componentOwnedUnionRect for a leaf component covers only its node`() {
        val (root, _) = tree()

        assertEquals(Rect(30, 60, 50, 10), componentOwnedUnionRect(root, buttonId))
    }

    @Test
    fun `componentOwnedUnionRect is null for a component that owns nothing`() {
        val (root, _) = tree()
        val foreign = ComponentInstanceId.root(Any()).child("Ghost", explicitKey = null, positionalIndex = 0)

        assertNull(componentOwnedUnionRect(root, foreign))
    }

    @Test
    fun `primaryOwnedNode returns the shallowest owned node`() {
        val (root, panelNode) = tree()

        assertSame(panelNode, primaryOwnedNode(root, panelId))
    }

    private fun tree(): Pair<ContainerNode, ContainerNode> {
        val root =
            ContainerNode(stackLayout = false, key = "app-root").apply {
                bounds = Rect(0, 0, 200, 200)
                ownerComponent = rootId
            }
        val panelNode =
            ContainerNode(stackLayout = false, key = "panel").apply {
                bounds = Rect(20, 20, 40, 30)
                ownerComponent = panelId
            }
        panelNode.applyParent(root)
        ContainerNode(stackLayout = false, key = "button")
            .apply {
                bounds = Rect(30, 60, 50, 10)
                ownerComponent = buttonId
            }.applyParent(panelNode)
        return root to panelNode
    }
}
