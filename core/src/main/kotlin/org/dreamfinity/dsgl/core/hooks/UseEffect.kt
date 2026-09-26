@file:Suppress("MatchingDeclarationName")

package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.dsl.UiScope

interface EffectScope {
    fun onDispose(cleanup: () -> Unit)
}

fun UiScope.useEffect(vararg deps: Any?, effect: EffectScope.() -> Unit) {
    requireHookOwner().useEffect(*deps, effect = effect)
}

/**
 * [useEffect] in a slot named by [key] rather than by call order, so an effect called conditionally before it cannot
 * shift it onto another effect's slot. [key] must be non-blank, free of dots and unique among the component's keyed
 * effects. A key names a slot; it does not keep one alive: an effect the component stops calling is still cleaned up
 * at the next commit, and runs again when it is called again.
 */
fun UiScope.useEffect(vararg deps: Any?, key: String, effect: EffectScope.() -> Unit) {
    requireHookOwner().useEffect(*deps, key = key, effect = effect)
}

fun UiScope.useEffectEveryCommit(effect: EffectScope.() -> Unit) {
    requireHookOwner().useEffectEveryCommit(effect = effect)
}

/** [useEffectEveryCommit] in a slot named by [key]; the rules of the keyed [useEffect] apply. */
fun UiScope.useEffectEveryCommit(key: String, effect: EffectScope.() -> Unit) {
    requireHookOwner().useEffectEveryCommit(key = key, effect = effect)
}

internal fun HookOwner.useEffect(vararg deps: Any?, key: String? = null, effect: EffectScope.() -> Unit) {
    val runtime = hookRuntime()
    runtime.registerEffectOnDependencyChange(deps.toList(), key) { registerCleanup ->
        val scope =
            object : EffectScope {
                override fun onDispose(cleanup: () -> Unit) {
                    registerCleanup(cleanup)
                }
            }
        effect(scope)
    }
}

internal fun HookOwner.useEffectEveryCommit(key: String? = null, effect: EffectScope.() -> Unit) {
    val runtime = hookRuntime()
    runtime.registerEffectEveryCommit(key) { registerCleanup ->
        val scope =
            object : EffectScope {
                override fun onDispose(cleanup: () -> Unit) {
                    registerCleanup(cleanup)
                }
            }
        effect(scope)
    }
}
