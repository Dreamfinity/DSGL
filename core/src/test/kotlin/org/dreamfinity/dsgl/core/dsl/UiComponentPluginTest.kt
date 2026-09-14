package org.dreamfinity.dsgl.core.dsl

import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.hooks.ComponentHookRuntime
import org.dreamfinity.dsgl.core.hooks.HookOwner
import org.dreamfinity.dsgl.core.hooks.HookRenderSessionMode
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A hook-less presentational component. Without the `@UiComponent` IR transform this leaves no trace in the
 * component runtime; with it, the compiler wraps the body in `enterComponent`/`leaveComponent`, so it must
 * appear in [ComponentHookRuntime.inspectComponentTree] with its own name.
 */
@UiComponent
internal fun UiScope.spikeSampleComponent() {
    div({ key = "spike-sample-node" })
}

/** A component whose `key` value parameter supplies its stable sibling identity. */
@UiComponent
internal fun UiScope.keyedSample(key: String) {
    text(key)
}

class UiComponentPluginTest {
    @Test
    fun `a UiComponent-annotated hook-less function registers a define-site component frame`() {
        val runtime = renderComponents { spikeSampleComponent() }

        val labels =
            runtime
                .inspectComponentTree()
                .components
                .map { it.label }
        assertTrue(
            labels.any { it == "spikeSampleComponent" },
            "Expected a define-site component named 'spikeSampleComponent'; got $labels",
        )
    }

    @Test
    fun `keyed UiComponent siblings get stable explicit-key identities`() {
        val runtime =
            renderComponents {
                keyedSample("a")
                keyedSample("b")
            }

        val paths =
            runtime
                .inspectComponentTree()
                .components
                .map { it.path }
        assertTrue(paths.any { it.contains("keyedSample[key=a]") }, "Expected keyedSample[key=a]; got $paths")
        assertTrue(paths.any { it.contains("keyedSample[key=b]") }, "Expected keyedSample[key=b]; got $paths")
    }

    private fun renderComponents(block: UiScope.() -> Unit): ComponentHookRuntime {
        val runtime = ComponentHookRuntime()
        val owner =
            object : HookOwner() {
                override fun hookRuntime(): ComponentHookRuntime = runtime

                override fun onHookStateChanged() = Unit
            }
        val root = ContainerNode(stackLayout = true, key = "root")

        runtime.beginRender(owner, HookRenderSessionMode.Normal)
        try {
            UiScope(root, owner).block()
        } finally {
            runtime.endRender()
        }
        return runtime
    }
}
