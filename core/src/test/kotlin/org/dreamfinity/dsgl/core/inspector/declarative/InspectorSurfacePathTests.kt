package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.inspector.InspectorPresentationSupport
import org.dreamfinity.dsgl.core.portal.InspectedSurfaceRoot
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurfaces
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Node paths across surfaces: the application root keeps its spelling, every other surface carries a root sentinel.
 *
 * The prefix is what lets a single path say which tree it belongs to - and what keeps a portal path from ever
 * resolving against the application root, where the same indices would name an unrelated node.
 */
class InspectorSurfacePathTests {
    private val appRoot = tree("app")
    private val portalRoot = tree("portal")
    private val trees =
        inspectedTrees(appRoot, listOf(InspectedSurfaceRoot(ScreenDomainSurfaces.ApplicationPortal, portalRoot)))

    @Test
    fun `every node in every tree round-trips through its path`() {
        trees.forEach { tree ->
            allNodes(tree.root).forEach { node ->
                val path = pathFromNode(tree.root, node, tree.rootPath) ?: error("no path for ${node.key}")
                assertSame(node, resolveInspectedPath(trees, path), "path $path must resolve to the node it came from")
            }
        }
        assertEquals("application-portal:0/1", pathFromNode(portalRoot, portalRoot.children[0].children[1], "application-portal:"))
    }

    @Test
    fun `application root paths keep their original spelling`() {
        assertEquals("", pathFromNode(appRoot, appRoot))
        assertEquals("0/1", pathFromNode(appRoot, appRoot.children[0].children[1]))
    }

    @Test
    fun `a surface path never resolves against the application root`() {
        // The same indices name a real node in the app tree - resolving there would silently select the wrong node.
        assertNull(resolveNodeByPath(appRoot, "application-portal:0"), "a prefixed path is not an index path")
        val appOnly = inspectedTrees(appRoot, emptyList())
        assertNull(resolveInspectedPath(appOnly, "application-portal:0"), "an absent surface resolves to nothing")
    }

    @Test
    fun `the rows to reveal a node stay within its own surface`() {
        assertEquals(setOf(""), ancestorPathsToReveal(""))
        assertEquals(setOf("", "0", "0/2"), ancestorPathsToReveal("0/2/1"))
        assertEquals(setOf("application-portal:"), ancestorPathsToReveal("application-portal:"))
        assertEquals(
            setOf("application-portal:", "application-portal:0"),
            ancestorPathsToReveal("application-portal:0/2"),
            "the portal root is revealed, and the application root is not",
        )
    }

    @Test
    fun `breadcrumbs start at the selected node's own surface root`() {
        assertEquals(listOf(""), breadcrumbPaths(""))
        assertEquals(listOf("", "0", "0/2", "0/2/1"), breadcrumbPaths("0/2/1"))
        assertEquals(
            listOf("application-portal:", "application-portal:0", "application-portal:0/2"),
            breadcrumbPaths("application-portal:0/2"),
        )
    }

    @Test
    fun `surface rows follow the application rows and start collapsed`() {
        val collapsed = inspectedTreeRows(trees, setOf("")).map { it.path }
        assertEquals(listOf("", "0", "1", "application-portal:"), collapsed)

        val expanded = inspectedTreeRows(trees, setOf("", "application-portal:")).map { it.path to it.depth }
        assertEquals(
            listOf("" to 0, "0" to 1, "1" to 1, "application-portal:" to 0, "application-portal:0" to 1, "application-portal:1" to 1),
            expanded,
            "no stray '/' after the root sentinel, and the surface root sits at depth 0",
        )
    }

    @Test
    fun `a surface root is labelled with its surface, everything else with its node`() {
        assertEquals("[application-portal]", inspectorRowLabel("application-portal:", portalRoot))
        val child = portalRoot.children[0]
        assertEquals(InspectorPresentationSupport.nodeLabel(child), inspectorRowLabel("application-portal:0", child))
        assertEquals(InspectorPresentationSupport.nodeLabel(appRoot), inspectorRowLabel("", appRoot))
    }

    @Test
    fun `the application root is never a surface root`() {
        val thrown = runCatching { InspectedSurfaceRoot(ScreenDomainSurfaces.ApplicationRoot, appRoot) }.exceptionOrNull()
        assertTrue(thrown is IllegalArgumentException, "the application root is supplied separately")
    }

    /** A root with two children, the first of which has two children of its own. */
    private fun tree(name: String): ContainerNode {
        val root = ContainerNode(stackLayout = false, key = "$name-root")
        val first = ContainerNode(stackLayout = false, key = "$name-0").applyParent(root)
        ContainerNode(stackLayout = false, key = "$name-1").applyParent(root)
        ContainerNode(stackLayout = false, key = "$name-0-0").applyParent(first)
        ContainerNode(stackLayout = false, key = "$name-0-1").applyParent(first)
        return root
    }

    private fun allNodes(node: DOMNode): List<DOMNode> = listOf(node) + node.children.flatMap { allNodes(it) }
}
