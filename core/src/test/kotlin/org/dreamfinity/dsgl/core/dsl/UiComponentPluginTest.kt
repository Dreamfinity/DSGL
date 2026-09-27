package org.dreamfinity.dsgl.core.dsl

import org.dreamfinity.dsgl.core.dnd.DragDropMonitorCallbacks
import org.dreamfinity.dsgl.core.dnd.useDragDropMonitor
import org.dreamfinity.dsgl.core.dnd.useDroppable
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.hooks.ComponentHookRuntime
import org.dreamfinity.dsgl.core.hooks.ComponentSnapshot
import org.dreamfinity.dsgl.core.hooks.HookOwner
import org.dreamfinity.dsgl.core.hooks.HookRenderSessionMode
import org.dreamfinity.dsgl.core.hooks.useState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

internal const val COUNTING_RESULT = 7

/**
 * A hook-less presentational component. Without the `@UiComponent` IR transform this leaves no trace in the
 * component runtime; with it, the compiler wraps the body in `enterComponent`/`leaveComponent`, so it must
 * appear in [ComponentHookRuntime.inspectComponentTree] with its own name.
 */
@UiComponent
internal fun UiScope.spikeSampleComponent() {
    div({ key = "spike-sample-node" })
}

/** Sibling identity comes from the call site (`key {}`), never from a parameter. */
@UiComponent
internal fun UiScope.keyedSample(label: String) {
    text(label)
}

/** Hook-bearing component: its state must follow its key across reorders (bumped inside the render, like a queue). */
@UiComponent
internal fun UiScope.statefulSample(id: String, bumps: MutableSet<String>, observed: MutableMap<String, Int>) {
    var count by useState(0)
    if (bumps.remove(id)) {
        count += 1
    }
    observed[id] = count
}

/**
 * A component that both owns state and calls a drag-and-drop hook, which opens its own explicit `nodeKey`-keyed
 * frame. This is the shape the demo's lane cards and file tiles use, and the shape a since-corrected comment
 * claimed could not be annotated because a fresh component frame would "reset the drag bindings on every render".
 */
@UiComponent
internal fun UiScope.droppableSample(id: String, bumps: MutableSet<String>, observed: MutableMap<String, Int>) {
    var count by useState(0)
    useDroppable(id = id, nodeKey = "droppable.$id")
    if (bumps.remove(id)) {
        count += 1
    }
    observed[id] = count
}

/** Expression body returning the node it created: the transform must wrap it and pass the value through. */
@UiComponent
internal fun UiScope.wrapperSample(content: UiScope.() -> Unit) = div({ key = "wrapper-sample" }) { content() }

/** Non-Unit block body. */
@UiComponent
internal fun UiScope.countingSample(): Int {
    text("counting")
    return COUNTING_RESULT
}

internal class SampleProps : ComponentProps()

/** Receives a props object: its `key` is the component's sibling identity. */
@UiComponent
internal fun UiScope.propsSample(props: SampleProps) {
    text("props:${props.key}")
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
    fun `key blocks give same-named siblings explicit-key identities`() {
        val runtime =
            renderComponents {
                key("a") { keyedSample("x") }
                key("b") { keyedSample("y") }
            }

        val paths = componentPaths(runtime)
        assertTrue(paths.any { it.contains("keyedSample[key=a]") }, "Expected keyedSample[key=a]; got $paths")
        assertTrue(paths.any { it.contains("keyedSample[key=b]") }, "Expected keyedSample[key=b]; got $paths")
    }

    @Test
    fun `every component called directly inside a key block gets the key while nested ones stay positional`() {
        val runtime =
            renderComponents {
                key("a") {
                    keyedSample("x")
                    wrapperSample { keyedSample("nested") }
                }
            }

        val components = runtime.inspectComponentTree().components
        val paths = components.map { it.path }
        assertTrue(paths.any { it.endsWith("keyedSample[key=a]") }, "Expected keyedSample[key=a]; got $paths")
        val wrapper = components.single { it.path.endsWith("wrapperSample[key=a]") }
        val nested = components.single { it.parentPath == wrapper.path }
        assertTrue(nested.path.endsWith("keyedSample[#0]"), "Expected the nested component to be positional; got ${nested.path}")
    }

    @Test
    fun `a nested key block overrides the outer key for its own block only`() {
        val runtime =
            renderComponents {
                key("outer") {
                    key("inner") { keyedSample("x") }
                    keyedSample("y")
                }
            }

        val paths = componentPaths(runtime)
        assertTrue(paths.any { it.endsWith("keyedSample[key=inner]") }, "Expected keyedSample[key=inner]; got $paths")
        assertTrue(paths.any { it.endsWith("keyedSample[key=outer]") }, "Expected keyedSample[key=outer]; got $paths")
    }

    @Test
    fun `a key that no component consumed does not leak past its block`() {
        val runtime =
            renderComponents {
                key("orphan") { text("plain") }
                keyedSample("z")
            }

        val paths = componentPaths(runtime)
        assertTrue(paths.any { it.endsWith("keyedSample[#0]") }, "Expected a positional keyedSample; got $paths")
        assertTrue(paths.none { it.contains("orphan") }, "The unconsumed key leaked: $paths")
    }

    @Test
    fun `explicit runtime frames do not consume a pending key`() {
        val runtime =
            renderComponents {
                key("k") {
                    requireHookOwner().hookRuntime().withComponentInstance("useDraggable", key = "n") { }
                    keyedSample("x")
                }
            }

        val paths = componentPaths(runtime)
        assertTrue(paths.any { it.endsWith("useDraggable[key=n]") }, "Expected the explicit frame's own key; got $paths")
        assertTrue(paths.any { it.endsWith("keyedSample[key=k]") }, "Expected keyedSample[key=k]; got $paths")
    }

    @Test
    fun `drag-and-drop frames do not consume a pending key`() {
        val runtime =
            renderComponents {
                key("k") {
                    useDragDropMonitor(DragDropMonitorCallbacks())
                    keyedSample("x")
                }
            }

        val paths = componentPaths(runtime)
        assertTrue(paths.any { it.endsWith("useDragDropMonitor[#0]") }, "Expected a positional monitor; got $paths")
        assertTrue(paths.any { it.endsWith("keyedSample[key=k]") }, "Expected keyedSample[key=k]; got $paths")
        runtime.disposeAll()
    }

    @Test
    fun `owner-less ui trees run key blocks and components without a runtime`() {
        val tree = ui { key("a") { spikeSampleComponent() } }

        assertTrue(
            tree.root.children
                .any { it.key == "spike-sample-node" },
        )
    }

    @Test
    fun `expression-body and non-Unit components register frames and return their values`() {
        var wrapper: ContainerNode? = null
        var counted = 0
        val runtime =
            renderComponents {
                wrapper = wrapperSample { text("inner") }
                counted = countingSample()
            }

        assertEquals("wrapper-sample", assertNotNull(wrapper).key)
        assertEquals(COUNTING_RESULT, counted)
        val labels =
            runtime
                .inspectComponentTree()
                .components
                .map { it.label }
        assertTrue(labels.contains("wrapperSample") && labels.contains("countingSample"), "Got $labels")
    }

    @Test
    fun `hook state follows the key when keyed siblings reorder`() {
        val runtime = ComponentHookRuntime()
        val owner = hookOwnerFor(runtime)
        val observed = linkedMapOf<String, Int>()
        val bumps = mutableSetOf("b")

        renderComponents(runtime, owner) {
            listOf("a", "b").forEach { id -> key(id) { statefulSample(id, bumps, observed) } }
        }
        assertEquals(mapOf("a" to 0, "b" to 1), observed)

        renderComponents(runtime, owner) {
            listOf("b", "a").forEach { id -> key(id) { statefulSample(id, bumps, observed) } }
        }
        assertEquals(mapOf("a" to 0, "b" to 1), observed, "State must follow the key, not the position")
    }

    @Test
    fun `positional siblings rebind state by position when they reorder`() {
        val runtime = ComponentHookRuntime()
        val owner = hookOwnerFor(runtime)
        val observed = linkedMapOf<String, Int>()
        val bumps = mutableSetOf("b")

        renderComponents(runtime, owner) {
            listOf("a", "b").forEach { id -> statefulSample(id, bumps, observed) }
        }
        assertEquals(mapOf("a" to 0, "b" to 1), observed)

        renderComponents(runtime, owner) {
            listOf("b", "a").forEach { id -> statefulSample(id, bumps, observed) }
        }
        assertEquals(mapOf("b" to 0, "a" to 1), observed, "Without keys, state stays with the position")
    }

    @Test
    fun `an annotated component that calls a dnd hook keeps its state across renders`() {
        val runtime = ComponentHookRuntime()
        val owner = hookOwnerFor(runtime)
        val observed = linkedMapOf<String, Int>()
        val bumps = mutableSetOf("a")

        renderComponents(runtime, owner) { key("a") { droppableSample("a", bumps, observed) } }
        assertEquals(mapOf("a" to 1), observed)

        // `bumps` is consumed on first use, so a second 1 here can only come from state that survived the render.
        renderComponents(runtime, owner) { key("a") { droppableSample("a", bumps, observed) } }
        assertEquals(mapOf("a" to 1), observed, "A re-pushed component frame must not reset hook state")

        val paths = componentPaths(runtime)
        assertTrue(paths.any { it.endsWith("droppableSample[key=a]") }, "Expected the keyed component; got $paths")
        assertTrue(paths.any { it.contains("useDroppable") }, "Expected the hook's own frame; got $paths")
    }

    @Test
    fun `a keyed dnd component keeps its state when siblings reorder`() {
        val runtime = ComponentHookRuntime()
        val owner = hookOwnerFor(runtime)
        val observed = linkedMapOf<String, Int>()
        val bumps = mutableSetOf("b")

        renderComponents(runtime, owner) {
            listOf("a", "b").forEach { id -> key(id) { droppableSample(id, bumps, observed) } }
        }
        assertEquals(mapOf("a" to 0, "b" to 1), observed)

        renderComponents(runtime, owner) {
            listOf("b", "a").forEach { id -> key(id) { droppableSample(id, bumps, observed) } }
        }
        assertEquals(mapOf("a" to 0, "b" to 1), observed, "State must follow the key, not the position")
    }

    @Test
    fun `a props object key becomes the component sibling identity`() {
        val runtime =
            renderComponents {
                propsSample(SampleProps().apply { key = "p" })
                propsSample(SampleProps())
            }

        val paths = componentPaths(runtime)
        assertTrue(paths.any { it.endsWith("propsSample[key=p]") }, "Expected propsSample[key=p]; got $paths")
        assertTrue(paths.any { it.endsWith("propsSample[#0]") }, "Expected a positional propsSample; got $paths")
    }

    @Test
    fun `a props key takes precedence over the enclosing key block`() {
        val runtime =
            renderComponents {
                key("block") { propsSample(SampleProps().apply { key = "props" }) }
                key("fallback") { propsSample(SampleProps()) }
            }

        val paths = componentPaths(runtime)
        assertTrue(paths.any { it.endsWith("propsSample[key=props]") }, "Expected the props key to win; got $paths")
        assertTrue(paths.any { it.endsWith("propsSample[key=fallback]") }, "Expected the block key as fallback; got $paths")
    }

    private fun renderComponents(block: UiScope.() -> Unit): ComponentHookRuntime {
        val runtime = ComponentHookRuntime()
        renderComponents(runtime, hookOwnerFor(runtime), block)
        return runtime
    }

    // Several renders on one runtime/owner keep hook state alive between them, like a window that re-renders.
    private fun renderComponents(runtime: ComponentHookRuntime, owner: HookOwner, block: UiScope.() -> Unit) {
        val root = ContainerNode(stackLayout = true, key = "root")
        runtime.beginRender(owner, HookRenderSessionMode.Normal)
        try {
            UiScope(root, owner).block()
        } finally {
            runtime.endRender()
        }
    }

    private fun hookOwnerFor(runtime: ComponentHookRuntime): HookOwner =
        object : HookOwner() {
            override fun hookRuntime(): ComponentHookRuntime = runtime

            override fun onHookStateChanged() = Unit
        }

    private fun componentPaths(runtime: ComponentHookRuntime): List<String> =
        runtime
            .inspectComponentTree()
            .components
            .map(ComponentSnapshot::path)
}
