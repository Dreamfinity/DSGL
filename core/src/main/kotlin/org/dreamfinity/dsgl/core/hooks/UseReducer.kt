package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.dsl.UiScope
import kotlin.reflect.KClass

fun <S, A> UiScope.useReducer(initialState: S, reducer: (S, A) -> S): Pair<S, (A) -> Unit> =
    requireHookOwner().useReducer(initialState = initialState, reducer = reducer)

/**
 * [useReducer] in a slot named by [key] rather than by call order, so a reducer called conditionally before it cannot
 * shift it onto another reducer's state. The rules of the keyed `useEffect` apply: [key] is non-blank, free of dots and
 * unique among the component's keyed reducers, and a reducer the component stops calling loses its state at the next
 * commit.
 */
fun <S, A> UiScope.useReducer(initialState: S, key: String, reducer: (S, A) -> S): Pair<S, (A) -> Unit> =
    requireHookOwner().useReducer(initialState = initialState, reducer = reducer, key = key)

internal fun <S, A> HookOwner.useReducer(initialState: S, reducer: (S, A) -> S): Pair<S, (A) -> Unit> =
    createReducerHookPair(
        owner = this,
        initialState = initialState,
        reducer = reducer,
    )

internal fun <S, A> HookOwner.useReducer(initialState: S, key: String, reducer: (S, A) -> S): Pair<S, (A) -> Unit> =
    createReducerHookPair(
        owner = this,
        initialState = initialState,
        reducer = reducer,
        key = key,
    )

internal fun <S, A> createReducerHookPair(
    owner: HookOwner,
    initialState: S,
    reducer: (S, A) -> S,
    key: String? = null,
): Pair<S, (A) -> Unit> {
    val runtime = owner.hookRuntime()
    val signature =
        HookSignatures.reducer(
            stateClass = reducerStateClassOf(initialState),
            initialWasNull = initialState == null,
        )
    val initializer = {
        HookStateCell(initialState) {
            owner.onHookStateChanged()
        }
    }
    val resolved =
        if (key == null) {
            runtime.resolveUnnamedTypedEntry(
                kind = HookEntryKind.Reducer,
                hookName = "useReducer",
                signature = signature,
                expectedRawType = HookStateCell::class.java,
                initializer = initializer,
            )
        } else {
            runtime.resolveNamedTypedEntry(
                kind = HookEntryKind.Reducer,
                delegateName = runtime.keyedHookName("useReducer", key),
                signature = signature,
                expectedRawType = HookStateCell::class.java,
                initializer = initializer,
            )
        }
    val stateCell = resolved.value
    val dispatch: (A) -> Unit = { action ->
        stateCell.write(reducer(stateCell.read(), action))
    }
    return stateCell.read() to dispatch
}

private fun reducerStateClassOf(value: Any?): KClass<*>? = value?.let { current -> current::class }
