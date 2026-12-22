package com.skd.dictionary.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R
import kotlin.random.Random
import kotlinx.coroutines.launch

/** A tile to pick in Create my story: a kind of story, or what it is about. */
class CreateTile(val id: String, val emoji: String, val name: String)

/** The three steps of Create my story. */
enum class CreateStep { FORM, MAKING, STORY }

/** What Create my story shows; [com.skd.dictionary.fragment.CreateStoryScreen] keeps it up to date. */
@Stable
class CreateUi {
    var step by mutableStateOf(CreateStep.FORM)
    var name by mutableStateOf("")
    var girl by mutableStateOf<Boolean?>(null)
    val kinds = mutableStateListOf<CreateTile>()
    var kind by mutableStateOf<String?>(null)
    val choices = mutableStateListOf<CreateTile>()
    var choice by mutableStateOf<String?>(null)
    /** What is still missing, said under the choices; it gives a little shake each time. */
    var note by mutableStateOf<String?>(null)
    var noteShake by mutableIntStateOf(0)

    var picture by mutableStateOf<ImageBitmap?>(null)
    var emoji by mutableStateOf("")
    var painting by mutableStateOf(false)
    var words by mutableStateOf("")
    /** The sentence being read aloud, lit up in the page's words. */
    var lit by mutableStateOf<IntRange?>(null)
    var count by mutableStateOf("")
    var canBack by mutableStateOf(false)
    var canNext by mutableStateOf(false)
    var telling by mutableStateOf(false)
    /** Goes up each time a page turns; [turnedBack] says which way it slides in. */
    var turned by mutableIntStateOf(0)
    var turnedBack by mutableStateOf(false)
    /** Goes up each time stars should fall over the picture. */
    var sparkles by mutableIntStateOf(0)
}

/** What Create my story's buttons do. */
class CreateActions(
    val onBack: () -> Unit,
    val onGirl: (Boolean) -> Unit,
    val onKind: (String) -> Unit,
    val onChoice: (String) -> Unit,
    val onMake: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onTell: () -> Unit,
    val onNew: () -> Unit,
)

private val Ink = Color(0xFF1A2433)
private val LabelInk = Color(0xFF3A2A7A)
private val WhiteShadow = Shadow(Color(0x55000000), offset = androidx.compose.ui.geometry.Offset(0f, 2f), blurRadius = 4f)

/** The bright tile colours: lip, face and edge. Yellow, green, pink and blue, the same by day and night. */
private class TileLook(val lip: Color, val face: Color)

private val TileLooks = listOf(
    TileLook(Color(0xFFF2B630), Color(0xFFFFF3C4)),
    TileLook(Color(0xFF3DBE84), Color(0xFFD9F7E8)),
    TileLook(Color(0xFFF06A9B), Color(0xFFFFE0EC)),
    TileLook(Color(0xFF4E9BEA), Color(0xFFDDEEFF)),
)
private val Plain = TileLook(Color(0xFFE0A82E), Color.White)

/**
 * Create my story: the child's name, boy or girl, a kind of story and what it is about; then the
 * story being written; then their own picture book, which can be read aloud.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CreateStory(ui: CreateUi, actions: CreateActions) {
    val scroll = rememberScrollState()
    LaunchedEffect(ui.step) { scroll.scrollTo(0) }
    WordbloomTheme {
        Column(
            Modifier
                .fillMaxSize()
                .semantics { testTagsAsResourceId = true }
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .testTag("btnCreateBack")
                        .size(48.dp)
                        .remoteFocus(CircleShape)
                        .clickable(role = Role.Button, onClick = actions.onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back), tint = Color.White)
                }
                Text(
                    stringResource(R.string.create_open),
                    Modifier.weight(1f).padding(start = 8.dp),
                    style = TextStyle(shadow = WhiteShadow),
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            when (ui.step) {
                CreateStep.FORM -> Form(ui, actions)
                CreateStep.MAKING -> Making()
                CreateStep.STORY -> Book(ui, actions)
            }
        }
    }
}

@Composable
private fun Form(ui: CreateUi, actions: CreateActions) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    // A row of story friends that say hello
    Text(
        "🦸 🐘 🚀 🧚 🦁",
        Modifier.fillMaxWidth().padding(top = 4.dp),
        fontSize = 34.sp,
        letterSpacing = 6.sp,
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(R.string.create_open_about),
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        style = TextStyle(shadow = WhiteShadow),
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
    val card = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0x33000000), card)
            .padding(bottom = 4.dp)
            .background(Color.White, card)
            .border(2.dp, Color(0xFFC9B6F2), card)
            .padding(start = 16.dp, end = 16.dp, bottom = 22.dp),
    ) {
        Label(stringResource(R.string.create_name))
        val box = RoundedCornerShape(22.dp)
        BasicTextField(
            ui.name,
            onValueChange = { ui.name = it.take(20) },
            modifier = Modifier
                .testTag("etCreateName")
                .fillMaxWidth()
                .height(56.dp)
                .remoteFocus(box)
                .background(Color(0xFFE0A82E), box)
                .padding(bottom = 4.dp)
                .background(Color.White, box)
                .border(2.dp, Color(0xFFFFD36B), box)
                .padding(horizontal = 18.dp),
            textStyle = TextStyle(color = Ink, fontSize = 22.sp),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                autoCorrect = false,
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focus.clearFocus() }),
            decorationBox = { field ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    if (ui.name.isEmpty()) Text(stringResource(R.string.create_name_hint), color = Color(0xFF7A8699), fontSize = 22.sp)
                    field()
                }
            },
        )
        Label(stringResource(R.string.create_who))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Boy in blue, girl in pink
            Tile(stringResource(R.string.create_boy), "btnCreateBoy", TileLooks[3], ui.girl == false, Modifier.weight(1f)) { actions.onGirl(false) }
            Tile(stringResource(R.string.create_girl), "btnCreateGirl", TileLooks[2], ui.girl == true, Modifier.weight(1f)) { actions.onGirl(true) }
        }
        Label(stringResource(R.string.create_kind))
        Column(Modifier.fillMaxWidth().testTag("createKinds"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ui.kinds.withIndex().chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (i, kind) ->
                        Tile("${kind.emoji}\n${kind.name}", "kind_${kind.id}", TileLooks[i % TileLooks.size], ui.kind == kind.id, Modifier.weight(1f)) {
                            actions.onKind(kind.id)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (ui.choices.isNotEmpty()) {
            Label(stringResource(R.string.create_pick))
            Row(Modifier.fillMaxWidth().testTag("createChoices"), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ui.choices.forEachIndexed { i, c ->
                    Tile("${c.emoji}\n${c.name}", "choice_${c.id}", TileLooks[(i + ui.kinds.size) % TileLooks.size], ui.choice == c.id, Modifier.weight(1f), size = 15.sp) {
                        actions.onChoice(c.id)
                    }
                }
            }
        }
        ui.note?.let { note ->
            val shake = remember { Animatable(0f) }
            LaunchedEffect(ui.noteShake) {
                if (ui.noteShake > 0) shake.animateTo(0f, keyframes { durationMillis = 120; 12f at 60 })
            }
            Text(
                note,
                Modifier.fillMaxWidth().padding(top = 10.dp).testTag("tvCreateNote").graphicsLayer { translationX = shake.value * density },
                color = Color(0xFFA6311D),
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(20.dp))
        BigKey(stringResource(R.string.create_make), "btnCreateMake", 68.dp, actions.onMake)
    }
}

@Composable
private fun Label(text: String) = Text(
    text,
    Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
    color = LabelInk,
    fontSize = 19.sp,
    fontWeight = FontWeight.Bold,
)

/** A bright tile; a picked one turns white with a thick violet edge, and grows. */
@Composable
private fun Tile(
    label: String,
    tag: String,
    look: TileLook,
    picked: Boolean,
    modifier: Modifier = Modifier,
    size: TextUnit = 18.sp,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    val grow by animateFloatAsState(if (picked) 1.08f else 1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f), label = "grow")
    val lip = if (picked) Color(0xFF5B3FA8) else look.lip
    val face = if (picked) Color.White else look.face
    val edge = if (picked) Color(0xFF7B6CF6) else look.lip
    Box(
        modifier
            .testTag(tag)
            .graphicsLayer { scaleX = grow; scaleY = grow }
            .heightIn(min = 72.dp)
            .remoteFocus(shape)
            .background(lip, shape)
            .padding(bottom = 6.dp)
            .background(face, shape)
            .border(if (picked) 4.dp else 3.dp, edge, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Ink, fontSize = size, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** The chunky yellow button with a darker lip under it. */
@Composable
private fun BigKey(label: String, tag: String, height: Dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier
            .testTag(tag)
            .fillMaxWidth()
            .height(height)
            .remoteFocus(shape)
            .background(colorResource(R.color.play_sun_lip), shape)
            .padding(bottom = 4.dp)
            .background(colorResource(R.color.play_sun), shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = colorResource(R.color.play_on_sun), fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** While the story is written: a spinning sparkle. */
@Composable
private fun Making() {
    val spin = rememberInfiniteTransition(label = "spin")
    val turn by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "turn")
    val grow by spin.animateFloat(1f, 1.15f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "grow")
    Column(Modifier.fillMaxWidth().padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("✨", Modifier.testTag("tvCreateMagic").graphicsLayer { rotationZ = turn; scaleX = grow; scaleY = grow }, fontSize = 80.sp)
        Text(
            stringResource(R.string.create_making),
            Modifier.padding(top = 16.dp),
            style = TextStyle(shadow = WhiteShadow),
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

/** The child's own picture book: the picture, the page's words, page arrows, Tell my story and New story. */
@Composable
private fun Book(ui: CreateUi, actions: CreateActions) {
    // The page slides in; the picture drifts slowly closer
    val slide = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val drift = remember { Animatable(1f) }
    LaunchedEffect(ui.turned) {
        slide.snapTo(if (ui.turnedBack) -0.3f else 0.3f)
        fade.snapTo(0f)
        drift.snapTo(1f)
        kotlinx.coroutines.coroutineScope {
            launch { slide.animateTo(0f, tween(350)) }
            launch { fade.animateTo(1f, tween(350)) }
            launch { drift.animateTo(1.08f, tween(9000, easing = LinearEasing)) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth.toFloat()
        val frame = RoundedCornerShape(24.dp)
        Box(
            Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .height(200.dp)
                .graphicsLayer { translationX = slide.value * width; alpha = fade.value }
                .clip(frame)
                .background(colorResource(R.color.surface), frame),
        ) {
            Crossfade(ui.picture, label = "picture") { bitmap ->
                if (bitmap != null) {
                    Image(
                        bitmap, null,
                        Modifier.fillMaxSize().graphicsLayer { scaleX = drift.value; scaleY = drift.value },
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(ui.emoji, fontSize = 96.sp) }
                }
            }
            Sparkles(ui.sparkles)
            if (ui.painting) {
                val breathe = rememberInfiniteTransition(label = "breathe")
                val glow by breathe.animateFloat(1f, 0.55f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "glow")
                Text(
                    stringResource(R.string.create_painting),
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .graphicsLayer { alpha = glow }
                        .background(Color.White, RoundedCornerShape(24.dp))
                        .border(2.dp, Color(0xFF9CC9F5), RoundedCornerShape(24.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
    val highlight = colorResource(R.color.read_highlight)
    val words = remember(ui.words, ui.lit, highlight) {
        AnnotatedString.Builder(ui.words).apply {
            ui.lit?.let { if (it.last < ui.words.length && it.first <= it.last) addStyle(SpanStyle(background = highlight), it.first, it.last + 1) }
        }.toAnnotatedString()
    }
    val bubble = RoundedCornerShape(24.dp)
    Text(
        words,
        Modifier
            .testTag("tvCreatePage")
            .padding(top = 14.dp)
            .fillMaxWidth()
            .graphicsLayer { alpha = fade.value }
            .background(Color.White, bubble)
            .border(2.dp, Color(0xFF9CC9F5), bubble)
            .padding(16.dp),
        color = Ink,
        fontSize = 22.sp,
        lineHeight = 30.sp,
    )
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Tile("◀", "btnCreatePrev", Plain, false, Modifier.width(64.dp).graphicsLayer { alpha = if (ui.canBack) 1f else 0.35f }, onClick = actions.onPrevious)
        Text(
            ui.count,
            Modifier.weight(1f),
            style = TextStyle(shadow = WhiteShadow),
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Tile("▶", "btnCreateNext", Plain, false, Modifier.width(64.dp).graphicsLayer { alpha = if (ui.canNext) 1f else 0.35f }, onClick = actions.onNext)
    }
    Spacer(Modifier.height(16.dp))
    BigKey(stringResource(if (ui.telling) R.string.create_stop else R.string.create_tell), "btnCreateTell", 64.dp, actions.onTell)
    Spacer(Modifier.height(12.dp))
    Tile(stringResource(R.string.create_new), "btnCreateNew", Plain, false, Modifier.fillMaxWidth(), onClick = actions.onNew)
}

/** Six stars that fall a little way over the picture and fade, each time [key] goes up. */
@Composable
private fun Sparkles(key: Int) {
    if (key == 0) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        repeat(6) { i ->
            androidx.compose.runtime.key(key, i) {
                val x = remember { Random.nextFloat() }
                val depth = remember { 0.4f + Random.nextFloat() * 0.5f }
                val spin = remember { Random.nextFloat() * 180f }
                val fall = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(i * 90L)
                    fall.animateTo(1f, tween(1400, easing = LinearEasing))
                }
                val p = fall.value
                Text(
                    listOf("✨", "⭐", "🌟")[i % 3],
                    Modifier
                        .offset(x = (w - 40.dp) * x, y = -30.dp + h * depth * minOf(1f, p / 0.78f))
                        .graphicsLayer {
                            rotationZ = spin * p
                            alpha = when {
                                p <= 0f -> 0f
                                p < 0.78f -> 1f
                                else -> (1f - p) / 0.22f
                            }
                        },
                    fontSize = 22.sp,
                )
            }
        }
    }
}
