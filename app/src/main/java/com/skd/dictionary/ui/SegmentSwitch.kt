package com.skd.dictionary.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R

/** One side of a [SegmentSwitch]: its words, and the tag the screen checks find it by. */
class Segment(val label: String, val tag: String)

/**
 * A row of sides of which one is chosen, like Poem / Story / Play / Quiz: the chosen side is filled
 * with the app's colour. It takes the whole height it is given, as the older switches did.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SegmentSwitch(segments: List<Segment>, chosen: Int, onChoose: (Int) -> Unit, modifier: Modifier = Modifier) {
    val outer = RoundedCornerShape(14.dp)
    val inner = RoundedCornerShape(11.dp)
    Row(
        modifier
            .fillMaxSize()
            .semantics { testTagsAsResourceId = true }
            .background(colorResource(R.color.surface), outer)
            .border(1.dp, colorResource(R.color.card_border), outer)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        segments.forEachIndexed { i, segment ->
            val on = i == chosen
            val fill by animateColorAsState(if (on) colorResource(R.color.primary) else Color.Transparent, label = "fill")
            Box(
                Modifier
                    // A long word (Colouring) gets a little more room, so it shows whole on small phones
                    .weight(maxOf(1f, segment.label.length / 6.5f))
                    .fillMaxHeight()
                    .testTag(segment.tag)
                    .remoteFocus(inner)
                    .background(fill, inner)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { if (!on) onChoose(i) })
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    segment.label,
                    style = TextStyle(
                        color = if (on) Color.White else colorResource(R.color.text_primary),
                        fontSize = if (segment.label.length > 8) 13.sp else 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
