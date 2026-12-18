package com.aksharlens.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import com.aksharlens.ui.theme.Spacing

/**
 * A screen whose buttons are always on screen (Prabhat, 2026-12-15: "we don't have to scroll
 * down for the next"). [content] scrolls if it is long; [actions] stay pinned at the bottom.
 */
@Composable
fun PinnedActionsColumn(
    modifier: Modifier = Modifier,
    top: @Composable ColumnScope.() -> Unit = {},
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
        top()
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
        Column(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = actions,
        )
    }
}

/**
 * A square drawing area (writing pad, tracing area) that is [widthFraction] of the width but
 * shrinks to the height that is left, so the buttons below it never fall off the screen.
 * The parent Column must have a bounded height.
 */
@Composable
fun ColumnScope.FlexSquare(
    widthFraction: Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(Modifier.weight(1f, fill = false).fillMaxWidth(widthFraction), contentAlignment = Alignment.Center) {
        Box(modifier.aspectRatio(1f, matchHeightConstraintsFirst = true), contentAlignment = Alignment.Center, content = content)
    }
}

/**
 * A square drawing area centred in all the height that is left (space above and below it is
 * shared evenly), [widthFraction] of the width at most. The parent Column must have a bounded height.
 */
@Composable
fun ColumnScope.CenteredSquare(
    widthFraction: Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth(widthFraction).aspectRatio(1f, matchHeightConstraintsFirst = true).then(modifier), contentAlignment = Alignment.Center, content = content)
    }
}

/**
 * Shows [content] at its natural size when it fits the height it is given, and scales it down
 * evenly (from the top centre) when it doesn't, so a screen never needs to scroll. Taps still
 * land where they look.
 */
@Composable
fun ShrinkToFit(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier.clipToBounds()) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity, minWidth = 0)
        val placeables = measurables.map { it.measure(loose) }
        val w = constraints.maxWidth
        val h = if (constraints.hasBoundedHeight) constraints.maxHeight else placeables.maxOfOrNull { it.height } ?: 0
        layout(w, h) {
            placeables.forEach { p ->
                val s = if (p.height > h && h > 0) h.toFloat() / p.height else 1f
                p.placeWithLayer((w - p.width) / 2, 0) {
                    scaleX = s
                    scaleY = s
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }
            }
        }
    }
}
