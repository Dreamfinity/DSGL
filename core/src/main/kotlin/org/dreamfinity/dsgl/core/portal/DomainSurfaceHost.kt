package org.dreamfinity.dsgl.core.portal

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.layout.UiMeasureContext
import org.dreamfinity.dsgl.core.event.MouseButton
import org.dreamfinity.dsgl.core.render.RenderCommand

interface DomainSurfaceHost {
    val surface: ScreenDomainSurface

    /**
     * The DOM root devtools browse for this surface, or null when the surface has none to offer.
     *
     * Its layout must be current whenever the surface is render- or input-enabled: the inspector reads node bounds
     * from it to highlight and hit-test, in the same global coordinate space as every other surface.
     */
    val inspectableRoot: DOMNode?
        get() = null

    fun onInputFrame(viewportWidth: Int, viewportHeight: Int) {}

    fun render(ctx: UiMeasureContext, width: Int, height: Int)

    fun paint(ctx: UiMeasureContext): List<RenderCommand>

    fun clearRefs()

    fun handleMouseMove(mouseX: Int, mouseY: Int): Boolean = false

    fun handleMouseDown(mouseX: Int, mouseY: Int, button: MouseButton): Boolean = false

    fun handleMouseUp(mouseX: Int, mouseY: Int, button: MouseButton): Boolean = false

    fun handleMouseWheel(mouseX: Int, mouseY: Int, delta: Int): Boolean = false

    fun handleKeyDown(keyCode: Int, keyChar: Char): Boolean = false

    fun handleKeyUp(keyCode: Int, keyChar: Char): Boolean = false
}

/**
 * A domain surface's DOM root, handed to devtools alongside the application root.
 *
 * The application root is never one of these: it has no surface host and is supplied separately.
 */
data class InspectedSurfaceRoot(
    val surface: ScreenDomainSurface,
    val root: DOMNode,
) {
    init {
        require(surface != ScreenDomainSurfaces.ApplicationRoot) { "The application root is supplied separately." }
    }
}
