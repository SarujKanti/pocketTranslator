package com.skd.dictionary.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R

/**
 * Previous / Clear / Next under the board. Sideways, in the narrow column beside the board, the
 * arrows alone say Previous and Next, which leaves room for the word Clear or Replay between them.
 * [clearWord] is the middle button's word: Clear while tracing, Replay in the game.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LearnButtons(clearWord: MutableState<Int>, onPrevious: () -> Unit, onClear: () -> Unit, onNext: () -> Unit) {
    val sideways = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    val height = dimensionResource(R.dimen.learn_button_height)
    val outlined = ButtonDefaults.buttonColors(containerColor = colorResource(R.color.surface), contentColor = colorResource(R.color.text_primary))
    val soft = ButtonDefaults.buttonColors(containerColor = colorResource(R.color.bg_soft_button), contentColor = colorResource(R.color.text_primary))
    val filled = ButtonDefaults.buttonColors(containerColor = colorResource(R.color.primary), contentColor = Color.White)
    val edge = BorderStroke(1.dp, colorResource(R.color.card_border))
    WordbloomTheme {
        Row(Modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }) {
            val previous = stringResource(R.string.previous)
            val next = stringResource(R.string.next)
            if (sideways) {
                ArrowKey(R.drawable.ic_arrow_back, previous, "btnPrevLetter", outlined, edge, height, onPrevious)
                LearnKey(stringResource(clearWord.value), null, "btnClearBoard", soft, null, Modifier.weight(1f).padding(horizontal = 6.dp).height(height), onClear)
                ArrowKey(R.drawable.ic_arrow_forward, next, "btnNextLetter", filled, null, height, onNext)
            } else {
                // On a narrow phone the words of Previous and Replay need the room their icons take
                val roomy = LocalConfiguration.current.screenWidthDp >= 380
                LearnKey(previous, R.drawable.ic_arrow_back.takeIf { roomy }, "btnPrevLetter", outlined, edge, Modifier.weight(1f).height(height), onPrevious)
                LearnKey(stringResource(clearWord.value), R.drawable.ic_refresh.takeIf { roomy }, "btnClearBoard", soft, null, Modifier.weight(1f).padding(horizontal = 8.dp).height(height), onClear)
                LearnKey(next, R.drawable.ic_arrow_forward, "btnNextLetter", filled, null, Modifier.weight(1f).height(height), onNext, iconAfter = true)
            }
        }
    }
}

@Composable
private fun LearnKey(
    label: String,
    icon: Int?,
    tag: String,
    colors: ButtonColors,
    border: BorderStroke?,
    modifier: Modifier,
    onClick: () -> Unit,
    iconAfter: Boolean = false,
) {
    val shape = RoundedCornerShape(24.dp)
    Button(
        onClick,
        modifier.testTag(tag).remoteFocus(shape),
        shape = shape,
        colors = colors,
        border = border,
        contentPadding = PaddingValues(horizontal = 4.dp),
    ) {
        val picture: @Composable () -> Unit = {
            if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp))
        }
        if (!iconAfter) {
            picture()
            if (icon != null) Spacer(Modifier.width(6.dp))
        }
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (iconAfter) {
            if (icon != null) Spacer(Modifier.width(6.dp))
            picture()
        }
    }
}

/** A square button with an arrow alone; its name is read out by TalkBack. */
@Composable
private fun ArrowKey(
    icon: Int,
    label: String,
    tag: String,
    colors: ButtonColors,
    border: BorderStroke?,
    height: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Button(
        onClick,
        Modifier.testTag(tag).width(48.dp).height(height).remoteFocus(shape),
        shape = shape,
        colors = colors,
        border = border,
        contentPadding = PaddingValues(0.dp),
    ) {
        Icon(painterResource(icon), label, Modifier.size(20.dp))
    }
}
