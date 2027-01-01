package com.nuvio.tv.ui.testing

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import org.junit.Assert.assertTrue
import kotlin.math.abs

/** The five screens a page is looked at on (docs/THEME.md, "Checks on five screens"): `@Config(qualifiers = Screens.TV)`. */
object Screens {
    const val TV = "w960dp-h540dp-land-television-xhdpi"
    const val PHONE = "w411dp-h924dp-port-xhdpi"
    const val PHONE_SIDEWAYS = "w740dp-h360dp-land-xhdpi"
    const val TABLET = "sw800dp-w800dp-h1280dp-port-xhdpi"
    const val TABLET_SIDEWAYS = "sw800dp-w1280dp-h800dp-land-xhdpi"
}

private const val ALIGNED = 1f // dp

/** The four edges of a thing on the page. */
enum class Edge(val of: (Rect) -> Float) { START({ it.left }), TOP({ it.top }), END({ it.right }), BOTTOM({ it.bottom }) }

/**
 * Fails unless the things called [names] (their text, spoken name or test tag; the first of each on the page) share this [edge], within
 * 1 dp: a heading and the cards under it, or a picture and the list beside it. A control counts from its own edge and not its words'.
 */
fun ComposeContentTestRule.assertSameEdge(edge: Edge, vararg names: String) {
    val edges = names.map { name ->
        val named = SemanticsMatcher("called $name") { it.called(name) }
        val nodes = onAllNodes(named).fetchSemanticsNodes().filter { it.boundsInRoot.height > 0f }
        assertTrue("\"$name\" is not on the page", nodes.isNotEmpty())
        name to edge.of(nodes.first().boundsInRoot) / density.density
    }
    val apart = edges.maxOf { it.second } - edges.minOf { it.second }
    assertTrue("Not in line (${edge.name.lowercase()}), $apart dp apart (docs/THEME.md): " + edges.joinToString { "\"${it.first}\" at ${it.second} dp" }, apart <= ALIGNED)
}

/** [assertSameEdge] for where things start. */
fun ComposeContentTestRule.assertSameStart(vararg names: String) = assertSameEdge(Edge.START, *names)

/**
 * Fails when two neighbours are nearly in line and not quite, which reads as a mistake: one under the other whose starts are a few dp
 * apart, or two side by side whose tops or bottoms are. Sharing a middle or the opposite edge is in line too. It can't know what a
 * page meant when things are far apart: say that with [assertSameEdge]. [skip]: what is off on purpose (say why where you pass it).
 */
fun ComposeContentTestRule.assertLinesUp(skip: (String) -> Boolean = { false }) {
    val dp = density.density
    val things = onAllNodes(SemanticsMatcher("something to see") { it.isThing() }).fetchSemanticsNodes(atLeastOneRootRequired = false)
        .filter { it.layoutInfo.isPlaced && !it.boundsInRoot.isEmpty && it.whole() && !skip(it.name()) }
    val problems = linkedSetOf<String>()
    fun nearly(one: Float, other: Float) = abs(one - other) / dp in ALIGNED * 1.5f..NEARLY
    fun same(one: Float, other: Float) = abs(one - other) / dp <= ALIGNED * 1.5f
    val starts = things.filter { thing ->
        val its = thing.boundsInRoot
        things.none { it !== thing && it.root === thing.root && it.boundsInRoot.right <= its.left && it.boundsInRoot.top < its.bottom && it.boundsInRoot.bottom > its.top && its.left - it.boundsInRoot.right <= NEIGHBOURS * dp }
    }.toSet()
    for ((at, a) in things.withIndex()) for (b in things.drop(at + 1)) {
        if (a.root !== b.root || a.id in b.family() || b.id in a.family()) continue
        val one = a.boundsInRoot
        val other = b.boundsInRoot
        val across = minOf(one.right, other.right) - maxOf(one.left, other.left)
        val down = minOf(one.bottom, other.bottom) - maxOf(one.top, other.top)
        // Neighbours only: nothing else between them, and not far apart.
        if (across > 0 && down <= 0 && -down <= NEIGHBOURS * dp) {
            // What comes second in its row starts where the first one ends.
            if (a in starts && b in starts && nearly(one.left, other.left) && !same(one.center.x, other.center.x) && !same(one.right, other.right))
                problems += "\"${a.name()}\" and \"${b.name()}\" start ${abs(one.left - other.left) / dp} dp apart"
        } else if (down > 0 && across <= 0 && -across <= NEIGHBOURS * dp && !a.isText() && !b.isText()) {
            if (same(one.center.y, other.center.y)) continue
            if (nearly(one.top, other.top) && !same(one.bottom, other.bottom)) problems += "The tops of \"${a.name()}\" and \"${b.name()}\" are ${abs(one.top - other.top) / dp} dp apart"
            if (nearly(one.bottom, other.bottom) && !same(one.top, other.top)) problems += "The bottoms of \"${a.name()}\" and \"${b.name()}\" are ${abs(one.bottom - other.bottom) / dp} dp apart"
        }
    }
    assertTrue("Nearly in line, but not quite (docs/THEME.md):\n" + problems.joinToString("\n"), problems.isEmpty())
}

private const val NEARLY = 8f // dp: further apart than this looks meant
private const val NEIGHBOURS = 48f // dp

private fun SemanticsNode.isControl() = config.getOrNull(SemanticsActions.OnClick) != null
private fun SemanticsNode.isText() = !isControl() && config.getOrNull(SemanticsProperties.Text) != null

/** A control, or a text or picture that isn't part of one. */
private fun SemanticsNode.isThing() = isControl() ||
    (config.getOrNull(SemanticsProperties.Text) != null || config.getOrNull(SemanticsProperties.ContentDescription) != null) && generateSequence(parent) { it.parent }.none { it.isControl() }

/** All of it shows: what a list cuts at its edge has another edge there. */
private fun SemanticsNode.whole() = abs(boundsInRoot.width - size.width) <= 2f && abs(boundsInRoot.height - size.height) <= 2f

private fun SemanticsNode.called(name: String): Boolean =
    config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains(name) } == true ||
        config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.contains(name) } == true ||
        config.getOrNull(SemanticsProperties.TestTag) == name
