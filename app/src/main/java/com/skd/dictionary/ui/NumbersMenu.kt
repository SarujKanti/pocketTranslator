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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R

/** One tile of the Numbers menu: a game or a screen to learn with. */
data class NumberTile(
    val game: String,
    val name: String,
    val icon: String,
    /** A screen to learn with, not a game: it shows "Learn" in place of stars. */
    val learn: Boolean,
    val stars: Int,
)

/**
 * The Numbers tab's menu: the title, what this age group learns, the age chips and a bright tile
 * for each game and screen, with its stars so far. Tiles pop in one after another and their
 * pictures sway gently.
 */
@Composable
fun NumbersMenu(
    ages: List<AgeChoice>,
    level: Int,
    about: String,
    tiles: List<NumberTile>,
    onLevel: (Int) -> Unit,
    onOpen: (String) -> Unit,
) {
    val side = dimensionResource(R.dimen.home_side_padding)
    val columns = integerResource(R.integer.numbers_columns)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = side, end = side, top = 10.dp, bottom = 16.dp),
    ) {
        Text(
            stringResource(R.string.numbers_title),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Inter,
        )
        Text(
            about,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            fontFamily = Inter,
            modifier = Modifier.padding(top = 2.dp),
        )
        AgeChips(ages, level, onLevel, Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(4.dp))
        tiles.chunked(columns).forEachIndexed { r, line ->
            Row(
                Modifier.fillMaxWidth().height(140.dp).padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (c in 0 until columns) {
                    val tile = line.getOrNull(c)
                    if (tile == null) Spacer(Modifier.weight(1f))
                    else NumberTileCard(tile, r * columns + c, Modifier.weight(1f).fillMaxSize(), level) { onOpen(tile.game) }
                }
            }
        }
    }
}

@Composable
private fun NumberTileCard(tile: NumberTile, index: Int, modifier: Modifier, level: Int, onClick: () -> Unit) {
    val (edge, face) = Play.Tiles[index % Play.Tiles.size]
    // Pops in, one after another, each time the age group changes
    val pop = remember(level, tile.game) { Animatable(0.3f) }
    LaunchedEffect(level, tile.game) {
        kotlinx.coroutines.delay(70L * index)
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
            .semantics { contentDescription = tile.name },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
        ) {
            Text(tile.icon, fontSize = 44.sp, modifier = Modifier.graphicsLayer { rotationZ = sway.value })
            Text(
                tile.name,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = Inter,
                color = Play.Ink,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
            if (tile.learn) Text(stringResource(R.string.numbers_learn), fontSize = 14.sp, color = Play.Learn, fontFamily = Inter)
            else Text(
                "★".repeat(tile.stars) + "☆".repeat(3 - tile.stars),
                fontSize = 18.sp,
                color = if (tile.stars > 0) Play.StarOn else Play.StarOff,
            )
        }
    }
}
