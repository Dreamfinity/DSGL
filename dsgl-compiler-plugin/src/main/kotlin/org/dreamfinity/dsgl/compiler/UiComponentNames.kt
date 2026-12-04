package org.dreamfinity.dsgl.compiler

import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

// Names of the `:core` DSL declarations the transform reads and calls. They must stay in sync with
// `core/src/main/kotlin/org/dreamfinity/dsgl/core/dsl/UiComponent.kt` and `ComponentProps.kt`.
internal val DSL_PACKAGE = FqName("org.dreamfinity.dsgl.core.dsl")
internal val UI_SCOPE_FQ_NAME = FqName("org.dreamfinity.dsgl.core.dsl.UiScope")
internal val UI_COMPONENT_FQ_NAME = FqName("org.dreamfinity.dsgl.core.dsl.UiComponent")
internal val COMPONENT_PROPS_CLASS_ID = ClassId(DSL_PACKAGE, Name.identifier("ComponentProps"))
internal val ENTER_NAME = Name.identifier("enterComponent")
internal val LEAVE_NAME = Name.identifier("leaveComponent")
internal val KEY_PROPERTY_NAME = Name.identifier("key")
internal const val ENTER_REGULAR_PARAMETERS = 2
