package org.dreamfinity.dsgl.mcForge1710

import cpw.mods.fml.relauncher.Side
import cpw.mods.fml.relauncher.SideOnly
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiScreen
import org.dreamfinity.dsgl.core.DomTree
import org.dreamfinity.dsgl.core.DsglWindow
import org.dreamfinity.dsgl.core.HotReloadBridge
import org.dreamfinity.dsgl.core.animation.*
import org.dreamfinity.dsgl.core.colorpicker.*
import org.dreamfinity.dsgl.core.debug.DebugDomainPortalHost
import org.dreamfinity.dsgl.core.debug.DebugDomainRootHost
import org.dreamfinity.dsgl.core.debug.DomainSurfaceDebugState
import org.dreamfinity.dsgl.core.dnd.*
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.elements.*
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.*
import org.dreamfinity.dsgl.core.hooks.HookHotReloadRemountException
import org.dreamfinity.dsgl.core.hooks.HookRenderSessionMode
import org.dreamfinity.dsgl.core.host.DsglWindowHost
import org.dreamfinity.dsgl.core.host.Viewport
import org.dreamfinity.dsgl.core.host.rawMouseToDsglX
import org.dreamfinity.dsgl.core.host.rawMouseToDsglY
import org.dreamfinity.dsgl.core.input.ClipboardAccess
import org.dreamfinity.dsgl.core.input.ClipboardBridge
import org.dreamfinity.dsgl.core.inspector.*
import org.dreamfinity.dsgl.core.portal.ApplicationPortalHost
import org.dreamfinity.dsgl.core.portal.DomainSurfaceHost
import org.dreamfinity.dsgl.core.portal.InspectedSurfaceRoot
import org.dreamfinity.dsgl.core.portal.ScreenDomainId
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurface
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurfaces
import org.dreamfinity.dsgl.core.portal.appendDndGhostPortalCommands
import org.dreamfinity.dsgl.core.portal.appendFloatingPortalCommands
import org.dreamfinity.dsgl.core.portal.captureColorPickerEyedropperSample
import org.dreamfinity.dsgl.core.portal.closeFloatingPortals
import org.dreamfinity.dsgl.core.portal.closeFloatingPortalsOnViewportChange
import org.dreamfinity.dsgl.core.portal.handlePortalKeyDownAfterDom
import org.dreamfinity.dsgl.core.portal.handlePortalKeyDownBeforeDom
import org.dreamfinity.dsgl.core.portal.handlePortalKeyUpAfterDom
import org.dreamfinity.dsgl.core.portal.handlePortalKeyUpBeforeDom
import org.dreamfinity.dsgl.core.portal.handlePortalPointerAfterDom
import org.dreamfinity.dsgl.core.portal.handlePortalPointerBeforeDom
import org.dreamfinity.dsgl.core.portal.hasActiveColorPickerEyedropper
import org.dreamfinity.dsgl.core.portal.hasActiveModalPortal
import org.dreamfinity.dsgl.core.portal.hasDomPointerTargetAt
import org.dreamfinity.dsgl.core.portal.hasOpenColorPickerPortal
import org.dreamfinity.dsgl.core.portal.hasOpenContextMenuPortal
import org.dreamfinity.dsgl.core.portal.hasOpenSelectPortal
import org.dreamfinity.dsgl.core.portal.input.PointerCaptureSession
import org.dreamfinity.dsgl.core.portal.syncPortalFrame
import org.dreamfinity.dsgl.core.portal.system.SystemPortalHost
import org.dreamfinity.dsgl.core.portal.toggleFloatingWindowDemo
import org.dreamfinity.dsgl.core.render.RenderCommand
import org.dreamfinity.dsgl.core.style.*
import org.lwjgl.input.Keyboard
import org.lwjgl.input.Mouse
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Minecraft 1.7.10 host that owns UI lifecycle and boilerplate.
 *
 * Subclass or instantiate with a [DsglWindow] and open it via
 * `Minecraft.getMinecraft().displayGuiScreen(...)`.
 */
@SideOnly(Side.CLIENT)
abstract class DsglScreenHost(
    private val windowFactory: () -> DsglWindow,
    var rendersCount: Long = 0,
) : GuiScreen(),
    DsglWindowHost {
    companion object {
        @Volatile
        private var stylesPreloadedOnce: Boolean = false
    }

    constructor(window: DsglWindow) : this({ window })

    override lateinit var window: DsglWindow
    private lateinit var adapter: Mc1710UiAdapter
    private var domTree: DomTree? = null
    private var lastWidth: Int = 0
    private var lastHeight: Int = 0
    private var lastViewport: Viewport = Viewport(width = 0, height = 0)
    private var needsRender: Boolean = true
    private var needsLayout: Boolean = true
    private var lastMouseEvent: Long = 0
    private var eventButton: Int = -1
    private var higherSurfacePointerButton: Int = -1
    private var lastMouseX: Int = 0
    private var lastMouseY: Int = 0
    private var lastMoveX: Int = Int.MIN_VALUE
    private var lastMoveY: Int = Int.MIN_VALUE
    private val pressedKeys: MutableSet<Int> = HashSet()
    private val hoverChain: MutableList<DOMNode> = mutableListOf()
    private var hoverTarget: DOMNode? = null
    private val pointerCapture: PointerCaptureSession = PointerCaptureSession()
    private var inspectorPointerCaptured: Boolean = false
    private var layoutRevision: Long = 0L
    private val pendingCleanupRoots: MutableSet<DOMNode> =
        Collections.newSetFromMap(IdentityHashMap<DOMNode, Boolean>())
    private val composedCommandsBuffer: MutableList<RenderCommand> = ArrayList(512)
    private val stagingCommandsBuffer: MutableList<RenderCommand> = ArrayList(512)
    private val applicationPortalCommandsBuffer: MutableList<RenderCommand> = ArrayList(256)
    private val systemPortalCommandsBuffer: MutableList<RenderCommand> = ArrayList(256)
    private var activeTarget: DOMNode? = null
    private var lastFrameNanos: Long = 0L

    /** Between an open and [onGuiClosed]; a re-init inside that span resumes the screen instead of opening it again. */
    private var screenOpen: Boolean = false
    private val inspector: InspectorController = InspectorController()
    private val applicationPortalHost: ApplicationPortalHost = ApplicationPortalHost()
    private val systemPortalHost: SystemPortalHost = SystemPortalHost(inspector)
    private val debugDomainRootHost: DebugDomainRootHost = DebugDomainRootHost()
    private val debugDomainPortalHost: DebugDomainPortalHost = DebugDomainPortalHost()
    private val domainOrchestrator: ScreenDomainSurfaceOrchestrator = ScreenDomainSurfaceOrchestrator()

    /** Every surface host, for the one question asked of all of them uniformly: what may the inspector browse. */
    private val surfaceHosts: List<DomainSurfaceHost> =
        listOf(applicationPortalHost, systemPortalHost, debugDomainRootHost, debugDomainPortalHost)
    private val colorSamplerOwnershipRouter: ActiveColorSamplerOwnershipRouter = ActiveColorSamplerOwnershipRouter()
    private var activeColorSamplerOwner: ActiveColorSamplerOwner = ActiveColorSamplerOwner.None
    private var activeInlineColorSamplerNode: ColorPickerInlineNode? = null
    private val perfDebug: Boolean =
        java.lang.Boolean
            .getBoolean("dsgl.perf.debug")
    private val phaseTraceDebug: Boolean =
        java.lang.Boolean
            .getBoolean("dsgl.rebuild.trace")
    private var lastPerfLogMs: Long = 0L
    private var frameIndex: Long = 0L
    private var blankFrameGuardSkips: Long = 0L
    private val pipelineErrorLogTimes: MutableMap<String, Long> = linkedMapOf()
    private val clipboardAccess: ClipboardAccess =
        object : ClipboardAccess {
            override fun readText(): String =
                try {
                    getClipboardString() ?: ""
                } catch (_: Exception) {
                    ""
                }

            override fun writeText(value: String) {
                try {
                    setClipboardString(value)
                } catch (_: Exception) {
                }
            }
        }

    override fun initGui() {
        DsglFonts.ensureInitialized(mc.mcDataDir, javaClass.classLoader)
        adapter = Mc1710UiAdapter(mc)
        ClipboardBridge.install(clipboardAccess)
        ScreenColorSamplerBridge.install(
            object : ScreenColorSampler {
                override fun sampleColorAt(x: Int, y: Int): Int? = adapter.sampleScreenColor(x, y)

                override fun sampleArea(
                    x: Int,
                    y: Int,
                    width: Int,
                    height: Int,
                    outArgb: IntArray,
                ): Boolean = adapter.sampleScreenArea(x, y, width, height, outArgb)
            },
        )
        StyleEngine.setStylesDirectory(File(mc.mcDataDir, "dsgl/styles"))
        if (!stylesPreloadedOnce) {
            StyleEngine.forceReloadStylesheets()
            stylesPreloadedOnce = true
        }
        openOrResumeScreen()
        updateSize(force = true)
    }

    /**
     * Minecraft calls [initGui] when the screen opens and again on every window resize or fullscreen toggle. Only an
     * open starts the screen afresh; a re-init resumes it, keeping the window and its hook state, the retained tree,
     * the inspector and its edits. The platform services and the viewport are refreshed by [initGui] either way.
     */
    private fun openOrResumeScreen() {
        if (!screenOpen) openScreen()
        needsRender = true
        needsLayout = true
    }

    private fun openScreen() {
        screenOpen = true
        inspector.deactivate()
        inspectorPointerCaptured = false
        higherSurfacePointerButton = -1
        colorSamplerOwnershipRouter.reset()
        activeColorSamplerOwner = ActiveColorSamplerOwner.None
        activeInlineColorSamplerNode = null
        layoutRevision = 0L
        StyleEngine.clearAllInspectorOverrides()
        StyleAnimationEngine.clear()
        // A re-shown instance must not reconcile its new window into the tree the closed session left behind.
        domTree = null
        window = windowFactory()
        window.attachHost(this)
        window.markOpened(Instant.now(), ZoneId.systemDefault())
        window.onOpen()
    }

    override fun drawScreen(mouseX: Int, mouseY: Int, partialTicks: Float) {
        if (!::adapter.isInitialized) return
        frameIndex += 1
        tracePhase("draw.start")
        val frameCursor = prepareFrameCursor()
        val rebuiltThisFrame = rebuildIfNeeded()
        val tree = domTree ?: return
        val dtSeconds = tickFrameAndAnimations(tree, partialTicks)
        val layoutPhase =
            commitLayoutPhaseOrFallback(
                tree = tree,
                mouseX = mouseX,
                mouseY = mouseY,
                partialTicks = partialTicks,
            ) ?: return
        val domainDebugState =
            syncInspectorAndResolveSurfaceState(
                dsglMouseX = frameCursor.mouseX,
                dsglMouseY = frameCursor.mouseY,
            )
        syncFeatureRuntimeFrame(
            tree = tree,
            dsglMouseX = frameCursor.mouseX,
            dsglMouseY = frameCursor.mouseY,
        )
        syncApplicationPortalSurface(
            appPortalEnabled = domainDebugState.appPortalRenderEnabled || domainDebugState.appPortalInputEnabled,
        )
        val systemPortalCommands =
            syncSystemPortalAndCollectCommands(
                tree = tree,
                dsglMouseX = frameCursor.mouseX,
                dsglMouseY = frameCursor.mouseY,
                systemPortalRenderEnabled = domainDebugState.systemPortalRenderEnabled,
            )
        stageSystemPortalCommands(
            systemPortalCommands = systemPortalCommands,
            systemPortalRenderEnabled = domainDebugState.systemPortalRenderEnabled,
        )
        val debugDomainCommands = collectDebugDomainCommands()
        updateFrameInteractionState(
            tree = tree,
            dtSeconds = dtSeconds,
            dsglMouseX = frameCursor.mouseX,
            dsglMouseY = frameCursor.mouseY,
            appPortalInputEnabled = domainDebugState.appPortalInputEnabled,
            systemPortalInputEnabled = domainDebugState.systemPortalInputEnabled,
            inspectorBlocks = domainDebugState.inspectorBlocks,
        )
        val commands =
            paintApplicationRootOrFallback(
                tree = tree,
                stylesAlreadyApplied = layoutPhase.stylesAlreadyApplied,
                mouseX = mouseX,
                mouseY = mouseY,
                partialTicks = partialTicks,
            ) ?: return
        syncCollectAndStageApplicationPortalAfterRootPaint(
            tree = tree,
            appPortalRenderEnabled = domainDebugState.appPortalRenderEnabled,
            appPortalInputEnabled = domainDebugState.appPortalInputEnabled,
        )
        composeAndPresentFrame(
            tree = tree,
            commands = commands,
            debugDomainCommands = debugDomainCommands,
            rebuiltThisFrame = rebuiltThisFrame,
            layoutCommittedThisFrame = layoutPhase.layoutCommittedThisFrame,
        )
        finishDrawScreenFrame(
            tree = tree,
            mouseX = mouseX,
            mouseY = mouseY,
            partialTicks = partialTicks,
        )
    }

    private data class FrameCursorPosition(
        val mouseX: Int,
        val mouseY: Int,
    )

    private data class LayoutPhaseResult(
        val stylesAlreadyApplied: Boolean,
        val layoutCommittedThisFrame: Boolean,
    )

    private data class DomainSurfaceFrameState(
        val appPortalRenderEnabled: Boolean,
        val systemPortalRenderEnabled: Boolean,
        val appPortalInputEnabled: Boolean,
        val systemPortalInputEnabled: Boolean,
        val inspectorBlocks: Boolean,
    )

    private data class DebugDomainCommands(
        val root: List<RenderCommand>,
        val portal: List<RenderCommand>,
    )

    private fun prepareFrameCursor(): FrameCursorPosition {
        updateSize(force = false)
        val dsglMouseX = lastViewport.rawMouseToDsglX(Mouse.getX())
        val dsglMouseY = lastViewport.rawMouseToDsglY(Mouse.getY())
        window.onFrame(System.currentTimeMillis())
        return FrameCursorPosition(
            mouseX = dsglMouseX,
            mouseY = dsglMouseY,
        )
    }

    private fun tickFrameAndAnimations(tree: DomTree, partialTicks: Float): Double {
        val nowNanos = System.nanoTime()
        val dtSeconds =
            if (lastFrameNanos == 0L) {
                1.0 / 60.0
            } else {
                ((nowNanos - lastFrameNanos).toDouble() / 1_000_000_000.0).coerceIn(0.0, 0.25)
            }
        lastFrameNanos = nowNanos
        DomainSurfaceDebugState.updateFrameTiming(dtSeconds)
        window.tick(dtSeconds.toFloat(), partialTicks)
        val animationVisualsChanged = StyleAnimationEngine.tickAndApply(tree.root, dtSeconds, partialTicks)
        if (animationVisualsChanged) {
            tree.markVisualDirty()
        }
        return dtSeconds
    }

    private fun commitLayoutPhaseOrFallback(
        tree: DomTree,
        mouseX: Int,
        mouseY: Int,
        partialTicks: Float,
    ): LayoutPhaseResult? {
        var stylesAlreadyApplied = false
        var layoutCommittedThisFrame = false
        if (needsLayout) {
            tracePhase("layout.start")
            if (tryCommitLayout(tree, "drawScreen")) {
                needsLayout = false
                stylesAlreadyApplied = true
                layoutCommittedThisFrame = true
                tracePhase("layout.end")
            } else {
                tracePhase("layout.fail")
                adapter.paint(composedCommandsBuffer)
                flushPendingCleanup()
                super.drawScreen(mouseX, mouseY, partialTicks)
                captureColorPickerEyedropperSamples()
                return null
            }
        }
        return LayoutPhaseResult(
            stylesAlreadyApplied = stylesAlreadyApplied,
            layoutCommittedThisFrame = layoutCommittedThisFrame,
        )
    }

    private fun syncInspectorAndResolveSurfaceState(dsglMouseX: Int, dsglMouseY: Int): DomainSurfaceFrameState {
        val appPortalRenderEnabled = DomainSurfaceDebugState.isRenderEnabled(ScreenDomainSurfaces.ApplicationPortal)
        val systemPortalRenderEnabled = DomainSurfaceDebugState.isRenderEnabled(ScreenDomainSurfaces.SystemPortal)
        val appPortalInputEnabled = DomainSurfaceDebugState.isInputEnabled(ScreenDomainSurfaces.ApplicationPortal)
        val systemPortalInputEnabled = DomainSurfaceDebugState.isInputEnabled(ScreenDomainSurfaces.SystemPortal)
        val inspectorBlocks =
            systemPortalInputEnabled &&
                systemPortalHost.isDeclarativeInspectorActive() &&
                systemPortalHost.declarativeInspectorContainsPoint(dsglMouseX, dsglMouseY)
        return DomainSurfaceFrameState(
            appPortalRenderEnabled = appPortalRenderEnabled,
            systemPortalRenderEnabled = systemPortalRenderEnabled,
            appPortalInputEnabled = appPortalInputEnabled,
            systemPortalInputEnabled = systemPortalInputEnabled,
            inspectorBlocks = inspectorBlocks,
        )
    }

    private fun paintApplicationRootOrFallback(
        tree: DomTree,
        stylesAlreadyApplied: Boolean,
        mouseX: Int,
        mouseY: Int,
        partialTicks: Float,
    ): List<RenderCommand>? {
        tracePhase("commands.start")
        if (!stylesAlreadyApplied) {
            tracePhase("style.start")
        }
        val commands =
            try {
                tree.paint(adapter, applyStyles = !stylesAlreadyApplied)
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Throwable,
            ) {
                logPipelineError(
                    key = "draw.paint",
                    message = "[DSGL] Paint pipeline failed; rendering previous committed frame: ${error.message}",
                )
                adapter.paint(composedCommandsBuffer)
                flushPendingCleanup()
                super.drawScreen(mouseX, mouseY, partialTicks)
                captureColorPickerEyedropperSamples()
                return null
            }
        if (!stylesAlreadyApplied) {
            tracePhase("style.end")
        }
        return commands
    }

    private fun syncFeatureRuntimeFrame(tree: DomTree, dsglMouseX: Int, dsglMouseY: Int) {
        applicationPortalHost.syncPortalFrame(
            measureContext = adapter,
            viewportWidth = lastWidth,
            viewportHeight = lastHeight,
            viewportScale = 1f,
            mouseX = dsglMouseX,
            mouseY = dsglMouseY,
        )
        systemPortalHost.syncPortalFrame(adapter, lastWidth, lastHeight, 1f)
        refreshActiveColorSamplerOwner(tree.root)
    }

    private fun syncApplicationPortalSurface(appPortalEnabled: Boolean) {
        if (!appPortalEnabled) return
        try {
            applicationPortalHost.render(adapter, lastWidth, lastHeight)
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Throwable,
        ) {
            logPipelineError(
                key = "draw.applicationPortal.sync",
                message =
                    "[DSGL] Application portal sync failed; " +
                        "skipping application portal sync frame: ${error.message}",
            )
        }
    }

    private fun syncCollectAndStageApplicationPortalAfterRootPaint(
        tree: DomTree,
        appPortalRenderEnabled: Boolean,
        appPortalInputEnabled: Boolean,
    ) {
        syncApplicationPortalSurface(
            appPortalEnabled = appPortalRenderEnabled || appPortalInputEnabled,
        )
        val applicationPortalCommands = collectApplicationPortalCommands(appPortalRenderEnabled)
        stageApplicationPortalCommands(
            tree = tree,
            applicationPortalCommands = applicationPortalCommands,
            appPortalRenderEnabled = appPortalRenderEnabled,
        )
    }

    private fun collectApplicationPortalCommands(appPortalRenderEnabled: Boolean): List<RenderCommand> {
        if (!appPortalRenderEnabled) {
            return emptyList()
        }
        return try {
            applicationPortalHost.paint(adapter)
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Throwable,
        ) {
            logPipelineError(
                key = "draw.applicationPortal",
                message = "[DSGL] Application portal paint failed; skipping application portal frame: ${error.message}",
            )
            emptyList()
        }
    }

    private fun syncSystemPortalAndCollectCommands(
        tree: DomTree,
        dsglMouseX: Int,
        dsglMouseY: Int,
        systemPortalRenderEnabled: Boolean,
    ): List<RenderCommand> {
        syncSystemPortalFrame(tree, dsglMouseX, dsglMouseY)
        if (!systemPortalRenderEnabled) {
            return emptyList()
        }
        return try {
            systemPortalHost.render(adapter, lastWidth, lastHeight)
            systemPortalHost.paint(adapter)
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Throwable,
        ) {
            logPipelineError(
                key = "draw.systemPortal",
                message = "[DSGL] System portal paint failed; skipping system portal frame: ${error.message}",
            )
            emptyList()
        }
    }

    private fun stageSystemPortalCommands(
        systemPortalCommands: List<RenderCommand>,
        systemPortalRenderEnabled: Boolean,
    ) {
        systemPortalCommandsBuffer.clear()
        systemPortalCommandsBuffer.addAll(systemPortalCommands)
        if (systemPortalRenderEnabled) {
            systemPortalHost.appendFloatingPortalCommands(
                measureContext = adapter,
                viewportWidth = lastWidth,
                viewportHeight = lastHeight,
                out = systemPortalCommandsBuffer,
            )
        }
    }

    private fun collectDebugDomainCommands(): DebugDomainCommands {
        val root =
            runCatching {
                debugDomainRootHost.render(adapter, lastWidth, lastHeight)
                debugDomainRootHost.paint(adapter)
            }.getOrElse {
                emptyList()
            }
        val portal =
            runCatching {
                debugDomainPortalHost.render(adapter, lastWidth, lastHeight)
                debugDomainPortalHost.paint(adapter)
            }.getOrElse {
                emptyList()
            }
        return DebugDomainCommands(root = root, portal = portal)
    }

    private fun updateFrameInteractionState(
        tree: DomTree,
        dtSeconds: Double,
        dsglMouseX: Int,
        dsglMouseY: Int,
        appPortalInputEnabled: Boolean,
        systemPortalInputEnabled: Boolean,
        inspectorBlocks: Boolean,
    ) {
        val applicationRootFrameBlocked =
            isApplicationRootFrameBlocked(
                dsglMouseX = dsglMouseX,
                dsglMouseY = dsglMouseY,
                appPortalInputEnabled = appPortalInputEnabled,
                systemPortalInputEnabled = systemPortalInputEnabled,
                inspectorBlocks = inspectorBlocks,
            )
        val prevX = if (lastMoveX == Int.MIN_VALUE) dsglMouseX else lastMoveX
        val prevY = if (lastMoveY == Int.MIN_VALUE) dsglMouseY else lastMoveY
        val dx = dsglMouseX - prevX
        val dy = dsglMouseY - prevY
        val applicationModalBlocks = applicationPortalHost.hasActiveModalPortal()
        val applicationPortalBlocks =
            isApplicationPortalFrameBlocking(
                dsglMouseX = dsglMouseX,
                dsglMouseY = dsglMouseY,
                appPortalInputEnabled = appPortalInputEnabled,
            )
        if (applicationRootFrameBlocked) {
            if (applicationModalBlocks) {
                DndRuntime.engine.cancelActiveDrag()
            }
            if (applicationModalBlocks || applicationPortalBlocks) {
                applicationPortalHost.handleMouseMove(dsglMouseX, dsglMouseY)
            }
            clearHoverChainStates(postLeaveEvents = true, mouseX = dsglMouseX, mouseY = dsglMouseY)
            hoverTarget = null
        } else {
            updateFrameApplicationRootInteraction(tree, dsglMouseX, dsglMouseY, prevX, prevY, dx, dy)
        }
        if (!applicationModalBlocks) {
            DndRuntime.engine.onFrame(tree.root, dtSeconds)
        }
        lastMoveX = dsglMouseX
        lastMoveY = dsglMouseY
    }

    private fun isApplicationRootFrameBlocked(
        dsglMouseX: Int,
        dsglMouseY: Int,
        appPortalInputEnabled: Boolean,
        systemPortalInputEnabled: Boolean,
        inspectorBlocks: Boolean,
    ): Boolean {
        if (appPortalInputEnabled && applicationPortalHost.hasActiveModalPortal()) return true
        if (isApplicationRootPointerDragActive() && pointerCapture.target != null) return false
        if (inspectorBlocks || higherSurfacePointerButton != -1) return true
        if (isApplicationPortalFrameBlocking(dsglMouseX, dsglMouseY, appPortalInputEnabled)) return true
        if (systemPortalInputEnabled && systemPortalHost.hasOpenPortal()) return true
        return isColorPickerFrameBlocking(
            appPortalInputEnabled = appPortalInputEnabled,
            systemPortalInputEnabled = systemPortalInputEnabled,
        )
    }

    private fun isApplicationPortalFrameBlocking(
        dsglMouseX: Int,
        dsglMouseY: Int,
        appPortalInputEnabled: Boolean,
    ): Boolean {
        if (!appPortalInputEnabled) return false
        return applicationPortalHost.hasOpenContextMenuPortal() ||
            applicationPortalHost.hasOpenSelectPortal() ||
            applicationPortalHost.hasDomPointerTargetAt(dsglMouseX, dsglMouseY)
    }

    private fun isColorPickerFrameBlocking(
        appPortalInputEnabled: Boolean,
        systemPortalInputEnabled: Boolean,
    ): Boolean {
        val inlineSamplerOwnsSession = activeColorSamplerOwner is ActiveColorSamplerOwner.Inline
        val systemPickerBlocks = systemPortalInputEnabled && systemPortalHost.isSystemColorPickerOpen()
        val applicationPickerBlocks =
            appPortalInputEnabled &&
                applicationPortalHost.hasOpenColorPickerPortal() &&
                !inlineSamplerOwnsSession
        return systemPickerBlocks || applicationPickerBlocks
    }

    private fun updateFrameApplicationRootInteraction(
        tree: DomTree,
        dsglMouseX: Int,
        dsglMouseY: Int,
        prevX: Int,
        prevY: Int,
        dx: Int,
        dy: Int,
    ) {
        updateHover(tree.root, hoverChain, dsglMouseX, dsglMouseY, dx, dy)
        hoverTarget = hoverChain.lastOrNull()
        if (pointerCapture.target != null && pointerCapture.hasFocusChanged()) {
            releaseDragCapture()
        }
        if (dx != 0 || dy != 0) {
            if (isApplicationRootPointerDragActive()) {
                dispatchApplicationRootPointerDragDelta(
                    tree = tree,
                    mouseX = dsglMouseX,
                    mouseY = dsglMouseY,
                    previousMouseX = prevX,
                    previousMouseY = prevY,
                    dx = dx,
                    dy = dy,
                )
                lastMouseX = dsglMouseX
                lastMouseY = dsglMouseY
            } else {
                DndRuntime.engine.onMouseMove(tree.root, dsglMouseX, dsglMouseY)
                val moveEvent = MouseMoveEvent(dsglMouseX, dsglMouseY, prevX, prevY)
                moveEvent.target = resolveForcedPointerTarget() ?: pointerCapture.target ?: hoverTarget
                EventBus.post(moveEvent)
            }
        }
    }

    private fun stageApplicationPortalCommands(
        tree: DomTree,
        applicationPortalCommands: List<RenderCommand>,
        appPortalRenderEnabled: Boolean,
        measureContext: UiMeasureContext = adapter,
    ) {
        applicationPortalCommandsBuffer.clear()
        if (appPortalRenderEnabled) {
            applicationPortalCommandsBuffer.addAll(applicationPortalCommands)
            if (!applicationPortalHost.hasActiveModalPortal()) {
                applicationPortalHost.appendDndGhostPortalCommands(
                    root = tree.root,
                    measureContext = measureContext,
                    viewportWidth = lastWidth,
                    viewportHeight = lastHeight,
                    out = applicationPortalCommandsBuffer,
                )
            }
            applicationPortalHost.appendFloatingPortalCommands(
                measureContext = measureContext,
                viewportWidth = lastWidth,
                viewportHeight = lastHeight,
                out = applicationPortalCommandsBuffer,
            )
            appendInlineColorPickerPortalCommands(applicationPortalCommandsBuffer)
        }
    }

    private fun composeAndPresentFrame(
        tree: DomTree,
        commands: List<RenderCommand>,
        debugDomainCommands: DebugDomainCommands,
        rebuiltThisFrame: Boolean,
        layoutCommittedThisFrame: Boolean,
    ) {
        domainOrchestrator.composePaintCommands(
            applicationRoot = commands,
            applicationPortal = applicationPortalCommandsBuffer,
            systemPortal = systemPortalCommandsBuffer,
            debugRoot = debugDomainCommands.root,
            debugPortal = debugDomainCommands.portal,
            out = stagingCommandsBuffer,
            shouldRenderSurface = DomainSurfaceDebugState::isRenderEnabled,
        )
        val keepPrevious =
            shouldKeepPreviousFrameCommands(
                tree = tree,
                rebuiltThisFrame = rebuiltThisFrame,
                layoutCommittedThisFrame = layoutCommittedThisFrame,
                candidate = stagingCommandsBuffer,
            )
        if (!keepPrevious) {
            composedCommandsBuffer.clear()
            composedCommandsBuffer.addAll(stagingCommandsBuffer)
        } else {
            blankFrameGuardSkips += 1
            tracePhase("commands.guard-preserved")
        }
        tracePhase("commands.end")
        adapter.paint(composedCommandsBuffer)
    }

    private fun finishDrawScreenFrame(
        tree: DomTree,
        mouseX: Int,
        mouseY: Int,
        partialTicks: Float,
    ) {
        tracePhase("draw.end")
        maybeLogPerf(tree)
        flushPendingCleanup()
        super.drawScreen(mouseX, mouseY, partialTicks)
        captureColorPickerEyedropperSamples()
    }

    override fun keyTyped(typedChar: Char, keyCode: Int) {
        window.onKeyTyped(typedChar, keyCode)
    }

    override fun onGuiClosed() {
        screenOpen = false
        ClipboardBridge.install(null)
        ScreenColorSamplerBridge.install(null)
        FocusManager.clearFocus()
        // The Escape that closed this screen is usually still held: its key-up goes to whatever is shown next, unless
        // it was already queued this tick. Left in, a re-shown instance of the same screen would swallow its first
        // Escape as a repeat.
        pressedKeys.clear()
        DndRuntime.engine.cancelActiveDrag()
        applicationPortalHost.closeFloatingPortals()
        systemPortalHost.clearRefs()
        clearActiveTarget()
        flushPendingCleanup()
        clearHoverChainStates()
        inspector.deactivate()
        inspectorPointerCaptured = false
        colorSamplerOwnershipRouter.reset()
        activeColorSamplerOwner = ActiveColorSamplerOwner.None
        activeInlineColorSamplerNode = null
        layoutRevision = 0L
        StyleEngine.clearAllInspectorOverrides()
        StyleAnimationEngine.clear()
        domTree?.clearRefs()
        applicationPortalHost.clearRefs()
        systemPortalHost.clearRefs()
        debugDomainRootHost.clearRefs()
        debugDomainPortalHost.clearRefs()
        domTree?.root?.let { root ->
            EventBus.run { root.clearListenersDeep() }
        }
        hoverChain.clear()
        hoverTarget = null
        releaseDragCapture()
        lastFrameNanos = 0L
        systemPortalHost.disposeHookRuntime()
        window.disposeHookRuntime()
        window.onClose()
        super.onGuiClosed()
    }

    override fun doesGuiPauseGame(): Boolean = false

    override fun requestRebuild(reason: String?) {
        needsRender = true
    }

    @Suppress("EmptyFunctionBlock")
    override fun requestRedraw() {
    }

    override fun getViewport(): Viewport = lastViewport

    private fun updateSize(force: Boolean) {
        applyViewport(adapter.viewport(), force)
    }

    /**
     * A new viewport, or [force] on every init: popups placed against the old layout close, while panes - the
     * floating window, the colour picker - stay and clamp themselves into it.
     */
    private fun applyViewport(viewport: Viewport, force: Boolean) {
        val width = viewport.width
        val height = viewport.height
        lastViewport = viewport
        if (force || width != lastWidth || height != lastHeight) {
            applicationPortalHost.closeFloatingPortalsOnViewportChange()
            lastWidth = width
            lastHeight = height
            needsLayout = true
            needsRender = true
            window.onResize(width, height)
        }
    }

    private fun rebuildIfNeeded(): Boolean {
        val hotSwapped = HotReloadBridge.consumeHotSwap()
        if (!hotSwapped && !needsRender && domTree != null) {
            return false
        }

        if (hotSwapped) {
            println("Hot swapped - re-building the DOM")
        }

        return try {
            tracePhase("rebuild.start")
            rendersCount++
            val nextTree = renderWithHookSession(hotSwapped)
            val currentTree = domTree
            if (currentTree == null) {
                domTree = nextTree
            } else {
                val reconcile = currentTree.reconcileWith(nextTree)
                if (reconcile.detachedRoots.isNotEmpty()) {
                    pendingCleanupRoots.addAll(reconcile.detachedRoots)
                    flushPendingCleanup()
                }
                domTree = currentTree
            }
            // Reconcile may involve selector-state mutations on template nodes.
            // Force a full style pass on the active retained tree to avoid one-frame unstyled flashes.
            StyleEngine.markSelectorStateChanged()
            needsRender = false
            needsLayout = true
            domTree?.root?.let { root ->
                // Stamp unconditionally, retain only what this tree owns. The reconcile above already re-resolved
                // focus for the application tree; an unguarded retain here would additionally search a foreign
                // surface's focus by position and could move it onto an application node.
                FocusManager.setFallbackFocusRoot(root)
                FocusManager.retainFocusWithin(root)
                restoreDragCapture(root)
                DndRuntime.engine.rebindAfterReconcile(root)
            }
            window.commitRenderBuild()
            tracePhase("rebuild.end")
            true
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Throwable,
        ) {
            window.discardRenderBuild()
            logPipelineError(
                key = "rebuild",
                message = "[DSGL] Rebuild failed; keeping previous committed frame/tree: ${error.message}",
            )
            false
        }
    }

    private fun renderWithHookSession(hotSwapped: Boolean): DomTree {
        val mode = if (hotSwapped) HookRenderSessionMode.HotReload else HookRenderSessionMode.Normal
        val maxAttempts = if (hotSwapped) 8 else 1
        var attempt = 0
        var lastRemountRequest: HookHotReloadRemountException? = null

        while (attempt < maxAttempts) {
            attempt += 1
            window.beginRenderBuild(mode)
            var remountRequested = false
            try {
                return window.render()
            } catch (remount: HookHotReloadRemountException) {
                if (!hotSwapped) {
                    throw remount
                }
                remountRequested = true
                lastRemountRequest = remount
                println(remount.message)
            } finally {
                window.endRenderBuild()
                if (remountRequested) {
                    window.discardRenderBuild()
                }
            }
        }

        error(
            "Hot-reload hook remount recovery exceeded $maxAttempts attempts: ${lastRemountRequest?.message}",
        )
    }

    override fun handleKeyboardInput() {
        updateSize(force = false)
        KeyModifiers.sync(
            shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT),
            control = Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL),
            meta = Keyboard.isKeyDown(Keyboard.KEY_LMETA) || Keyboard.isKeyDown(Keyboard.KEY_RMETA),
        )
        runSurfaceInputFrame(applicationPortalHost)
        runSurfaceInputFrame(systemPortalHost)
        applicationPortalHost.syncPortalFrame(
            measureContext = adapter,
            viewportWidth = lastWidth,
            viewportHeight = lastHeight,
            viewportScale = 1f,
            mouseX = if (lastMoveX == Int.MIN_VALUE) lastMouseX else lastMoveX,
            mouseY = if (lastMoveY == Int.MIN_VALUE) lastMouseY else lastMoveY,
        )
        val keyCode = Keyboard.getEventKey()
        val keyChar = Keyboard.getEventCharacter()
        val inspectorMouseX = if (lastMoveX == Int.MIN_VALUE) lastMouseX else lastMoveX
        val inspectorMouseY = if (lastMoveY == Int.MIN_VALUE) lastMouseY else lastMoveY
        if (Keyboard.getEventKeyState()) {
            if (handleKeyboardKeyDown(
                    keyCode = keyCode,
                    keyChar = keyChar,
                    inspectorMouseX = inspectorMouseX,
                    inspectorMouseY = inspectorMouseY,
                )
            ) {
                return
            }
        } else {
            if (handleKeyboardKeyUp(keyCode, keyChar)) return
        }

        mc.dispatchKeypresses()
    }

    private fun handleKeyboardKeyDown(
        keyCode: Int,
        keyChar: Char,
        inspectorMouseX: Int,
        inspectorMouseY: Int,
    ): Boolean {
        if (!Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) && keyCode == Keyboard.KEY_F12) {
            inspector.toggle()
            inspectorPointerCaptured = false
            if (inspector.active) {
                DndRuntime.engine.cancelActiveDrag()
                releaseDragCapture()
                clearActiveTarget()
                clearHoverChainStates()
            }
            mc.dispatchKeypresses()
            return true
        }
        // TODO(Veritaris): remove this handling from production build
        if (keyCode == Keyboard.KEY_F6) {
            StyleEngine.forceReloadStylesheets()
            requestRebuild("style reload")
        }
        if (keyCode == Keyboard.KEY_F10) {
            val demoAnchorX = if (lastMoveX == Int.MIN_VALUE) inspectorMouseX else lastMoveX
            val demoAnchorY = if (lastMoveY == Int.MIN_VALUE) inspectorMouseY else lastMoveY
            applicationPortalHost.toggleFloatingWindowDemo(demoAnchorX, demoAnchorY)
            mc.dispatchKeypresses()
            return true
        }
        when (
            dispatchDomainKeyDown(
                keyCode = keyCode,
                keyChar = keyChar,
            )
        ) {
            DomainKeyDispatchResult.HigherSurfaceConsumed -> {
                mc.dispatchKeypresses()
                return true
            }

            DomainKeyDispatchResult.ApplicationRootHandled, DomainKeyDispatchResult.None -> return false
        }
    }

    private enum class DomainKeyDispatchResult {
        None,
        HigherSurfaceConsumed,
        ApplicationRootHandled,
    }

    private fun handleKeyboardKeyUp(keyCode: Int, keyChar: Char): Boolean {
        when (
            dispatchDomainKeyUp(
                keyCode = keyCode,
                keyChar = keyChar,
            )
        ) {
            DomainKeyDispatchResult.HigherSurfaceConsumed -> {
                mc.dispatchKeypresses()
                return true
            }

            DomainKeyDispatchResult.ApplicationRootHandled, DomainKeyDispatchResult.None -> return false
        }
    }

    override fun handleMouseInput() {
        updateSize(force = false)
        rebuildIfNeeded()
        val tree = prepareMouseInputTree() ?: return
        val inputEvent = readMouseInputEvent()
        syncMouseInputFrame(tree, inputEvent)
        when (dispatchDomainPointerPhase(tree, inputEvent)) {
            DomainPointerDispatchResult.HigherSurfaceConsumed -> return
            DomainPointerDispatchResult.ApplicationRootHandled, DomainPointerDispatchResult.None ->
                finishMouseInputEvent(inputEvent)
        }
    }

    private enum class DomainPointerDispatchResult {
        None,
        HigherSurfaceConsumed,
        ApplicationRootHandled,
    }

    private data class MouseInputEvent(
        val mouseX: Int,
        val mouseY: Int,
        val dWheel: Int,
        val mouseButton: Int,
    )

    private data class DomainPointerDispatchContext(
        val inputEvent: MouseInputEvent,
        val mappedButton: MouseButton?,
        val buttonPressed: Boolean,
        val applicationRootPressMove: Boolean,
    )

    private fun prepareMouseInputTree(): DomTree? {
        val tree = domTree ?: return null
        if (needsLayout) {
            if (tryCommitLayout(tree, "handleMouseInput")) {
                needsLayout = false
            } else {
                return null
            }
        }
        return tree
    }

    private fun readMouseInputEvent(): MouseInputEvent =
        MouseInputEvent(
            mouseX = lastViewport.rawMouseToDsglX(Mouse.getEventX()),
            mouseY = lastViewport.rawMouseToDsglY(Mouse.getEventY()),
            dWheel = Mouse.getDWheel(),
            mouseButton = Mouse.getEventButton(),
        )

    private fun syncMouseInputFrame(tree: DomTree, inputEvent: MouseInputEvent) {
        applicationPortalHost.syncPortalFrame(
            measureContext = adapter,
            viewportWidth = lastWidth,
            viewportHeight = lastHeight,
            viewportScale = 1f,
            mouseX = inputEvent.mouseX,
            mouseY = inputEvent.mouseY,
        )
        systemPortalHost.syncPortalFrame(
            measureContext = adapter,
            viewportWidth = lastWidth,
            viewportHeight = lastHeight,
            viewportScale = 1f,
        )
        runSurfaceInputFrame(applicationPortalHost)
        runSurfaceInputFrame(systemPortalHost)
        runSurfaceInputFrame(debugDomainRootHost)
        runSurfaceInputFrame(debugDomainPortalHost)
        syncSystemPortalFrame(tree, inputEvent.mouseX, inputEvent.mouseY)
        refreshActiveColorSamplerOwner(tree.root)
    }

    /**
     * Hands the System portal - and through it the inspector - the frame, from both the draw and the input path.
     *
     * The two paths must pass the same surfaces: the input path re-syncs just before dispatching a press, so a call
     * that left them out would clear them right before every inspector pick.
     */
    private fun syncSystemPortalFrame(tree: DomTree, cursorX: Int, cursorY: Int) {
        systemPortalHost.syncFrame(
            inspectedRoot = tree.root,
            inspectedLayoutRevision = layoutRevision,
            inspectedHookOwner = window,
            cursorX = cursorX,
            cursorY = cursorY,
            inspectorPointerCaptured = inspectorPointerCaptured,
            inspectedSurfaces = inspectedSurfaces(),
        )
    }

    /**
     * The surfaces besides the application root whose DOM the inspector may browse.
     *
     * A surface counts only while it is render- or input-enabled, because that is when it is laid out - otherwise its
     * node bounds would be stale for highlighting and picking.
     */
    internal fun inspectedSurfaces(): List<InspectedSurfaceRoot> =
        buildList {
            for (host in surfaceHosts) {
                val enabled =
                    DomainSurfaceDebugState.isRenderEnabled(host.surface) ||
                        DomainSurfaceDebugState.isInputEnabled(host.surface)
                val root = host.inspectableRoot
                if (enabled && root != null) add(InspectedSurfaceRoot(host.surface, root))
            }
        }

    private fun runSurfaceInputFrame(host: DomainSurfaceHost) {
        host.onInputFrame(lastWidth, lastHeight)
    }

    private fun dispatchDomainPointerPhase(tree: DomTree, inputEvent: MouseInputEvent): DomainPointerDispatchResult {
        val context =
            DomainPointerDispatchContext(
                inputEvent = inputEvent,
                mappedButton = mapButton(inputEvent.mouseButton),
                buttonPressed = Mouse.getEventButtonState(),
                applicationRootPressMove = inputEvent.mouseButton == -1 && eventButton != -1,
            )
        val consumedBy =
            domainOrchestrator.firstInputConsumer(
                canConsume = { surface ->
                    consumeDomainPointerSurface(surface = surface, tree = tree, context = context)
                },
                isSurfaceInputEnabled = DomainSurfaceDebugState::isInputEnabled,
            )
        return when (consumedBy) {
            null ->
                if (isHigherSurfaceOwnedPointerRelease(context)) {
                    higherSurfacePointerButton = -1
                    consumePortalPointerState(
                        mouseX = inputEvent.mouseX,
                        mouseY = inputEvent.mouseY,
                        cancelRootDnd = context.inputEvent.mouseButton != -1,
                    )
                    DomainPointerDispatchResult.HigherSurfaceConsumed
                } else {
                    DomainPointerDispatchResult.None
                }
            ScreenDomainSurfaces.ApplicationRoot -> DomainPointerDispatchResult.ApplicationRootHandled
            else -> {
                updateHigherSurfacePointerOwnership(context)
                consumePortalPointerState(
                    mouseX = inputEvent.mouseX,
                    mouseY = inputEvent.mouseY,
                    cancelRootDnd = context.inputEvent.mouseButton != -1,
                )
                DomainPointerDispatchResult.HigherSurfaceConsumed
            }
        }
    }

    private fun consumeDomainPointerSurface(
        surface: ScreenDomainSurface,
        tree: DomTree,
        context: DomainPointerDispatchContext,
    ): Boolean =
        when (surface) {
            ScreenDomainSurfaces.DebugPortal -> consumeDebugPortalPointerSurface(context)
            ScreenDomainSurfaces.DebugRoot -> consumeDebugRootPointerSurface(context)
            ScreenDomainSurfaces.SystemPortal -> consumeSystemPortalPointerSurface(context)
            ScreenDomainSurfaces.SystemRoot -> false
            ScreenDomainSurfaces.ApplicationPortal -> consumeApplicationPortalPointerSurface(context)
            ScreenDomainSurfaces.ApplicationRoot ->
                if (isHigherSurfaceOwnedPointerRelease(context)) {
                    false
                } else {
                    dispatchApplicationRootPointerSurface(
                        tree = tree,
                        inputEvent = context.inputEvent,
                    )
                }

            else -> false
        }

    private fun isHigherSurfaceOwnedPointerRelease(context: DomainPointerDispatchContext): Boolean =
        context.inputEvent.mouseButton != -1 &&
            !context.buttonPressed &&
            context.inputEvent.mouseButton == higherSurfacePointerButton

    private fun updateHigherSurfacePointerOwnership(context: DomainPointerDispatchContext) {
        if (context.inputEvent.mouseButton == -1 || context.mappedButton == null) return
        if (context.buttonPressed) {
            higherSurfacePointerButton = context.inputEvent.mouseButton
        } else if (higherSurfacePointerButton == context.inputEvent.mouseButton) {
            higherSurfacePointerButton = -1
        }
    }

    private fun consumeDebugRootPointerSurface(context: DomainPointerDispatchContext): Boolean {
        if (context.applicationRootPressMove) {
            return false
        }
        return consumeDebugPointerEvent(
            host = debugDomainRootHost,
            mouseX = context.inputEvent.mouseX,
            mouseY = context.inputEvent.mouseY,
            dWheel = context.inputEvent.dWheel,
            mappedButton = context.mappedButton,
            mouseButton = context.inputEvent.mouseButton,
            buttonPressed = context.buttonPressed,
        )
    }

    private fun consumeDebugPortalPointerSurface(context: DomainPointerDispatchContext): Boolean {
        if (context.applicationRootPressMove) {
            return false
        }
        return consumeDebugPointerEvent(
            host = debugDomainPortalHost,
            mouseX = context.inputEvent.mouseX,
            mouseY = context.inputEvent.mouseY,
            dWheel = context.inputEvent.dWheel,
            mappedButton = context.mappedButton,
            mouseButton = context.inputEvent.mouseButton,
            buttonPressed = context.buttonPressed,
        )
    }

    private fun consumeSystemPortalPointerSurface(context: DomainPointerDispatchContext): Boolean {
        if (context.applicationRootPressMove) {
            return false
        }
        return consumeSystemPortalPointerEvent(
            mouseX = context.inputEvent.mouseX,
            mouseY = context.inputEvent.mouseY,
            dWheel = context.inputEvent.dWheel,
            mouseButton = context.inputEvent.mouseButton,
            mappedButton = context.mappedButton,
            buttonPressed = context.buttonPressed,
        )
    }

    private fun consumeApplicationPortalPointerSurface(context: DomainPointerDispatchContext): Boolean {
        if (context.applicationRootPressMove) {
            return false
        }
        return consumeApplicationPortalPointerEvent(
            mouseX = context.inputEvent.mouseX,
            mouseY = context.inputEvent.mouseY,
            dWheel = context.inputEvent.dWheel,
            mouseButton = context.inputEvent.mouseButton,
            mappedButton = context.mappedButton,
            buttonPressed = context.buttonPressed,
        )
    }

    private fun dispatchApplicationRootPointerSurface(tree: DomTree, inputEvent: MouseInputEvent): Boolean {
        refreshHoverTarget(inputEvent.mouseX, inputEvent.mouseY)
        if (inputEvent.mouseButton > 2) {
            return false
        }
        val pointerHandled = dispatchApplicationRootPointerPhase(tree, inputEvent)
        val wheelHandled = dispatchApplicationRootWheelPhase(inputEvent)
        return pointerHandled || wheelHandled
    }

    private fun dispatchApplicationRootPointerPhase(tree: DomTree, inputEvent: MouseInputEvent): Boolean {
        if (inputEvent.mouseButton != -1 && Mouse.getEventButtonState()) {
            dispatchApplicationRootPointerDown(tree, inputEvent, Minecraft.getSystemTime())
            return true
        } else if (inputEvent.mouseButton != -1 && eventButton == inputEvent.mouseButton) {
            dispatchApplicationRootPointerUp(tree, inputEvent)
            return true
        } else if (eventButton != -1 && lastMouseEvent > 0L) {
            dispatchApplicationRootPointerDrag(tree, inputEvent)
            return true
        }
        return false
    }

    private fun dispatchApplicationRootPointerDown(tree: DomTree, inputEvent: MouseInputEvent, eventTimeMs: Long) {
        eventButton = inputEvent.mouseButton
        lastMouseEvent = eventTimeMs
        mapButton(inputEvent.mouseButton)?.let { mappedButton ->
            val event = MouseDownEvent(inputEvent.mouseX, inputEvent.mouseY, mappedButton)
            event.target = resolvePointerDownTarget()
            EventBus.post(event)
            if (mappedButton == MouseButton.LEFT) {
                setActiveTarget(event.target ?: hoverTarget)
                val captureTarget =
                    PointerCaptureSession.resolveCaptureTarget(
                        start = event.target ?: hoverTarget,
                        mouseX = inputEvent.mouseX,
                        mouseY = inputEvent.mouseY,
                    )
                if (captureTarget != null) {
                    setDragCapture(captureTarget)
                    captureTarget.beginPointerCapture(inputEvent.mouseX, inputEvent.mouseY, mappedButton)
                } else if (pointerCapture.target != null) {
                    releaseDragCapture()
                }
                if (captureTarget == null && !event.cancelled) {
                    DndRuntime.engine.onMouseDown(tree.root, event.target ?: hoverTarget, event)
                }
            } else if (!event.cancelled) {
                DndRuntime.engine.onMouseDown(tree.root, event.target ?: hoverTarget, event)
            }
        }
    }

    private fun dispatchApplicationRootPointerUp(tree: DomTree, inputEvent: MouseInputEvent) {
        val releaseTarget = resolvePointerUpTarget()
        val hadDragCapture = pointerCapture.target != null
        eventButton = -1
        mapButton(inputEvent.mouseButton)?.let { mappedButton ->
            val upEvent = MouseUpEvent(inputEvent.mouseX, inputEvent.mouseY, mappedButton)
            upEvent.target = releaseTarget
            EventBus.post(upEvent)
            pointerCapture.target?.endPointerCapture(inputEvent.mouseX, inputEvent.mouseY, mappedButton)
            val dndConsumed = DndRuntime.engine.onMouseUp(tree.root, upEvent)
            if (!hadDragCapture && !dndConsumed) {
                val clickEvent = MouseClickEvent(inputEvent.mouseX, inputEvent.mouseY, mappedButton)
                clickEvent.target = resolveClickTarget()
                EventBus.post(clickEvent)
            }
        }
        clearActiveTarget()
        releaseDragCapture()
    }

    private fun dispatchApplicationRootPointerDrag(tree: DomTree, inputEvent: MouseInputEvent) {
        mapButton(eventButton)?.let { mappedButton ->
            val dx = inputEvent.mouseX - lastMouseX
            val dy = inputEvent.mouseY - lastMouseY
            if (dx != 0 || dy != 0) {
                dispatchApplicationRootPointerDragDelta(
                    tree = tree,
                    mouseX = inputEvent.mouseX,
                    mouseY = inputEvent.mouseY,
                    previousMouseX = lastMouseX,
                    previousMouseY = lastMouseY,
                    dx = dx,
                    dy = dy,
                    mappedButton = mappedButton,
                )
            }
        }
    }

    private fun dispatchApplicationRootPointerDragDelta(
        tree: DomTree,
        mouseX: Int,
        mouseY: Int,
        previousMouseX: Int,
        previousMouseY: Int,
        dx: Int,
        dy: Int,
        mappedButton: MouseButton? = mapButton(eventButton),
    ) {
        val button = mappedButton ?: return
        val captured = pointerCapture.target
        if (captured == null) {
            DndRuntime.engine.onMouseMove(tree.root, mouseX, mouseY)
        }
        val dragEvent =
            MouseDragEvent(
                previousMouseX,
                previousMouseY,
                dx,
                dy,
                button,
            )
        if (captured != null || !DndRuntime.engine.isDragging) {
            dragEvent.target = captured ?: hoverTarget
            EventBus.post(dragEvent)
        }
        captured?.continuePointerCapture(
            mouseX = mouseX,
            mouseY = mouseY,
            mouseDX = dx,
            mouseDY = dy,
            button = button,
        )
    }

    private fun dispatchApplicationRootWheelPhase(inputEvent: MouseInputEvent): Boolean {
        if (inputEvent.dWheel != 0) {
            val wheelTarget = resolveWheelTarget()
            if (wheelTarget != null) {
                val wheelEvent = MouseWheelEvent(inputEvent.mouseX, inputEvent.mouseY, inputEvent.dWheel)
                wheelEvent.target = wheelTarget
                EventBus.post(wheelEvent)
                if (!wheelEvent.cancelled) {
                    bubbleGenericWheel(wheelTarget, inputEvent.mouseX, inputEvent.mouseY, inputEvent.dWheel)
                }
                return true
            }
        }
        return false
    }

    private fun finishMouseInputEvent(inputEvent: MouseInputEvent) {
        lastMouseX = inputEvent.mouseX
        lastMouseY = inputEvent.mouseY
    }

    private fun dispatchDomainKeyDown(keyCode: Int, keyChar: Char): DomainKeyDispatchResult {
        val consumedBy =
            domainOrchestrator.firstInputConsumer(
                canConsume = { surface ->
                    when (surface) {
                        ScreenDomainSurfaces.DebugPortal -> debugDomainPortalHost.handleKeyDown(keyCode, keyChar)
                        ScreenDomainSurfaces.DebugRoot -> debugDomainRootHost.handleKeyDown(keyCode, keyChar)

                        ScreenDomainSurfaces.SystemPortal ->
                            consumeSystemPortalKeyDown(
                                keyCode = keyCode,
                                keyChar = keyChar,
                            )

                        ScreenDomainSurfaces.ApplicationPortal -> consumeApplicationPortalKeyDown(keyCode, keyChar)
                        ScreenDomainSurfaces.ApplicationRoot -> {
                            dispatchApplicationRootKeyDown(keyCode, keyChar)
                            true
                        }
                        ScreenDomainSurfaces.SystemRoot -> false
                        else -> false
                    }
                },
                isSurfaceInputEnabled = DomainSurfaceDebugState::isInputEnabled,
            )
        return when (consumedBy) {
            null -> DomainKeyDispatchResult.None
            ScreenDomainSurfaces.ApplicationRoot -> DomainKeyDispatchResult.ApplicationRootHandled
            else -> DomainKeyDispatchResult.HigherSurfaceConsumed
        }
    }

    private fun dispatchDomainKeyUp(keyCode: Int, keyChar: Char): DomainKeyDispatchResult {
        val consumedBy =
            domainOrchestrator.firstInputConsumer(
                canConsume = { surface ->
                    when (surface) {
                        ScreenDomainSurfaces.DebugPortal -> debugDomainPortalHost.handleKeyUp(keyCode, keyChar)
                        ScreenDomainSurfaces.DebugRoot -> debugDomainRootHost.handleKeyUp(keyCode, keyChar)

                        ScreenDomainSurfaces.SystemPortal ->
                            consumeSystemPortalKeyUp(
                                keyCode = keyCode,
                                keyChar = keyChar,
                            )

                        ScreenDomainSurfaces.ApplicationPortal -> consumeApplicationPortalKeyUp(keyCode, keyChar)
                        ScreenDomainSurfaces.ApplicationRoot -> dispatchApplicationRootKeyUp(keyCode, keyChar)
                        ScreenDomainSurfaces.SystemRoot -> false
                        else -> false
                    }
                },
                isSurfaceInputEnabled = DomainSurfaceDebugState::isInputEnabled,
            )
        return when (consumedBy) {
            null -> DomainKeyDispatchResult.None
            ScreenDomainSurfaces.ApplicationRoot -> DomainKeyDispatchResult.ApplicationRootHandled
            else -> DomainKeyDispatchResult.HigherSurfaceConsumed
        }
    }

    private fun dispatchApplicationRootKeyDown(keyCode: Int, keyChar: Char) {
        if (pressedKeys.add(keyCode)) {
            val downEvent = dispatchFocusedApplicationRootKeyDown(keyCode, keyChar)
            if (!downEvent.cancelled && keyCode == Keyboard.KEY_ESCAPE && downEvent.target != null) {
                FocusManager.clearFocus()
                downEvent.cancelled = true
            }
            if (downEvent.cancelled) {
                pressedKeys.remove(keyCode)
            } else {
                window.onKeyTyped(keyChar, keyCode)
                if (keyCode == Keyboard.KEY_ESCAPE) {
                    closeScreenOrInspectorOnEscape()
                }
            }
        }
    }

    /**
     * An Escape no surface claimed closes the screen - unless the inspector is open. Closing the screen clears every
     * inspector edit, so that Escape closes the inspector instead, keeping the edits, as F12 does; the next one closes
     * the screen. Decided here, where nothing else wanted the Escape, so open modals and menus still close first.
     */
    private fun closeScreenOrInspectorOnEscape() {
        if (inspector.active) {
            inspector.deactivate()
        } else {
            mc.displayGuiScreen(null)
        }
    }

    private fun dispatchApplicationRootKeyUp(keyCode: Int, keyChar: Char): Boolean {
        if (!pressedKeys.remove(keyCode)) return false
        dispatchFocusedApplicationRootKeyUp(keyCode, keyChar)
        return true
    }

    private fun dispatchFocusedApplicationRootKeyDown(keyCode: Int, keyChar: Char): KeyboardKeyDownEvent {
        val downEvent = KeyboardKeyDownEvent(keyChar, keyCode)
        val root = domTree?.root
        if (root != null) {
            downEvent.target = FocusManager.focusedNodeWithin(root)
            if (downEvent.target != null) {
                EventBus.post(downEvent)
            }
        }
        return downEvent
    }

    private fun dispatchFocusedApplicationRootKeyUp(keyCode: Int, keyChar: Char) {
        val root = domTree?.root ?: return
        val focused = FocusManager.focusedNodeWithin(root) ?: return
        val upEvent = KeyboardKeyUpEvent(keyChar, keyCode)
        upEvent.target = focused
        EventBus.post(upEvent)
    }

    private fun consumeSystemPortalKeyDown(keyCode: Int, keyChar: Char): Boolean {
        if (systemPortalHost.handlePortalKeyDown(keyCode, keyChar)) {
            return true
        }
        if (systemPortalHost.handleKeyDown(keyCode, keyChar)) {
            return true
        }
        return false
    }

    private fun consumeSystemPortalKeyUp(keyCode: Int, keyChar: Char): Boolean {
        if (systemPortalHost.handlePortalKeyUp(keyCode, keyChar)) {
            return true
        }
        if (systemPortalHost.handleKeyUp(keyCode, keyChar)) {
            return true
        }
        return false
    }

    private fun consumeApplicationPortalKeyDown(keyCode: Int, keyChar: Char): Boolean {
        if (applicationPortalHost.handlePortalKeyDownBeforeDom(keyCode, keyChar)) {
            return true
        }
        if (applicationPortalHost.handleKeyDown(keyCode, keyChar)) {
            return true
        }
        if (applicationPortalHost.handlePortalKeyDownAfterDom(keyCode, keyChar)) {
            return true
        }
        return false
    }

    private fun consumeApplicationPortalKeyUp(keyCode: Int, keyChar: Char): Boolean {
        if (applicationPortalHost.handlePortalKeyUpBeforeDom(keyCode, keyChar)) {
            return true
        }
        if (applicationPortalHost.handleKeyUp(keyCode, keyChar)) {
            return true
        }
        if (applicationPortalHost.handlePortalKeyUpAfterDom(keyCode, keyChar)) {
            return true
        }
        return false
    }

    private fun consumeDebugPointerEvent(
        host: DomainSurfaceHost,
        mouseX: Int,
        mouseY: Int,
        dWheel: Int,
        mappedButton: MouseButton?,
        mouseButton: Int,
        buttonPressed: Boolean,
    ): Boolean {
        if (dWheel != 0 && host.handleMouseWheel(mouseX, mouseY, dWheel)) {
            return true
        }
        if (mouseButton != -1 && mappedButton != null) {
            return if (buttonPressed) {
                host.handleMouseDown(mouseX, mouseY, mappedButton)
            } else {
                host.handleMouseUp(mouseX, mouseY, mappedButton)
            }
        }
        if (mouseButton == -1 && host.handleMouseMove(mouseX, mouseY)) {
            return true
        }
        return false
    }

    private fun consumeSystemPortalPointerEvent(
        mouseX: Int,
        mouseY: Int,
        dWheel: Int,
        mouseButton: Int,
        mappedButton: MouseButton?,
        buttonPressed: Boolean,
    ): Boolean {
        if (dWheel != 0 && systemPortalHost.handlePortalMouseWheel(mouseX, mouseY, dWheel)) {
            return true
        }
        if (dWheel != 0 && systemPortalHost.handleMouseWheel(mouseX, mouseY, dWheel)) {
            return true
        }
        if (mouseButton != -1 && mappedButton != null) {
            val consumedBySystemSelect =
                if (buttonPressed) {
                    systemPortalHost.handlePortalMouseDown(mouseX, mouseY, mappedButton)
                } else {
                    systemPortalHost.handlePortalMouseUp(mouseX, mouseY, mappedButton)
                }
            if (consumedBySystemSelect) {
                return true
            }
            val consumedBySystemPortal =
                if (buttonPressed) {
                    systemPortalHost.handleMouseDown(mouseX, mouseY, mappedButton)
                } else {
                    systemPortalHost.handleMouseUp(mouseX, mouseY, mappedButton)
                }
            if (consumedBySystemPortal) {
                return true
            }
        } else if (mouseButton == -1 && systemPortalHost.handlePortalMouseMove(mouseX, mouseY)) {
            return true
        } else if (mouseButton == -1 && systemPortalHost.handleMouseMove(mouseX, mouseY)) {
            return true
        }

        if (!systemPortalHost.isDeclarativeInspectorActive()) return false
        return systemPortalHost.declarativeInspectorContainsPoint(mouseX, mouseY)
    }

    private fun consumeApplicationPortalPointerEvent(
        mouseX: Int,
        mouseY: Int,
        dWheel: Int,
        mouseButton: Int,
        mappedButton: MouseButton?,
        buttonPressed: Boolean,
    ): Boolean {
        val inlineSamplerOwnsSession = activeColorSamplerOwner is ActiveColorSamplerOwner.Inline
        if (!inlineSamplerOwnsSession) {
            if (
                applicationPortalHost.handlePortalPointerBeforeDom(
                    mouseX = mouseX,
                    mouseY = mouseY,
                    dWheel = dWheel,
                    button = mappedButton,
                    pressed = buttonPressed,
                )
            ) {
                return true
            }
        }

        if (dWheel != 0 && applicationPortalHost.handleMouseWheel(mouseX, mouseY, dWheel)) {
            return true
        }
        if (mouseButton != -1 && mappedButton != null) {
            val consumedByApplicationPortal =
                if (buttonPressed) {
                    applicationPortalHost.handleMouseDown(mouseX, mouseY, mappedButton)
                } else {
                    applicationPortalHost.handleMouseUp(mouseX, mouseY, mappedButton)
                }
            if (consumedByApplicationPortal) {
                return true
            }
        } else if (mouseButton == -1 && applicationPortalHost.handleMouseMove(mouseX, mouseY)) {
            return true
        }

        return applicationPortalHost.handlePortalPointerAfterDom(
            mouseX = mouseX,
            mouseY = mouseY,
            dWheel = dWheel,
            button = mappedButton,
            pressed = buttonPressed,
        )
    }

    private fun consumePortalPointerState(mouseX: Int, mouseY: Int, cancelRootDnd: Boolean = false) {
        if (cancelRootDnd) {
            DndRuntime.engine.cancelActiveDrag()
        }
        eventButton = -1
        clearActiveTarget()
        releaseDragCapture()
        clearHoverChainStates(postLeaveEvents = true, mouseX = mouseX, mouseY = mouseY)
        hoverTarget = null
        lastMouseX = mouseX
        lastMouseY = mouseY
    }

    private fun mapButton(button: Int): MouseButton? =
        when (button) {
            0 -> MouseButton.LEFT
            1 -> MouseButton.RIGHT
            2 -> MouseButton.MIDDLE
            else -> null
        }

    private fun isApplicationRootPointerDragActive(): Boolean = eventButton != -1 && lastMouseEvent > 0L

    init {
        inspector.installColorPickerPortalService(systemPortalHost.systemInspectorColorPickerService())
    }

    private fun refreshActiveColorSamplerOwner(root: DOMNode?) {
        val inlineByToken = LinkedHashMap<Any, ColorPickerInlineNode>()
        if (root != null) {
            collectActiveInlineColorSamplers(root, inlineByToken)
        }
        val focusedInline = FocusManager.focusedNode() as? ColorPickerInlineNode
        if (focusedInline != null && focusedInline.wantsGlobalPointerInput()) {
            inlineByToken.putIfAbsent(colorSamplerToken(focusedInline), focusedInline)
        }
        activeColorSamplerOwner =
            colorSamplerOwnershipRouter.update(
                popupEyedropperActive = applicationPortalHost.hasActiveColorPickerEyedropper(),
                inlineActiveTokens = inlineByToken.keys.toSet(),
            )
        activeInlineColorSamplerNode =
            when (val owner = activeColorSamplerOwner) {
                is ActiveColorSamplerOwner.Inline -> inlineByToken[owner.token]
                else -> null
            }
    }

    private fun collectActiveInlineColorSamplers(node: DOMNode, out: MutableMap<Any, ColorPickerInlineNode>) {
        if (node is ColorPickerInlineNode && node.wantsGlobalPointerInput()) {
            out.putIfAbsent(colorSamplerToken(node), node)
        }
        for (child in node.children) {
            collectActiveInlineColorSamplers(child, out)
        }
    }

    private fun colorSamplerToken(node: ColorPickerInlineNode): Any = node.key ?: node

    private fun resolveForcedPointerTarget(): DOMNode? {
        if (activeColorSamplerOwner is ActiveColorSamplerOwner.Inline) {
            val inline = activeInlineColorSamplerNode
            if (inline != null && inline.wantsGlobalPointerInput()) {
                return inline
            }
        }
        return null
    }

    private fun appendInlineColorPickerPortalCommands(out: MutableList<RenderCommand>) {
        val surface = ScreenDomainSurfaces.portalSurfaceForDomain(ScreenDomainId.Application)
        if (surface != ScreenDomainSurfaces.ApplicationPortal) return
        if (activeColorSamplerOwner is ActiveColorSamplerOwner.Inline) {
            val inline = activeInlineColorSamplerNode ?: return
            if (!inline.wantsGlobalPointerInput()) return
            inline.appendEyedropperPortalCommands(
                viewportWidth = lastWidth.coerceAtLeast(1),
                viewportHeight = lastHeight.coerceAtLeast(1),
                out = out,
            )
        }
    }

    private fun captureColorPickerEyedropperSamples() {
        refreshActiveColorSamplerOwner(domTree?.root)
        if (ScreenDomainSurfaces.portalSurfaceForDomain(ScreenDomainId.System) == ScreenDomainSurfaces.SystemPortal) {
            systemPortalHost.captureSystemColorPickerEyedropperSample()
        }
        if (ScreenDomainSurfaces.portalSurfaceForDomain(ScreenDomainId.Application) !=
            ScreenDomainSurfaces.ApplicationPortal
        ) {
            return
        }
        when (activeColorSamplerOwner) {
            ActiveColorSamplerOwner.Popup -> applicationPortalHost.captureColorPickerEyedropperSample()
            is ActiveColorSamplerOwner.Inline -> {
                val inline = activeInlineColorSamplerNode
                if (inline != null && inline.wantsGlobalPointerInput()) {
                    inline.captureEyedropperSample()
                }
            }

            ActiveColorSamplerOwner.None -> {
                if (applicationPortalHost.hasActiveColorPickerEyedropper()) {
                    applicationPortalHost.captureColorPickerEyedropperSample()
                }
            }
        }
    }

    private fun flushPendingCleanup() {
        if (pendingCleanupRoots.isEmpty()) return
        val detachedRoots = pendingCleanupRoots.toList()
        pendingCleanupRoots.clear()
        detachedRoots.forEach { root ->
            EventBus.run { root.clearListenersDeep() }
        }
    }

    internal fun debugPendingCleanupCount(): Int = pendingCleanupRoots.size

    internal fun debugInspectorForTests(): InspectorController = inspector

    /** The surfaces' key dispatch, in input-priority order; the name of the result. */
    internal fun debugDomainKeyDownForTests(keyCode: Int, keyChar: Char): String =
        dispatchDomainKeyDown(keyCode, keyChar).name

    /** The Minecraft-free part of [updateSize]: applying a viewport the adapter would have read from the display. */
    internal fun debugApplyViewportForTests(viewport: Viewport, force: Boolean) {
        applyViewport(viewport, force)
    }

    /** The Minecraft-free part of [initGui]: whether this init opens the screen or resumes it. */
    internal fun debugOpenOrResumeScreenForTests() {
        openOrResumeScreen()
    }

    internal fun debugApplicationRootKeyDownForTests(keyCode: Int, keyChar: Char) {
        dispatchApplicationRootKeyDown(keyCode, keyChar)
    }

    internal fun debugRetainedRootForTests(): DOMNode? = domTree?.root

    internal fun debugBindTreeForTests(tree: DomTree, needsLayout: Boolean = false) {
        domTree = tree
        this.needsLayout = needsLayout
    }

    internal fun debugRefreshHoverTargetForTests(mouseX: Int, mouseY: Int) {
        refreshHoverTarget(mouseX, mouseY)
    }

    internal fun debugHoverTargetForTests(): DOMNode? = hoverTarget

    internal fun debugResolvePointerDownTargetForTests(): DOMNode? = resolvePointerDownTarget()

    internal fun debugResolveClickTargetForTests(): DOMNode? = resolveClickTarget()

    internal fun debugSetNeedsRenderForTests(value: Boolean) {
        needsRender = value
    }

    internal fun debugRebuildIfNeededForTests(): Boolean = rebuildIfNeeded()

    internal fun debugComposeDomainPaintCommandsForTests(
        applicationRoot: List<RenderCommand>,
        applicationPortal: List<RenderCommand>,
        systemRoot: List<RenderCommand> = emptyList(),
        systemPortal: List<RenderCommand>,
        debugRoot: List<RenderCommand>,
        debugPortal: List<RenderCommand> = emptyList(),
        shouldRenderSurface: (ScreenDomainSurface) -> Boolean = { true },
    ): List<RenderCommand> {
        val out = ArrayList<RenderCommand>()
        domainOrchestrator.composePaintCommands(
            applicationRoot = applicationRoot,
            applicationPortal = applicationPortal,
            systemRoot = systemRoot,
            systemPortal = systemPortal,
            debugRoot = debugRoot,
            debugPortal = debugPortal,
            out = out,
            shouldRenderSurface = shouldRenderSurface,
        )
        return out
    }

    internal fun debugStageApplicationPortalCommandsForTests(
        tree: DomTree,
        applicationPortalCommands: List<RenderCommand>,
        appPortalRenderEnabled: Boolean = true,
        measureContext: UiMeasureContext,
    ): List<RenderCommand> {
        stageApplicationPortalCommands(
            tree = tree,
            applicationPortalCommands = applicationPortalCommands,
            appPortalRenderEnabled = appPortalRenderEnabled,
            measureContext = measureContext,
        )
        return applicationPortalCommandsBuffer.toList()
    }

    internal fun debugSyncApplicationPortalSurfaceForTests(
        measureContext: UiMeasureContext,
        width: Int,
        height: Int,
        appPortalEnabled: Boolean = true,
    ) {
        if (appPortalEnabled) {
            applicationPortalHost.render(measureContext, width, height)
        }
    }

    internal fun debugCollectApplicationPortalCommandsForTests(
        measureContext: UiMeasureContext,
        appPortalRenderEnabled: Boolean = true,
    ): List<RenderCommand> =
        if (appPortalRenderEnabled) {
            applicationPortalHost.paint(measureContext)
        } else {
            emptyList()
        }

    internal fun debugFirstDomainInputConsumerForTests(
        canConsume: (ScreenDomainSurface) -> Boolean,
        isSurfaceInputEnabled: (ScreenDomainSurface) -> Boolean = { true },
    ): ScreenDomainSurface? =
        domainOrchestrator.firstInputConsumer(
            canConsume = canConsume,
            isSurfaceInputEnabled = isSurfaceInputEnabled,
        )

    internal fun debugDispatchApplicationPortalThenRootPointerForTests(
        mouseButton: Int,
        buttonPressed: Boolean,
        mouseX: Int = 0,
        mouseY: Int = 0,
        applicationPortalConsumes: () -> Boolean,
        applicationRootConsumes: () -> Boolean,
    ): ScreenDomainSurface? {
        val context =
            DomainPointerDispatchContext(
                inputEvent =
                    MouseInputEvent(
                        mouseX = mouseX,
                        mouseY = mouseY,
                        dWheel = 0,
                        mouseButton = mouseButton,
                    ),
                mappedButton = mapButton(mouseButton),
                buttonPressed = buttonPressed,
                applicationRootPressMove = false,
            )
        val consumedBy =
            domainOrchestrator.firstInputConsumer(
                canConsume = { surface ->
                    when (surface) {
                        ScreenDomainSurfaces.ApplicationPortal -> applicationPortalConsumes()
                        ScreenDomainSurfaces.ApplicationRoot ->
                            if (isHigherSurfaceOwnedPointerRelease(context)) {
                                false
                            } else {
                                applicationRootConsumes()
                            }

                        else -> false
                    }
                },
            )
        if (consumedBy != null && consumedBy != ScreenDomainSurfaces.ApplicationRoot) {
            updateHigherSurfacePointerOwnership(context)
            consumePortalPointerState(
                mouseX = mouseX,
                mouseY = mouseY,
                cancelRootDnd = context.inputEvent.mouseButton != -1,
            )
        } else if (consumedBy == null && isHigherSurfaceOwnedPointerRelease(context)) {
            higherSurfacePointerButton = -1
            consumePortalPointerState(
                mouseX = mouseX,
                mouseY = mouseY,
                cancelRootDnd = context.inputEvent.mouseButton != -1,
            )
            return ScreenDomainSurfaces.ApplicationPortal
        }
        return consumedBy
    }

    internal fun debugApplicationPortalHostForTests(): ApplicationPortalHost = applicationPortalHost

    internal fun debugUpdateFrameInteractionStateForTests(
        tree: DomTree,
        mouseX: Int,
        mouseY: Int,
        appPortalInputEnabled: Boolean = true,
        systemPortalInputEnabled: Boolean = true,
        inspectorBlocks: Boolean = false,
    ) {
        updateFrameInteractionState(
            tree = tree,
            dtSeconds = 1.0 / 60.0,
            dsglMouseX = mouseX,
            dsglMouseY = mouseY,
            appPortalInputEnabled = appPortalInputEnabled,
            systemPortalInputEnabled = systemPortalInputEnabled,
            inspectorBlocks = inspectorBlocks,
        )
    }

    internal fun debugDispatchApplicationRootPointerDownForTests(
        tree: DomTree,
        mouseX: Int,
        mouseY: Int,
        mouseButton: Int = 0,
    ) {
        val inputEvent =
            MouseInputEvent(
                mouseX = mouseX,
                mouseY = mouseY,
                dWheel = 0,
                mouseButton = mouseButton,
            )
        refreshHoverTarget(mouseX, mouseY)
        dispatchApplicationRootPointerDown(tree, inputEvent, eventTimeMs = 1L)
        finishMouseInputEvent(inputEvent)
        lastMoveX = mouseX
        lastMoveY = mouseY
    }

    private fun setDragCapture(target: DOMNode) {
        pointerCapture.capture(target)
    }

    private fun releaseDragCapture() {
        pointerCapture.release()
    }

    private fun setActiveTarget(target: DOMNode?) {
        if (target?.styleDisabled == true) return
        if (activeTarget === target) return
        activeTarget?.setActiveState(false)
        activeTarget = target
        activeTarget?.setActiveState(true)
    }

    private fun clearActiveTarget() {
        activeTarget?.setActiveState(false)
        activeTarget = null
    }

    private fun restoreDragCapture(root: DOMNode) {
        pointerCapture.restore(root, pointerPressed = eventButton != -1)
    }

    private fun refreshHoverTarget(mouseX: Int, mouseY: Int) {
        val tree = domTree ?: return
        if (needsLayout) {
            if (tryCommitLayout(tree, "refreshHoverTarget")) {
                needsLayout = false
            } else {
                return
            }
        }
        val chain = collectHoverChain(tree.root, mouseX, mouseY)
        hoverTarget = chain.lastOrNull()
    }

    private fun resolvePointerDownTarget(): DOMNode? = resolveForcedPointerTarget() ?: hoverTarget

    private fun resolvePointerUpTarget(): DOMNode? =
        pointerCapture.target ?: resolveForcedPointerTarget() ?: hoverTarget

    private fun resolveClickTarget(): DOMNode? = hoverTarget

    private fun resolveWheelTarget(): DOMNode? {
        val focused = FocusManager.focusedNode()
        if (focused is TextAreaNode) {
            val hovered = hoverTarget
            if (!isSameOrAncestor(focused, hovered)) {
                return focused
            }
        }
        return hoverTarget
    }

    private fun bubbleGenericWheel(
        target: DOMNode,
        mouseX: Int,
        mouseY: Int,
        delta: Int,
    ): Boolean {
        var current: DOMNode? = target
        while (current != null) {
            if (current.handleGenericWheel(mouseX, mouseY, delta)) {
                return true
            }
            current = current.parent
        }
        return false
    }

    private fun isSameOrAncestor(candidate: DOMNode, node: DOMNode?): Boolean {
        var current = node
        while (current != null) {
            if (current === candidate) return true
            current = current.parent
        }
        return false
    }

    private fun clearHoverChainStates(
        postLeaveEvents: Boolean = false,
        mouseX: Int = lastMoveX,
        mouseY: Int = lastMoveY,
    ) {
        hoverChain.forEach { node ->
            node.setHoveredState(false)
            if (postLeaveEvents) {
                val leave = MouseLeaveEvent(mouseX, mouseY)
                leave.target = node
                EventBus.post(leave)
                node.onmouseleave?.invoke(leave)
            }
        }
        hoverChain.clear()
    }

    private fun tryCommitLayout(tree: DomTree, phase: String): Boolean {
        return try {
            tree.render(adapter, lastWidth, lastHeight)
            val rootBounds = tree.root.bounds
            if (lastWidth > 0 && lastHeight > 0 && (rootBounds.width <= 0 || rootBounds.height <= 0)) {
                logPipelineError(
                    key = "layout.$phase.invalidBounds",
                    message =
                        "[DSGL] Layout commit produced invalid root bounds " +
                            "${rootBounds.width}x${rootBounds.height} in $phase.",
                )
                return false
            }
            layoutRevision++
            true
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Throwable,
        ) {
            logPipelineError(
                key = "layout.$phase",
                message = "[DSGL] Layout commit failed in $phase; keeping previous frame: ${error.message}",
            )
            false
        }
    }

    private fun shouldKeepPreviousFrameCommands(
        tree: DomTree,
        rebuiltThisFrame: Boolean,
        layoutCommittedThisFrame: Boolean,
        candidate: List<RenderCommand>,
    ): Boolean {
        val shape = validateCommandShape(candidate)
        if (!shape.valid) {
            logPipelineError(
                key = "shape.guard",
                message =
                    "[DSGL] Guarded invalid command shape " +
                        "(clip=${shape.clipDepth}, transform=${shape.transformDepth}, " +
                        "opacity=${shape.opacityDepth}); keeping previous frame.",
            )
            return composedCommandsBuffer.isNotEmpty()
        }
        if (candidate.isNotEmpty()) return false
        if (composedCommandsBuffer.isEmpty()) return false
        if (!rebuiltThisFrame && !layoutCommittedThisFrame) return false
        if (!hasRenderableNodes(tree.root)) return false
        logPipelineError(
            key = "blank.guard",
            message = "[DSGL] Guarded against blank rebuild frame; keeping previous commands.",
        )
        return true
    }

    private data class CommandShape(
        val valid: Boolean,
        val clipDepth: Int,
        val transformDepth: Int,
        val opacityDepth: Int,
    )

    private fun validateCommandShape(commands: List<RenderCommand>): CommandShape {
        var clipDepth = 0
        var transformDepth = 0
        var opacityDepth = 0
        for (command in commands) {
            when (command) {
                is RenderCommand.PushClip -> clipDepth += 1
                is RenderCommand.PopClip -> {
                    clipDepth -= 1
                    if (clipDepth < 0) return CommandShape(false, clipDepth, transformDepth, opacityDepth)
                }

                is RenderCommand.PushTransform -> transformDepth += 1
                is RenderCommand.PopTransform -> {
                    transformDepth -= 1
                    if (transformDepth < 0) return CommandShape(false, clipDepth, transformDepth, opacityDepth)
                }

                is RenderCommand.PushOpacity -> opacityDepth += 1
                is RenderCommand.PopOpacity -> {
                    opacityDepth -= 1
                    if (opacityDepth < 0) return CommandShape(false, clipDepth, transformDepth, opacityDepth)
                }

                else -> Unit
            }
        }
        return CommandShape(
            valid = clipDepth == 0 && transformDepth == 0 && opacityDepth == 0,
            clipDepth = clipDepth,
            transformDepth = transformDepth,
            opacityDepth = opacityDepth,
        )
    }

    private fun hasRenderableNodes(node: DOMNode): Boolean {
        if (node.display != Display.None && node.children.isNotEmpty()) {
            return true
        }
        node.children.forEach { child ->
            if (hasRenderableNodes(child)) return true
        }
        return false
    }

    private fun tracePhase(phase: String) {
        if (!phaseTraceDebug) return
        println("[DSGL-RebuildTrace] frame=$frameIndex phase=$phase needsRender=$needsRender needsLayout=$needsLayout")
    }

    private fun logPipelineError(key: String, message: String) {
        val now = System.currentTimeMillis()
        val previous = pipelineErrorLogTimes[key] ?: 0L
        if (now - previous < 2_000L) return
        pipelineErrorLogTimes[key] = now
        println(message)
    }

    private fun maybeLogPerf(tree: DomTree) {
        if (!perfDebug) return
        val now = System.currentTimeMillis()
        if (now - lastPerfLogMs < 2_000L) return
        lastPerfLogMs = now
        val paintStats = tree.paintStats()
        val styleStats = StyleEngine.lastStyleApplyReport()
        println(
            "[DSGL-PERF] frames=${paintStats.frames} commandRebuilds=${paintStats.commandRebuilds} " +
                "chunkVisited=${paintStats.chunkNodesVisitedLastFrame} " +
                "chunkRebuilt=${paintStats.chunkNodesRebuiltLastFrame} " +
                "styled=${styleStats.visitedNodes} styleCacheHit=${styleStats.cacheHits} " +
                "styleRecomputed=${styleStats.recomputedNodes} blankGuardSkips=$blankFrameGuardSkips",
        )
    }
}
