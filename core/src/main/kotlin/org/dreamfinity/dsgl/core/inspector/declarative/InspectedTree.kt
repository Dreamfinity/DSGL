package org.dreamfinity.dsgl.core.inspector.declarative

import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.portal.ScreenDomainSurface

/**
 * One tree the inspector browses: the application root, or another domain surface's root.
 *
 * [rootPath] prefixes every node path in this tree, so a path alone says which surface it belongs to.
 */
internal class InspectedTree(
    val surface: ScreenDomainSurface,
    val root: DOMNode,
) {
    val rootPath: String = surfaceRootPath(surface)
}

/** A node the inspector found, with the path that selects it. */
internal class InspectedNode(
    val path: String,
    val node: DOMNode,
)
