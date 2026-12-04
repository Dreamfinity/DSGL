package org.dreamfinity.dsgl.mcForge1710

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleProperty
import org.lwjgl.input.Keyboard
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * An Escape no surface claims closes the screen - and closing the screen clears every inspector edit. With the
 * inspector open, that Escape closes the inspector instead. Decided at the point the screen would close, so a modal or
 * menu that claims the Escape first still closes.
 */
class DsglScreenHostEscapeTests {
    @AfterTest
    fun cleanup() {
        FocusManager.clearFocus()
        StyleEngine.clearAllInspectorOverrides()
    }

    @Test
    fun `an unclaimed escape closes the inspector instead of the screen, keeping its edits`() {
        val tree = DomTree(ContainerNode(key = "root"))
        val window =
            object : DsglWindow() {
                override fun render(): DomTree = tree
            }
        val host = object : DsglScreenHost(window) {}
        host.window = window
        host.debugBindTreeForTests(tree)
        val inspector = host.debugInspectorForTests()
        inspector.toggle()
        StyleEngine.setInspectorOverrideLiteral("tests.escape.target", StyleProperty.MARGIN, "3px").getOrThrow()
        assertTrue(inspector.active, "seed: the inspector is open")

        // Were the screen closed, this would reach Minecraft, which a unit test does not have.
        host.debugApplicationRootKeyDownForTests(Keyboard.KEY_ESCAPE, NO_CHAR)

        assertFalse(inspector.active, "the inspector is closed")
        assertNotNull(StyleEngine.inspectorOverrideFor("tests.escape.target", StyleProperty.MARGIN), "the edit survives")
    }

    private companion object {
        const val NO_CHAR: Char = '\u0000'
    }
}
