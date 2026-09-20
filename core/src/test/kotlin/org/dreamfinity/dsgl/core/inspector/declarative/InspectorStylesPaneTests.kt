package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.inspector.InspectorComputedStyleSupport
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleProperty
import org.dreamfinity.dsgl.core.style.StyleSourceKind
import org.dreamfinity.dsgl.core.style.validateLiteralForProperty
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InspectorStylesPaneTests {
    @Test
    fun `style rows surface an inspector override with its kind and computed value`() {
        val node = ContainerNode(stackLayout = false, key = "styled-node")
        StyleEngine.setInspectorOverrideLiteral(node, StyleProperty.BACKGROUND_COLOR, "#FF112233").getOrThrow()
        try {
            val rows = inspectorStyleRows(StyleEngine.inspect(node))
            val background = rows.firstOrNull { it.key == StyleProperty.BACKGROUND_COLOR.key }
            assertNotNull(background)
            assertEquals(StyleSourceKind.InspectorOverride, background.kind)
            assertEquals("#FF112233", background.value)
        } finally {
            StyleEngine.clearAllInspectorOverrides()
        }
    }

    @Test
    fun `style rows omit properties left at the browser default`() {
        val node = ContainerNode(stackLayout = false, key = "plain-node")

        val rows = inspectorStyleRows(StyleEngine.inspect(node))

        assertTrue(rows.none { it.kind == StyleSourceKind.Default })
        assertTrue(rows.none { it.key == StyleProperty.GRID_COLUMN_SPAN.key })
    }

    @Test
    fun `a font-size auto row shows the resolved size and marks what it came from`() {
        val node = ContainerNode(stackLayout = false, key = "unset-font-node")
        StyleEngine.setInspectorOverrideLiteral(node, StyleProperty.FONT_SIZE, "auto").getOrThrow()
        try {
            val rows = inspectorStyleRows(StyleEngine.inspect(node))
            val fontSize = rows.firstOrNull { it.key == StyleProperty.FONT_SIZE.key }

            assertNotNull(fontSize)
            assertEquals("16px", fontSize.value, "an unset font-size still renders at a definite size")
            assertEquals("auto", fontSize.resolvedFrom, "and the row must say that nothing declared it")
        } finally {
            StyleEngine.clearAllInspectorOverrides()
        }
    }

    @Test
    fun `a width auto row keeps the keyword because layout decides the value`() {
        val node = ContainerNode(stackLayout = false, key = "auto-width-node")
        StyleEngine.setInspectorOverrideLiteral(node, StyleProperty.WIDTH, "auto").getOrThrow()
        try {
            val rows = inspectorStyleRows(StyleEngine.inspect(node))
            val width = rows.firstOrNull { it.key == StyleProperty.WIDTH.key }

            assertNotNull(width)
            assertEquals("auto", width.value)
            assertNull(width.resolvedFrom, "this layer cannot see the used width, so it must not invent one")
        } finally {
            StyleEngine.clearAllInspectorOverrides()
        }
    }

    @Test
    fun `the edit literal stays round-trippable even where the row displays a resolved value`() {
        // The display text ("16px") and the edit literal ("auto") are deliberately different. Only the latter has to
        // survive validation - if these two were ever collapsed back into one string, this fails.
        val node = ContainerNode(stackLayout = false, key = "round-trip-node")
        StyleEngine.setInspectorOverrideLiteral(node, StyleProperty.FONT_SIZE, "auto").getOrThrow()
        try {
            val computed = StyleEngine.inspect(node).computed
            val editLiteral = InspectorComputedStyleSupport.literalFromComputed(computed, StyleProperty.FONT_SIZE)

            assertEquals("auto", editLiteral)
            validateLiteralForProperty(StyleProperty.FONT_SIZE, editLiteral)
        } finally {
            StyleEngine.clearAllInspectorOverrides()
        }
    }

    @Test
    fun `an unset colour row carries no swatch, so the picker cannot overwrite it`() {
        // "none" is a legal background-color literal but not a colour. It used to draw a swatch in the fallback
        // slate - visually identical to a declared colour - and clicking it opened the picker seeded to opaque
        // white, so one drag wrote #FFFFFFFF over the unset.
        assertTrue(isSwatchableColor("#FF112233"))
        assertTrue(isSwatchableColor("#ABC"))
        assertFalse(isSwatchableColor("none"))
    }
}
