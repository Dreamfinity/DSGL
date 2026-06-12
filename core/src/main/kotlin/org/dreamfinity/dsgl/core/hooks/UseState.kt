package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.dsl.UiScope
import kotlin.ExperimentalStdlibApi
import kotlin.reflect.KProperty
import kotlin.reflect.typeOf

internal class HookStateCell<T>(
    initial: T,
    private val onChange: () -> Unit,
) {
    private var stored: T = initial

    fun read(): T = stored

    fun write(next: T) {
        if (next != stored) {
            stored = next
            onChange()
        }
    }
}

class StateHookDelegate<T>
    @PublishedApi
    internal constructor(
        private val owner: HookOwner,
        private val initial: T,
        private val signature: HookSignature,
    ) {
        private val runtime = owner.hookRuntime()
        private val bindingToken = runtime.registerStorageBackedHookCandidate("useState")
        private var boundCell: HookStateCell<T>? = null

        operator fun provideDelegate(thisRef: Any?, property: KProperty<*>): StateHookDelegate<T> {
            runtime.markStorageBackedHookBound(bindingToken)
            val resolved =
                runtime.resolveNamedTypedEntry(
                    kind = HookEntryKind.State,
                    delegateName = property.name,
                    signature = signature,
                    expectedRawType = HookStateCell::class.java,
                ) {
                    HookStateCell(initial) {
                        owner.onHookStateChanged()
                    }
                }
            boundCell = resolved.value
            return this
        }

        operator fun getValue(thisRef: Any?, property: KProperty<*>): T = requireBoundCell().read()

        operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            requireBoundCell().write(value)
        }

        private fun requireBoundCell(): HookStateCell<T> {
            val resolved = boundCell
            if (resolved != null) {
                return resolved
            }
            runtime.failStorageBackedHookWithoutDelegate("useState")
        }
    }

@OptIn(ExperimentalStdlibApi::class)
inline fun <reified T> UiScope.useState(initial: T): StateHookDelegate<T> =
    createStateHookDelegate(owner = requireHookOwner(), initial = initial)

@PublishedApi
@OptIn(ExperimentalStdlibApi::class)
internal inline fun <reified T> HookOwner.useState(initial: T): StateHookDelegate<T> =
    createStateHookDelegate(owner = this, initial = initial)

@PublishedApi
@OptIn(ExperimentalStdlibApi::class)
internal inline fun <reified T> createStateHookDelegate(owner: HookOwner, initial: T): StateHookDelegate<T> =
    StateHookDelegate(
        owner = owner,
        initial = initial,
        signature = HookSignatures.state(typeOf<T>()),
    )
