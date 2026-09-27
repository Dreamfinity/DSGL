package org.dreamfinity.dsgl.core.hooks

import org.dreamfinity.dsgl.core.DsglWindow
import java.util.ArrayDeque
import kotlin.reflect.KClass
import kotlin.reflect.KType

internal enum class HookEntryKind {
    Ref,
    State,
    Reducer,
    Memo,
    Effect,
    CustomScope,
    Custom,
}

enum class HookRenderSessionMode {
    Normal,
    HotReload,
}

class HookHotReloadRemountException(
    message: String,
) : RuntimeException(message)

internal class HookUsageException(
    message: String,
) : IllegalStateException(message)

@PublishedApi
internal sealed interface HookSignature {
    fun diagnosticLabel(): String
}

internal data class KindOnlyHookSignature(
    val kind: HookEntryKind,
) : HookSignature {
    override fun diagnosticLabel(): String = "KindOnly($kind)"
}

internal data class StateHookSignature(
    val valueType: KType,
) : HookSignature {
    override fun diagnosticLabel(): String = "State<$valueType>"
}

internal data class RefHookSignature(
    val valueType: KType,
) : HookSignature {
    override fun diagnosticLabel(): String = "Ref<$valueType>"
}

internal data class MemoHookSignature(
    val valueType: KType,
) : HookSignature {
    override fun diagnosticLabel(): String = "Memo<$valueType>"
}

internal data class ReducerHookSignature(
    val stateClass: KClass<*>?,
    val initialWasNull: Boolean,
) : HookSignature {
    override fun diagnosticLabel(): String {
        val classLabel = stateClass?.qualifiedName ?: "unknown"
        val nullabilityLabel = if (initialWasNull) "null-initial" else "non-null-initial"
        return "Reducer<state=$classLabel,$nullabilityLabel>"
    }
}

internal enum class EffectHookRunMode {
    OnDependencyChange,
    EveryCommit,
}

internal data class EffectHookSignature(
    val runMode: EffectHookRunMode,
) : HookSignature {
    override fun diagnosticLabel(): String = "Effect<$runMode>"
}

@PublishedApi
internal object HookSignatures {
    @PublishedApi
    internal fun kindOnly(kind: HookEntryKind): HookSignature = KindOnlyHookSignature(kind)

    @PublishedApi
    internal fun state(valueType: KType): HookSignature = StateHookSignature(valueType)

    @PublishedApi
    internal fun ref(valueType: KType): HookSignature = RefHookSignature(valueType)

    @PublishedApi
    internal fun memo(valueType: KType): HookSignature = MemoHookSignature(valueType)

    @PublishedApi
    internal fun reducer(stateClass: KClass<*>?, initialWasNull: Boolean): HookSignature =
        ReducerHookSignature(
            stateClass = stateClass,
            initialWasNull = initialWasNull,
        )

    @PublishedApi
    internal fun effect(runMode: EffectHookRunMode): HookSignature = EffectHookSignature(runMode)
}

internal data class HookPath(
    val segments: List<String>,
) {
    init {
        require(segments.isNotEmpty()) { "Hook path must contain at least one segment." }
    }

    override fun toString(): String = segments.joinToString(".")
}

internal class OwnerIdentity(
    private val owner: Any,
) {
    override fun equals(other: Any?): Boolean = other is OwnerIdentity && owner === other.owner

    override fun hashCode(): Int = System.identityHashCode(owner)
}

internal sealed interface ComponentDiscriminator {
    fun debugLabel(): String
}

private data class ExplicitKeyDiscriminator(
    val key: Any,
) : ComponentDiscriminator {
    override fun debugLabel(): String = "key=$key"
}

private data class PositionalIndexDiscriminator(
    val index: Int,
) : ComponentDiscriminator {
    override fun debugLabel(): String = "#$index"
}

internal data class ComponentIdentitySegment(
    val name: String,
    private val discriminator: ComponentDiscriminator,
) {
    fun debugLabel(): String = "$name[${discriminator.debugLabel()}]"
}

internal data class ComponentInstanceId(
    private val ownerIdentity: OwnerIdentity,
    val segments: List<ComponentIdentitySegment>,
) {
    companion object {
        fun root(owner: Any): ComponentInstanceId =
            ComponentInstanceId(
                ownerIdentity = OwnerIdentity(owner),
                segments = emptyList(),
            )
    }

    fun child(name: String, explicitKey: Any?, positionalIndex: Int): ComponentInstanceId {
        val discriminator =
            if (explicitKey != null) {
                ExplicitKeyDiscriminator(explicitKey)
            } else {
                PositionalIndexDiscriminator(positionalIndex)
            }
        return ComponentInstanceId(
            ownerIdentity = ownerIdentity,
            segments = segments + ComponentIdentitySegment(name, discriminator),
        )
    }

    fun isSameOrDescendantOf(ancestor: ComponentInstanceId): Boolean {
        if (ownerIdentity != ancestor.ownerIdentity) {
            return false
        }
        if (segments.size < ancestor.segments.size) {
            return false
        }
        return segments.subList(0, ancestor.segments.size) == ancestor.segments
    }

    fun debugPath(): String {
        if (segments.isEmpty()) return "root"
        return segments.joinToString(".") { segment -> segment.debugLabel() }
    }
}

internal data class HookEntry(
    val kind: HookEntryKind,
    val signature: HookSignature,
    var value: Any?,
    val synthetic: Boolean,
    val createdRenderEpoch: Long,
) {
    var lastVisitedRenderEpoch: Long = createdRenderEpoch
}

internal data class ResolvedHookEntry(
    val path: HookPath,
    val entry: HookEntry,
    val created: Boolean,
    val synthetic: Boolean,
)

internal data class ResolvedTypedHookEntry<T : Any>(
    val path: HookPath,
    val value: T,
    val created: Boolean,
    val synthetic: Boolean,
)

private data class SyntheticCounterKey(
    val scopeSegments: List<String>,
    val hookName: String,
)

private enum class HookCompatibilityMismatchReason {
    Kind,
    Signature,
}

private data class HookCompatibilityMismatch(
    val componentId: ComponentInstanceId,
    val path: HookPath,
    val existingKind: HookEntryKind,
    val requestedKind: HookEntryKind,
    val existingSignature: HookSignature,
    val requestedSignature: HookSignature,
    val reason: HookCompatibilityMismatchReason,
) {
    fun runtimeErrorMessage(): String {
        val guidance = "Use distinct delegated property names/scopes for semantically different hooks."
        return when (reason) {
            HookCompatibilityMismatchReason.Kind -> {
                "Hook kind mismatch at path '$path' in component '${componentId.debugPath()}': " +
                    "existing=$existingKind (${existingSignature.diagnosticLabel()}), " +
                    "requested=$requestedKind (${requestedSignature.diagnosticLabel()}). $guidance"
            }

            HookCompatibilityMismatchReason.Signature -> {
                "Hook signature mismatch at path '$path' in component '${componentId.debugPath()}': " +
                    "existing=${existingSignature.diagnosticLabel()}, " +
                    "requested=${requestedSignature.diagnosticLabel()}. $guidance"
            }
        }
    }

    fun hotReloadWarningMessage(): String =
        "[DSGL][Hooks] Hot-reload remount/reset for component '${componentId.debugPath()}' due to " +
            "incompatible hook at path '$path': " +
            "previous=${existingSignature.diagnosticLabel()} ($existingKind), " +
            "next=${requestedSignature.diagnosticLabel()} ($requestedKind). " +
            "Local hook state for this component subtree was reset. " +
            "Use distinct delegated property names/scopes for semantically different hooks."
}

private class HookCompatibilityMismatchException(
    val mismatch: HookCompatibilityMismatch,
) : RuntimeException()

internal class ComponentHookContext(
    val componentId: ComponentInstanceId,
    /** The render that created this context; a discarded render drops the contexts it created. */
    val createdRenderEpoch: Long = -1L,
) {
    private val entriesByPath: MutableMap<HookPath, HookEntry> = linkedMapOf()
    private val claimedPathsThisRender: MutableSet<HookPath> = linkedSetOf()
    private val syntheticCounterByScope: MutableMap<SyntheticCounterKey, Int> = linkedMapOf()

    var lastVisitedRenderEpoch: Long = -1L
        private set

    /**
     * Position of this component in the current render's depth-first entry sequence. Component contexts are stored in
     * a map keyed by identity, whose iteration order is first-creation order and therefore says nothing about where a
     * component sits today - so devtools sorts on this to show the live tree instead. Paired with
     * [lastVisitedRenderEpoch] because a context the latest render did not visit keeps an older render's stamps until
     * a commit evicts it - after a hot-reload remount abort, for example.
     */
    var lastEntryOrder: Int = -1
        private set

    // The stamps a render overwrote, put back if that render is discarded.
    private var previousVisitedRenderEpoch: Long = -1L
    private var previousEntryOrder: Int = -1

    var renderCount: Long = 0L
        private set

    /** Devtools only - how the frame entering this context was opened; never part of the component's identity. */
    var inferred: Boolean = false
        private set

    /** Devtools only - the frame belongs to DSGL's own hooks rather than to the application. */
    var framework: Boolean = false
        private set

    fun beginRender(
        renderEpoch: Long,
        entryOrder: Int,
        inferred: Boolean = false,
        framework: Boolean = false,
    ) {
        previousVisitedRenderEpoch = lastVisitedRenderEpoch
        previousEntryOrder = lastEntryOrder
        lastVisitedRenderEpoch = renderEpoch
        lastEntryOrder = entryOrder
        this.inferred = inferred
        this.framework = framework
        renderCount += 1L
        claimedPathsThisRender.clear()
        syntheticCounterByScope.clear()
    }

    fun inspectionEntries(): List<Pair<HookPath, HookEntry>> = entriesByPath.entries.map { it.key to it.value }

    fun resolveNamedEntry(
        scopeSegments: List<String>,
        delegateName: String,
        kind: HookEntryKind,
        signature: HookSignature,
        renderEpoch: Long,
        initializer: () -> Any?,
    ): ResolvedHookEntry {
        val path = HookPath(scopeSegments + delegateName)
        return resolvePath(
            path = path,
            kind = kind,
            signature = signature,
            synthetic = false,
            renderEpoch = renderEpoch,
            initializer = initializer,
        )
    }

    fun resolveUnnamedEntry(
        scopeSegments: List<String>,
        hookName: String,
        kind: HookEntryKind,
        signature: HookSignature,
        renderEpoch: Long,
        initializer: () -> Any?,
    ): ResolvedHookEntry {
        val counterKey = SyntheticCounterKey(scopeSegments = scopeSegments, hookName = hookName)
        val index = syntheticCounterByScope[counterKey] ?: 0
        syntheticCounterByScope[counterKey] = index + 1
        val syntheticSegment = "$hookName#$index"
        val path = HookPath(scopeSegments + syntheticSegment)
        return resolvePath(
            path = path,
            kind = kind,
            signature = signature,
            synthetic = true,
            renderEpoch = renderEpoch,
            initializer = initializer,
        )
    }

    /** Undoes what a discarded render did to this context: its visit stamps and the entries it created. */
    fun rollBackRender(renderEpoch: Long) {
        entriesByPath.values.removeAll { entry -> entry.createdRenderEpoch == renderEpoch }
        if (lastVisitedRenderEpoch == renderEpoch) {
            lastVisitedRenderEpoch = previousVisitedRenderEpoch
            lastEntryOrder = previousEntryOrder
        }
    }

    fun cleanupUnvisitedEntries(renderEpoch: Long) {
        val iterator = entriesByPath.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value.lastVisitedRenderEpoch != renderEpoch) {
                iterator.remove()
            }
        }
    }

    fun entryCount(): Int = entriesByPath.size

    @Suppress("ThrowsCount")
    private fun resolvePath(
        path: HookPath,
        kind: HookEntryKind,
        signature: HookSignature,
        synthetic: Boolean,
        renderEpoch: Long,
        initializer: () -> Any?,
    ): ResolvedHookEntry {
        if (!claimedPathsThisRender.add(path)) {
            if (synthetic) {
                throw HookUsageException(
                    "Synthetic hook key collision at path '$path' in component '${componentId.debugPath()}'.",
                )
            }
            throw HookUsageException(
                "Duplicate hook path '$path' in component '${componentId.debugPath()}'.",
            )
        }

        val existing = entriesByPath[path]
        if (existing != null) {
            if (existing.synthetic != synthetic) {
                throw HookUsageException(
                    "Synthetic hook key collision at path '$path' in component '${componentId.debugPath()}'.",
                )
            }
            if (existing.kind != kind) {
                throw HookCompatibilityMismatchException(
                    HookCompatibilityMismatch(
                        componentId = componentId,
                        path = path,
                        existingKind = existing.kind,
                        requestedKind = kind,
                        existingSignature = existing.signature,
                        requestedSignature = signature,
                        reason = HookCompatibilityMismatchReason.Kind,
                    ),
                )
            }
            if (existing.signature != signature) {
                throw HookCompatibilityMismatchException(
                    HookCompatibilityMismatch(
                        componentId = componentId,
                        path = path,
                        existingKind = existing.kind,
                        requestedKind = kind,
                        existingSignature = existing.signature,
                        requestedSignature = signature,
                        reason = HookCompatibilityMismatchReason.Signature,
                    ),
                )
            }
            existing.lastVisitedRenderEpoch = renderEpoch
            return ResolvedHookEntry(path = path, entry = existing, created = false, synthetic = synthetic)
        }

        val created =
            HookEntry(
                kind = kind,
                signature = signature,
                value = initializer(),
                synthetic = synthetic,
                createdRenderEpoch = renderEpoch,
            )
        created.lastVisitedRenderEpoch = renderEpoch
        entriesByPath[path] = created
        return ResolvedHookEntry(path = path, entry = created, created = true, synthetic = synthetic)
    }
}

internal class ComponentHookRuntime {
    internal data class StorageHookBindingToken(
        val hookName: String,
        val renderEpoch: Long,
        var bound: Boolean = false,
    )

    private enum class ComponentFrameOrigin {
        Root,
        Explicit,
        Inferred,
    }

    private data class InferredComponentDescriptor(
        val ownerClassName: String,
        val methodName: String,
        val componentName: String,
    )

    private data class HookCallSite(
        val className: String,
        val methodName: String,
        val lineNumber: Int,
    )

    private data class InferenceSnapshot(
        val descriptors: List<InferredComponentDescriptor>,
        val leafCallSite: HookCallSite?,
    )

    private data class ComponentFrame(
        val componentId: ComponentInstanceId,
        var context: ComponentHookContext,
        val scopeSegments: ArrayDeque<String> = ArrayDeque(),
        val positionalChildCounters: MutableMap<String, Int> = linkedMapOf(),
        val origin: ComponentFrameOrigin,
        val inferredDescriptor: InferredComponentDescriptor? = null,
        val seenHookCallSitesThisRender: MutableSet<HookCallSite> = linkedSetOf(),
    )

    private data class EffectRegistrationKey(
        val componentId: ComponentInstanceId,
        val path: HookPath,
    )

    private data class EffectRenderRegistration(
        val componentId: ComponentInstanceId,
        val path: HookPath,
        val runMode: EffectHookRunMode,
        val deps: List<Any?>,
        val effect: (registerCleanup: (() -> Unit) -> Unit) -> Unit,
    )

    private data class CommittedEffectState(
        val runMode: EffectHookRunMode,
        val deps: List<Any?>,
        val cleanup: (() -> Unit)?,
    )

    private data class PendingEffectCommitBatch(
        val renderEpoch: Long,
        val visitedComponents: Set<ComponentInstanceId>,
        val registrationsInOrder: List<EffectRenderRegistration>,
    )

    private data class ComponentDisplay(
        val path: String,
        val parentPath: String?,
        val label: String,
        val depth: Int,
    )

    private val contextsByComponent: MutableMap<ComponentInstanceId, ComponentHookContext> = linkedMapOf()
    private val enteredComponentIdsThisRender: MutableSet<ComponentInstanceId> = linkedSetOf()

    // Depth-first entry counter for the current render, stamped onto each context so devtools can order siblings by
    // where they sit now rather than by when they were first created.
    private var componentEntryCounterThisRender: Int = 0
    private val componentStack: ArrayDeque<ComponentFrame> = ArrayDeque()

    // Sibling key supplied by `UiScope.key {}`: applies to bridge-opened component frames that are direct children of
    // the frame that was current when the block started. Explicit `withComponentInstance` and library frames never
    // read it.
    private var pendingComponentKey: Any? = null
    private var pendingComponentKeyDepth: Int = -1

    // Inferred frames lifted off the stack while a library frame is open, one entry per open library frame, restored
    // as the same objects when it closes. See [enterLibraryComponentInstance].
    private val liftedInferredFrames: ArrayDeque<List<ComponentFrame>> = ArrayDeque()
    private val pendingStorageHookBindings: MutableList<StorageHookBindingToken> = arrayListOf()
    private val renderEffectRegistrations: MutableMap<EffectRegistrationKey, EffectRenderRegistration> = linkedMapOf()

    @Suppress("ktlint:standard:max-line-length", "ktlint:standard:property-wrapping", "MaxLineLength")
    private val committedEffectsByComponent: MutableMap<ComponentInstanceId, MutableMap<HookPath, CommittedEffectState>> =
        linkedMapOf()
    private var pendingEffectCommitBatch: PendingEffectCommitBatch? = null

    private var renderEpoch: Long = 0L
    private var renderActive: Boolean = false
    private var renderSessionMode: HookRenderSessionMode = HookRenderSessionMode.Normal

    // Set by a hot-reload render and cleared by the next commit. A hot-reload render the host discards may not have
    // reached every component whose hook signatures changed, and the renders after it run in normal mode - so they
    // keep remounting on a mismatch, as a hot-reload render would, until one is committed.
    private var hotReloadCommitPending: Boolean = false
    private var renderAbortedByHotReloadRemount: Boolean = false
    private val windowSubclassCacheByClassName: MutableMap<String, Boolean> = linkedMapOf()
    private var currentInferenceLeafCallSite: HookCallSite? = null

    private var profilingEnabled: Boolean = false
    private var renderPhaseStartNanos: Long = 0L
    private var lastRenderPhaseDurationNanos: Long = 0L

    fun setProfilingEnabled(enabled: Boolean) {
        profilingEnabled = enabled
    }

    fun beginRender(owner: Any, sessionMode: HookRenderSessionMode = HookRenderSessionMode.Normal) {
        ensureNotActiveRender()
        // A host is meant to commit or discard every render. One that did neither still gets that render's state
        // cleanup here - as it always did at the end of the render - so hook state cannot grow without bound.
        pendingEffectCommitBatch?.let { unresolved -> dropStateNotVisitedIn(unresolved.renderEpoch) }
        pendingEffectCommitBatch = null
        renderActive = true
        renderSessionMode = sessionMode
        if (sessionMode == HookRenderSessionMode.HotReload) {
            hotReloadCommitPending = true
        }
        renderAbortedByHotReloadRemount = false
        renderEpoch += 1L
        if (profilingEnabled) {
            renderPhaseStartNanos = System.nanoTime()
        }
        enteredComponentIdsThisRender.clear()
        componentStack.clear()
        pendingComponentKey = null
        pendingComponentKeyDepth = -1
        liftedInferredFrames.clear()
        pendingStorageHookBindings.clear()
        renderEffectRegistrations.clear()
        componentEntryCounterThisRender = 0

        val rootId = ComponentInstanceId.root(owner)
        val rootContext = contextsByComponent.getOrPut(rootId) { ComponentHookContext(rootId, renderEpoch) }
        rootContext.beginRender(renderEpoch, componentEntryCounterThisRender++)
        enteredComponentIdsThisRender.add(rootId)
        componentStack.addLast(
            ComponentFrame(
                componentId = rootId,
                context = rootContext,
                origin = ComponentFrameOrigin.Root,
            ),
        )
    }

    fun endRender() {
        ensureActiveRender()
        if (renderAbortedByHotReloadRemount) {
            clearRenderSessionStateOnly()
            return
        }

        unwindInferredFramesForRenderEnd()

        val unboundStorageHook =
            pendingStorageHookBindings.firstOrNull { token ->
                token.renderEpoch == renderEpoch && !token.bound
            }
        if (unboundStorageHook != null) {
            failStorageBackedHookWithoutDelegate(unboundStorageHook.hookName)
        }
        val current = componentStack.lastOrNull()
        if (componentStack.size != 1 || current == null) {
            throw HookUsageException(
                "Invalid nested component scope behavior: render ended with unbalanced component scopes.",
            )
        }
        if (current.scopeSegments.isNotEmpty()) {
            throw HookUsageException(
                "Invalid nested hook scope behavior: render ended with unclosed custom hook scope " +
                    "'${current.scopeSegments.last()}'.",
            )
        }

        // State the render did not reach is dropped when the render is committed - or, if the host neither commits nor
        // discards it, at the next beginRender. A render the host discards drops none of it: the components it did
        // not reach keep their state. See [commitPostRenderEffects] and [discardPostRenderEffects].
        pendingEffectCommitBatch =
            PendingEffectCommitBatch(
                renderEpoch = renderEpoch,
                visitedComponents = enteredComponentIdsThisRender.toSet(),
                registrationsInOrder = renderEffectRegistrations.values.toList(),
            )

        if (profilingEnabled) {
            lastRenderPhaseDurationNanos = System.nanoTime() - renderPhaseStartNanos
        }

        clearRenderSessionStateOnly()
    }

    fun registerEffectOnDependencyChange(
        deps: List<Any?>,
        key: Any? = null,
        effect: (registerCleanup: (() -> Unit) -> Unit) -> Unit,
    ) {
        registerEffectInvocation(
            runMode = EffectHookRunMode.OnDependencyChange,
            deps = deps,
            key = key,
            effect = effect,
        )
    }

    fun registerEffectEveryCommit(key: Any? = null, effect: (registerCleanup: (() -> Unit) -> Unit) -> Unit) {
        registerEffectInvocation(
            runMode = EffectHookRunMode.EveryCommit,
            deps = emptyList(),
            key = key,
            effect = effect,
        )
    }

    /**
     * The slot name of an unnamed hook called with a key: `useEffect[poll]`, named by the key's text ([hookKeyText]).
     * It resolves on the named path, so it keeps its slot whatever is called before it, and cannot meet a delegated
     * hook's name, which is a Kotlin identifier.
     */
    fun keyedHookName(hookName: String, key: Any): String = "$hookName[${hookKeyText(key)}]"

    /**
     * Commits the last render: drops the hook state it did not reach - components it did not render, and hooks a
     * rendered component no longer calls - then runs its effects, cleaning up those of the components it dropped.
     */
    fun commitPostRenderEffects() {
        ensureNotActiveRender()
        val pending = pendingEffectCommitBatch ?: return
        pendingEffectCommitBatch = null
        hotReloadCommitPending = false
        dropStateNotVisitedIn(pending.renderEpoch)
        applyEffectCommitBatch(pending)
    }

    /**
     * Discards the last render: its effects do not run, the hook state it did not reach is kept, and what it created -
     * components and hooks that did not exist before it - is dropped again. Values it wrote into existing state stay.
     */
    fun discardPostRenderEffects() {
        ensureNotActiveRender()
        val discarded = pendingEffectCommitBatch ?: return
        pendingEffectCommitBatch = null
        val iterator = contextsByComponent.values.iterator()
        while (iterator.hasNext()) {
            val context = iterator.next()
            if (context.createdRenderEpoch == discarded.renderEpoch) {
                iterator.remove()
            } else {
                context.rollBackRender(discarded.renderEpoch)
            }
        }
    }

    private fun dropStateNotVisitedIn(epoch: Long) {
        contextsByComponent.values.forEach { context ->
            if (context.lastVisitedRenderEpoch == epoch) {
                context.cleanupUnvisitedEntries(epoch)
            }
        }
        val iterator = contextsByComponent.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator
                    .next()
                    .value.lastVisitedRenderEpoch != epoch
            ) {
                iterator.remove()
            }
        }
    }

    fun disposeAll() {
        if (renderActive) {
            throw HookUsageException("Cannot dispose hook runtime during an active render session.")
        }
        pendingEffectCommitBatch = null
        hotReloadCommitPending = false
        runCommittedEffectCleanupForSubtree(
            root = null,
            reason = "component runtime disposal",
        )
        committedEffectsByComponent.clear()
        contextsByComponent.clear()
        enteredComponentIdsThisRender.clear()
        componentStack.clear()
        liftedInferredFrames.clear()
        pendingStorageHookBindings.clear()
        renderEffectRegistrations.clear()
    }

    /** Opens an explicit component frame; [framework] marks one opened by DSGL's own hooks, for devtools only. */
    fun enterComponentInstance(componentName: String, key: Any? = null, framework: Boolean = false) {
        val parent = currentFrame()
        val normalizedName = validateSegment(componentName, "component name")
        pushComponentFrame(
            parent = parent,
            componentName = normalizedName,
            key = key,
            origin = ComponentFrameOrigin.Explicit,
            inferredDescriptor = null,
            framework = framework,
        )
    }

    @Suppress("ThrowsCount")
    fun leaveComponentInstance() {
        ensureActiveRender()
        if (componentStack.size <= 1) {
            throw HookUsageException("Cannot leave root component hook scope.")
        }
        val frame = componentStack.last()
        if (frame.origin != ComponentFrameOrigin.Explicit) {
            throw HookUsageException(
                "Cannot leave inferred/root component hook scope with explicit leave call.",
            )
        }
        if (frame.scopeSegments.isNotEmpty()) {
            throw HookUsageException(
                "Invalid nested hook scope behavior: component '${frame.componentId.debugPath()}' " +
                    "ended with unclosed custom hook scope '${frame.scopeSegments.last()}'.",
            )
        }
        componentStack.removeLast()
    }

    /**
     * Runs [block] in an explicit frame parented at the current frame, an inferred one included. DSGL's own frames use
     * [withLibraryComponentInstance] instead, so their identity does not depend on code that ran before them.
     */
    inline fun <T> withComponentInstance(
        componentName: String,
        key: Any? = null,
        framework: Boolean = false,
        block: () -> T,
    ): T {
        enterComponentInstance(componentName = componentName, key = key, framework = framework)
        return try {
            block()
        } finally {
            leaveComponentInstance()
        }
    }

    /**
     * Runs [block] with [key] as the pending sibling key for every component frame the generated `enterComponent`
     * bridge opens directly inside it (nested frames stay positional). Scoped: a nested call overrides the key for its
     * own block and the outer key is restored afterwards; nothing leaks past the block.
     */
    fun <T> withPendingComponentKey(key: Any, block: () -> T): T {
        ensureActiveRender()
        discardStaleInferredFrames()
        val previousKey = pendingComponentKey
        val previousDepth = pendingComponentKeyDepth
        pendingComponentKey = key
        pendingComponentKeyDepth = componentStack.size
        return try {
            block()
        } finally {
            pendingComponentKey = previousKey
            pendingComponentKeyDepth = previousDepth
        }
    }

    /**
     * Entry point of the compiler-generated `enterComponent` bridge. Unlike [enterComponentInstance] it first
     * discards stale inferred frames (see [discardStaleInferredFrames]) and lets [key] fall back to the pending
     * `key {}` block key for frames opened at the block's own depth.
     */
    fun enterGeneratedComponentInstance(componentName: String, key: Any?) {
        discardStaleInferredFrames()
        enterComponentInstance(componentName, key ?: pendingComponentKeyForNextFrame())
    }

    /**
     * Opens a component frame for DSGL's own code - modals and the drag-and-drop hooks - parented at the nearest real
     * component - the deepest explicit or root frame - instead of at whatever inferred frames are on the stack.
     *
     * Inferred frames are pushed lazily, only when a hook resolves, so parenting under one would make this frame's
     * identity - and the hook state under it - depend on whether code that ran just before happened to call a hook.
     * The inferred frames above the base are lifted off for the frame's lifetime and put back, as the same objects,
     * by [leaveLibraryComponentInstance], so the caller's own inferred identity is untouched.
     *
     * A null [key] makes the frame positional among the base's same-named children; a pending `key {}` never applies.
     * A frame that cannot open - a duplicate identity, an invalid name - leaves the stack as it found it.
     */
    fun enterLibraryComponentInstance(componentName: String, key: Any?, framework: Boolean = false) {
        ensureActiveRender()
        val baseIndex = findDeepestNonInferredFrameIndex()
        val lifted = ArrayList<ComponentFrame>(componentStack.size - baseIndex - 1)
        while (componentStack.size > baseIndex + 1) {
            lifted.add(0, componentStack.removeLast())
        }
        liftedInferredFrames.addLast(lifted)
        var entered = false
        try {
            enterComponentInstance(componentName, key, framework)
            entered = true
        } finally {
            if (!entered) {
                liftedInferredFrames.removeLast()
                componentStack.addAll(lifted)
            }
        }
    }

    /** Runs [block] in a frame opened by [enterLibraryComponentInstance], and closes it however [block] ends. */
    inline fun <T> withLibraryComponentInstance(
        componentName: String,
        key: Any? = null,
        framework: Boolean = false,
        block: () -> T,
    ): T {
        enterLibraryComponentInstance(componentName, key, framework)
        return try {
            block()
        } finally {
            leaveLibraryComponentInstance()
        }
    }

    /** Closes the frame opened by [enterLibraryComponentInstance] and puts back the inferred frames it lifted. */
    fun leaveLibraryComponentInstance() {
        leaveComponentInstance()
        val lifted =
            liftedInferredFrames.pollLast()
                ?: throw HookUsageException("Cannot leave a library component frame that was never entered.")
        componentStack.addAll(lifted)
    }

    private fun pendingComponentKeyForNextFrame(): Any? =
        if (componentStack.size == pendingComponentKeyDepth) pendingComponentKey else null

    fun enterCustomHookScope(delegateName: String) {
        val frame = currentFrameForHookResolution()
        val normalizedName = validateSegment(delegateName, "custom hook delegated property")
        frame.context.resolveNamedEntry(
            scopeSegments = frame.scopeSegments.toList(),
            delegateName = normalizedName,
            kind = HookEntryKind.CustomScope,
            signature = HookSignatures.kindOnly(HookEntryKind.CustomScope),
            renderEpoch = renderEpoch,
        ) { Unit }
        recordInferredHookCallSite(frame)
        frame.scopeSegments.addLast(normalizedName)
    }

    fun leaveCustomHookScope() {
        val frame = currentFrame()
        if (frame.scopeSegments.isEmpty()) {
            throw HookUsageException(
                "Invalid nested hook scope behavior: no active custom hook scope to leave.",
            )
        }
        frame.scopeSegments.removeLast()
    }

    inline fun <T> withCustomHookScope(delegateName: String, block: () -> T): T {
        enterCustomHookScope(delegateName)
        return try {
            block()
        } finally {
            leaveCustomHookScope()
        }
    }

    fun resolveNamedEntry(kind: HookEntryKind, delegateName: String, initializer: () -> Any?): ResolvedHookEntry {
        val frame = currentFrameForHookResolution()
        val normalizedName = validateSegment(delegateName, "delegated property")
        val signature = HookSignatures.kindOnly(kind)
        return resolveNamedEntryWithSignature(frame, kind, signature, normalizedName, initializer)
    }

    fun resolveUnnamedEntry(kind: HookEntryKind, hookName: String, initializer: () -> Any?): ResolvedHookEntry {
        val frame = currentFrameForHookResolution()
        val normalizedHookName = validateSegment(hookName, "hook name")
        val signature = HookSignatures.kindOnly(kind)
        return resolveUnnamedEntryWithSignature(frame, kind, signature, normalizedHookName, initializer)
    }

    fun <T : Any> resolveNamedTypedEntry(
        kind: HookEntryKind,
        delegateName: String,
        signature: HookSignature,
        expectedRawType: Class<*>,
        initializer: () -> T,
    ): ResolvedTypedHookEntry<T> {
        val frame = currentFrameForHookResolution()
        val normalizedName = validateSegment(delegateName, "delegated property")
        val resolved = resolveNamedEntryWithSignature(frame, kind, signature, normalizedName, initializer)
        return typedEntry(frame, resolved, expectedRawType)
    }

    /**
     * [resolveNamedTypedEntry] for a keyed unnamed hook, on the slot [keyedHookName] names. The key's text is checked by
     * [hookKeyText] instead of as a property name, so it may contain `.`.
     */
    fun <T : Any> resolveKeyedTypedEntry(
        kind: HookEntryKind,
        hookName: String,
        key: Any,
        signature: HookSignature,
        expectedRawType: Class<*>,
        initializer: () -> T,
    ): ResolvedTypedHookEntry<T> {
        val frame = currentFrameForHookResolution()
        val resolved = resolveNamedEntryWithSignature(frame, kind, signature, keyedHookName(hookName, key), initializer)
        return typedEntry(frame, resolved, expectedRawType)
    }

    private fun <T : Any> typedEntry(
        frame: ComponentFrame,
        resolved: ResolvedHookEntry,
        expectedRawType: Class<*>,
    ): ResolvedTypedHookEntry<T> {
        val typedValue: T =
            castResolvedEntryValue(
                value = resolved.entry.value,
                path = resolved.path,
                componentLabel = frame.componentId.debugPath(),
                expectedRawType = expectedRawType,
            )
        return ResolvedTypedHookEntry(
            path = resolved.path,
            value = typedValue,
            created = resolved.created,
            synthetic = resolved.synthetic,
        )
    }

    inline fun <reified T : Any> resolveNamedTypedEntry(
        kind: HookEntryKind,
        delegateName: String,
        signature: HookSignature,
        noinline initializer: () -> T,
    ): ResolvedTypedHookEntry<T> =
        resolveNamedTypedEntry(
            kind = kind,
            delegateName = delegateName,
            signature = signature,
            expectedRawType = T::class.java,
            initializer = initializer,
        )

    fun <T : Any> resolveUnnamedTypedEntry(
        kind: HookEntryKind,
        hookName: String,
        signature: HookSignature,
        expectedRawType: Class<*>,
        initializer: () -> T,
    ): ResolvedTypedHookEntry<T> {
        val frame = currentFrameForHookResolution()
        val normalizedHookName = validateSegment(hookName, "hook name")
        val resolved = resolveUnnamedEntryWithSignature(frame, kind, signature, normalizedHookName, initializer)
        val typedValue: T =
            castResolvedEntryValue(
                value = resolved.entry.value,
                path = resolved.path,
                componentLabel = frame.componentId.debugPath(),
                expectedRawType = expectedRawType,
            )
        return ResolvedTypedHookEntry(
            path = resolved.path,
            value = typedValue,
            created = resolved.created,
            synthetic = resolved.synthetic,
        )
    }

    inline fun <reified T : Any> resolveUnnamedTypedEntry(
        kind: HookEntryKind,
        hookName: String,
        signature: HookSignature,
        noinline initializer: () -> T,
    ): ResolvedTypedHookEntry<T> =
        resolveUnnamedTypedEntry(
            kind = kind,
            hookName = hookName,
            signature = signature,
            expectedRawType = T::class.java,
            initializer = initializer,
        )

    fun failStorageBackedHookWithoutDelegate(hookName: String): Nothing =
        throw HookUsageException(
            "Storage-backed hook '$hookName' must be bound via delegated property syntax (`by $hookName(...)`). " +
                "Direct assignment is not supported.",
        )

    fun registerStorageBackedHookCandidate(hookName: String): StorageHookBindingToken {
        ensureActiveRender()
        val token =
            StorageHookBindingToken(
                hookName = hookName,
                renderEpoch = renderEpoch,
            )
        pendingStorageHookBindings.add(token)
        return token
    }

    fun markStorageBackedHookBound(token: StorageHookBindingToken) {
        ensureActiveRender()
        if (token.renderEpoch != renderEpoch) {
            throw HookUsageException(
                "Storage-backed hook '${token.hookName}' binding token does not belong to current render session.",
            )
        }
        token.bound = true
    }

    fun debugComponentContextCount(): Int = contextsByComponent.size

    fun debugTotalEntryCount(): Int = contextsByComponent.values.sumOf { context -> context.entryCount() }

    /**
     * Snapshot of the component tree for devtools, with siblings in **current render order**.
     *
     * `contextsByComponent` is keyed by identity, so its iteration order is first-creation order: a component that
     * survives a sibling reorder keeps its original slot and the tree stops matching the screen. Sorting by
     * [ComponentHookContext.lastEntryOrder] restores the depth-first order the render actually took, and
     * `orderComponentsDepthFirst` preserves it because it groups children in input order. The epoch is the primary
     * key because contexts are evicted only when a render is committed, so one the latest render did not visit -
     * after a hot-reload remount abort, for example - still carries an older render's stamp. A discarded render puts
     * back the stamps it overwrote, so the tree keeps the order of the tree on screen.
     *
     * Entry order equals DOM order wherever DOM order is defined, and is the only order available for the component
     * frames that emit no DOM at all - the drag-and-drop hooks each open one.
     */
    internal fun inspectComponentTree(): ComponentTreeSnapshot {
        val rootPath = ComponentInstanceId.root(this).debugPath()
        val components =
            contextsByComponent.values
                .sortedWith(compareBy({ it.lastVisitedRenderEpoch }, { it.lastEntryOrder }))
                .map { context ->
                    val display = componentDisplay(context, rootPath)
                    ComponentSnapshot(
                        path = display.path,
                        parentPath = display.parentPath,
                        label = display.label,
                        depth = display.depth,
                        hooks =
                            context.inspectionEntries().map { (hookPath, entry) ->
                                hookCellSnapshot(hookPath.toString(), entry)
                            },
                        instanceId = context.componentId,
                        inferred = context.inferred,
                        framework = context.framework,
                        renderCount = context.renderCount,
                    )
                }
        return buildComponentTreeSnapshot(components)
    }

    internal fun inspectRenderProfile(): RenderProfileSnapshot {
        val rootPath = ComponentInstanceId.root(this).debugPath()
        val stats =
            contextsByComponent.values.map { context ->
                val display = componentDisplay(context, rootPath)
                ComponentRenderStat(
                    path = display.path,
                    label = display.label,
                    depth = display.depth,
                    renderCount = context.renderCount,
                    lastRenderedEpoch = context.lastVisitedRenderEpoch,
                )
            }
        return RenderProfileSnapshot(
            profiling = profilingEnabled,
            currentEpoch = renderEpoch,
            lastRenderDurationNanos = lastRenderPhaseDurationNanos,
            components = orderRenderStatsByCost(stats),
        )
    }

    private fun componentDisplay(context: ComponentHookContext, rootPath: String): ComponentDisplay {
        val segments = context.componentId.segments
        return ComponentDisplay(
            path = context.componentId.debugPath(),
            parentPath =
                when {
                    segments.isEmpty() -> null
                    segments.size == 1 -> rootPath
                    else -> segments.dropLast(1).joinToString(".") { it.debugLabel() }
                },
            label =
                if (segments.isEmpty()) {
                    rootPath
                } else {
                    prettyComponentLabel(segments.last().name, segments.last().debugLabel())
                },
            depth = segments.size,
        )
    }

    private fun resolveNamedEntryWithSignature(
        frame: ComponentFrame,
        kind: HookEntryKind,
        signature: HookSignature,
        delegateName: String,
        initializer: () -> Any?,
    ): ResolvedHookEntry =
        try {
            val resolved =
                frame.context.resolveNamedEntry(
                    scopeSegments = frame.scopeSegments.toList(),
                    delegateName = delegateName,
                    kind = kind,
                    signature = signature,
                    renderEpoch = renderEpoch,
                    initializer = initializer,
                )
            recordInferredHookCallSite(frame)
            resolved
        } catch (mismatch: HookCompatibilityMismatchException) {
            handleCompatibilityMismatch(mismatch.mismatch)
        }

    private fun resolveUnnamedEntryWithSignature(
        frame: ComponentFrame,
        kind: HookEntryKind,
        signature: HookSignature,
        hookName: String,
        initializer: () -> Any?,
    ): ResolvedHookEntry =
        try {
            val resolved =
                frame.context.resolveUnnamedEntry(
                    scopeSegments = frame.scopeSegments.toList(),
                    hookName = hookName,
                    kind = kind,
                    signature = signature,
                    renderEpoch = renderEpoch,
                    initializer = initializer,
                )
            recordInferredHookCallSite(frame)
            resolved
        } catch (mismatch: HookCompatibilityMismatchException) {
            handleCompatibilityMismatch(mismatch.mismatch)
        }

    private fun handleCompatibilityMismatch(mismatch: HookCompatibilityMismatch): Nothing {
        if (renderSessionMode != HookRenderSessionMode.HotReload && !hotReloadCommitPending) {
            throw HookUsageException(mismatch.runtimeErrorMessage())
        }
        resetComponentSubtree(mismatch.componentId)
        renderAbortedByHotReloadRemount = true
        throw HookHotReloadRemountException(mismatch.hotReloadWarningMessage())
    }

    private fun resetComponentSubtree(root: ComponentInstanceId) {
        val idsToRemove =
            contextsByComponent.keys
                .filter { componentId -> componentId.isSameOrDescendantOf(root) }
                .toSet()
        if (idsToRemove.isEmpty()) return
        val iterator = contextsByComponent.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key in idsToRemove) {
                iterator.remove()
            }
        }
        runCommittedEffectCleanupForSubtree(
            root = root,
            reason = "hot-reload remount/reset",
        )
        committedEffectsByComponent.keys
            .filter { componentId -> componentId.isSameOrDescendantOf(root) }
            .toList()
            .forEach { componentId ->
                committedEffectsByComponent.remove(componentId)
            }
    }

    private fun clearRenderSessionStateOnly() {
        enteredComponentIdsThisRender.clear()
        componentStack.clear()
        pendingComponentKey = null
        pendingComponentKeyDepth = -1
        liftedInferredFrames.clear()
        pendingStorageHookBindings.clear()
        renderEffectRegistrations.clear()
        renderActive = false
        renderSessionMode = HookRenderSessionMode.Normal
        renderAbortedByHotReloadRemount = false
    }

    private fun registerEffectInvocation(
        runMode: EffectHookRunMode,
        deps: List<Any?>,
        key: Any?,
        effect: (registerCleanup: (() -> Unit) -> Unit) -> Unit,
    ) {
        val frame = currentFrameForHookResolution()
        val signature = HookSignatures.effect(runMode)
        val resolved =
            if (key == null) {
                resolveUnnamedEntryWithSignature(
                    frame = frame,
                    kind = HookEntryKind.Effect,
                    signature = signature,
                    hookName = "useEffect",
                ) { }
            } else {
                resolveNamedEntryWithSignature(
                    frame = frame,
                    kind = HookEntryKind.Effect,
                    signature = signature,
                    delegateName = keyedHookName("useEffect", key),
                ) { }
            }
        val registrationKey =
            EffectRegistrationKey(
                componentId = frame.componentId,
                path = resolved.path,
            )
        renderEffectRegistrations[registrationKey] =
            EffectRenderRegistration(
                componentId = frame.componentId,
                path = resolved.path,
                runMode = runMode,
                deps = deps,
                effect = effect,
            )
    }

    private fun applyEffectCommitBatch(batch: PendingEffectCommitBatch) {
        val cleanupQueue: MutableList<Pair<EffectRegistrationKey, () -> Unit>> = arrayListOf()
        val removeQueue: MutableList<EffectRegistrationKey> = arrayListOf()
        val runQueue: MutableList<EffectRenderRegistration> = arrayListOf()

        val visitedComponents = batch.visitedComponents
        val registrationsByComponent: MutableMap<ComponentInstanceId, MutableList<EffectRenderRegistration>> =
            linkedMapOf()
        batch.registrationsInOrder.forEach { registration ->
            registrationsByComponent
                .getOrPut(registration.componentId) { arrayListOf() }
                .add(registration)
        }

        committedEffectsByComponent.forEach { (componentId, effectsByPath) ->
            if (componentId !in visitedComponents) {
                effectsByPath.forEach { (path, state) ->
                    val cleanup = state.cleanup
                    if (cleanup != null) {
                        cleanupQueue.add(EffectRegistrationKey(componentId, path) to cleanup)
                    }
                    removeQueue.add(EffectRegistrationKey(componentId, path))
                }
            }
        }

        batch.registrationsInOrder.forEach { registration ->
            val committedByPath = committedEffectsByComponent[registration.componentId]
            val existing = committedByPath?.get(registration.path)
            if (existing == null) {
                runQueue.add(registration)
                return@forEach
            }
            val shouldRerun =
                when (registration.runMode) {
                    EffectHookRunMode.EveryCommit -> true
                    EffectHookRunMode.OnDependencyChange -> existing.deps != registration.deps
                }
            if (shouldRerun) {
                val cleanup = existing.cleanup
                if (cleanup != null) {
                    cleanupQueue.add(
                        EffectRegistrationKey(registration.componentId, registration.path) to cleanup,
                    )
                }
                runQueue.add(registration)
            }
        }

        committedEffectsByComponent.forEach { (componentId, committedByPath) ->
            if (componentId !in visitedComponents) {
                return@forEach
            }
            val registrations = registrationsByComponent[componentId].orEmpty()
            val visitedPaths = registrations.mapTo(linkedSetOf()) { registration -> registration.path }
            committedByPath.forEach { (path, state) ->
                if (path !in visitedPaths) {
                    val cleanup = state.cleanup
                    if (cleanup != null) {
                        cleanupQueue.add(EffectRegistrationKey(componentId, path) to cleanup)
                    }
                    removeQueue.add(EffectRegistrationKey(componentId, path))
                }
            }
        }

        cleanupQueue.forEach { (key, cleanup) ->
            runEffectCleanup(
                componentId = key.componentId,
                path = key.path,
                cleanup = cleanup,
                reason = "effect cleanup",
            )
        }

        removeQueue.forEach { key ->
            val committedByPath = committedEffectsByComponent[key.componentId] ?: return@forEach
            committedByPath.remove(key.path)
            if (committedByPath.isEmpty()) {
                committedEffectsByComponent.remove(key.componentId)
            }
        }

        runQueue.forEach { registration ->
            val committedByPath =
                committedEffectsByComponent
                    .getOrPut(registration.componentId) { linkedMapOf() }
            val cleanup =
                runCommittedEffect(
                    componentId = registration.componentId,
                    path = registration.path,
                    effect = registration.effect,
                )
            committedByPath[registration.path] =
                CommittedEffectState(
                    runMode = registration.runMode,
                    deps = registration.deps,
                    cleanup = cleanup,
                )
        }
    }

    private fun runCommittedEffect(
        componentId: ComponentInstanceId,
        path: HookPath,
        effect: (registerCleanup: (() -> Unit) -> Unit) -> Unit,
    ): (() -> Unit)? {
        var cleanupRegistration: (() -> Unit)? = null
        effect { cleanup ->
            if (cleanupRegistration != null) {
                throw HookUsageException(
                    "Effect at path '$path' in component '${componentId.debugPath()}' " +
                        "registered multiple cleanup handlers via onDispose.",
                )
            }
            cleanupRegistration = cleanup
        }
        return cleanupRegistration
    }

    private fun runEffectCleanup(
        componentId: ComponentInstanceId,
        path: HookPath,
        cleanup: () -> Unit,
        reason: String,
    ) {
        try {
            cleanup()
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Throwable,
        ) {
            println(
                "[DSGL][Hooks] Effect cleanup failed at path '$path' in component '${componentId.debugPath()}' " +
                    "during $reason: ${error.message}",
            )
        }
    }

    private fun runCommittedEffectCleanupForSubtree(root: ComponentInstanceId?, reason: String) {
        val entries = committedEffectsByComponent.entries.toList()
        entries.forEach { (componentId, byPath) ->
            if (root != null && !componentId.isSameOrDescendantOf(root)) {
                return@forEach
            }
            byPath.forEach { (path, state) ->
                val cleanup = state.cleanup ?: return@forEach
                runEffectCleanup(
                    componentId = componentId,
                    path = path,
                    cleanup = cleanup,
                    reason = reason,
                )
            }
        }
    }

    private fun currentFrame(): ComponentFrame {
        ensureActiveRender()
        return componentStack.lastOrNull()
            ?: throw HookUsageException("Hook runtime has no active component frame.")
    }

    /**
     * Top-of-stack component id during an active render build, or null when no build is active.
     *
     * Used by [org.dreamfinity.dsgl.core.dsl.UiScope.add] to stamp the owning component onto emitted node.
     * Unlike [currentFrame] this never throws outside a render.
     */
    internal fun currentComponentId(): ComponentInstanceId? = componentStack.lastOrNull()?.componentId

    private fun currentFrameForHookResolution(): ComponentFrame {
        currentInferenceLeafCallSite = null
        prepareInferredComponentFramesForHookResolution()
        val frame = currentFrame()
        return if (frame.origin == ComponentFrameOrigin.Inferred) {
            maybeAdvanceInferredSiblingFrame(frame)
        } else {
            frame
        }
    }

    private fun prepareInferredComponentFramesForHookResolution() {
        ensureActiveRender()
        val top =
            componentStack.lastOrNull()
                ?: throw HookUsageException("Hook runtime has no active component frame.")
        if (top.origin == ComponentFrameOrigin.Explicit) {
            currentInferenceLeafCallSite = null
            return
        }
        val snapshot = inferComponentSnapshotFromCallContext()
        currentInferenceLeafCallSite = snapshot.leafCallSite
        reconcileInferredFrames(snapshot.descriptors)
    }

    private fun reconcileInferredFrames(desiredPath: List<InferredComponentDescriptor>) {
        val commonPrefixLength = popInferredFramesOutside(desiredPath)

        var parent =
            componentStack.lastOrNull()
                ?: throw HookUsageException("Hook runtime has no active component frame.")
        var index = commonPrefixLength
        while (index < desiredPath.size) {
            val descriptor = desiredPath[index]
            parent =
                pushComponentFrame(
                    parent = parent,
                    componentName = descriptor.componentName,
                    key = null,
                    origin = ComponentFrameOrigin.Inferred,
                    inferredDescriptor = descriptor,
                )
            index += 1
        }
    }

    // Pops the inferred frames above the deepest explicit/root frame that are not a prefix of [desiredPath] and
    // returns the length of the prefix that was kept.
    private fun popInferredFramesOutside(desiredPath: List<InferredComponentDescriptor>): Int {
        val baseIndex = findDeepestNonInferredFrameIndex()
        var commonPrefixLength = 0
        val existingCount = componentStack.size - (baseIndex + 1)
        while (commonPrefixLength < existingCount && commonPrefixLength < desiredPath.size) {
            val existingFrame = componentStack.elementAt(baseIndex + 1 + commonPrefixLength)
            val existingDescriptor = existingFrame.inferredDescriptor
            if (existingFrame.origin != ComponentFrameOrigin.Inferred ||
                existingDescriptor != desiredPath[commonPrefixLength]
            ) {
                break
            }
            commonPrefixLength += 1
        }

        while (componentStack.size > baseIndex + 1 + commonPrefixLength) {
            popInferredFrameForTransition()
        }
        return commonPrefixLength
    }

    /**
     * Discards inferred frames left behind by unannotated hook-using helpers that have already returned. Inference
     * reconciles only lazily, at the next hook resolution, so without this an explicit frame opened right after such
     * a helper would be parented under the stale frame and the `key {}` depth rule would see a different stack than
     * the block did. Never pushes frames: which helpers count as components stays a hook-resolution decision.
     */
    private fun discardStaleInferredFrames() {
        if (currentFrame().origin == ComponentFrameOrigin.Explicit) return
        popInferredFramesOutside(inferComponentSnapshotFromCallContext().descriptors)
    }

    private fun findDeepestNonInferredFrameIndex(): Int {
        var index = componentStack.size - 1
        while (index >= 0) {
            if (componentStack.elementAt(index).origin != ComponentFrameOrigin.Inferred) {
                return index
            }
            index -= 1
        }
        throw HookUsageException("Hook runtime internal error: no non-inferred frame in component stack.")
    }

    @Suppress("ThrowsCount")
    private fun popInferredFrameForTransition() {
        val frame =
            componentStack.lastOrNull()
                ?: throw HookUsageException("Hook runtime has no active component frame.")
        if (frame.origin != ComponentFrameOrigin.Inferred) {
            throw HookUsageException(
                "Hook runtime internal error: attempted to pop non-inferred frame during inference transition.",
            )
        }
        if (frame.scopeSegments.isNotEmpty()) {
            throw HookUsageException(
                "Invalid nested hook scope behavior: component '${frame.componentId.debugPath()}' " +
                    "ended with unclosed custom hook scope '${frame.scopeSegments.last()}'.",
            )
        }
        componentStack.removeLast()
    }

    private fun unwindInferredFramesForRenderEnd() {
        while (componentStack.size > 1) {
            val frame = componentStack.last()
            when (frame.origin) {
                ComponentFrameOrigin.Inferred -> popInferredFrameForTransition()
                ComponentFrameOrigin.Explicit -> {
                    throw HookUsageException(
                        "Invalid nested component scope behavior: " +
                            "render ended with unbalanced explicit component scopes.",
                    )
                }

                ComponentFrameOrigin.Root -> {
                    throw HookUsageException(
                        "Hook runtime internal error: root frame encountered before stack unwind completed.",
                    )
                }
            }
        }
    }

    private fun pushComponentFrame(
        parent: ComponentFrame,
        componentName: String,
        key: Any?,
        origin: ComponentFrameOrigin,
        inferredDescriptor: InferredComponentDescriptor?,
        framework: Boolean = false,
    ): ComponentFrame {
        val positionalIndex =
            if (key == null) {
                val current = parent.positionalChildCounters[componentName] ?: 0
                parent.positionalChildCounters[componentName] = current + 1
                current
            } else {
                -1
            }

        val childId =
            parent.componentId.child(
                name = componentName,
                explicitKey = key,
                positionalIndex = positionalIndex,
            )
        if (!enteredComponentIdsThisRender.add(childId)) {
            throw HookUsageException(
                "Duplicate component identity '${childId.debugPath()}' in a single render pass.",
            )
        }
        val childContext = contextsByComponent.getOrPut(childId) { ComponentHookContext(childId, renderEpoch) }
        childContext.beginRender(
            renderEpoch = renderEpoch,
            entryOrder = componentEntryCounterThisRender++,
            inferred = origin == ComponentFrameOrigin.Inferred,
            framework = framework,
        )
        val childFrame =
            ComponentFrame(
                componentId = childId,
                context = childContext,
                origin = origin,
                inferredDescriptor = inferredDescriptor,
            )
        componentStack.addLast(childFrame)
        return childFrame
    }

    // Stack-frame walker mutates three independent pieces of state (innerToOuter list,
    // leafCallSite, foundRenderBoundary flag) while classifying each frame; skip-frame and
    // stop-at-boundary are distinct control flows that don't collapse into a filter chain.
    @Suppress("LoopWithTooManyJumpStatements")
    private fun inferComponentSnapshotFromCallContext(): InferenceSnapshot {
        val innerToOuter: MutableList<InferredComponentDescriptor> = arrayListOf()
        var leafCallSite: HookCallSite? = null
        var foundRenderBoundary = false
        val trace = Throwable("hook-call-context-inference").stackTrace
        for (frame in trace) {
            if (isInferenceFrameworkFrame(frame)) {
                continue
            }
            val methodName = normalizeInferenceMethodName(frame.methodName) ?: continue
            if (isRenderBoundaryFrame(frame.className, methodName)) {
                foundRenderBoundary = true
                break
            }
            val descriptor =
                InferredComponentDescriptor(
                    ownerClassName = frame.className,
                    methodName = methodName,
                    componentName = inferredComponentName(frame.className, methodName),
                )
            if (leafCallSite == null) {
                leafCallSite =
                    HookCallSite(
                        className = frame.className,
                        methodName = methodName,
                        lineNumber = frame.lineNumber,
                    )
            }
            if (innerToOuter.lastOrNull() == descriptor) {
                continue
            }
            innerToOuter += descriptor
        }
        if (!foundRenderBoundary || innerToOuter.isEmpty()) {
            return InferenceSnapshot(
                descriptors = emptyList(),
                leafCallSite = null,
            )
        }
        val result = innerToOuter.toMutableList()
        result.reverse()
        return InferenceSnapshot(
            descriptors = result,
            leafCallSite = leafCallSite,
        )
    }

    private fun isInferenceFrameworkFrame(frame: StackTraceElement): Boolean {
        val className = frame.className
        if (className.startsWith("org.dreamfinity.dsgl.core.hooks.")) return true
        if (className.startsWith("org.dreamfinity.dsgl.core.dsl.")) return true
        if (className == DsglWindow::class.java.name) return true
        if (className == "org.dreamfinity.dsgl.core.dsl.UiScopeKt") return true
        if (className.startsWith("java.")) return true
        if (className.startsWith("jdk.")) return true
        if (className.startsWith("sun.")) return true
        if (className.startsWith("kotlin.")) return true
        if (className.startsWith("org.jetbrains.")) return true
        return false
    }

    private fun normalizeInferenceMethodName(rawMethodName: String): String? {
        val method =
            when {
                rawMethodName.endsWith("\$default") -> rawMethodName.removeSuffix("\$default")
                else -> rawMethodName
            }
        if (method.isBlank()) return null
        if (method == "getStackTrace") return null
        if (method.startsWith("invoke")) return null
        if (method.startsWith("access\$")) return null
        if (method.contains("\$lambda")) return null
        if (method.contains("\$annotations")) return null
        if (method == "<init>" || method == "<clinit>") return null
        if (method == "ui") return null
        if (method == "buildUiTree") return null
        return method
    }

    private fun isRenderBoundaryFrame(className: String, methodName: String): Boolean {
        if (methodName != "render") return false
        return windowSubclassCacheByClassName.getOrPut(className) {
            runCatching {
                val cls = Class.forName(className, false, javaClass.classLoader)
                DsglWindow::class.java.isAssignableFrom(cls)
            }.getOrDefault(false)
        }
    }

    private fun inferredComponentName(className: String, methodName: String): String {
        val ownerSimple = className.substringAfterLast('.').replace('$', '_')
        val raw = "inferred_${ownerSimple}_$methodName"
        return validateSegment(
            value = raw.replace('.', '_'),
            label = "inferred component name",
        )
    }

    @Suppress("ThrowsCount")
    private fun maybeAdvanceInferredSiblingFrame(frame: ComponentFrame): ComponentFrame {
        if (frame.origin != ComponentFrameOrigin.Inferred) {
            return frame
        }
        val callSite = currentInferenceLeafCallSite ?: return frame
        if (!frame.seenHookCallSitesThisRender.contains(callSite)) {
            return frame
        }
        val descriptor =
            frame.inferredDescriptor
                ?: throw HookUsageException("Hook runtime internal error: inferred frame without descriptor.")
        if (frame.scopeSegments.isNotEmpty()) {
            throw HookUsageException(
                "Invalid nested hook scope behavior: component '${frame.componentId.debugPath()}' " +
                    "ended with unclosed custom hook scope '${frame.scopeSegments.last()}'.",
            )
        }
        componentStack.removeLast()
        val parent =
            componentStack.lastOrNull()
                ?: throw HookUsageException("Hook runtime has no parent frame for inferred sibling transition.")
        return pushComponentFrame(
            parent = parent,
            componentName = descriptor.componentName,
            key = null,
            origin = ComponentFrameOrigin.Inferred,
            inferredDescriptor = descriptor,
        )
    }

    private fun recordInferredHookCallSite(frame: ComponentFrame) {
        if (frame.origin != ComponentFrameOrigin.Inferred) {
            return
        }
        val callSite = currentInferenceLeafCallSite ?: return
        frame.seenHookCallSitesThisRender += callSite
    }

    private fun ensureActiveRender() {
        if (!renderActive) {
            throw HookUsageException("Hook usage outside active component render is not allowed.")
        }
    }

    private fun ensureNotActiveRender() {
        if (renderActive) {
            throw HookUsageException("Hook runtime render session is already active.")
        }
    }

    private fun validateSegment(value: String, label: String): String {
        val normalized = value.trim()
        if (normalized.isEmpty()) {
            throw HookUsageException("$label cannot be blank.")
        }
        if (normalized.contains(".")) {
            throw HookUsageException("$label '$value' cannot contain '.'.")
        }
        return normalized
    }

    private fun <T : Any> castResolvedEntryValue(
        value: Any?,
        path: HookPath,
        componentLabel: String,
        expectedRawType: Class<*>,
    ): T {
        if (value == null || !expectedRawType.isInstance(value)) {
            val actualType = if (value == null) "null" else value.javaClass.name
            throw HookUsageException(
                "Hook value type mismatch at path '$path' in component '$componentLabel': " +
                    "expected=${expectedRawType.name}, actual=$actualType.",
            )
        }
        @Suppress("UNCHECKED_CAST")
        return value as T
    }
}
