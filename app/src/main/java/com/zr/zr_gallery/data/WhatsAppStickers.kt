package com.zr.zr_gallery.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min

/**
 * Sends stickers to WhatsApp as sticker packs, the way WhatsApp lets other
 * apps add packs: each sticker as a 512 x 512 WebP under 100 KB (500 KB
 * when animated), a 96 x 96 tray icon, served by [WhatsAppStickerProvider].
 * Still and animated stickers can't share a pack, so there are two. Each
 * of them needs the person to
 * confirm in WhatsApp before it adds the pack.
 */
object WhatsAppStickers {
    class Pack(val id: String, val name: String, val animated: Boolean)

    val still = Pack("zrgallery_stickers", "zrGallery stickers", false)
    val moving = Pack("zrgallery_animated", "zrGallery animated", true)
    val packs = listOf(still, moving)
    fun pack(animated: Boolean) = if (animated) moving else still

    const val PUBLISHER = "zrGallery"
    const val MIN = 3
    const val MAX = 30

    fun authority(context: Context) = "${context.packageName}.stickercontentprovider"
    fun dir(context: Context, pack: Pack) = File(context.filesDir, "whatsapp/${pack.id}")

    /** WhatsApp or WhatsApp Business, whichever is on the phone. */
    fun installedPackage(context: Context): String? = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull {
        try { context.packageManager.getPackageInfo(it, 0); true } catch (_: Exception) { false }
    }

    /** Writes the pack for [ids] (newest first, at most [MAX]). Returns how many stickers it holds. */
    suspend fun prepare(context: Context, store: StickerStore, pack: Pack, ids: List<String>): Int = withContext(Dispatchers.IO) {
        val chosen = ids.take(MAX)
        val d = dir(context, pack)
        d.deleteRecursively()
        d.mkdirs()
        val names = JSONArray()
        var tray: Bitmap? = null
        for (id in chosen) {
            val src = BitmapFactory.decodeFile(store.file(id).path) ?: continue
            if (pack.animated) {
                // Already the right size and weight: made that way.
                val f = store.animatedFile(id)
                if (!f.exists()) { src.recycle(); continue }
                f.copyTo(File(d, "$id.webp"), overwrite = true)
            } else {
                val square = fit(src, 512, 16)
                File(d, "$id.webp").writeBytes(webpUnder(square, 100 * 1024))
                square.recycle()
            }
            if (tray == null) tray = fit(src, 96, 4)
            names.put("$id.webp")
            src.recycle()
        }
        tray?.let { t ->
            File(d, "tray.png").outputStream().use { t.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val meta = JSONObject()
            .put("stickers", names)
            // WhatsApp only fetches the pictures again when this changes.
            .put("version", System.currentTimeMillis().toString())
        File(d, "pack.json").writeText(meta.toString())
        names.length()
    }

    fun addIntent(context: Context, whatsappPackage: String, pack: Pack): Intent =
        Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
            .setPackage(whatsappPackage)
            .putExtra("sticker_pack_id", pack.id)
            .putExtra("sticker_pack_authority", authority(context))
            .putExtra("sticker_pack_name", pack.name)

    /** [src] centred in a transparent [size] square with [margin] pixels around it. */
    private fun fit(src: Bitmap, size: Int, margin: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val inner = (size - margin * 2).toFloat()
        val k = min(inner / src.width, inner / src.height)
        val w = src.width * k
        val h = src.height * k
        Canvas(out).drawBitmap(src, null, RectF((size - w) / 2f, (size - h) / 2f, (size + w) / 2f, (size + h) / 2f), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    @Suppress("DEPRECATION")
    private fun webpUnder(b: Bitmap, limit: Int): ByteArray {
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        var q = 92
        while (true) {
            val out = ByteArrayOutputStream()
            b.compress(format, q, out)
            if (out.size() <= limit || q <= 30) return out.toByteArray()
            q -= 8
        }
    }
}

/**
 * The content provider WhatsApp reads a sticker pack from. Only WhatsApp
 * can read it (it holds the com.whatsapp.sticker.READ permission).
 */
class WhatsAppStickerProvider : ContentProvider() {
    private lateinit var matcher: UriMatcher

    override fun onCreate(): Boolean {
        val authority = WhatsAppStickers.authority(context!!)
        matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(authority, "metadata", METADATA)
            addURI(authority, "metadata/*", METADATA_ONE)
            addURI(authority, "stickers/*", STICKERS)
            addURI(authority, "stickers_asset/*/*", ASSET)
        }
        return true
    }

    private fun read(pack: WhatsAppStickers.Pack): JSONObject? = try {
        JSONObject(File(WhatsAppStickers.dir(context!!, pack), "pack.json").readText())
    } catch (_: Exception) {
        null
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        return when (matcher.match(uri)) {
            METADATA, METADATA_ONE -> {
                val c = MatrixCursor(arrayOf(
                    "sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
                    "android_play_store_link", "ios_app_download_link", "sticker_pack_publisher_email",
                    "sticker_pack_publisher_website", "sticker_pack_privacy_policy_website",
                    "sticker_pack_license_agreement_website", "image_data_version",
                    "whatsapp_will_not_cache_stickers", "animated_sticker_pack",
                ))
                for (pack in WhatsAppStickers.packs) {
                    if (matcher.match(uri) == METADATA_ONE && uri.lastPathSegment != pack.id) continue
                    val p = read(pack) ?: continue
                    c.addRow(arrayOf<Any>(
                        pack.id, pack.name, WhatsAppStickers.PUBLISHER, "tray.png",
                        "", "", "", "", "", "", p.optString("version", "1"), 0, if (pack.animated) 1 else 0,
                    ))
                }
                c
            }
            STICKERS -> {
                val c = MatrixCursor(arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text"))
                val p = WhatsAppStickers.packs.firstOrNull { it.id == uri.lastPathSegment }?.let { read(it) }
                if (p != null) {
                    val names = p.optJSONArray("stickers") ?: JSONArray()
                    for (i in 0 until names.length()) c.addRow(arrayOf<Any>(names.getString(i), "✨", "zrGallery sticker"))
                }
                c
            }
            else -> null
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != ASSET) return null
        val segs = uri.pathSegments
        if (segs.size != 3) return null
        val pack = WhatsAppStickers.packs.firstOrNull { it.id == segs[1] } ?: return null
        val name = segs[2]
        // Only plain file names of this pack, nothing outside its folder.
        if (name.contains('/') || name.contains("..")) return null
        val f = File(WhatsAppStickers.dir(context!!, pack), name)
        if (!f.exists()) return null
        return AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun getType(uri: Uri): String? {
        val a = WhatsAppStickers.authority(context!!)
        return when (matcher.match(uri)) {
            METADATA -> "vnd.android.cursor.dir/vnd.$a.metadata"
            METADATA_ONE -> "vnd.android.cursor.item/vnd.$a.metadata"
            STICKERS -> "vnd.android.cursor.dir/vnd.$a.stickers"
            ASSET -> if (uri.lastPathSegment?.endsWith(".png") == true) "image/png" else "image/webp"
            else -> null
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()

    private companion object {
        const val METADATA = 1
        const val METADATA_ONE = 2
        const val STICKERS = 3
        const val ASSET = 4
    }
}
