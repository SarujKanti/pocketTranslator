package com.skd.dictionary.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R
import java.util.Locale
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The card pops in a little past its size and settles, as the older screens did. */
private val overshoot = android.view.animation.OvershootInterpolator()
private val Overshoot = Easing { overshoot.getInterpolation(it) }

/** A picture (an emoji) and a word that starts with the letter. */
class CelebrateWord(val emoji: String, val word: String, val onTap: () -> Unit)

/** What the card over the board shows when a letter is finished. */
@Stable
class CelebrateUi {
    var letter by mutableStateOf("")
    var words by mutableStateOf<List<CelebrateWord>>(emptyList())
    var locale by mutableStateOf<Locale>(Locale.ENGLISH)
    /** A number of 123 is finished: the button says Next number. */
    var numbers by mutableStateOf(false)
    /** Goes up each time the card is shown, so it pops in again. */
    var shown by mutableIntStateOf(0)
}

/**
 * Shown over the board when a letter is finished: a star, the letter, its words with their pictures,
 * then Next letter and Try again. Sideways the buttons stand to the right and nothing scrolls.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CelebrateCard(ui: CelebrateUi, onNext: () -> Unit, onAgain: () -> Unit) {
    val sideways = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    val pop = remember { Animatable(1f) }
    val turn = remember { Animatable(0f) }
    LaunchedEffect(ui.shown) {
        if (ui.shown == 0) return@LaunchedEffect
        pop.snapTo(0.6f)
        turn.snapTo(-40f)
        coroutineScope {
            launch { pop.animateTo(1f, tween(380, easing = Overshoot)) }
            launch { turn.animateTo(0f, tween(520, easing = Overshoot)) }
        }
    }
    val words = TextStyle(localeList = LocaleList(ui.locale.toLanguageTag()))
    WordbloomTheme {
        Box(
            Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
            contentAlignment = Alignment.Center,
        ) {
            val card = Modifier
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .background(colorResource(R.color.surface), RoundedCornerShape(22.dp))
            if (sideways) {
                Row(card.fillMaxSize().padding(10.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Star(turn.value, 28.sp, Modifier.padding(end = 10.dp))
                            Letter(ui.letter, words, 36.sp)
                        }
                        Words(ui, words, Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp), share = true)
                    }
                    Column(
                        Modifier.width(150.dp).fillMaxHeight().padding(start = 8.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Buttons(onNext, onAgain, gap = 10.dp, size = 15.sp, numbers = ui.numbers)
                    }
                }
            } else {
                Column(
                    card.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Star(turn.value, 32.sp)
                    Letter(ui.letter, words, 48.sp)
                    Words(ui, words, Modifier.padding(top = 4.dp), share = false)
                    Box(Modifier.height(10.dp))
                    Buttons(onNext, onAgain, gap = 6.dp, size = 17.sp, numbers = ui.numbers)
                }
            }
        }
    }
}

@Composable
private fun Star(turn: Float, size: TextUnit, modifier: Modifier = Modifier) = Text(
    stringResource(R.string.star),
    modifier.graphicsLayer { rotationZ = turn },
    color = colorResource(R.color.play_sun),
    fontSize = size,
)

@Composable
private fun Letter(letter: String, style: TextStyle, size: TextUnit) = Text(
    letter,
    Modifier.testTag("tvCelebrateLetter"),
    style = style,
    color = colorResource(R.color.play_tangerine_text),
    fontSize = size,
    fontWeight = FontWeight.Bold,
)

/**
 * The words side by side where they fit; long ones go one above the other. Sideways ([share]) they
 * always share the row, each card taking an equal part of it.
 */
@Composable
private fun Words(ui: CelebrateUi, style: TextStyle, modifier: Modifier, share: Boolean) {
    if (share) {
        Row(modifier.testTag("llExamples")) {
            ui.words.forEach { WordCard(it, style, Modifier.weight(1f).fillMaxHeight().padding(horizontal = 4.dp), fill = true) }
        }
        return
    }
    BoxWithConstraints(modifier) {
        val needed = ui.words.sumOf { estimate(it.word) + 12 }
        if (needed.dp <= maxWidth) {
            Row(Modifier.testTag("llExamples")) {
                ui.words.forEach { WordCard(it, style, Modifier.padding(horizontal = 6.dp), fill = false) }
            }
        } else {
            Column(Modifier.testTag("llExamples"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ui.words.forEach { WordCard(it, style, Modifier.padding(horizontal = 6.dp), fill = false) }
            }
        }
    }
}

/** About how wide a word's card is, in dp: at least 108, more for a long word. */
private fun estimate(word: String) = maxOf(108, word.length * 10 + 20)

@Composable
private fun WordCard(word: CelebrateWord, style: TextStyle, modifier: Modifier, fill: Boolean) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .then(if (fill) Modifier else Modifier.widthIn(min = 108.dp))
            .remoteFocus(shape)
            .background(colorResource(R.color.play_peach), shape)
            .clickable(role = Role.Button, onClick = word.onTap)
            .padding(horizontal = if (fill) 6.dp else 10.dp, vertical = if (fill) 4.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Things to count (two rows of up to five) get smaller pictures, so all of them show
        Text(word.emoji, fontSize = if ('\n' in word.emoji) 28.sp else if (fill) 34.sp else 44.sp, textAlign = TextAlign.Center)
        Text(
            word.word,
            style = style,
            color = colorResource(R.color.text_primary),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Buttons(onNext: () -> Unit, onAgain: () -> Unit, gap: Dp, size: TextUnit, numbers: Boolean = false) {
    PlayKey(stringResource(if (numbers) R.string.next_number else R.string.next_letter), "btnCelebrateNext", quiet = false, size, onNext)
    Box(Modifier.height(gap))
    PlayKey(stringResource(R.string.try_again), "btnCelebrateAgain", quiet = true, size, onAgain)
}

/** A chunky button with a darker lip under it: yellow, or white for the quieter choice. */
@Composable
private fun PlayKey(label: String, tag: String, quiet: Boolean, size: TextUnit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    val lip = colorResource(if (quiet) R.color.card_border else R.color.play_sun_lip)
    val face = colorResource(if (quiet) R.color.surface else R.color.play_sun)
    val ink = colorResource(if (quiet) R.color.play_blue_text else R.color.play_on_sun)
    Box(
        Modifier
            .testTag(tag)
            .fillMaxWidth()
            .height(52.dp)
            .remoteFocus(shape)
            .background(lip, shape)
            .padding(bottom = 4.dp)
            .background(face, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = ink, fontSize = size, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center)
    }
}
