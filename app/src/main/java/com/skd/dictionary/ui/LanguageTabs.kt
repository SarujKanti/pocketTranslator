package com.skd.dictionary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R

/** A language's pill: its letter in a round badge, its name, and what TalkBack reads for it. */
class LanguageTab(val index: Int, val letter: String, val name: String, val spoken: String)

/**
 * The Indian languages to pick from. The pills are padded so that the row ends half way along one
 * of them, which shows there are more to swipe to; where they all fit, they share the row instead.
 * The picked one is kept in view.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LanguageTabs(tabs: List<LanguageTab>, picked: Int, onPick: (Int) -> Unit) {
    val scroll = rememberScrollState()
    val gap = 6.dp
    val height = dimensionResource(R.dimen.language_tab_height)
    WordbloomTheme {
        SubcomposeLayout(
            Modifier
                .fillMaxWidth()
                .semantics { testTagsAsResourceId = true }
                .testTag("languageTabs"),
        ) { constraints ->
            val gapPx = gap.roundToPx()
            // First the pills at their own width, to see how much room each needs
            val natural = subcompose("natural") {
                tabs.forEach { Pill(it, it.index == picked, height, extra = 0.dp, onPick = {}) }
            }.map { it.measure(Constraints()).width }
            val count = natural.size
            val total = natural.sum() + gapPx * (count - 1).coerceAtLeast(0)
            // Some layouts (tablets) let the row be as wide as it likes: then it is just as wide as the pills
            val width = if (constraints.hasBoundedWidth) constraints.maxWidth else total
            val extra = when {
                count == 0 -> 0
                total <= width -> (width - total) / count
                else -> {
                    // The most whole pills that still leave half of the next, each padded to suit
                    fun extraFor(whole: Int) =
                        ((width - natural.take(whole).sum() - gapPx * whole - natural[whole] / 2) / (whole + 0.5f)).toInt()
                    val tightest = -(4.dp.roundToPx())
                    val whole = (count - 1 downTo 1).firstOrNull { extraFor(it) >= tightest } ?: 1
                    extraFor(whole).coerceAtLeast(tightest)
                }
            }
            val row = subcompose("row") {
                val starts = remember(natural, extra) {
                    natural.runningFold(0) { at, w -> at + w + extra + gapPx }
                }
                LaunchedEffect(picked, extra) {
                    val i = tabs.indexOfFirst { it.index == picked }
                    if (i < 0) return@LaunchedEffect
                    // Stays at the start while the picked pill shows there; otherwise the one before it leads
                    val right = starts[i] + natural[i] + extra
                    scroll.animateScrollTo(if (right <= width) 0 else starts[(i - 1).coerceAtLeast(0)])
                }
                Row(Modifier.horizontalScroll(scroll)) {
                    tabs.forEachIndexed { i, tab ->
                        Pill(tab, tab.index == picked, height, extra.toDp(), onPick = { onPick(tab.index) })
                        if (i < tabs.lastIndex) Box(Modifier.width(gap))
                    }
                }
            }.first().measure(Constraints(maxWidth = width, maxHeight = constraints.maxHeight))
            layout(width, row.height) { row.place(0, 0) }
        }
    }
}

@Composable
private fun Pill(tab: LanguageTab, on: Boolean, height: Dp, extra: Dp, onPick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val fill = colorResource(if (on) R.color.language_picked else R.color.language_chip)
    Row(
        Modifier
            .height(height)
            .remoteFocus(shape)
            .background(fill, shape)
            .then(if (on) Modifier else Modifier.border(1.dp, colorResource(R.color.language_chip_edge), shape))
            .selectable(selected = on, role = Role.RadioButton, onClick = onPick)
            .semantics { contentDescription = tab.spoken }
            .padding(start = 4.dp + extra / 2, end = 10.dp + extra - extra / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(28.dp).background(if (on) Color.White else colorResource(R.color.language_badge_plain), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                tab.letter,
                color = colorResource(if (on) R.color.language_picked else R.color.language_badge_ink),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        Text(
            tab.name,
            Modifier.padding(start = 5.dp),
            color = if (on) Color.White else colorResource(R.color.language_name_plain),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
