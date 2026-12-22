package com.skd.dictionary.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R

/** What a story book's page bar shows: which page (or question) this is, and the stars earned. */
@Stable
class StoryBarUi {
    var counter by mutableStateOf("")
    var stars by mutableStateOf("")
    /** Goes up each time a star is earned, so the stars bounce. */
    var starBounce by mutableIntStateOf(0)
}

/** A story book's page bar: back a page, which page this is, stars earned, next page. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun StoryPageBar(ui: StoryBarUi, onBack: () -> Unit, onNext: () -> Unit) {
    WordbloomTheme {
        Row(
            Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PageArrow("◀", stringResource(R.string.book_page_back), "btnPagePrev", onBack)
            Text(
                ui.counter,
                Modifier.weight(1f).testTag("tvPageCount"),
                color = colorResource(R.color.text_secondary),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            val bounce = remember { Animatable(1f) }
            LaunchedEffect(ui.starBounce) {
                if (ui.starBounce > 0) {
                    bounce.animateTo(1f, keyframes { durationMillis = 380; 1.5f at 160 })
                }
            }
            Text(
                ui.stars,
                Modifier
                    .padding(end = 10.dp)
                    .testTag("tvBookStars")
                    .graphicsLayer { scaleX = bounce.value; scaleY = bounce.value },
                color = colorResource(R.color.text_primary),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            PageArrow("▶", stringResource(R.string.book_page_next), "btnPageNext", onNext)
        }
    }
}

@Composable
private fun PageArrow(arrow: String, label: String, tag: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .testTag(tag)
            .height(44.dp)
            .widthIn(min = 64.dp)
            .remoteFocus(shape)
            .background(colorResource(R.color.card_border), shape)
            .padding(bottom = 4.dp)
            .background(colorResource(R.color.surface), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(arrow, color = colorResource(R.color.primary), fontSize = 20.sp)
    }
}

/** One answer or button on a story page's card. */
class StoryAnswer(val label: String, val primary: Boolean, val onTap: () -> Unit)

/** What a story page's card shows: a picture, what to do, and answers or a "did it" button. */
@Stable
class StoryActivityUi {
    var picture by mutableStateOf("")
    var showPicture by mutableStateOf(true)
    var prompt by mutableStateOf("")
    val answers = mutableStateListOf<StoryAnswer>()
    var feedback by mutableStateOf<String?>(null)
    /** Short screens: smaller answers, and plain answers two to a row. */
    var tight by mutableStateOf(false)
    var short by mutableStateOf(false)
    /** Goes up on each wrong answer; [wrongAt] is which one shakes. */
    var shake by mutableIntStateOf(0)
    var wrongAt by mutableIntStateOf(-1)
}

/** Something to do on a story page: a picture, what to do, and answers or a "did it" button. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun StoryActivityCard(ui: StoryActivityUi, onHear: () -> Unit) {
    val hear = stringResource(R.string.book_hear_again)
    WordbloomTheme {
        Column(Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (ui.showPicture && ui.picture.isNotEmpty()) {
                    Text(ui.picture, Modifier.padding(end = 10.dp), fontSize = 40.sp)
                }
                Text(
                    ui.prompt,
                    Modifier.weight(1f).testTag("tvActPrompt"),
                    color = colorResource(R.color.text_primary),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Box(
                    Modifier
                        .testTag("btnActHear")
                        .size(48.dp)
                        .remoteFocus(CircleShape)
                        .background(colorResource(R.color.bg_soft_button), CircleShape)
                        .clickable(role = Role.Button, onClick = onHear)
                        .semantics { contentDescription = hear },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("🔊", fontSize = 20.sp)
                }
            }
            if (ui.answers.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Answers(ui)
            }
            ui.feedback?.let {
                Text(
                    it,
                    Modifier.fillMaxWidth().padding(top = 8.dp).testTag("tvActFeedback"),
                    color = colorResource(R.color.text_primary),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Answers(ui: StoryActivityUi) {
    val gap = 8.dp
    Column(Modifier.fillMaxWidth().testTag("actAnswers"), verticalArrangement = Arrangement.spacedBy(gap)) {
        val indexed = ui.answers.withIndex().toList()
        // Sideways phones: two plain answers to a row, so a question fits whole
        val rows = if (ui.tight) indexed.chunkedBy { it.value.primary } else indexed.map { listOf(it) }
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { (i, answer) -> AnswerButton(ui, i, answer, Modifier.weight(1f)) }
            }
        }
    }
}

/** Primary buttons stand alone; plain answers go two to a row. */
private fun List<IndexedValue<StoryAnswer>>.chunkedBy(alone: (IndexedValue<StoryAnswer>) -> Boolean): List<List<IndexedValue<StoryAnswer>>> {
    val rows = mutableListOf<MutableList<IndexedValue<StoryAnswer>>>()
    for (item in this) {
        val last = rows.lastOrNull()
        if (alone(item) || last == null || last.size >= 2 || alone(last.first())) rows += mutableListOf(item)
        else last += item
    }
    return rows
}

@Composable
private fun AnswerButton(ui: StoryActivityUi, i: Int, answer: StoryAnswer, modifier: Modifier) {
    val shape = RoundedCornerShape(if (answer.primary) 28.dp else 22.dp)
    val shake = remember { Animatable(0f) }
    LaunchedEffect(ui.shake) {
        if (ui.shake > 0 && ui.wrongAt == i) {
            shake.animateTo(0f, keyframes { durationMillis = 420; -14f at 70; 12f at 150; -8f at 240; 5f at 330 })
        }
    }
    val (fill, edge, ink) = if (answer.primary) {
        Triple(colorResource(R.color.play_sun), colorResource(R.color.play_sun_lip), colorResource(R.color.play_on_sun))
    } else {
        Triple(colorResource(R.color.surface), colorResource(R.color.card_border), colorResource(R.color.text_primary))
    }
    Box(
        modifier
            .graphicsLayer { translationX = shake.value * density }
            .heightIn(min = if (ui.tight || ui.short) 46.dp else 52.dp)
            .remoteFocus(shape)
            .background(edge, shape)
            .padding(bottom = 4.dp)
            .background(fill, shape)
            .clickable(role = Role.Button, onClick = answer.onTap)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            answer.label,
            color = ink,
            fontSize = if (ui.tight) 16.sp else 18.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}
