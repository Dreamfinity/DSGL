package org.dreamfinity.dsgl.core.dsl

/**
 * Marks a `fun UiScope.…()` extension as a UI component so the DSGL compiler plugin wraps its body in a
 * component frame ([UiScope.enterComponent] / [UiScope.leaveComponent]). This gives the function define-site
 * identity in the devtools Components tree — it appears **by its own function name**, whether or not it calls
 * hooks. If the function declares a value parameter named `key`, its value becomes the component's stable
 * sibling identity (so hook state survives reorders); otherwise siblings fall back to positional identity.
 */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.BINARY)
annotation class UiComponent

/**
 * Pushes a component frame for a [UiComponent]-annotated function. **Compiler-generated — not for manual
 * use.** A no-op for owner-less `ui {}` trees, which keeps it balanced with [leaveComponent].
 */
fun UiScope.enterComponent(name: String, key: Any? = null) {
    hookOwner?.hookRuntime()?.enterComponentInstance(name, key)
}

/** Pops the component frame pushed by [enterComponent]. **Compiler-generated — not for manual use.** */
fun UiScope.leaveComponent() {
    hookOwner?.hookRuntime()?.leaveComponentInstance()
}
