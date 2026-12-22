package com.skd.dictionary.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R

/** One short rule of how coins work: a round picture and a line of words. */
@Composable
private fun CoinRule(icon: String, words: String) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).background(colorResource(R.color.primary_container), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(icon, fontSize = 20.sp) }
        Text(
            words,
            Modifier.weight(1f).padding(start = 14.dp),
            color = colorResource(R.color.text_primary),
            fontSize = 17.sp,
            lineHeight = 23.sp,
        )
    }
}

/** How coins are earned and spent, one short rule to a line. */
@Composable
private fun CoinRules() {
    Column(Modifier.fillMaxWidth()) {
        CoinRule("🪙", stringResource(R.string.coins_rule_earn))
        CoinRule("📚", stringResource(R.string.coins_rule_free))
        CoinRule("🔓", stringResource(R.string.coins_rule_open))
    }
}

/** The app's filled button, or its outlined one, as on the older screens. */
@Composable
private fun CoinButton(
    label: String,
    tag: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    size: TextUnit = 17.sp,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val words: @Composable () -> Unit = {
        Text(label, fontSize = size, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center)
    }
    val look = modifier.testTag(tag).heightIn(min = 52.dp).remoteFocus(shape)
    if (filled) {
        Button(
            onClick, look, shape = shape,
            colors = ButtonDefaults.buttonColors(containerColor = colorResource(R.color.primary), contentColor = Color.White),
        ) { words() }
    } else {
        OutlinedButton(
            onClick, look, shape = shape,
            border = BorderStroke(1.dp, colorResource(R.color.card_border)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colorResource(R.color.surface),
                contentColor = colorResource(R.color.text_primary),
            ),
        ) { words() }
    }
}

/**
 * Shown from the coins while nobody is signed in: how coins work, with Login / Sign up and See my
 * coins. The rules scroll; the buttons stay in view. Sideways the two buttons share one row.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CoinsAsk(onLogin: () -> Unit, onMine: () -> Unit) {
    val sideways = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    WordbloomTheme {
        Column(
            Modifier
                .fillMaxWidth()
                .semantics { testTagsAsResourceId = true }
                .padding(start = 22.dp, top = 22.dp, end = 22.dp, bottom = 12.dp),
        ) {
            Text(
                stringResource(R.string.coins_login_title),
                Modifier.fillMaxWidth(),
                color = colorResource(R.color.text_primary),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Column(Modifier.weight(1f, fill = false).padding(top = 4.dp).verticalScroll(rememberScrollState())) {
                CoinRules()
                CoinRule("⭐", stringResource(R.string.coins_rule_login))
            }
            val login = stringResource(R.string.coins_login)
            val mine = stringResource(R.string.coins_see)
            if (sideways) {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CoinButton(mine, "btnCoinsMine", filled = false, Modifier.weight(1f), 15.sp, onMine)
                    CoinButton(login, "btnCoinsLogin", filled = true, Modifier.weight(1.3f), 15.sp, onLogin)
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CoinButton(login, "btnCoinsLogin", filled = true, Modifier.fillMaxWidth(), onClick = onLogin)
                    CoinButton(mine, "btnCoinsMine", filled = false, Modifier.fillMaxWidth(), onClick = onMine)
                }
            }
        }
    }
}

/** What the coins sheet shows: the balance, and the account line with its button. */
@Stable
class CoinSheetUi {
    var balance by mutableStateOf("")
    var account by mutableStateOf("")
    var button by mutableStateOf("")
}

/** The coins sheet: how many coins there are, how coins work, and the account. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CoinSheet(ui: CoinSheetUi, onButton: () -> Unit) {
    WordbloomTheme {
        Column(
            Modifier
                .fillMaxWidth()
                .semantics { testTagsAsResourceId = true }
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
        ) {
            val pill = RoundedCornerShape(50)
            Text(
                ui.balance,
                Modifier
                    .fillMaxWidth()
                    .testTag("tvCoinBalance")
                    .background(colorResource(R.color.coin_fill), pill)
                    .border(1.5.dp, colorResource(R.color.coin_edge), pill)
                    .padding(vertical = 14.dp),
                color = colorResource(R.color.coin_text),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Box(Modifier.padding(top = 6.dp)) { CoinRules() }
            Text(
                ui.account,
                Modifier.fillMaxWidth().padding(top = 18.dp).testTag("tvCoinAccount"),
                color = colorResource(R.color.text_secondary),
                fontSize = 15.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
            )
            CoinButton(ui.button, "btnCoinAccount", filled = true, Modifier.fillMaxWidth().padding(top = 14.dp), onClick = onButton)
        }
    }
}
