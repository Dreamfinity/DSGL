package org.dreamfinity.dsgl.core.dsl

/**
 * Marks a `fun UiScope.…()` extension as a UI component so the DSGL compiler plugin wraps its body in a
 * component frame ([UiScope.enterComponent] / [UiScope.leaveComponent]). This gives the function define-site
 * identity in the devtools Components tree — it appears **by its own function name**, whether or not it calls
 * hooks. Block bodies and expression bodies of any return type are supported; the function must have a `UiScope`
 * extension receiver and a body, and must be named (the compiler reports anything else as an error).
 *
 * Sibling identity (which of several instances of the same component this one is, so hook state follows the item
 * rather than the position) comes from either the `key` of a [ComponentProps] object the function receives, or a
 * call-site [key] block; otherwise siblings are positional.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.BINARY)
annotation class UiComponent

/**
 * Pushes a component frame for a [UiComponent]-annotated function. **Compiler-generated — not for manual use.**
 * [key] is the component's props key when it received one; otherwise the pending [UiScope.key] block key applies.
 * A no-op for owner-less `ui {}` trees, which keeps it balanced with [leaveComponent].
 */
fun UiScope.enterComponent(name: String, key: Any? = null) {
    hookOwner?.hookRuntime()?.enterGeneratedComponentInstance(name, key)
}

/** Pops the component frame pushed by [enterComponent]. **Compiler-generated — not for manual use.** */
fun UiScope.leaveComponent() {
    hookOwner?.hookRuntime()?.leaveComponentInstance()
}

/**
 * Runs [block] inside a component frame opened by DSGL's own code. The frame is parented at the nearest real component
 * - the closest [UiComponent] or explicit frame, or the root - never at an inferred frame, so its identity does not
 * depend on whether code rendered just before it happened to call a hook. [key] is always explicit, so a pending [key]
 * block never applies to it. Owner-less `ui {}` trees just run [block].
 */
internal inline fun <T> UiScope.libraryComponent(name: String, key: Any, block: () -> T): T {
    val runtime = hookOwner?.hookRuntime() ?: return block()
    runtime.enterLibraryComponentInstance(name, key)
    return try {
        block()
    } finally {
        runtime.leaveLibraryComponentInstance()
    }
}

/**
 * Gives every [UiComponent] called directly inside [block] the sibling identity [key] — the DSGL equivalent of
 * React's `key={…}` / Compose's `key(id) { … }`:
 *
 * ```kotlin
 * items.forEach { item -> key(item.id) { card(item) } }
 * ```
 *
 * Components nested inside those components stay positional; a nested [key] block overrides the key for its own
 * block only; a props-object key on the component itself takes precedence. Keys must be value-equal across renders
 * and unique among same-named siblings. The key applies to components only — hooks called directly in [block]
 * resolve into the enclosing component as usual. Owner-less `ui {}` trees just run [block].
 */
fun <T> UiScope.key(key: Any, block: UiScope.() -> T): T {
    val runtime = hookOwner?.hookRuntime() ?: return block()
    return runtime.withPendingComponentKey(key) { block() }
}
