package com.skd.dictionary.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skd.dictionary.R

/** One story or poem in the list. */
data class TitleItem(
    val title: String,
    /** False while its words aren't in the app yet: it shows "Coming soon" and can't be opened. */
    val ready: Boolean,
    /** Coins it costs to unlock; 0 when it is open. */
    val cost: Int = 0,
    /** A poem given a heart shows it after its name. */
    val liked: Boolean = false,
)

/**
 * The story or poem titles of the Read tab, numbered, in one column on a phone and more on a
 * tablet. A locked title shows its price in coins; a tap on it asks to unlock it.
 */
@Composable
fun TitleList(items: List<TitleItem>, state: LazyGridState, onOpen: (String) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(integerResource(R.integer.read_columns)),
        state = state,
        contentPadding = PaddingValues(bottom = 4.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(items, key = { _, item -> item.title }) { i, item ->
            val locked = item.ready && item.cost > 0
            val shape = RoundedCornerShape(16.dp)
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .padding(3.dp)
                    .heightIn(min = 56.dp)
                    .remoteFocus(shape)
                    .then(if (item.ready) Modifier.clickable(role = Role.Button) { onOpen(item.title) } else Modifier),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val name = if (item.liked) "${item.title}  ♥" else item.title
                    Text(
                        stringResource(R.string.read_numbered, i + 1, name),
                        Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = Inter,
                    )
                    when {
                        !item.ready -> Text(
                            stringResource(R.string.coming_soon),
                            Modifier
                                .padding(start = 8.dp)
                                .background(colorResource(R.color.play_sun), RoundedCornerShape(99.dp))
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                            color = colorResource(R.color.play_on_sun), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        )
                        locked -> Text(
                            pluralStringResource(R.plurals.coin_lock, item.cost, item.cost),
                            Modifier
                                .padding(start = 8.dp)
                                .background(colorResource(R.color.coin_fill), RoundedCornerShape(99.dp))
                                .border(1.5.dp, colorResource(R.color.coin_edge), RoundedCornerShape(99.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            color = colorResource(R.color.coin_text), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        )
                        else -> Icon(
                            painterResource(R.drawable.ic_arrow_forward), null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp).size(20.dp),
                        )
                    }
                }
            }
        }
    }
}
