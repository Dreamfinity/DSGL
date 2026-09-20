package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.style.StyleProperty
import org.dreamfinity.dsgl.core.style.StyleSourceKind

internal class StyleRowEntry(
    val key: String,
    val value: String,
    val kind: StyleSourceKind,
    val property: StyleProperty,
    /**
     * The sentinel [value] was resolved from, when the row shows a resolved value rather than the literal itself.
     * Null for the ordinary case where [value] is the literal.
     */
    val resolvedFrom: String? = null,
)
