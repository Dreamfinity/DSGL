package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.style.StyleProperty
import org.dreamfinity.dsgl.core.style.StyleSourceKind

internal class StyleRowEntry(
    val key: String,
    val value: String,
    val kind: StyleSourceKind,
    val property: StyleProperty,
)
