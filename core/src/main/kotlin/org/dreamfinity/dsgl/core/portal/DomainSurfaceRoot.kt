package org.dreamfinity.dsgl.core.portal

import org.dreamfinity.dsgl.core.dom.DOMNode

/** The root node of one domain surface's DOM, naming the surface it roots. */
internal interface DomainSurfaceRoot {
    val surface: ScreenDomainSurface
}

/**
 * Whether this node sits on a surface that receives input before [surface], as named by a [DomainSurfaceRoot] at the
 * top of its tree.
 *
 * Only the System portal root and the Debug root claim their surface. Application trees are unclaimed on purpose, and
 * so are Debug-portal entries, each the top of its own tree; an unclaimed tree, like a detached one, is not above
 * anything. So this answers for [ScreenDomainSurfaces.ApplicationPortal] and the surfaces above it - asked about the
 * Application root, it would miss the Application portal.
 */
internal fun DOMNode.isOnSurfaceAbove(surface: ScreenDomainSurface): Boolean {
    var root: DOMNode = this
    while (true) {
        root = root.parent ?: break
    }
    val rootSurface = (root as? DomainSurfaceRoot)?.surface ?: return false
    val priority = ScreenDomainSurfaces.inputPriority
    return priority.indexOf(rootSurface) < priority.indexOf(surface)
}
