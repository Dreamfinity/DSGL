package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.core.style.StyleProperty
import org.dreamfinity.dsgl.core.style.StyleSourceKind
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The Computed pane lists every property, not only the authored ones.
 *
 * `inspectorComputedRows` is a sibling of `inspectorStyleRows`, not a variant of it - the latter's `Default` filter
 * is pinned by `InspectorStylesPaneTests` and must keep behaving exactly as it does.
 */
class InspectorComputedPaneTests {
    private val tempDirs: MutableList<File> = mutableListOf()

    @AfterTest
    fun cleanup() {
        StyleEngine.clearAllInspectorOverrides()
        StyleEngine.clearCache()
        StyleEngine.setStylesDirectory(null)
        tempDirs.forEach { it.deleteRecursively() }
        tempDirs.clear()
    }

    @Test
    fun `show-all lists every style property, including the untouched ones`() {
        val target = styledTarget(".target { background-color: #FF112233; }")

        val rows = inspectorComputedRows(StyleEngine.inspect(target), filter = "", showAll = true)

        assertEquals(StyleProperty.entries.size, rows.size, "every property must be listed")
        // A property nothing declares still has to appear, which is the whole difference from the Styles pane.
        assertNotNull(rows.firstOrNull { it.key == StyleProperty.GRID_COLUMN_SPAN.key })
        assertNotNull(rows.firstOrNull { it.key == StyleProperty.BACKGROUND_COLOR.key })
    }

    @Test
    fun `without show-all the at-default properties drop out and the declared ones stay`() {
        val target = styledTarget(".target { background-color: #FF112233; }")

        val rows = inspectorComputedRows(StyleEngine.inspect(target), filter = "", showAll = false)

        assertTrue(rows.none { it.kind == StyleSourceKind.Default }, "at-default rows must be hidden")
        assertTrue(
            rows.none { it.key == StyleProperty.GRID_COLUMN_SPAN.key },
            "a property nothing declared is at its default",
        )
        val background = rows.firstOrNull { it.key == StyleProperty.BACKGROUND_COLOR.key }
        assertNotNull(background, "the declared property must survive")
        assertEquals(StyleSourceKind.Selector, background.kind)
    }

    @Test
    fun `the filter narrows to matching property names and ignores case`() {
        val target = styledTarget(".target { background-color: #FF112233; }")
        val inspection = StyleEngine.inspect(target)

        val rows = inspectorComputedRows(inspection, filter = "BACKGROUND", showAll = true)

        // Asserting the exact surviving set, not just a smaller count: a filter that did nothing would still
        // produce "fewer than everything" if the corpus happened to be small.
        assertEquals(
            listOf(StyleProperty.BACKGROUND_COLOR.key, StyleProperty.BACKGROUND_IMAGE.key).sorted(),
            rows.map { it.key }.sorted(),
        )
    }

    @Test
    fun `a filter matching nothing yields no rows`() {
        val target = styledTarget(".target { background-color: #FF112233; }")

        val rows = inspectorComputedRows(StyleEngine.inspect(target), filter = "zzz-no-such", showAll = true)

        assertTrue(rows.isEmpty())
    }

    @Test
    fun `a colour row carries the swatch colour its value parses to`() {
        val target = styledTarget(".target { background-color: #FF112233; }")

        val rows = inspectorComputedRows(StyleEngine.inspect(target), filter = "", showAll = true)
        val background = rows.firstOrNull { it.key == StyleProperty.BACKGROUND_COLOR.key }

        assertNotNull(background)
        assertTrue(isSwatchableColor(background.value), "a set colour must be swatchable")
        assertEquals(0xFF112233.toInt(), swatchColor(background.value))
    }

    @Test
    fun `an unset colour stays listed under show-all but carries no swatch`() {
        val target = styledTarget(".target { background-image: \"panel.png\"; }")

        val rows = inspectorComputedRows(StyleEngine.inspect(target), filter = "", showAll = true)
        val background = rows.firstOrNull { it.key == StyleProperty.BACKGROUND_COLOR.key }

        assertNotNull(background)
        assertEquals(StyleSourceKind.Default, background.kind)
        assertEquals("none", background.value)
        assertTrue(!isSwatchableColor(background.value), "there is no colour to draw")
    }

    private fun styledTarget(dss: String): ContainerNode {
        val dir = Files.createTempDirectory("dsgl-computed-pane-").toFile()
        tempDirs += dir
        dir.resolve("contract.dss").writeText(dss)
        StyleEngine.setStylesDirectory(dir)
        StyleEngine.forceReloadStylesheets()

        val root = ContainerNode(stackLayout = false, key = "root")
        val target = ContainerNode(stackLayout = false, key = "target").applyParent(root)
        target.setClassNames("target")
        StyleEngine.applyStylesRecursively(root)
        return target
    }
}
