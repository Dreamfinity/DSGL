package org.dreamfinity.dsgl.mcForge1710.demo

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.StyleEngine
import org.dreamfinity.dsgl.mcForge1710.demo.support.DemoSection
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The only automated guard that every showcase section still builds. Each section is rendered through the real
 * [ShowcaseWindow] dispatch inside a hook render session, then laid out, so a broken hook path, an unbalanced
 * component frame or a duplicate component identity surfaces here rather than in-game.
 *
 * Deliberately a breadth check, not a behaviour check: only `POSITIONED_LAYOUT` has behavioural coverage, and the
 * other 22 sections have none at all.
 */
class ShowcaseSectionsRenderSmokeTests {
    private val width = 1024
    private val height = 720

    private val ctx =
        object : UiMeasureContext {
            override val fontHeight: Int = 9

            override fun measureText(text: String): Int = text.length * 6

            override fun paint(commands: List<RenderCommand>) = Unit
        }

    @AfterTest
    fun cleanup() {
        StyleEngine.clearAllInspectorOverrides()
        StyleEngine.clearCache()
    }

    @Test
    fun `every headless-renderable section builds and lays out without throwing`() {
        val failures =
            renderableSections().mapNotNull { section ->
                try {
                    renderTreeOf(section)
                    null
                } catch (error: Throwable) {
                    "${section.name}: ${error::class.simpleName}: ${error.message}"
                }
            }
        assertTrue(
            failures.isEmpty(),
            "Sections failed to render:\n" + failures.joinToString("\n"),
        )
    }

    @Test
    fun `every headless-renderable section produces a non-empty dom`() {
        val empty =
            renderableSections()
                .filter {
                    renderTreeOf(it)
                        .root.children
                        .isEmpty()
                }.map { it.name }
        assertTrue(
            empty.isEmpty(),
            "Sections rendered an empty DOM: ${empty.joinToString(", ")}",
        )
    }

    @Test
    fun `rendering a section twice reuses its hook state without error`() {
        val failures =
            renderableSections().mapNotNull { section ->
                val window = newWindowFor(section)
                try {
                    renderOnce(window)
                    renderOnce(window)
                    null
                } catch (error: Throwable) {
                    "${section.name}: ${error::class.simpleName}: ${error.message}"
                }
            }
        assertTrue(
            failures.isEmpty(),
            "Sections failed on re-render:\n" + failures.joinToString("\n"),
        )
    }

    private fun renderableSections(): List<DemoSection> = DemoSection.entries.filter { it !in HEADLESS_UNSUPPORTED }

    private fun newWindowFor(section: DemoSection): ShowcaseWindow =
        ShowcaseWindow().apply {
            onResize(width, height)
            selectedSection = section
        }

    private fun renderTreeOf(section: DemoSection): DomTree = renderOnce(newWindowFor(section))

    private fun renderOnce(window: ShowcaseWindow): DomTree {
        window.beginRenderBuild()
        val tree =
            try {
                window.render()
            } finally {
                window.endRenderBuild()
            }
        tree.render(ctx, width, height)
        return tree
    }

    private companion object {
        /**
         * `MC_FEATURES` cannot render outside the game: `ShowcaseWindow.currentGuiScale()` reads the live
         * `Minecraft` instance's game settings, which is null in a plain JVM test. The failure is in the host
         * callback the section is handed, not in the section itself - so excluding it costs no section coverage.
         */
        private val HEADLESS_UNSUPPORTED = setOf(DemoSection.MC_FEATURES)
    }
}
