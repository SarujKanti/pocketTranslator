package com.skd.dictionary.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.skd.dictionary.R
import com.skd.dictionary.view.GlassBackdropView
import com.skd.dictionary.view.SplashLogoView

/** What the sign-in screen shows. */
data class LoginState(
    val message: Int,
    val skipLabel: Int,
    val busy: Boolean,
    /** A short note under the button, after a try that didn't sign in; null for none. */
    val notice: Int?,
    /** False when the card has already risen into place (after the phone is turned). */
    val rise: Boolean,
)

/**
 * The grown-up's Gmail sign-in, on a pane of glass: the still logo, a welcome, the Google button,
 * Skip (or Back) and a note for parents. The card rises into place the first time.
 */
@Composable
fun LoginScreen(state: LoginState, onGoogle: () -> Unit, onSkip: () -> Unit) {
    val rise = remember { Animatable(if (state.rise) 0f else 1f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(420, delayMillis = 80)) }
    val glass = RoundedCornerShape(32.dp)
    Box(Modifier.fillMaxSize().background(colorResource(R.color.bg_page))) {
        AndroidView(::GlassBackdropView, Modifier.fillMaxSize())
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = dimensionResource(R.dimen.login_side_padding), vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = rise.value
                        translationY = (1f - rise.value) * 24.dp.toPx()
                    }
                    .background(colorResource(R.color.glass_fill), glass)
                    .background(Brush.verticalGradient(listOf(colorResource(R.color.glass_sheen), Color.Transparent)), glass)
                    .border(1.dp, colorResource(R.color.glass_rim), glass)
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The splash logo, standing still, on its own light panel so it reads in the dark too
                Box(Modifier.background(Color.White, RoundedCornerShape(20.dp)).padding(6.dp)) {
                    AndroidView(
                        factory = { SplashLogoView(it).apply { showStill() } },
                        modifier = Modifier.height(dimensionResource(R.dimen.login_logo_height)),
                    )
                }
                Text(
                    stringResource(R.string.login_title),
                    Modifier.padding(top = 28.dp),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = Inter, textAlign = TextAlign.Center,
                )
                Text(
                    stringResource(state.message),
                    Modifier.padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp, lineHeight = 21.sp, fontFamily = Inter, textAlign = TextAlign.Center,
                )
                OutlinedButton(
                    onClick = onGoogle,
                    enabled = !state.busy,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, colorResource(R.color.google_button_stroke)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colorResource(R.color.google_button_bg),
                        contentColor = colorResource(R.color.google_button_text),
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(top = 28.dp).remoteFocus(RoundedCornerShape(28.dp)),
                ) {
                    Image(painterResource(R.drawable.ic_google), null, Modifier.size(20.dp))
                    Spacer(Modifier.size(10.dp))
                    Text(stringResource(R.string.login_google), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                if (state.busy) CircularProgressIndicator(Modifier.padding(top = 12.dp).size(32.dp))
                state.notice?.let {
                    Text(
                        stringResource(it),
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp, textAlign = TextAlign.Center,
                    )
                }
                TextButton(onClick = onSkip, modifier = Modifier.padding(top = 8.dp).remoteFocus(RoundedCornerShape(20.dp))) {
                    Text(stringResource(state.skipLabel), fontWeight = FontWeight.Bold)
                }
                Text(
                    stringResource(R.string.login_parent_note),
                    Modifier.padding(top = 12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp, textAlign = TextAlign.Center,
                )
            }
        }
    }
}
