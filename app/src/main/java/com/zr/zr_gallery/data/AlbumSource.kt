package com.zr.zr_gallery.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.PanoramaHorizontal
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoCameraBack
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import com.zr.zr_gallery.model.CustomAlbum
import java.util.Calendar

/**
 * Anything shown as an album: a phone folder, a smart album or an album
 * made in zrGallery. Every one is a filter over the in-memory [Library].
 */
@Immutable
data class AlbumSource(
    val id: String,
    val name: String,
    val icon: ImageVector,
    val isSmart: Boolean = false,
    /** Set for albums made in zrGallery. */
    val customId: String? = null,
    /** Section on the Smart tab: library, moments, made or kinds. */
    val group: String = "",
    /** True when the items keep their own order (custom albums). */
    val keepsOrder: Boolean = false,
    private val pick: (Library, AppSettings) -> List<MediaItem>,
) {
    val isCustom: Boolean get() = customId != null
    val isFolder: Boolean get() = !isSmart && customId == null

    /**
     * The items, in the order Settings picks (custom albums keep theirs).
     * Hidden items are left out unless [includeHidden].
     */
    fun items(lib: Library, settings: AppSettings, includeHidden: Boolean = false): List<MediaItem> {
        var list = pick(lib, settings)
        if (!includeHidden && id != "smart:hidden") {
            val hidden = settings.hiddenAssets
            if (hidden.isNotEmpty()) list = list.filterNot { it.key in hidden }
        }
        return if (keepsOrder || settings.itemSort == "newest") list else sortItems(list, settings.itemSort)
    }

    override fun equals(other: Any?) = other is AlbumSource && other.id == id && other.name == name
    override fun hashCode() = id.hashCode() * 31 + name.hashCode()

    companion object {
        fun folder(f: Folder) = AlbumSource(
            id = f.id,
            name = f.name,
            icon = Icons.Rounded.Folder,
            pick = { lib, _ -> lib.foldersById[f.id]?.items ?: emptyList() },
        )

        fun custom(album: CustomAlbum) = AlbumSource(
            id = album.sourceId,
            name = album.name,
            icon = Icons.Rounded.PhotoAlbum,
            customId = album.id,
            keepsOrder = true,
            pick = { lib, s ->
                val ids = s.customAlbum(album.id)?.assetIds ?: album.assetIds
                ids.mapNotNull { lib.item(it) }
            },
        )

        /**
         * Items for smart albums: anything in a vault folder or in a folder
         * hidden from the album list is left out, so a hidden album never
         * shows up again inside Videos, Recent and the rest.
         */
        private fun visible(lib: Library, s: AppSettings): List<MediaItem> {
            val vault = s.hiddenAlbums
            val listHidden = s.listHiddenAlbums
            if (vault.isEmpty() && listHidden.isEmpty()) return lib.all
            return lib.all.filterNot { it.bucketId in vault || it.bucketId in listHidden }
        }

        private fun smart(
            id: String,
            name: String,
            icon: ImageVector,
            group: String,
            test: (MediaItem) -> Boolean,
        ) = AlbumSource(
            id = id, name = name, icon = icon, isSmart = true, group = group,
            pick = { lib, s -> visible(lib, s).filter(test) },
        )

        fun recent() = smart("smart:recent", "Recent", Icons.Rounded.Schedule, "library") { true }
        fun photos() = smart("smart:photos", "Photos", Icons.Rounded.Photo, "library") { !it.isVideo }
        fun videos() = smart("smart:videos", "Videos", Icons.Rounded.Movie, "library") { it.isVideo }

        fun favorites() = AlbumSource(
            id = "smart:favorites", name = "Favorites", icon = Icons.Rounded.Favorite,
            isSmart = true, group = "library",
            pick = { lib, s -> visible(lib, s).filter { it.key in s.favorites } },
        )

        fun onThisDay(now: Calendar = Calendar.getInstance()) = AlbumSource(
            id = "smart:onthisday", name = "On this day", icon = Icons.Rounded.History,
            isSmart = true, group = "moments",
            pick = { lib, s ->
                val ranges = onThisDayRanges(now)
                visible(lib, s).filter { item ->
                    item.takenMs > 0 && ranges.any { item.takenMs >= it.first && item.takenMs < it.last }
                }
            },
        )

        /**
         * Start and end (ms) of today's calendar day in each of the past 25
         * years, skipping 29 February in years without one.
         */
        fun onThisDayRanges(now: Calendar): List<LongRange> {
            val month = now.get(Calendar.MONTH)
            val day = now.get(Calendar.DAY_OF_MONTH)
            val year = now.get(Calendar.YEAR)
            val out = mutableListOf<LongRange>()
            for (back in 1..25) {
                val start = (now.clone() as Calendar).apply {
                    clear()
                    set(year - back, month, 1, 0, 0, 0)
                }
                if (day > start.getActualMaximum(Calendar.DAY_OF_MONTH)) continue
                start.set(Calendar.DAY_OF_MONTH, day)
                val end = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
                out += start.timeInMillis..end.timeInMillis
            }
            return out
        }

        private fun ownFolder(id: String, name: String, icon: ImageVector, folderId: (AppSettings) -> String?) =
            AlbumSource(
                id = id, name = name, icon = icon, isSmart = true, group = "made",
                pick = { lib, s -> folderId(s)?.let { lib.foldersById[it]?.items } ?: emptyList() },
            )

        fun collages() = ownFolder("smart:collages", "Collages", Icons.Rounded.Dashboard) { it.collageFolderId }
        fun snaps() = ownFolder("smart:snaps", "Video snaps", Icons.Rounded.PhotoCamera) { it.snapFolderId }

        fun screenshots() = smart("smart:screenshots", "Screenshots", Icons.Rounded.Screenshot, "kinds") {
            it.bucketName.contains("screenshot", ignoreCase = true)
        }

        fun camera() = smart("smart:camera", "Camera", Icons.Rounded.PhotoCameraBack, "kinds") {
            it.bucketName == "Camera"
        }

        fun downloads() = smart("smart:downloads", "Downloads", Icons.Rounded.Download, "kinds") {
            it.bucketName == "Download" || it.bucketName == "Downloads"
        }

        fun panoramas() = smart("smart:panoramas", "Panoramas", Icons.Rounded.PanoramaHorizontal, "kinds") {
            !it.isVideo && it.height > 0 && it.width >= it.height * 2
        }

        fun gifs() = smart("smart:gifs", "GIFs", Icons.Rounded.GifBox, "kinds") { it.isGif }

        fun longVideos() = smart("smart:long", "Long videos", Icons.Rounded.MovieFilter, "kinds") {
            it.isVideo && it.durationMs >= 60_000
        }

        fun bigFiles() = smart("smart:big", "Large files", Icons.Rounded.SdStorage, "kinds") {
            it.size >= 52_428_800
        }

        /** Items the user hid; shown only inside the vault. */
        fun hiddenItems() = AlbumSource(
            id = "smart:hidden", name = "Hidden items", icon = Icons.Rounded.Lock, isSmart = true,
            pick = { lib, s -> lib.all.filter { it.key in s.hiddenAssets } },
        )

        /** Every smart album, in the Smart tab's order. */
        fun allSmart(): List<AlbumSource> = listOf(
            recent(), photos(), videos(), favorites(),
            onThisDay(),
            collages(), snaps(),
            screenshots(), camera(), downloads(), panoramas(), gifs(), longVideos(), bigFiles(),
        )
    }
}
