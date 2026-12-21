package com.skd.dictionary.ui

import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.skd.dictionary.R

/**
 * What an opened rhyme shows. The rhyme's own code (PoemReader) sets these as it reads or sings,
 * and Compose draws them.
 */
@Stable
class PoemUi {
    var title by mutableStateOf("")
    var words by mutableStateOf("")
    /** The rhyme's colour, made lighter on a dark screen so it reads. */
    var main by mutableStateOf(Color(0xFF3949AB))
    /** The rhyme's own deep colour, for filled buttons and the word being sung. */
    var fill by mutableStateOf(Color(0xFF3949AB))
    var paper by mutableStateOf(Color.White)
    var soft by mutableStateOf(Color.White)
    var edge by mutableStateOf(Color.LightGray)
    var surface by mutableStateOf(Color.White)
    /** The picked-out words: where each is, and its patch colour. */
    var chips by mutableStateOf<List<Pair<IntRange, Color>>>(emptyList())
    /** The line being said, as a range of [words]; null for none. */
    var line by mutableStateOf<IntRange?>(null)
    var lineTint by mutableStateOf(Color.Transparent)
    /** The word being said or sung; null for none. */
    var word by mutableStateOf<IntRange?>(null)
    var singing by mutableStateOf(false)
    var reading by mutableStateOf(false)
    var repeating by mutableStateOf(false)
    var hasPrevious by mutableStateOf(false)
    var hasNext by mutableStateOf(false)
    var liked by mutableStateOf(false)
    var hasColour by mutableStateOf(false)
    /** Goes up each time a new rhyme opens, so its words start at the top. */
    var opened by mutableIntStateOf(0)
}

/** What a tap on the rhyme screen does. */
class PoemActions(
    val onBack: () -> Unit,
    val onHeart: () -> Unit,
    val onColour: () -> Unit,
    val onReadAlong: () -> Unit,
    val onPlay: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onRepeat: () -> Unit,
    /** A tap on a line: where that line starts in the words. */
    val onLine: (Int) -> Unit,
)

private val HeartRed = Color(0xFFE5446D)

/**
 * An opened rhyme: back, title, colour game and heart on top; the picture ([stage]); the words on
 * a card in the rhyme's colours, with stars ([scene]) behind; Read Along, previous, play, next and
 * Repeat below. Sideways the picture stands beside the words.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PoemPlayer(ui: PoemUi, actions: PoemActions, stage: View, scene: com.skd.dictionary.view.PoemSceneView) {
    val sideways = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val narrow = sideways || LocalConfiguration.current.screenWidthDp < 480
    Column(
        Modifier
            .fillMaxSize()
            .background(ui.paper)
            .semantics { testTagsAsResourceId = true }
            .padding(horizontal = dimensionResource(R.dimen.home_side_padding), vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(R.drawable.ic_arrow_back, stringResource(R.string.back), ui, "btnPoemBack", actions.onBack)
            Text(
                ui.title,
                Modifier.weight(1f).padding(horizontal = 8.dp),
                color = ui.main, fontSize = dimensionResource(R.dimen.poem_text_size).value.sp,
                fontWeight = FontWeight.Bold, fontFamily = Inter, maxLines = 2,
            )
            if (ui.hasColour) RoundIcon(R.drawable.ic_palette, stringResource(R.string.colour_time), ui, "btnPoemColour", actions.onColour, tint = Color.Unspecified)
            RoundIcon(
                if (ui.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                stringResource(if (ui.liked) R.string.poem_unfavourite else R.string.poem_favourite),
                ui, "btnPoemHeart", actions.onHeart, tint = if (ui.liked) HeartRed else ui.main,
            )
        }
        if (sideways) Row(Modifier.weight(1f).padding(top = 6.dp)) {
            Stage(stage, Modifier.weight(1f).fillMaxHeight())
            Words(ui, actions, scene, Modifier.weight(1.4f).fillMaxHeight().padding(start = 10.dp))
        } else {
            val most = dimensionResource(R.dimen.poem_picture_max)
            // The picture keeps near its own shape, up to a limit
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Stage(stage, Modifier.fillMaxWidth().height(minOf(maxWidth * 9f / 16f, most)))
            }
            Words(ui, actions, scene, Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NamedButton(R.drawable.ic_speaker, stringResource(R.string.poem_read_along), ui.reading, ui, narrow, "btnReadAlong", actions.onReadAlong)
            RoundIcon(R.drawable.ic_skip_previous, stringResource(R.string.poem_previous), ui, "btnPoemPrev", actions.onPrevious, enabled = ui.hasPrevious)
            Box(
                Modifier
                    .size(64.dp)
                    .remoteFocus(CircleShape)
                    .background(ui.fill, CircleShape)
                    .testTag("btnPoemPlay")
                    .pointerTapOrClick(actions.onPlay)
                    .semantics { contentDescription = "play" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (ui.singing) R.drawable.ic_pause else R.drawable.ic_play),
                    stringResource(if (ui.singing) R.string.poem_pause else R.string.poem_play),
                    tint = Color.White, modifier = Modifier.size(30.dp),
                )
            }
            RoundIcon(R.drawable.ic_skip_next, stringResource(R.string.poem_next), ui, "btnPoemNext", actions.onNext, enabled = ui.hasNext)
            NamedButton(R.drawable.ic_refresh, stringResource(R.string.poem_repeat), ui.repeating, ui, narrow, "btnPoemRepeat", actions.onRepeat)
        }
    }
}

/** A tap that also works from the TV remote's OK. */
private fun Modifier.pointerTapOrClick(onClick: () -> Unit) = this.clickable(onClick = onClick)

@Composable
private fun Stage(stage: View, modifier: Modifier) {
    AndroidView(
        factory = { (stage.parent as? ViewGroup)?.removeView(stage); stage },
        modifier = modifier,
    )
}

@Composable
private fun RoundIcon(
    icon: Int, label: String, ui: PoemUi, tag: String, onClick: () -> Unit,
    enabled: Boolean = true, tint: Color = ui.main,
) {
    Box(
        Modifier
            .size(44.dp)
            .remoteFocus(CircleShape)
            .background(ui.surface, CircleShape)
            .border(1.dp, ui.edge, CircleShape)
            .testTag(tag)
            .then(if (enabled) Modifier.pointerTapOrClick(onClick) else Modifier)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon), null,
            tint = if (tint == Color.Unspecified) Color.Unspecified else tint.copy(alpha = if (enabled) 1f else 0.3f),
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun RowScope.NamedButton(icon: Int, label: String, on: Boolean, ui: PoemUi, narrow: Boolean, tag: String, onClick: () -> Unit) {
    val ink = if (on) Color.White else ui.main
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, ui.edge),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (on) ui.fill else ui.surface, contentColor = ink),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).remoteFocus(RoundedCornerShape(22.dp)).testTag(tag),
    ) {
        if (narrow) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), null, tint = ink, modifier = Modifier.size(20.dp))
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, tint = ink, modifier = Modifier.size(20.dp))
            Text(label, Modifier.padding(start = 6.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/**
 * The words on their card. Picked-out words sit on soft patches of colour, the line being said has
 * a soft band, the word being sung is filled in; a tap on a line plays from there, and the card
 * scrolls to keep the line being said in view.
 */
@Composable
private fun Words(ui: PoemUi, actions: PoemActions, scene: com.skd.dictionary.view.PoemSceneView, modifier: Modifier) {
    val scroll = rememberScrollState()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val density = LocalDensity.current
    val shape = RoundedCornerShape(20.dp)
    LaunchedEffect(ui.opened) { scroll.scrollTo(0) }
    LaunchedEffect(ui.line, layout) {
        val l = layout ?: return@LaunchedEffect
        val line = ui.line ?: return@LaunchedEffect
        if (line.first >= ui.words.length) return@LaunchedEffect
        val top = l.getLineTop(l.getLineForOffset(line.first)).toInt()
        val bottom = l.getLineBottom(l.getLineForOffset(line.last.coerceAtMost(ui.words.length - 1))).toInt()
        val pad = with(density) { 18.dp.roundToPx() }
        val view = scroll.viewportSize
        if (top + pad < scroll.value || bottom + pad > scroll.value + view) {
            scroll.animateScrollTo((top + pad - view / 3).coerceAtLeast(0))
        }
    }
    val text = remember(ui.words, ui.line, ui.word, ui.lineTint) {
        AnnotatedString.Builder(ui.words).apply {
            ui.line?.let { if (it.last < ui.words.length) addStyle(SpanStyle(background = ui.lineTint), it.first, it.last + 1) }
            ui.word?.let { if (it.last < ui.words.length) addStyle(SpanStyle(color = Color.White), it.first, it.last + 1) }
        }.toAnnotatedString()
    }
    Box(modifier.background(ui.soft, shape).border(1.dp, ui.edge, shape)) {
        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            AndroidView(
                factory = { (scene.parent as? ViewGroup)?.removeView(scene); scene },
                modifier = Modifier.matchParentSize(),
            )
            Text(
                text,
                Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 76.dp)
                    .drawBehind {
                        val l = layout ?: return@drawBehind
                        val r = 8.dp.toPx()
                        val pad = 3.dp.toPx()
                        fun patch(place: IntRange, colour: Color) {
                            if (place.last >= ui.words.length) return
                            val a = l.getBoundingBox(place.first)
                            val b = l.getBoundingBox(place.last)
                            if (l.getLineForOffset(place.first) != l.getLineForOffset(place.last)) return
                            drawRoundRect(
                                colour,
                                Offset(a.left - pad, a.top + 1.dp.toPx()),
                                Size(b.right - a.left + 2 * pad, a.height - 2.dp.toPx()),
                                CornerRadius(r, r),
                            )
                        }
                        ui.chips.forEach { (place, colour) -> if (place != ui.word) patch(place, colour) }
                        ui.word?.let { patch(it, ui.fill) }
                    }
                    .pointerInput(ui.words) {
                        detectTapGestures { at ->
                            val l = layout ?: return@detectTapGestures
                            val offset = l.getOffsetForPosition(at)
                            // A tap plays from the start of its line
                            val start = ui.words.lastIndexOf('\n', (offset - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
                            val from = start + ui.words.substring(start).indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                            if (ui.words.getOrNull(start)?.let { it != '\n' } == true) actions.onLine(from)
                        }
                    }
                    .testTag("tvPoemText"),
                color = ui.main,
                fontSize = dimensionResource(R.dimen.poem_text_size).value.sp,
                lineHeight = (dimensionResource(R.dimen.poem_text_size).value * 1.25f + 9f).sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                onTextLayout = { result ->
                    layout = result
                    // The stars need room beside the longest line
                    val margin = (0 until result.lineCount).minOfOrNull { result.getLineLeft(it) }
                    scene.roomForStars = margin == null || margin >= with(density) { 46.dp.toPx() }
                },
            )
        }
    }
}
