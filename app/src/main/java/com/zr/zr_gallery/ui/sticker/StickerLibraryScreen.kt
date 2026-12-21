package com.zr.zr_gallery.ui.sticker

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.ui.common.GlassScreen
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.statusTop
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.LocalDark
import kotlinx.coroutines.launch

private val nameShadow = Shadow(Color(0xB3000000), Offset(0f, 1f), 6f)

/** The "Stickers" card under "Made in zrGallery": a few of your stickers on a soft backdrop. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickersCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val store = app.stickers
    val accent = MaterialTheme.colorScheme.primary
    val dark = LocalDark.current
    Box(
        modifier
            .shadow(8.dp, RoundedCornerShape(26.dp), ambientColor = Color.Black.copy(alpha = if (dark) 0.35f else 0.12f), spotColor = Color.Black.copy(alpha = if (dark) 0.35f else 0.12f))
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.55f), MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))))
            .combinedClickable(onClick = onClick),
    ) {
        val shown = store.library.take(4)
        if (shown.isEmpty()) {
            Icon(Icons.Rounded.EmojiEmotions, null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.align(Alignment.Center).size(42.dp))
        } else {
            Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 56.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (row in shown.chunked(2)) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (s in row) StickerThumb(s.id, Modifier.weight(1f).fillMaxSize(), checker = false)
                        if (row.size == 1 && shown.size > 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(96.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))))
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Stickers",
                style = androidx.compose.material3.LocalTextStyle.current.copy(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, shadow = nameShadow),
            )
            Text(
                "${store.library.size}",
                style = androidx.compose.material3.LocalTextStyle.current.copy(color = Color(0xD9FFFFFF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, shadow = nameShadow),
            )
        }
    }
}

/**
 * Every sticker you made: tap one to edit, rename or delete it, make new
 * ones, or send them to WhatsApp as a sticker pack.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerLibraryScreen() {
    val store = app.stickers
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val top = statusTop()
    GlassScreen(
        bars = {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = top + 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { nav.pop() })
                Spacer(Modifier.width(12.dp))
                Text("Stickers", color = Ink.onGlass, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                GlassIconButton(Icons.Rounded.Share, "Add to WhatsApp", { scope.launch { addStickersToWhatsApp(ctx, overlays) } })
                Spacer(Modifier.width(8.dp))
                GlassIconButton(Icons.Rounded.GifBox, "Make an animated sticker or GIF", { pickToAnimate(nav, scope) })
                Spacer(Modifier.width(8.dp))
                GlassIconButton(Icons.Rounded.Add, "Make a sticker", { makeSticker(nav, scope) })
            }
        },
    ) {
        if (store.library.isEmpty()) {
            Glass(Modifier.align(Alignment.Center).padding(24.dp), RoundedCornerShape(28.dp)) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.EmojiEmotions, null, tint = Ink.accent, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No stickers yet", color = Ink.onGlass, fontWeight = FontWeight.Bold)
                    Text("Cut the subject out of any photo, then stick it anywhere.", color = Ink.muted, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { makeSticker(nav, scope) }) { Text("Make a sticker") }
                }
            }
            return@GlassScreen
        }
        LazyVerticalGrid(
            GridCells.Adaptive(116.dp),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = top + 72.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "${store.library.size} sticker${if (store.library.size == 1) "" else "s"} · tap one to edit it",
                    color = Ink.muted, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
            }
            items(store.library, key = { it.id }) { s ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Glass(Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(20.dp)) {
                        StickerThumb(
                            s.id,
                            Modifier.fillMaxSize().combinedClickable(
                                onClick = { stickerActions(s.id, overlays, nav, scope) },
                                onLongClick = { if (s.animated) stickerActions(s.id, overlays, nav, scope) else editSticker(nav, s.id) },
                            ),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(s.name, color = Ink.onGlass, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
