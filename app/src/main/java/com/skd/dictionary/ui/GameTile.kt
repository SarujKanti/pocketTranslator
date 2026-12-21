package com.skd.dictionary.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R
import kotlinx.coroutines.delay

/**
 * A bright game tile, as on the Numbers and Play menus: a picture that sways gently, the game's
 * name, and its stars so far ([stars] null shows "Learn" instead). Tiles pop in one after another
 * ([index]) each time [replay] changes.
 */
@Composable
fun GameTile(
    icon: String,
    name: String,
    stars: Int?,
    index: Int,
    replay: Any,
    modifier: Modifier,
    iconSize: Int = 44,
    nameSize: Int = 17,
    onClick: () -> Unit,
) {
    val (edge, face) = Play.Tiles[index % Play.Tiles.size]
    val pop = remember(replay, name) { Animatable(0.3f) }
    LaunchedEffect(replay, name) {
        delay(70L * index)
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    val sway = rememberInfiniteTransition(label = "sway").animateFloat(
        initialValue = -7f,
        targetValue = 7f,
        animationSpec = infiniteRepeatable(tween(1100 + 130 * index), RepeatMode.Reverse),
        label = "sway",
    )
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                alpha = ((pop.value - 0.3f) / 0.7f).coerceIn(0f, 1f)
            }
            .remoteFocus(shape)
            .clip(shape)
            .background(edge)
            .padding(bottom = 6.dp)
            .clip(shape)
            .background(face)
            .border(3.dp, edge, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
        ) {
            Text(icon, fontSize = iconSize.sp, modifier = Modifier.graphicsLayer { rotationZ = sway.value })
            Text(
                name,
                fontSize = nameSize.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Inter,
                color = Play.Ink,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
            if (stars == null) Text(stringResource(R.string.numbers_learn), fontSize = 14.sp, color = Play.Learn, fontFamily = Inter)
            else Text(
                "★".repeat(stars) + "☆".repeat(3 - stars),
                fontSize = 18.sp,
                color = if (stars > 0) Play.StarOn else Play.StarOff,
            )
        }
    }
}

/** The tiles of a game menu, [columns] to a row: (name, icon, stars or null) for each. */
@Composable
fun GameTileGrid(
    tiles: List<Triple<String, String, Int?>>,
    columns: Int,
    replay: Any,
    tileHeight: Int,
    modifier: Modifier = Modifier,
    iconSize: Int = 44,
    nameSize: Int = 17,
    onOpen: (Int) -> Unit,
) {
    Column(modifier) {
        tiles.chunked(columns).forEachIndexed { r, line ->
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (c in 0 until columns) {
                    val n = r * columns + c
                    val tile = line.getOrNull(c)
                    if (tile == null) Spacer(Modifier.weight(1f))
                    else GameTile(
                        icon = tile.second, name = tile.first, stars = tile.third, index = n, replay = replay,
                        modifier = Modifier.weight(1f).height(tileHeight.dp),
                        iconSize = iconSize, nameSize = nameSize,
                    ) { onOpen(n) }
                }
            }
        }
    }
}
