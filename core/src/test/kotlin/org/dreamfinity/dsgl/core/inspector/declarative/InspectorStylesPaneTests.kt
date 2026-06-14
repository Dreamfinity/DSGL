package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleProperty
import org.dreamfinity.dsgl.core.style.StyleSourceKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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
}
