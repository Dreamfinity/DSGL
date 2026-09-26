package org.dreamfinity.dsgl.core.hooks

/**
 * The text that names a keyed hook's slot: [key]'s `toString()`, so any value can be a key and keys with equal text -
 * `1` and `"1"` - share a slot.
 *
 * Refused, as a [HookUsageException]:
 * - a key whose class keeps [Any.toString]'s identity text (`Foo@1b6d3586`): that text is the instance, not its value,
 *   so a key built anew on each render would move the hook to a fresh slot every time. The check covers the key's own
 *   class only: objects inside a key (a `Pair`, a list, a data class's properties) must have stable text too. The
 *   answer is cached per class for the JVM's life, so a hot swap that adds or removes a `toString` needs a restart;
 * - blank text, and text with leading or trailing whitespace, which trimming would alias onto another key.
 *
 * Unlike component path segments, the text may contain `.`: a hook path compares its segments, and joins them with
 * dots only for display.
 */
internal fun hookKeyText(key: Any): String {
    val text = key.toString()
    val problem =
        when {
            keepsIdentityToString.get(key.javaClass) -> {
                "hook key of class '${key.javaClass.name}' has no toString() of its own, so its text is its " +
                    "identity, not its value; use a String, a number, an enum, a data class or a data object, or " +
                    "override toString()."
            }
            text.isBlank() -> "hook key cannot be blank."
            // Trimming would alias "x" and "x " onto one slot; keys often come from data, so refuse instead.
            text.trim() != text -> "hook key '$text' cannot start or end with whitespace."
            else -> return text
        }
    throw HookUsageException(problem)
}

private val keepsIdentityToString: ClassValue<Boolean> =
    object : ClassValue<Boolean>() {
        override fun computeValue(type: Class<*>): Boolean =
            type.getMethod("toString").declaringClass == Any::class.java
    }
