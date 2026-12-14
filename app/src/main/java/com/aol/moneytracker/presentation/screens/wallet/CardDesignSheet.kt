package com.aol.moneytracker.presentation.screens.wallet

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aol.moneytracker.R
import com.aol.moneytracker.presentation.components.CardDesigns
import com.aol.moneytracker.presentation.components.FinLogoMapping
import com.aol.moneytracker.presentation.components.SmoothShape
import com.aol.moneytracker.presentation.components.StandardModalBottomSheet
import com.aol.moneytracker.presentation.components.WalletPassRatio
import com.aol.moneytracker.presentation.theme.MoneyTrackerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TileShape = SmoothShape(14.dp)

/** What the form calls the design now chosen. */
@Composable
internal fun cardDesignName(design: String?, providerKey: String): String {
    val art = CardDesigns.all.firstOrNull { CardDesigns.of(it) == design }
    return when {
        design == null -> stringResource(R.string.wallet_design_auto)
        design == CardDesigns.PLAIN -> stringResource(R.string.wallet_design_plain)
        art != null -> art.label
        else -> stringResource(R.string.wallet_design_custom)
    }
}

private class DesignTile(val label: String, val selected: Boolean, val onClick: () -> Unit, val picture: @Composable () -> Unit)

/** Every card a wallet can wear: the institution's own, a flat colour, the pictures, or one's own. */
@Composable
internal fun CardDesignSheet(
    selected: String?,
    providerKey: String,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = MoneyTrackerTheme.colors.isDark
    val gradient = remember(providerKey, isDark) {
        FinLogoMapping.resolveCardGradient(context, providerKey, isDark)
    }
    val defaultArt = remember(providerKey) { CardDesigns.defaultArt(providerKey) }
    val own = remember(selected, providerKey) {
        if (selected != null && selected.startsWith("file:")) {
            CardDesigns.face(context, selected, providerKey)?.image
        } else {
            null
        }
    }

    StandardModalBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.wallet_design_label)
    ) {
        fun choose(design: String?) = dismiss { onSelect(design) }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val design = withContext(Dispatchers.IO) { CardDesigns.import(context, uri) }
                if (design != null) {
                    choose(design)
                } else {
                    Toast.makeText(context, R.string.wallet_design_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }

        val plain: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(gradient)))
        }
        val tiles = buildList {
            add(
                DesignTile(stringResource(R.string.wallet_design_auto), selected == null, { choose(null) }) {
                    if (defaultArt == null) plain() else Picture(defaultArt.res)
                }
            )
            add(
                DesignTile(
                    stringResource(R.string.wallet_design_upload),
                    own != null,
                    { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                ) {
                    if (own != null) {
                        Image(own, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Box(
                            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.AddPhotoAlternate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            )
            add(
                DesignTile(
                    stringResource(R.string.wallet_design_plain),
                    selected == CardDesigns.PLAIN,
                    { choose(CardDesigns.PLAIN) },
                    plain
                )
            )
            CardDesigns.all.forEach { art ->
                val design = CardDesigns.of(art)
                add(DesignTile(art.label, selected == design, { choose(design) }) { Picture(art.res) })
            }
        }

        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { Tile(it, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Loaded off the main thread, as there are many of them. */
@Composable
private fun Picture(res: Int) {
    AsyncImage(
        model = res,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun Tile(tile: DesignTile, modifier: Modifier) {
    Column(
        modifier = modifier
            .semantics { selected = tile.selected }
            .clickable(role = Role.RadioButton, onClick = tile.onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .border(
                    width = 2.dp,
                    color = if (tile.selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.background.copy(alpha = 0f),
                    shape = TileShape
                )
                .padding(3.dp)
                .aspectRatio(WalletPassRatio)
                .clip(TileShape)
        ) { tile.picture() }
        Spacer(Modifier.height(4.dp))
        Text(
            text = tile.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (tile.selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
