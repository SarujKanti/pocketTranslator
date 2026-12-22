package com.skd.dictionary.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R
import com.skd.dictionary.utils.QuizAnswer
import kotlinx.coroutines.delay

/** How an answer button looks now. */
enum class AnswerLook { PLAIN, RIGHT, WRONG, FADED }

/**
 * What the quiz shows. The quiz's own code changes these and Compose draws them; a change of
 * [question] starts that question's animations again.
 */
@Stable
class QuizUi {
    var question by mutableIntStateOf(0)
    var count by mutableIntStateOf(0)
    var friend by mutableStateOf("🦉")
    var prompt by mutableStateOf("")
    var picture by mutableStateOf("")
    var glow by mutableStateOf(Color(0xFFFFF3C4))
    val answers = mutableStateListOf<QuizAnswer>()
    val looks = mutableStateListOf<AnswerLook>()
    /** The answer being read aloud, which grows a little; -1 for none. */
    var reading by mutableIntStateOf(-1)
    /** Goes up on each wrong tap, so the friend shakes its head. */
    var shakes by mutableIntStateOf(0)
    /** Goes up on each right answer, so the friend spins. */
    var cheers by mutableIntStateOf(0)
    /** Each question done: true when it earned a star on the first try. */
    val earned = mutableStateListOf<Boolean>()
    var streak by mutableIntStateOf(0)
    var done by mutableStateOf(false)
    var doneText by mutableStateOf("")
    var doneStars by mutableIntStateOf(0)
    /** Where each answer button is on the screen, for the confetti. */
    val places = mutableMapOf<Int, androidx.compose.ui.geometry.Rect>()
}

private val Ink = Color(0xFF1A2433)
private val Tiles = Play.Tiles

/** The picture quiz of the Read tab, a bright game show: the journey along the top, the question, the answers. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun QuizGame(
    ui: QuizUi,
    onBack: () -> Unit,
    onHear: () -> Unit,
    onPick: (Int) -> Unit,
    onAgain: () -> Unit,
    onStar: (Int) -> Unit,
) {
    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        if (ui.done) DonePanel(ui, onAgain, onBack, onStar) else Column(
            Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
        ) {
            TopBar(ui, onBack, onHear)
            Board(ui, onPick, Modifier.weight(1f).padding(top = 10.dp, bottom = 6.dp))
        }
    }
}

@Composable
private fun TopBar(ui: QuizUi, onBack: () -> Unit, onHear: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.remoteFocus(CircleShape)) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back), tint = Color.White)
        }
        // The journey: a stop for each question; the friend walks along it, stars behind
        Row(
            Modifier
                .weight(1f)
                .height(44.dp)
                .padding(horizontal = 6.dp)
                .background(Color(0x40FFFFFF), RoundedCornerShape(24.dp))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until ui.count) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    when {
                        i < ui.question || (ui.done && i < ui.earned.size) ->
                            Text(if (ui.earned.getOrElse(i) { false }) "⭐" else "✔️", fontSize = 15.sp)
                        i == ui.question -> {
                            val pop = remember(ui.question) { Animatable(0.3f) }
                            LaunchedEffect(ui.question) { pop.animateTo(1f, spring(dampingRatio = 0.4f)) }
                            Text(ui.friend, fontSize = 22.sp, modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value })
                        }
                        else -> Text("●", fontSize = 12.sp, color = Color(0xCCFFFFFF))
                    }
                }
            }
        }
        if (ui.streak >= 2) {
            val pop = remember(ui.streak) { Animatable(0.2f) }
            LaunchedEffect(ui.streak) { pop.animateTo(1f, spring(dampingRatio = 0.35f)) }
            Text(
                stringResource(R.string.quiz_streak, ui.streak),
                Modifier
                    .padding(end = 6.dp)
                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                    .background(Color(0xFFFF8A3D), RoundedCornerShape(18.dp))
                    .border(2.dp, Color.White, RoundedCornerShape(18.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            )
        }
        IconButton(
            onClick = onHear,
            modifier = Modifier.size(48.dp).remoteFocus(CircleShape).background(colorResource(R.color.bg_soft_button), CircleShape),
        ) {
            Icon(painterResource(R.drawable.ic_volume), stringResource(R.string.quiz_hear), tint = colorResource(R.color.primary))
        }
    }
}

@Composable
private fun Board(ui: QuizUi, onPick: (Int) -> Unit, modifier: Modifier) {
    val card = RoundedCornerShape(28.dp)
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // Shrinks on short screens so every answer stays on the screen
        val rows = (ui.answers.size + 1) / 2
        val tile = ((maxHeight - 150.dp) * 0.5f / rows.coerceAtLeast(1)).coerceIn(84.dp, 128.dp)
        val pictureSize = min(170.dp, (maxHeight - 110.dp - tile * rows) * 0.9f).coerceAtLeast(64.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .background(Color(0x33000000), card)
                .padding(bottom = 6.dp)
                .background(Color.White, card)
                .border(3.dp, Color(0xFFC9B6F2), card)
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The quiz friend asks the question in a speech bubble
            Row(verticalAlignment = Alignment.CenterVertically) {
                Friend(ui)
                Text(
                    ui.prompt,
                    Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                        .background(Color.White, RoundedCornerShape(24.dp))
                        .border(3.dp, Color(0xFF9CC9F5), RoundedCornerShape(24.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    fontFamily = Inter,
                )
            }
            if (ui.picture.isNotEmpty()) Picture(ui, pictureSize)
            Column(Modifier.fillMaxWidth().testTag("quizAnswers")) {
                ui.answers.chunked(2).forEachIndexed { r, pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        pair.forEachIndexed { c, answer ->
                            val i = r * 2 + c
                            AnswerTile(ui, i, answer, tile, Modifier.weight(1f)) { onPick(i) }
                        }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Friend(ui: QuizUi) {
    val hop = remember(ui.question) { Animatable(0f) }
    LaunchedEffect(ui.question) {
        hop.animateTo(-14f, tween(220))
        hop.animateTo(0f, spring(dampingRatio = 0.3f))
    }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(ui.shakes) {
        if (ui.shakes > 0) shake.animateTo(0f, keyframes { durationMillis = 500; -12f at 100; 12f at 220; -8f at 360 })
    }
    val spin = remember { Animatable(0f) }
    LaunchedEffect(ui.cheers) {
        if (ui.cheers > 0) { spin.snapTo(0f); spin.animateTo(360f, tween(500)) }
    }
    Text(
        ui.friend,
        fontSize = 54.sp,
        modifier = Modifier.graphicsLayer {
            translationY = hop.value
            rotationZ = shake.value + spin.value
            val s = 1f + 0.25f * kotlin.math.sin(Math.toRadians(spin.value.toDouble() / 2)).toFloat()
            scaleX = s; scaleY = s
        },
    )
}

@Composable
private fun Picture(ui: QuizUi, size: androidx.compose.ui.unit.Dp) {
    val pop = remember(ui.question) { Animatable(0.4f) }
    LaunchedEffect(ui.question) { pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessLow)) }
    // The picture floats gently while the child thinks
    val float by rememberInfiniteTransition(label = "float").animateFloat(
        -8f, 8f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float",
    )
    Box(
        Modifier
            .padding(vertical = 14.dp)
            .size(size)
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value; translationY = float }
            .background(ui.glow, CircleShape)
            .border(5.dp, Color(0xFFFFC94D), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(ui.picture, fontSize = (size.value * 0.5f).sp) }
}

@Composable
private fun AnswerTile(ui: QuizUi, i: Int, answer: QuizAnswer, height: androidx.compose.ui.unit.Dp, modifier: Modifier, onClick: () -> Unit) {
    val look = ui.looks.getOrElse(i) { AnswerLook.PLAIN }
    val (edge, face) = when (look) {
        AnswerLook.RIGHT -> colorResource(R.color.quiz_right) to colorResource(R.color.quiz_right)
        AnswerLook.WRONG -> colorResource(R.color.quiz_wrong) to colorResource(R.color.quiz_wrong)
        else -> Tiles[i % Tiles.size]
    }
    // Each button bounces in with a little twist
    val enter = remember(ui.question) { Animatable(0f) }
    LaunchedEffect(ui.question) {
        delay(300L + 140L * i)
        enter.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    val grow by animateFloatAsState(
        when { look == AnswerLook.RIGHT -> 1.15f; ui.reading == i -> 1.08f; else -> 1f }, spring(dampingRatio = 0.4f), label = "grow",
    )
    val fade by animateFloatAsState(when (look) { AnswerLook.FADED -> 0.35f; AnswerLook.WRONG -> 0.5f; else -> 1f }, label = "fade")
    val shake = remember { Animatable(0f) }
    LaunchedEffect(look) {
        if (look == AnswerLook.WRONG) shake.animateTo(0f, keyframes { durationMillis = 420; -18f at 70; 16f at 150; -10f at 240; 6f at 330 })
    }
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier
            .padding(6.dp)
            .heightIn(min = height)
            .graphicsLayer {
                val s = enter.value * grow
                scaleX = s; scaleY = s
                rotationZ = (1f - enter.value) * (if (i % 2 == 0) -12f else 12f)
                translationX = shake.value
                alpha = enter.value.coerceIn(0f, 1f) * fade
            }
            .onGloballyPositioned { ui.places[i] = it.boundsInRoot() }
            .remoteFocus(shape)
            .background(edge, shape)
            .padding(bottom = 6.dp)
            .background(face, shape)
            .border(3.dp, edge, shape)
            .clickable(enabled = look == AnswerLook.PLAIN, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = answer.say }
            .padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(answer.symbol, color = Ink, fontSize = 48.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (answer.label.isNotEmpty()) Text(
                answer.label, Modifier.padding(top = 4.dp),
                color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2,
                fontFamily = Inter,
            )
        }
        if (look == AnswerLook.RIGHT) Tick()
    }
}

/** A big tick pops up on the right answer, then floats away. */
@Composable
private fun Tick() {
    val pop = remember { Animatable(0f) }
    val away = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1.2f, spring(dampingRatio = 0.35f))
        delay(500)
        away.animateTo(1f, tween(400))
    }
    Text(
        "✅", fontSize = 54.sp,
        modifier = Modifier.graphicsLayer {
            scaleX = pop.value; scaleY = pop.value
            alpha = 1f - away.value
            translationY = -60f * away.value - 20f
        },
    )
}

@Composable
private fun DonePanel(ui: QuizUi, onAgain: () -> Unit, onBack: () -> Unit, onStar: (Int) -> Unit) {
    val trophy = remember { Animatable(0f) }
    LaunchedEffect(Unit) { trophy.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow)) }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("🏆", fontSize = 110.sp, modifier = Modifier.graphicsLayer { scaleX = trophy.value; scaleY = trophy.value })
        Row(Modifier.padding(top = 6.dp)) {
            for (i in 0 until 3) {
                val star = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(500L + 300L * i)
                    if (i < ui.doneStars) onStar(i)
                    star.animateTo(1f, spring(dampingRatio = 0.35f))
                }
                Text(
                    "⭐", fontSize = 44.sp,
                    modifier = Modifier
                        .alpha(if (i < ui.doneStars) 1f else 0.25f)
                        .graphicsLayer { scaleX = star.value; scaleY = star.value },
                )
            }
        }
        Text(
            ui.doneText, Modifier.padding(top = 12.dp),
            color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x55000000), androidx.compose.ui.geometry.Offset(0f, 2f), 4f)),
        )
        val sunShape = RoundedCornerShape(28.dp)
        Box(
            Modifier
                .padding(top = 28.dp)
                .testTag("btnQuizAgain")
                .widthIn(min = 200.dp)
                .height(60.dp)
                .remoteFocus(sunShape)
                .background(colorResource(R.color.play_sun_lip), sunShape)
                .padding(bottom = 4.dp)
                .background(colorResource(R.color.play_sun), sunShape)
                .clickable(role = Role.Button, onClick = onAgain),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.play_again), Modifier.padding(horizontal = 24.dp),
                color = colorResource(R.color.play_on_sun), fontSize = 19.sp, fontWeight = FontWeight.Bold,
            )
        }
        Box(
            Modifier
                .padding(top = 10.dp)
                .height(48.dp)
                .remoteFocus(RoundedCornerShape(24.dp))
                .clickable(role = Role.Button, onClick = onBack)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.read_all_done), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}
