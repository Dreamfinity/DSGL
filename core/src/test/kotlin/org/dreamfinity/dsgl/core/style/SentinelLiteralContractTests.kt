package org.dreamfinity.dsgl.core.style

import org.dreamfinity.dsgl.core.DsglColors
import org.dreamfinity.dsgl.core.dom.DOMNode
import org.dreamfinity.dsgl.core.dom.applyParent
import org.dreamfinity.dsgl.core.dom.elements.ButtonNode
import org.dreamfinity.dsgl.core.dom.elements.ContainerNode
import org.dreamfinity.dsgl.core.inspector.InspectorComputedStyleSupport
import org.dreamfinity.dsgl.core.portal.ApplicationPortalRootNode
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * `auto` and `none` are the literals `InspectorComputedStyleSupport.literalFromComputed` renders for an unset
 * property, so validation and [StyleEngine] must accept them back or "edit the text you see" cannot work. Four were
 * rejected outright; `background-image: none` was worse, silently storing a texture path literally named `none`.
 *
 * **Read this before adding a test here.** A rejected literal was swallowed by `computeStyle`, leaving the property
 * at its **node default** - and for every property below that default is normally `null`, which is also what a
 * successful sentinel produces. The two outcomes are therefore indistinguishable on a plain node, and a test written
 * the obvious way passes just as happily against the broken code.
 *
 * Escaping it means making the value asserted against non-null first. Only two routes actually do that: a
 * **non-null node default** (`DOMNode.width`/`height`, `ContainerNode.backgroundColor`, the portal roots' font
 * size), or a **sibling property** proving the stylesheet loaded at all - `StylesheetManager` drops a whole `.dss`
 * file on a parse error, so one surviving declaration distinguishes "applied" from "never loaded".
 *
 * `setInspectorOverrideLiteral`'s `Result` is **not** a third route, though it reads like one. It validates and
 * stores; it never calls `applyProperty`. It therefore pins the validation half and says nothing about apply -
 * which is exactly how the `height` apply arm once stayed green under mutation while silently broken. Assert a
 * seeded value too, never the `Result` alone.
 *
 * Seeding with a *losing* declaration does not work either: the cascade applies only the winner, so the loser
 * never touches the result.
 */
class SentinelLiteralContractTests {
    private val tempDirs: MutableList<File> = mutableListOf()
    private var root: DOMNode? = null

    @AfterTest
    fun cleanup() {
        StyleEngine.clearAllInspectorOverrides()
        StyleEngine.clearCache()
        StyleEngine.setStylesDirectory(null)
        tempDirs.forEach { it.deleteRecursively() }
        tempDirs.clear()
        root = null
    }

    @Test
    fun `an inline width of auto clears the node default instead of being dropped`() {
        // The maintainer's log line. `style { width = null }` emits the literal "auto", which used to throw inside
        // applyProperty and be swallowed.
        //
        // The seed has to be the node's OWN default, not a losing stylesheet declaration: the cascade applies only
        // the winning declaration, so a swallowed failure leaves the property at its default rather than at whatever
        // lost. With the usual null default, "cleared" and "dropped" are indistinguishable - which is exactly the
        // accidentally-correct trap that let this bug live in a shipping client.
        val created = ContainerNode(key = "root")
        val target = ContainerNode(key = "target").applyParent(created)
        target.width = 44
        root = created

        StyleEngine.applyStylesRecursively(created)
        assertEquals(CssLength(44f, CssUnit.Px), computed(target).width, "seed: the node default must be visible")

        target.applyStyle { width = null }
        reapply()

        assertNull(computed(target).width, "an inline auto must clear the width, not fall back to the default")
    }

    @Test
    fun `a dss rule may set width to auto`() {
        // A sentinel used to fail parsing, and StylesheetManager drops the WHOLE file on a parse error - so the
        // height assertion is what distinguishes "auto applied" from "the stylesheet never loaded".
        val target =
            styledTarget(
                """
                .target {
                  width: 50px;
                  height: 33px;
                }
                .target {
                  width: auto;
                }
                """.trimIndent(),
            )

        val style = computed(target)
        assertNull(style.width, "the later rule must win and unset the width")
        assertEquals(CssLength(33f, CssUnit.Px), style.height, "the stylesheet must have loaded at all")
    }

    @Test
    fun `an inspector override may set width or height to auto`() {
        // Both axes are seeded from the node's own fields, not from a stylesheet. Seeding from `.target { height:
        // 60px }` looks equivalent but is not: the override wins the cascade, so a swallowed failure falls back to
        // the DEFAULT rather than to 60px - and height's default is null, the same value success produces. An
        // earlier version of this test did exactly that, and reverting the HEIGHT apply arm alone left the whole
        // core suite green.
        val created = ContainerNode(key = "root")
        val target = ContainerNode(key = "target").applyParent(created)
        target.width = 44
        target.height = 55
        root = created

        StyleEngine.applyStylesRecursively(created)
        assertEquals(CssLength(44f, CssUnit.Px), computed(target).width, "seed: width default must be visible")
        assertEquals(CssLength(55f, CssUnit.Px), computed(target).height, "seed: height default must be visible")

        assertTrue(StyleEngine.setInspectorOverrideLiteral(target, StyleProperty.WIDTH, "auto").isSuccess)
        assertTrue(StyleEngine.setInspectorOverrideLiteral(target, StyleProperty.HEIGHT, "auto").isSuccess)
        reapply()

        val style = computed(target)
        assertNull(style.width)
        assertNull(style.height)
    }

    @Test
    fun `font-size auto unsets both the declared value and the resolved pixel size`() {
        // A declaration on the node itself cannot seed this: the cascade is `if (winner) apply else if (inherited)
        // inherit`, so an override suppresses inheritance and a swallowed failure lands on the node DEFAULT.
        // The portal roots (ApplicationPortalRootNode, SystemPortalRootNode) are the only core node types whose
        // defaultFontSize() is non-null, which is what makes the apply half provable rather than only validation.
        //
        // It has to BE the root: font-size is inherited, so giving it a plain parent would copy that parent's null
        // over the default and destroy the seed.
        val target = ApplicationPortalRootNode(key = "portal")
        root = target

        StyleEngine.applyStylesRecursively(target)
        assertEquals(PORTAL_DEFAULT_FONT_SIZE, computed(target).fontSize, "seed: the node default must be visible")

        assertTrue(StyleEngine.setInspectorOverrideLiteral(target, StyleProperty.FONT_SIZE, "auto").isSuccess)
        reapply()

        val style = computed(target)
        assertNull(style.fontSizeValue, "the declared length must be cleared")
        assertNull(style.fontSize, "the resolved size must be cleared too, so the node inherits again")
    }

    @Test
    fun `font-size auto inherits the parent size rather than dropping the subtree to the default`() {
        // `auto` is CSS `unset`, and font-size is inherited, so unset means inherit. The cascade's `if (winner)
        // apply else if (inherited) inherit` shape means the apply branch has to do this itself - otherwise a
        // declaration of `auto` silently drops the node AND everything under it to the default.
        val dir = Files.createTempDirectory("dsgl-sentinel-inherit-").toFile()
        tempDirs += dir
        dir.resolve("contract.dss").writeText(
            """
            .sized {
              font-size: 32px;
            }
            .unsized {
              font-size: auto;
            }
            """.trimIndent(),
        )
        StyleEngine.setStylesDirectory(dir)
        StyleEngine.forceReloadStylesheets()

        val created = ContainerNode(key = "root")
        val parent = ContainerNode(key = "parent").applyParent(created)
        val child = ContainerNode(key = "child").applyParent(parent)
        parent.setClassNames("sized")
        child.setClassNames("unsized")
        root = created

        StyleEngine.applyStylesRecursively(created)

        assertEquals(32, computed(parent).fontSize, "seed: the parent must actually carry 32px")
        assertEquals(32, computed(child).fontSize, "an explicit auto must inherit, not reset to the default")
    }

    @Test
    fun `background-color none clears the colour instead of falling back to the node default`() {
        val created = ContainerNode(key = "root")
        val target = ContainerNode(backgroundColor = SEEDED_BACKGROUND, key = "target").applyParent(created)
        root = created

        StyleEngine.applyStylesRecursively(created)
        assertEquals(SEEDED_BACKGROUND, computed(target).backgroundColor, "seed: the node default must be visible")

        assertTrue(StyleEngine.setInspectorOverrideLiteral(target, StyleProperty.BACKGROUND_COLOR, "none").isSuccess)
        reapply()

        assertNull(computed(target).backgroundColor)
    }

    @Test
    fun `background-color none stops the paint only where the background is optional`() {
        // A documented limitation, pinned so it cannot regress unnoticed and so the follow-up task has a target.
        // ContainerNode backs its background with `Int?` and paints it only when set; ButtonNode backs its own with
        // a required `Int` and emits DrawRect unconditionally, so the computed unset has nowhere to land.
        val created = ContainerNode(key = "root")
        val button = ButtonNode(text = "press", key = "button").applyParent(created)
        root = created

        StyleEngine.applyStylesRecursively(created)
        assertTrue(StyleEngine.setInspectorOverrideLiteral(button, StyleProperty.BACKGROUND_COLOR, "none").isSuccess)
        reapply()

        assertNull(computed(button).backgroundColor, "the computed style does record the unset")
        assertEquals(
            DsglColors.BUTTON,
            button.backgroundColor,
            "but the widget keeps its own required colour and goes on painting it - see docs/styling.md",
        )
    }

    @Test
    fun `background-image none clears the image instead of storing a path named none`() {
        // This one never threw - parseStringLiteral accepts anything - so the broken behaviour was a silent
        // corruption: backgroundImage became the string "none". assertNull separates all three states.
        val target = styledTarget(".target { background-image: \"textures/panel.png\"; }")
        assertEquals("textures/panel.png", computed(target).backgroundImage)

        assertTrue(StyleEngine.setInspectorOverrideLiteral(target, StyleProperty.BACKGROUND_IMAGE, "none").isSuccess)
        reapply()

        assertNull(computed(target).backgroundImage)
    }

    @Test
    fun `a quoted none stays a literal path`() {
        val target = styledTarget(".target { background-image: \"none\"; }")

        assertEquals("none", computed(target).backgroundImage, "only the bare keyword is a sentinel")
    }

    @Test
    fun `every literal the inspector renders is accepted back by validation`() {
        // The canary that would have caught font-size: both sides are exhaustive `when`s over StyleProperty, so any
        // future sentinel added to one side and not the other fails here by name.
        val target = styledTarget(".target { width: 50px; }")
        val style = computed(target)

        StyleProperty.entries.forEach { property ->
            val literal = InspectorComputedStyleSupport.literalFromComputed(style, property)
            runCatching { validateLiteralForProperty(property, literal) }
                .onFailure { fail("${property.key} rendered '$literal', which validation rejected: ${it.message}") }
        }
    }

    @Test
    fun `genuinely invalid lengths are still rejected`() {
        assertFails { validateLiteralForProperty(StyleProperty.WIDTH, "nope") }
        assertFails { validateLiteralForProperty(StyleProperty.HEIGHT, "12 px") }
        assertFails { validateLiteralForProperty(StyleProperty.WIDTH, "-5px") }
        assertFails { validateLiteralForProperty(StyleProperty.FONT_SIZE, "-3px") }
    }

    @Test
    fun `none stays rejected for the colours whose computed field is not nullable`() {
        assertFails { validateLiteralForProperty(StyleProperty.BORDER_COLOR, "none") }
        assertFails { validateLiteralForProperty(StyleProperty.FOREGROUND_COLOR, "none") }

        validateLiteralForProperty(StyleProperty.BACKGROUND_COLOR, "none")
    }

    private fun styledTarget(dss: String): ContainerNode {
        val dir = Files.createTempDirectory("dsgl-sentinel-literal-").toFile()
        tempDirs += dir
        dir.resolve("contract.dss").writeText(dss)
        StyleEngine.setStylesDirectory(dir)
        StyleEngine.forceReloadStylesheets()

        val created = ContainerNode(key = "root")
        val target = ContainerNode(key = "target").applyParent(created)
        target.setClassNames("target")
        root = created

        StyleEngine.applyStylesRecursively(created)
        return target
    }

    private fun reapply() {
        val current = root ?: error("styledTarget must run first")
        StyleEngine.clearCache()
        StyleEngine.applyStylesRecursively(current)
    }

    private fun computed(target: DOMNode): ComputedStyle = target.appliedComputedStyleSnapshot() ?: error("Missing computed style")

    private companion object {
        const val SEEDED_BACKGROUND: Int = 0xFF445566.toInt()
        const val PORTAL_DEFAULT_FONT_SIZE: Int = 16
    }
}
