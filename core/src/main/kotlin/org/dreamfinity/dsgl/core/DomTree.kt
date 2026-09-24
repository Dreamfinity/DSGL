package org.dreamfinity.dsgl.core

import org.dreamfinity.dsgl.core.debug.ScrollPerformanceCounters
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.debug.LayoutDebug
import org.dreamfinity.dsgl.core.dom.debug.LayoutValidator
import org.dreamfinity.dsgl.core.dom.debug.LayoutViolation
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.dom.reconcile.DomReconcileResult
import org.dreamfinity.dsgl.core.dom.reconcile.DomReconciler
import org.dreamfinity.dsgl.core.event.EventBus
import org.dreamfinity.dsgl.core.event.FocusManager
import org.dreamfinity.dsgl.core.event.MouseClickEvent
import org.dreamfinity.dsgl.core.event.dispatchClick
import org.dreamfinity.dsgl.core.hooks.ref.RefManager
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.render.RenderCommandChunk
import org.dreamfinity.dsgl.core.style.Display
import org.dreamfinity.dsgl.core.style.PositionMode
import org.dreamfinity.dsgl.core.style.StyleApplicationScope
import org.dreamfinity.dsgl.core.style.StyleEngine
import java.util.Collections
import java.util.IdentityHashMap
import java.util.WeakHashMap

/**
 * Retained DOM tree. Render phase builds this tree, paint phase draws it.
 *
 * Hosts should call [render] when size changes or when a rebuild is requested,
 * and [paint] every frame to obtain render commands.
 */
class DomTree(
    var root: DOMNode,
    private val styleScope: StyleApplicationScope = StyleApplicationScope.Application,
) {
    data class PaintStats(
        val frames: Long,
        val commandRebuilds: Long,
        val chunkNodesVisitedLastFrame: Int,
        val chunkNodesRebuiltLastFrame: Int,
        val styledNodesLastFrame: Int,
        val styleCacheHitsLastFrame: Int,
        val styleRecomputedLastFrame: Int,
    )

    private var lastWidth: Int = 0
    private var lastHeight: Int = 0
    private var laidOut: Boolean = false
    private var paintBuffer: MutableList<RenderCommand> = ArrayList(256)
    private var stagingPaintBuffer: MutableList<RenderCommand> = ArrayList(256)
    private val refManager: RefManager = RefManager()
    private var lastViolations: List<LayoutViolation> = emptyList()
    private var strictInvalidLayout: Boolean = false
    private var commandsDirty: Boolean = true
    private var lastStyleRevision: Long = Long.MIN_VALUE
    private var lastScrollAnimationNanos: Long = 0L
    private var frames: Long = 0L
    private var commandRebuilds: Long = 0L
    private var chunkNodesVisitedLastFrame: Int = 0
    private var chunkNodesRebuiltLastFrame: Int = 0
    private var chunkTreeChangedThisFrame: Boolean = false
    private var lastPaintBuildErrorMs: Long = 0L
    private val chunksByNode: MutableMap<DOMNode, RenderCommandChunk> = WeakHashMap()
    private val debugCommandStackChecks: Boolean =
        java.lang.Boolean
            .getBoolean("dsgl.render.debug.stack")
    private var lastStyleReport: StyleEngine.StyleApplyReport =
        StyleEngine.StyleApplyReport(
            layoutDirty = false,
            visualDirty = false,
            visitedNodes = 0,
            cacheHits = 0,
            recomputedNodes = 0,
        )

    /** Measures and lays out the tree for the given viewport. */
    fun render(ctx: UiMeasureContext, width: Int, height: Int) {
        lastWidth = width
        lastHeight = height
        StyleEngine.setViewportSize(width, height)
        lastStyleReport = StyleEngine.applyStylesRecursivelyDetailed(root, styleScope)
        lastStyleRevision = StyleEngine.currentStyleRevision(styleScope)
        root.resolveLayoutStyleValues(
            ctx = ctx,
            parentContentWidth = width,
            parentContentHeight = height,
        )
        root.render(ctx, 0, 0, width, height)
        validateLayout(ctx)
        refManager.commit(root)
        laidOut = true
        commandsDirty = true
    }

    /**
     * Builds render commands for the current layout.
     *
     * The returned list is valid until the next [paint] call and must not be retained
     * across frames; consume or copy it within the same frame.
     */
    fun paint(ctx: UiMeasureContext, applyStyles: Boolean = true): List<RenderCommand> {
        val paintStartNanos = System.nanoTime()
        try {
            frames += 1
            StyleEngine.setViewportSize(lastWidth, lastHeight)
            val scrollDtSeconds = nextScrollAnimationDtSeconds()
            if (root.advanceScrollAnimationsRecursively(scrollDtSeconds)) {
                commandsDirty = true
            }
            val scrollInvalidation = root.consumeScrollInvalidationRecursively()
            val styleRevision = if (applyStyles) StyleEngine.currentStyleRevision(styleScope) else lastStyleRevision
            val styleReport =
                if (applyStyles && (styleRevision != lastStyleRevision || !laidOut)) {
                    val styleStartNanos = System.nanoTime()
                    StyleEngine.applyStylesRecursivelyDetailed(root, styleScope).also {
                        lastStyleReport = it
                        lastStyleRevision = styleRevision
                        ScrollPerformanceCounters.recordStyleApplyDuration(System.nanoTime() - styleStartNanos)
                    }
                } else {
                    StyleEngine.StyleApplyReport.CLEAN
                }
            val canUseGuardedScrollVisualFastPath =
                laidOut &&
                    lastWidth > 0 &&
                    lastHeight > 0 &&
                    styleScope == StyleApplicationScope.Application &&
                    !styleReport.layoutDirty &&
                    !styleReport.visualDirty &&
                    scrollInvalidation.visualDirty &&
                    !scrollInvalidation.layoutDirty
            val stickyLayoutInvalidated = styleReport.layoutDirty || scrollInvalidation.layoutDirty
            if (stickyLayoutInvalidated) {
                root.invalidateStickyVisualOffsetsRecursively()
            }

            if (canUseGuardedScrollVisualFastPath) {
                val translatedNodes = root.applyScrollVisualGeometryRecursively()
                val resolvedStickyNodes = root.refreshStickyVisualOffsetsRecursively()
                commandsDirty = true
                ScrollPerformanceCounters.incrementGuardedScrollVisualFastPathRuns()
                ScrollPerformanceCounters.recordScrollVisualGeometryRefresh(translatedNodes)
                ScrollPerformanceCounters.recordStickyVisualRefresh(resolvedStickyNodes)
            }
            val requiresIsolatedScopeScrollLayoutFallback =
                styleScope != StyleApplicationScope.Application && scrollInvalidation.visualDirty
            val requiresLayoutPass =
                !laidOut ||
                    styleReport.layoutDirty ||
                    scrollInvalidation.layoutDirty ||
                    requiresIsolatedScopeScrollLayoutFallback
            val hasKnownViewport = lastWidth > 0 && lastHeight > 0
            if (requiresLayoutPass && hasKnownViewport) {
                val layoutStartNanos = System.nanoTime()
                root.resolveLayoutStyleValues(
                    ctx = ctx,
                    parentContentWidth = lastWidth,
                    parentContentHeight = lastHeight,
                )
                root.render(ctx, 0, 0, lastWidth, lastHeight)
                val resolvedStickyNodes = root.refreshStickyVisualOffsetsRecursively()
                validateLayout(ctx)
                refManager.commit(root)
                laidOut = true
                commandsDirty = true
                ScrollPerformanceCounters.recordFullRerenderLayoutDuration(System.nanoTime() - layoutStartNanos)
                ScrollPerformanceCounters.recordStickyVisualRefresh(resolvedStickyNodes)
            } else if (styleReport.visualDirty || scrollInvalidation.visualDirty) {
                if (!canUseGuardedScrollVisualFastPath) {
                    val resolvedStickyNodes = root.refreshStickyVisualOffsetsRecursively()
                    ScrollPerformanceCounters.recordStickyVisualRefresh(resolvedStickyNodes)
                }
                commandsDirty = true
            }
            val chunkStartNanos = System.nanoTime()
            if (rebuildPaintCommands(ctx)) {
                commandRebuilds += 1
            }
            ScrollPerformanceCounters.recordChunkRebuildDuration(System.nanoTime() - chunkStartNanos)
            return paintBuffer
        } finally {
            ScrollPerformanceCounters.recordPaintCall(System.nanoTime() - paintStartNanos)
        }
    }

    /**
     * Reconciles this retained tree against a freshly built tree.
     * Reuses compatible nodes and returns detached subtrees for cleanup.
     */
    fun reconcileWith(next: DomTree): DomReconcileResult {
        val previousRoot = root
        val result = DomReconciler.reconcile(root, next.root)
        cleanupDiscardedTemplateListeners(templateRoot = next.root, retainedRoot = result.root)
        root = result.root
        laidOut = false
        commandsDirty = true
        chunksByNode.clear()
        // Reconciliation is what invalidates node identity, so focus is re-resolved here rather than by each
        // caller - the application root, the per-domain hook builds and the modal portal all reconcile through
        // this one function, and so will any future domain.
        FocusManager.retainFocusWithin(root, previousRoot = previousRoot)
        return result
    }

    fun paintStats(): PaintStats =
        PaintStats(
            frames = frames,
            commandRebuilds = commandRebuilds,
            chunkNodesVisitedLastFrame = chunkNodesVisitedLastFrame,
            chunkNodesRebuiltLastFrame = chunkNodesRebuiltLastFrame,
            styledNodesLastFrame = lastStyleReport.visitedNodes,
            styleCacheHitsLastFrame = lastStyleReport.cacheHits,
            styleRecomputedLastFrame = lastStyleReport.recomputedNodes,
        )

    fun markVisualDirty() {
        commandsDirty = true
    }

    fun invalidateRenderCommandChunks() {
        chunksByNode.clear()
        commandsDirty = true
    }

    private fun nextScrollAnimationDtSeconds(): Double {
        val nowNanos = System.nanoTime()
        val dtSeconds =
            if (lastScrollAnimationNanos == 0L) {
                1.0 / 60.0
            } else {
                ((nowNanos - lastScrollAnimationNanos).toDouble() / 1_000_000_000.0)
                    .coerceIn(1.0 / 240.0, 0.2)
            }
        lastScrollAnimationNanos = nowNanos
        return dtSeconds
    }

    private fun rebuildPaintCommands(ctx: UiMeasureContext): Boolean {
        return try {
            val nowMs = System.currentTimeMillis()
            chunkNodesVisitedLastFrame = 0
            chunkNodesRebuiltLastFrame = 0
            chunkTreeChangedThisFrame = false
            val chunkChanged =
                if (!strictInvalidLayout) {
                    rebuildChunkRecursive(root, ctx, nowMs)
                    chunkTreeChangedThisFrame
                } else {
                    false
                }
            val changed = commandsDirty || chunkChanged
            if (!changed) {
                return false
            }
            stagingPaintBuffer.clear()
            if (!strictInvalidLayout) {
                val rootChunk = chunksByNode[root]
                if (rootChunk != null) {
                    appendChunkCommands(rootChunk, stagingPaintBuffer)
                }
            }
            LayoutValidator.appendDebugCommands(root, lastViolations, stagingPaintBuffer)
            if (debugCommandStackChecks) {
                validateCommandStacks(stagingPaintBuffer)
            }
            // Swap instead of copy: addAll would clone the full command list every rebuild.
            val rebuilt = stagingPaintBuffer
            stagingPaintBuffer = paintBuffer
            paintBuffer = rebuilt
            commandsDirty = false
            true
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Throwable,
        ) {
            // Paint rebuild is a defensive boundary: any element can throw during chunk building.
            // Swallow and keep the previous frame's commands to avoid tearing down the UI.
            // TODO(Veritaris): Add some error display
            val now = System.currentTimeMillis()
            if (now - lastPaintBuildErrorMs >= 2_000L) {
                lastPaintBuildErrorMs = now
                println(
                    "[DSGL-DomTree] Paint command rebuild failed; keeping previous frame commands: ${error.message}",
                )
            }
            false
        }
    }

    private fun cleanupDiscardedTemplateListeners(templateRoot: DOMNode, retainedRoot: DOMNode) {
        if (templateRoot === retainedRoot) return
        val retainedNodes: MutableSet<DOMNode> = Collections.newSetFromMap(IdentityHashMap())
        collectNodes(retainedRoot, retainedNodes)
        EventBus.run {
            traverseNodes(templateRoot) { node ->
                if (!retainedNodes.contains(node)) {
                    node.clearOwnListeners()
                }
            }
        }
    }

    private fun traverseNodes(root: DOMNode, visitor: (DOMNode) -> Unit) {
        visitor(root)
        root.children.forEach { child ->
            traverseNodes(child, visitor)
        }
    }

    private fun collectNodes(root: DOMNode, out: MutableSet<DOMNode>) {
        out.add(root)
        root.children.forEach { child ->
            collectNodes(child, out)
        }
    }

    private fun validateCommandStacks(commands: List<RenderCommand>) {
        var clipDepth = 0
        var transformDepth = 0
        var opacityDepth = 0
        commands.forEach { command ->
            when (command) {
                is RenderCommand.PushClip -> clipDepth += 1
                RenderCommand.PopClip -> {
                    clipDepth -= 1
                    require(clipDepth >= 0) { "clip stack underflow" }
                }

                is RenderCommand.PushTransform -> transformDepth += 1
                RenderCommand.PopTransform -> {
                    transformDepth -= 1
                    require(transformDepth >= 0) { "transform stack underflow" }
                }

                is RenderCommand.PushOpacity -> opacityDepth += 1
                RenderCommand.PopOpacity -> {
                    opacityDepth -= 1
                    require(opacityDepth >= 0) { "opacity stack underflow" }
                }

                else -> Unit
            }
        }
        require(clipDepth == 0) { "clip stack imbalance: $clipDepth" }
        require(transformDepth == 0) { "transform stack imbalance: $transformDepth" }
        require(opacityDepth == 0) { "opacity stack imbalance: $opacityDepth" }
    }

    private fun rebuildChunkRecursive(node: DOMNode, ctx: UiMeasureContext, nowMs: Long): RenderCommandChunk {
        ScrollPerformanceCounters.incrementChunkTraversalCalls()
        chunkNodesVisitedLastFrame += 1
        val chunk = chunksByNode.getOrPut(node) { RenderCommandChunk() }
        val nodeHidden = node.dragRenderHidden || node.display == Display.None

        val childSignature =
            if (nodeHidden) {
                if (chunk.children.isNotEmpty()) {
                    chunk.children.clear()
                    chunkTreeChangedThisFrame = true
                }
                0L
            } else {
                var signature = 1L
                val expectedChildren = node.orderedChildrenForPaintTraversal()
                var childrenChanged = chunk.children.size != expectedChildren.size
                if (childrenChanged) {
                    chunk.children.clear()
                }
                expectedChildren.forEachIndexed { index, child ->
                    val childChunk = rebuildChunkRecursive(child, ctx, nowMs)
                    if (childrenChanged) {
                        chunk.children += childChunk
                    } else if (chunk.children[index] !== childChunk) {
                        childrenChanged = true
                    }
                    signature = 31L * signature + childChunk.subtreeSignature
                }
                if (childrenChanged) {
                    chunkTreeChangedThisFrame = true
                    chunk.children.clear()
                    expectedChildren.forEach { child ->
                        chunk.children += chunksByNode.getOrPut(child) { RenderCommandChunk() }
                    }
                }
                signature
            }

        val nodeSignature = node.renderCommandsSignature(nowMs)
        val rebuildSelf =
            chunk.lastNodeSignature != nodeSignature ||
                chunk.lastChildrenSignature != childSignature ||
                chunk.lastNodeSignature == Long.MIN_VALUE

        if (rebuildSelf) {
            ScrollPerformanceCounters.incrementChunkRebuildCalls()
            chunkTreeChangedThisFrame = true
            chunkNodesRebuiltLastFrame += 1
            rebuildChunkCommands(node, chunk, ctx, nodeHidden)
            chunk.lastNodeSignature = nodeSignature
            chunk.lastChildrenSignature = childSignature
        }

        chunk.subtreeSignature = 31L * nodeSignature + childSignature
        return chunk
    }

    private fun rebuildChunkCommands(
        node: DOMNode,
        chunk: RenderCommandChunk,
        ctx: UiMeasureContext,
        nodeHidden: Boolean,
    ) {
        chunk.prefixCommands.clear()
        chunk.selfCommands.clear()
        chunk.childrenPrefixCommands.clear()
        chunk.suffixCommands.clear()
        chunk.childrenSuffixCommands.clear()
        if (nodeHidden) return

        val activeTransform = node.effectiveTransform()
        val activeOpacity = node.effectiveOpacity()
        val transformPushed = !activeTransform.isIdentity()
        val opacityPushed = activeOpacity < 0.999f
        val promotedFixedRootViewportClipRect =
            if (node.position == PositionMode.Fixed) {
                node.fixedViewportClipRectForPromotedParticipation()
            } else {
                null
            }

        if (promotedFixedRootViewportClipRect != null) {
            chunk.prefixCommands +=
                RenderCommand.PushClip(
                    x = promotedFixedRootViewportClipRect.x,
                    y = promotedFixedRootViewportClipRect.y,
                    width = promotedFixedRootViewportClipRect.width.coerceAtLeast(0),
                    height = promotedFixedRootViewportClipRect.height.coerceAtLeast(0),
                )
        }

        if (transformPushed) {
            val ox = node.bounds.x + node.bounds.width * node.transformOrigin.originX
            val oy = node.bounds.y + node.bounds.height * node.transformOrigin.originY
            chunk.prefixCommands +=
                RenderCommand.PushTransform(
                    originX = ox,
                    originY = oy,
                    translateX = activeTransform.translateX,
                    translateY = activeTransform.translateY,
                    scaleX = activeTransform.scaleX,
                    scaleY = activeTransform.scaleY,
                    rotateDeg = activeTransform.rotateDeg,
                )
        }
        if (opacityPushed) {
            chunk.prefixCommands += RenderCommand.PushOpacity(activeOpacity)
        }

        DOMNode.withChildrenRenderPass(enabled = false) {
            node.buildRenderCommands(ctx, chunk.selfCommands)
        }

        val clipRect = node.overflowViewportRect()
        if (clipRect != null) {
            chunk.childrenPrefixCommands +=
                RenderCommand.PushClip(
                    x = clipRect.x,
                    y = clipRect.y,
                    width = clipRect.width.coerceAtLeast(0),
                    height = clipRect.height.coerceAtLeast(0),
                )
            chunk.childrenSuffixCommands += RenderCommand.PopClip
        }

        if (opacityPushed) {
            chunk.suffixCommands += RenderCommand.PopOpacity
        }
        if (transformPushed) {
            chunk.suffixCommands += RenderCommand.PopTransform
        }
        if (promotedFixedRootViewportClipRect != null) {
            chunk.suffixCommands += RenderCommand.PopClip
        }
    }

    private fun appendChunkCommands(chunk: RenderCommandChunk, out: MutableList<RenderCommand>) {
        appendCommands(chunk.prefixCommands, out)
        appendCommands(chunk.selfCommands, out)
        appendCommands(chunk.childrenPrefixCommands, out)
        val children = chunk.children
        for (index in children.indices) {
            appendChunkCommands(children[index], out)
        }
        appendCommands(chunk.childrenSuffixCommands, out)
        appendCommands(chunk.suffixCommands, out)
    }

    private fun appendCommands(source: List<RenderCommand>, out: MutableList<RenderCommand>) {
        for (index in source.indices) {
            out.add(source[index])
        }
    }

    fun dispatchClick(event: MouseClickEvent): Boolean {
        if (lastWidth <= 0 || lastHeight <= 0) {
            return false
        }
        if (strictInvalidLayout) {
            return false
        }

        return dispatchClick(root, event)
    }

    fun clearRefs() {
        refManager.clear()
    }

    private fun validateLayout(ctx: UiMeasureContext) {
        val previousStrict = strictInvalidLayout
        if (!LayoutDebug.validateLayouts) {
            lastViolations = emptyList()
            LayoutDebug.lastViolationCount = 0
            strictInvalidLayout = false
            if (previousStrict != strictInvalidLayout) {
                commandsDirty = true
            }
            return
        }
        val violations = LayoutValidator.validate(root, ctx)
        lastViolations = violations
        strictInvalidLayout = violations.isNotEmpty() && LayoutDebug.strictBounds
        if (previousStrict != strictInvalidLayout) {
            commandsDirty = true
        }
        if (strictInvalidLayout) {
            val first = violations.first()
            println(
                "[DSGL-Layout] strict mode invalidated paint/hit-test due to ${first.code} " +
                    "key=${first.nodeKey} parent=${first.parentKey}: ${first.message}",
            )
        }
    }
}
