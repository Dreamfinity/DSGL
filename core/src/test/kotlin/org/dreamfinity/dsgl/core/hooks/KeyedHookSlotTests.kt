package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.dsl.UiScope
import org.dreamfinity.dsgl.core.dsl.div
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Unnamed hooks - `useEffect`, `useEffectEveryCommit`, `useReducer` - take their slot from call order, so one called
 * conditionally shifts every later one onto the slot before it. A key names the slot instead.
 */
class KeyedHookSlotTests {
    @Test
    fun `a keyed effect keeps its slot when a conditional effect before it goes away`() {
        val window =
            ProbeWindow { probe ->
                if (probe.first) probe.effect("a", key = "first")
                probe.effect("b", key = "second")
            }
        window.renderCommitted()

        window.first = false
        window.renderCommitted()

        assertEquals(listOf("run:a", "run:b", "cleanup:a"), window.events, "only the effect that went away is touched")
    }

    @Test
    fun `without keys the same effect shifts onto the slot before it`() {
        // What the key is for: the second effect takes the first one's slot - and, with equal dependencies, its running
        // effect and cleanup - while its own slot is dropped.
        val window =
            ProbeWindow { probe ->
                if (probe.first) probe.effect("a", key = null)
                probe.effect("b", key = null)
            }
        window.renderCommitted()

        window.first = false
        window.renderCommitted()

        assertEquals(
            listOf("run:a", "run:b", "cleanup:b"),
            window.events,
            "the second effect was cleaned up, and the first one's kept running in its place",
        )
    }

    @Test
    fun `keyed effects keep their slots when their order changes`() {
        // Each depends on its own value, so an effect landing on the other's slot would see its dependencies change.
        val window =
            ProbeWindow { probe ->
                if (probe.first) {
                    probe.effect("a", key = "a", deps = "a")
                    probe.effect("b", key = "b", deps = "b")
                } else {
                    probe.effect("b", key = "b", deps = "b")
                    probe.effect("a", key = "a", deps = "a")
                }
            }
        window.renderCommitted()

        window.first = false
        window.renderCommitted()

        assertEquals(listOf("run:a", "run:b"), window.events, "neither effect re-ran nor was cleaned up")
    }

    @Test
    fun `a keyed every-commit effect takes no positional slot from the effects after it`() {
        // Were it positional, the unkeyed effect after it would land on its slot when it goes, and fail on the
        // signature mismatch.
        val window =
            ProbeWindow { probe ->
                if (probe.first) probe.everyCommit("tick", key = "tick")
                probe.effect("b", key = null)
            }
        window.renderCommitted()

        window.first = false
        window.renderCommitted()

        assertEquals(listOf("run:tick", "run:b", "cleanup:tick"), window.events)
    }

    @Test
    fun `a keyed every-commit effect keeps its slot under a key of any type`() {
        val window =
            ProbeWindow { probe ->
                if (probe.first) probe.effect("gone", key = 1)
                probe.everyCommit("tick", key = Side.Left)
            }
        window.renderCommitted()

        window.first = false
        window.renderCommitted()

        assertEquals(
            listOf("run:gone", "run:tick", "cleanup:tick", "cleanup:gone", "run:tick"),
            window.events,
            "the every-commit effect re-runs on each commit, but in its own slot",
        )
    }

    @Test
    fun `a keyed reducer keeps its state when a conditional reducer before it goes away`() {
        val window =
            ProbeWindow { probe ->
                if (probe.first) probe.reducer(key = "first")
                probe.second = probe.reducer(key = "second")
            }
        window.renderCommitted()
        window.second
            ?.second
            ?.invoke(5)
        window.renderCommitted()

        window.first = false
        window.renderCommitted()

        assertEquals(5, window.second?.first, "the second reducer kept its own state")
    }

    @Test
    fun `without keys a reducer shifts onto the state of the one before it`() {
        val window =
            ProbeWindow { probe ->
                if (probe.first) probe.firstReducer = probe.reducer(key = null)
                probe.second = probe.reducer(key = null)
            }
        window.renderCommitted()
        window.firstReducer
            ?.second
            ?.invoke(7)
        window.second
            ?.second
            ?.invoke(5)
        window.renderCommitted()

        window.first = false
        window.renderCommitted()

        assertEquals(7, window.second?.first, "the second reducer now reads the first one's state")
    }

    @Test
    fun `keying a reducer moves it to a fresh slot, and the unkeyed ones after it shift`() {
        // What the docs warn about: adding a key is a slot change, like removing a positional call.
        val window =
            ProbeWindow { probe ->
                probe.firstReducer = probe.reducer(key = if (probe.keyed) "first" else null)
                probe.second = probe.reducer(key = null)
            }
        window.renderCommitted()
        window.firstReducer
            ?.second
            ?.invoke(7)
        window.second
            ?.second
            ?.invoke(5)
        window.renderCommitted()

        window.keyed = true
        window.renderCommitted()

        assertEquals(0, window.firstReducer?.first, "the keyed reducer starts afresh")
        assertEquals(7, window.second?.first, "the unkeyed one after it took over the old first slot")
    }

    @Test
    fun `keying an effect cleans it up and runs it again in its new slot`() {
        val window = ProbeWindow { probe -> probe.effect("a", key = if (probe.keyed) "a" else null) }
        window.renderCommitted()

        window.keyed = true
        window.renderCommitted()

        assertEquals(listOf("run:a", "cleanup:a", "run:a"), window.events)
    }

    @Test
    fun `keys are per hook kind and never meet a delegated hook's name`() {
        val window = ProbeWindow { probe -> probe.sharedName() }

        window.renderCommitted()
        window.renderCommitted()

        assertEquals(listOf("run:count"), window.events, "an effect, a reducer and a state all named count coexist")
    }

    @Test
    fun `a keyed effect that comes back runs again`() {
        // A key names a slot; it does not keep one alive while the effect is not called.
        val window = ProbeWindow { probe -> if (probe.first) probe.effect("a", key = "a") }
        window.renderCommitted()
        window.first = false
        window.renderCommitted()

        window.first = true
        window.renderCommitted()

        assertEquals(listOf("run:a", "cleanup:a", "run:a"), window.events)
    }

    @Test
    fun `a blank, padded or repeated key fails loudly`() {
        assertFailsWith<HookUsageException> { ProbeWindow { it.effect("a", key = " ") }.renderCommitted() }
        assertFailsWith<HookUsageException> { ProbeWindow { it.reducer(key = "") }.renderCommitted() }
        // Trimmed, "a " would share a slot with "a".
        assertFailsWith<HookUsageException> { ProbeWindow { it.effect("a", key = "a ") }.renderCommitted() }
        assertFailsWith<HookUsageException> {
            ProbeWindow { probe ->
                probe.effect("a", key = "same")
                probe.effect("b", key = "same")
            }.renderCommitted()
        }
    }

    @Test
    fun `a key of any type names its slot by its text`() {
        val window =
            ProbeWindow { probe ->
                if (probe.first) probe.effect("gone", key = 7)
                probe.effect("id", key = 42)
                probe.effect("enum", key = Side.Left)
                probe.effect("data", key = ItemKey("apple", 3))
                probe.effect("dotted", key = 1.5)
                probe.effect("path", key = "a.b")
            }
        window.renderCommitted()
        window.first = false
        window.renderCommitted()

        assertEquals(
            listOf("run:gone", "run:id", "run:enum", "run:data", "run:dotted", "run:path", "cleanup:gone"),
            window.events,
            "only the effect that went away is cleaned up; each keyed one kept its slot",
        )
    }

    @Test
    fun `a fresh but equal data class key keeps the slot`() {
        // Built anew on every render, as a key from data usually is.
        val window = ProbeWindow { probe -> probe.effect("a", key = ItemKey("apple", 3)) }
        window.renderCommitted()
        window.renderCommitted()

        assertEquals(listOf("run:a"), window.events)
    }

    @Test
    fun `keys with equal text are one key`() {
        val window = ProbeWindow { probe -> probe.effect("a", key = if (probe.keyed) "1" else 1) }
        window.renderCommitted()
        window.keyed = true
        window.renderCommitted()

        assertEquals(listOf("run:a"), window.events, "1 then \"1\" is the same slot")
        assertFailsWith<HookUsageException>("and both in one render are a repeated key") {
            ProbeWindow { probe ->
                probe.effect("a", key = 1)
                probe.effect("b", key = "1")
            }.renderCommitted()
        }
    }

    @Test
    fun `a keyed reducer keeps its state under a dotted or number key`() {
        val window =
            ProbeWindow { probe ->
                if (probe.first) probe.reducer(key = "a.b")
                probe.second = probe.reducer(key = 1.5)
            }
        window.renderCommitted()
        window.second
            ?.second
            ?.invoke(5)
        window.first = false
        window.renderCommitted()

        assertEquals(5, window.second?.first)
    }

    @Test
    fun `a key without a toString of its own fails loudly, naming its class`() {
        val failure =
            assertFailsWith<HookUsageException> {
                ProbeWindow { probe -> probe.effect("a", key = PlainKey()) }.renderCommitted()
            }
        assertTrue(
            failure.message
                .orEmpty()
                .contains("PlainKey"),
            failure.message,
        )
        val reducerFailure =
            assertFailsWith<HookUsageException> { ProbeWindow { probe -> probe.reducer(key = PlainKey()) }.renderCommitted() }
        assertTrue(
            reducerFailure.message
                .orEmpty()
                .contains("toString"),
            reducerFailure.message,
        )
    }

    private enum class Side { Left }

    private data class ItemKey(
        val name: String,
        val weight: Int,
    )

    private class PlainKey

    private class Probe(
        private val scope: UiScope,
        private val window: ProbeWindow,
    ) {
        val first: Boolean get() = window.first

        val keyed: Boolean get() = window.keyed

        var firstReducer: Pair<Int, (Int) -> Unit>?
            get() = window.firstReducer
            set(value) {
                window.firstReducer = value
            }

        var second: Pair<Int, (Int) -> Unit>?
            get() = window.second
            set(value) {
                window.second = value
            }

        fun effect(name: String, key: Any?, deps: Any = Unit) {
            val body: EffectScope.() -> Unit = {
                window.events += "run:$name"
                onDispose { window.events += "cleanup:$name" }
            }
            if (key == null) scope.useEffect(deps, effect = body) else scope.useEffect(deps, key = key, effect = body)
        }

        fun everyCommit(name: String, key: Any) {
            scope.useEffectEveryCommit(key) {
                window.events += "run:$name"
                onDispose { window.events += "cleanup:$name" }
            }
        }

        fun sharedName() {
            effect("count", key = "count")
            reducer(key = "count")
            scope.run {
                val count by useState(0)
                check(count == 0)
            }
        }

        fun reducer(key: Any?): Pair<Int, (Int) -> Unit> {
            val reduce = { old: Int, action: Int -> old + action }
            return if (key == null) scope.useReducer(0, reduce) else scope.useReducer(0, key, reduce)
        }
    }

    private class ProbeWindow(
        private val body: (Probe) -> Unit,
    ) : DsglWindow() {
        var first: Boolean = true
        var keyed: Boolean = false
        var firstReducer: Pair<Int, (Int) -> Unit>? = null
        var second: Pair<Int, (Int) -> Unit>? = null
        val events: MutableList<String> = arrayListOf()

        override fun render(): DomTree =
            ui {
                body(Probe(this, this@ProbeWindow))
                div({ key = "keyed-hooks.root" })
            }

        fun renderCommitted() {
            beginRenderBuild()
            var rendered = false
            try {
                render()
                rendered = true
            } finally {
                endRenderBuild()
                if (rendered) commitRenderBuild() else discardRenderBuild()
            }
        }
    }
}
