package com.skd.dictionary.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R

/** What the Settings screen shows. */
data class SettingsState(
    /** 0 follows the phone, 1 light, 2 dark. */
    val theme: Int,
    /** 1 to [pencilLevels]. */
    val pencil: Int,
    val pencilLevels: Int,
    /** How thick the pencil line is drawn at each level, times the middle one. */
    val pencilScale: (Int) -> Float,
    val name: String,
    val title: String,
    val accountLine: String,
    val signedIn: Boolean,
    /** False when sign-in isn't set up in this build. */
    val canSignIn: Boolean,
    val rowPicture: ImageBitmap?,
    val bigPicture: ImageBitmap?,
    val openProfile: Boolean,
)

/** What a tap on Settings does. */
class SettingsActions(
    val onTheme: (Int) -> Unit,
    val onPencil: (Int) -> Unit,
    val onSaveName: (String) -> Unit,
    val onPhoto: () -> Unit,
    val onAccount: () -> Unit,
    val onVoice: () -> Unit,
    val onClearSaved: () -> Unit,
    /** The parents' report, after a grown-up's sum. */
    val onParents: () -> Unit = {},
)

/**
 * The settings, in two cards: the account (profile, picture, name, sign-in) and the preferences
 * (theme, pencil thickness, voice), then deleting the saved translations. Rows open and close.
 */
@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) {
    var profileOpen by rememberSaveable { mutableStateOf(state.openProfile) }
    var themeOpen by rememberSaveable { mutableStateOf(false) }
    var pencilOpen by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
        ) {
            SectionTitle(stringResource(R.string.settings_account))
            Card {
                ExpandRow(
                    open = profileOpen,
                    onToggle = { profileOpen = !profileOpen },
                    title = state.title,
                    value = state.accountLine,
                    leading = { Avatar(state.rowPicture, 44) },
                )
                AnimatedVisibility(profileOpen) { ProfileOptions(state, actions) }
            }
            SectionTitle(stringResource(R.string.settings_preferences), top = 16)
            Card {
                val themes = listOf(R.string.theme_default, R.string.theme_light, R.string.theme_dark)
                ExpandRow(
                    open = themeOpen,
                    onToggle = { themeOpen = !themeOpen },
                    title = stringResource(R.string.theme),
                    value = stringResource(themes[state.theme]),
                    leading = { RowIcon(R.drawable.ic_theme) },
                )
                AnimatedVisibility(themeOpen) {
                    Column(Modifier.selectableGroup().padding(start = 52.dp, bottom = 8.dp)) {
                        themes.forEachIndexed { i, label ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .remoteFocus(RoundedCornerShape(12.dp))
                                    .selectable(state.theme == i, role = Role.RadioButton) { actions.onTheme(i) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = state.theme == i, onClick = null)
                                Text(stringResource(label), Modifier.padding(start = 8.dp), fontFamily = Inter)
                            }
                        }
                    }
                }
                Divider()
                ExpandRow(
                    open = pencilOpen,
                    onToggle = { pencilOpen = !pencilOpen },
                    title = stringResource(R.string.pencil_thickness),
                    value = stringResource(R.string.pencil_level, state.pencil, state.pencilLevels),
                    leading = { RowIcon(R.drawable.ic_pencil) },
                )
                AnimatedVisibility(pencilOpen) { PencilOptions(state, actions) }
                Divider()
                ExpandRow(
                    open = false,
                    onToggle = actions.onVoice,
                    title = stringResource(R.string.voice_settings),
                    value = stringResource(R.string.voice_settings_value),
                    leading = { RowIcon(R.drawable.ic_speaker) },
                    turns = false,
                )
            }
            Spacer(Modifier.height(16.dp))
            Card {
                ExpandRow(
                    open = false,
                    onToggle = actions.onParents,
                    title = stringResource(R.string.parents_row),
                    value = stringResource(R.string.parents_row_value),
                    leading = { RowIcon(R.drawable.ic_book_open) },
                    turns = false,
                )
            }
            Spacer(Modifier.height(16.dp))
            Card {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .remoteFocus(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { asking = true }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_delete), null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        stringResource(R.string.clear_saved),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = Inter,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                }
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.clear_saved)) },
        text = { Text(stringResource(R.string.clear_saved_confirm)) },
        confirmButton = {
            TextButton(onClick = { asking = false; actions.onClearSaved() }) {
                Text(stringResource(R.string.delete_all), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun SectionTitle(text: String, top: Int = 0) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = Inter,
        modifier = Modifier.padding(start = 4.dp, top = top.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) { Column { content() } }
}

@Composable
private fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(start = 56.dp))

@Composable
private fun RowIcon(icon: Int) = Icon(
    painterResource(icon), null,
    tint = MaterialTheme.colorScheme.primary,
    modifier = Modifier.size(24.dp),
)

@Composable
private fun Avatar(picture: ImageBitmap?, size: Int) {
    if (picture != null) Image(picture, null, Modifier.size(size.dp).clip(CircleShape))
    else Box(Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer))
}

/** A row that opens what is under it: icon, title and value, and an arrow that turns. */
@Composable
private fun ExpandRow(
    open: Boolean,
    onToggle: () -> Unit,
    title: String,
    value: String,
    leading: @Composable () -> Unit,
    turns: Boolean = true,
) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    Row(
        Modifier
            .fillMaxWidth()
            .remoteFocus(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontFamily = Inter, color = MaterialTheme.colorScheme.onSurface)
            Text(value, fontSize = 13.sp, fontFamily = Inter, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            painterResource(R.drawable.ic_chevron_down), null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.rotate(if (turns) turn else -90f),
        )
    }
}

@Composable
private fun ProfileOptions(state: SettingsState, actions: SettingsActions) {
    var name by rememberSaveable(state.name) { mutableStateOf(state.name) }
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.clip(CircleShape).clickable(onClick = actions.onPhoto)) { Avatar(state.bigPicture, 84) }
        OutlinedButton(onClick = actions.onPhoto, modifier = Modifier.remoteFocus(CircleShape)) {
            Text(stringResource(R.string.profile_change_photo))
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.profile_name_hint)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { actions.onSaveName(name) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { actions.onSaveName(name) }, modifier = Modifier.remoteFocus(CircleShape)) {
            Text(stringResource(R.string.profile_save))
        }
        Text(state.accountLine, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Inter)
        if (state.canSignIn) OutlinedButton(onClick = actions.onAccount, modifier = Modifier.remoteFocus(CircleShape)) {
            Text(stringResource(if (state.signedIn) R.string.coins_sign_out else R.string.login_google))
        }
    }
}

@Composable
private fun PencilOptions(state: SettingsState, actions: SettingsActions) {
    Column(Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 12.dp)) {
        // The line as thick as the pencil draws it
        Box(
            Modifier
                .fillMaxWidth()
                .height((12f * state.pencilScale(state.pencil)).dp)
                .clip(CircleShape)
                .background(colorResource(R.color.pencil_body)),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp).selectableGroup(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            for (level in 1..state.pencilLevels) {
                val on = level == state.pencil
                Surface(
                    shape = CircleShape,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = if (on) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .size(44.dp)
                        .remoteFocus(CircleShape)
                        .selectable(on, role = Role.RadioButton) { actions.onPencil(level) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            level.toString(),
                            fontWeight = FontWeight.Bold,
                            color = if (on) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
