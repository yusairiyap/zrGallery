package com.zr.zr_gallery.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.Library
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.ui.theme.LocalDark

private val nameShadow = Shadow(Color(0xB3000000), Offset(0f, 1f), 6f)

/** The items of an album, worked out again only when something they depend on changes. */
@Composable
fun rememberItems(source: AlbumSource, lib: Library, includeHidden: Boolean = false): List<MediaItem> {
    val s = app.settings
    // Smart albums also change while the phone looks through new photos.
    val index = if (source.isSmart) rememberSmart() else null
    val custom = source.customId?.let { s.customAlbum(it)?.assetIds }
    return remember(source.id, lib, s.hiddenAssets, s.itemSort, s.favorites, s.hiddenAlbums, s.listHiddenAlbums, s.collageFolderId, s.snapFolderId, custom, includeHidden, index, s.notIn) {
        source.items(lib, s, includeHidden)
    }
}

/** A big rounded album card: its background or newest photo, with the name and count on a soft fade. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumCard(
    source: AlbumSource,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    lifted: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    /**
     * Gestures that must see touches before the click does, like a drag
     * handle. Put here, not in [modifier]: the click would otherwise take the
     * hold first and the drag would never start.
     */
    handle: Modifier = Modifier,
    /** In the vault: hidden items count as the album's, and no count is shown. */
    inVault: Boolean = false,
) {
    val lib = rememberLibrary()
    val settings = app.settings
    val items = rememberItems(source, lib, includeHidden = inVault)
    val background = settings.backgroundFor(source.id)
    val dark = LocalDark.current
    val accent = MaterialTheme.colorScheme.primary
    val border by animateColorAsState(if (selected) accent else Color.Transparent, label = "b")
    // Follows the corner roundness setting; the default (12) gives 24dp cards.
    // 0 gives fully square cards.
    val r = (settings.tileRadius * 2).coerceAtMost(44)
    val shape = RoundedCornerShape(r.dp)
    val outer = RoundedCornerShape((if (r == 0) 0 else r + 2).dp)
    // The card is clipped to its rounded shape; its stickers sit on top in an
    // unclipped layer so they can hang over the edge.
    Box(modifier) {
    Box(
        Modifier.fillMaxSize()
            .shadow(if (lifted) 18.dp else 8.dp, outer, ambientColor = Color.Black.copy(alpha = if (dark) 0.35f else 0.12f), spotColor = Color.Black.copy(alpha = if (dark) 0.35f else 0.12f))
            .border(2.5.dp, border, outer)
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .then(handle),
    ) {
        val first = items.firstOrNull()
        when {
            background != null -> FolderBackground(background, Modifier.fillMaxSize(), animate = false, scrim = false)
            first != null -> ThumbImage(first, 384, Modifier.fillMaxSize())
            !lib.loaded -> Shimmer(Modifier.fillMaxSize())
            else -> Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(accent.copy(alpha = 0.5f), MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f))),
                ),
                contentAlignment = Alignment.Center,
            ) { Icon(source.icon, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(42.dp)) }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(96.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val long = source.name.length > 16
            Text(
                source.name,
                maxLines = if (long) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = androidx.compose.material3.LocalTextStyle.current.copy(color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (long) 13.5.sp else 15.sp, lineHeight = 17.sp, shadow = nameShadow),
            )
            if (!inVault) Text(
                if (lib.loaded) "${items.size}" else "",
                style = androidx.compose.material3.LocalTextStyle.current.copy(color = Color(0xD9FFFFFF), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, shadow = nameShadow),
            )
        }
        if (background != null) {
            Icon(Icons.Rounded.Wallpaper, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(18.dp))
        }
        if (settings.isPinned(source.id)) {
            Box(Modifier.align(Alignment.TopStart).padding(10.dp).clip(CircleShape).background(Color(0x73000000)).padding(6.dp)) {
                Icon(Icons.Rounded.PushPin, null, tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
    }
    com.zr.zr_gallery.ui.sticker.StickerLayer("card:${source.id}", Modifier.matchParentSize(), "${source.name} card")
    }
}
