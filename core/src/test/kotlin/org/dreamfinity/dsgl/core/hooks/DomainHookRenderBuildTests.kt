package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.style.StyleApplicationScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Validates the per-domain rebuild/reconcile driver: dirty-gating, hook-state persistence across reconcile
 * (with stable retained-root identity), and clean recovery after a failing build.
 */
class DomainHookRenderBuildTests {
    @Test
    fun `rebuildIfDirty gates on the dirty flag`() {
        val build = newBuild { }

        assertTrue(build.rebuildIfDirty())
        assertFalse(build.rebuildIfDirty())
        build.markDirty()
        assertTrue(build.rebuildIfDirty())
    }

    @Test
    fun `reconcile preserves hook state and reuses the retained root`() {
        var dispatch: ((Int) -> Unit)? = null
        var observed = -1
        val build =
            newBuild {
                val (value, setValue) = useReducer<Int, Int>(0) { _, next -> next }
                dispatch = setValue
                observed = value
            }
        val rootBefore = build.root

        build.rebuildIfDirty()
        assertEquals(0, observed)

        dispatch?.invoke(42)
        build.rebuildIfDirty()
        assertEquals(42, observed)
        assertSame(rootBefore, build.root)
    }

    @Test
    fun `a failing build cleans up and leaves the runtime recoverable`() {
        var calls = 0
        val build =
            newBuild {
                calls += 1
                if (calls == 2) error("boom")
            }

        build.rebuildIfDirty()
        val rootAfterFirst = build.root

        build.markDirty()
        assertFailsWith<IllegalStateException> { build.rebuildIfDirty() }
        assertSame(rootAfterFirst, build.root)

        build.markDirty()
        build.rebuildIfDirty()
        assertEquals(3, calls)
    }

    private fun newBuild(buildBlock: UiScope.() -> Unit): DomainHookRenderBuild =
        DomainHookRenderBuild(
            rootFactory = { ContainerNode(stackLayout = true).also { it.key = "dsgl-test-hook-root" } },
            styleScope = StyleApplicationScope.System,
            buildBlock = buildBlock,
        )
}
