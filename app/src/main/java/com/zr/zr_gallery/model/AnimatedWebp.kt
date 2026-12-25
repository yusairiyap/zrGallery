package com.zr.zr_gallery.model

import java.io.ByteArrayOutputStream

/**
 * Joins single WebP pictures into one animated WebP. Android can write a
 * still WebP but not an animated one, so this builds the file around the
 * stills Android made: a header, an "endless loop" note, then each picture
 * as one full-size frame.
 *
 * File layout: https://developers.google.com/speed/webp/docs/riff_container
 */
object AnimatedWebp {
    class Frame(val webp: ByteArray, val durationMs: Int)

    private class Chunk(val id: String, val data: ByteArray)

    fun join(width: Int, height: Int, frames: List<Frame>): ByteArray {
        require(frames.isNotEmpty()) { "No frames" }
        val body = ByteArrayOutputStream()
        body.write("WEBP".toByteArray(Charsets.US_ASCII))
        // VP8X: animation and see-through flags, then the canvas size less one.
        val head = ByteArray(10)
        head[0] = 0x12
        put24(head, 4, width - 1)
        put24(head, 7, height - 1)
        body.chunk("VP8X", head)
        // ANIM: clear background, loop count 0 (forever).
        body.chunk("ANIM", ByteArray(6))
        for (f in frames) {
            val pic = pictureChunks(f.webp)
            val data = ByteArrayOutputStream()
            val fh = ByteArray(16)
            put24(fh, 6, width - 1)
            put24(fh, 9, height - 1)
            put24(fh, 12, f.durationMs.coerceIn(8, 0xFFFFFF))
            // Replace the last frame instead of drawing over it, so see-through parts stay clear.
            fh[15] = 0x02
            data.write(fh)
            for (c in pic) data.chunk(c.id, c.data)
            body.chunk("ANMF", data.toByteArray())
        }
        val b = body.toByteArray()
        val out = ByteArrayOutputStream(b.size + 8)
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        out.write(le32(b.size))
        out.write(b)
        return out.toByteArray()
    }

    /** The picture data of a still WebP: its alpha (if separate) and its image. */
    private fun pictureChunks(webp: ByteArray): List<Chunk> {
        require(webp.size > 20 && String(webp, 0, 4, Charsets.US_ASCII) == "RIFF" && String(webp, 8, 4, Charsets.US_ASCII) == "WEBP") { "Not a WebP" }
        val out = ArrayList<Chunk>()
        var i = 12
        while (i + 8 <= webp.size) {
            val id = String(webp, i, 4, Charsets.US_ASCII)
            val n = (webp[i + 4].toInt() and 255) or ((webp[i + 5].toInt() and 255) shl 8) or
                ((webp[i + 6].toInt() and 255) shl 16) or ((webp[i + 7].toInt() and 255) shl 24)
            require(n >= 0 && i + 8 + n <= webp.size) { "Damaged WebP" }
            if (id == "ALPH" || id == "VP8 " || id == "VP8L") out += Chunk(id, webp.copyOfRange(i + 8, i + 8 + n))
            i += 8 + n + (n and 1)
        }
        require(out.any { it.id != "ALPH" }) { "No picture in WebP" }
        return out
    }

    private fun ByteArrayOutputStream.chunk(id: String, data: ByteArray) {
        write(id.toByteArray(Charsets.US_ASCII))
        write(le32(data.size))
        write(data)
        if (data.size % 2 == 1) write(0)
    }

    private fun le32(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
    private fun put24(b: ByteArray, at: Int, v: Int) {
        b[at] = v.toByte(); b[at + 1] = (v shr 8).toByte(); b[at + 2] = (v shr 16).toByte()
    }
}
