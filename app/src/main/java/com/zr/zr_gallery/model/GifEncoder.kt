package com.zr.zr_gallery.model

import java.io.OutputStream

/**
 * Writes an animated GIF that loops forever. Each frame gets its own 255
 * colours (median cut) with light dithering, plus one see-through colour.
 */
class GifEncoder(private val out: OutputStream, private val w: Int, private val h: Int) {
    init {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        short(w); short(h)
        out.write(byteArrayOf(0x70, 0, 0))
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 11))
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(3, 1, 0, 0, 0))
    }

    private fun short(v: Int) { out.write(v and 255); out.write((v shr 8) and 255) }

    /** Adds one frame of ARGB [px]. GIF times are in hundredths of a second. */
    fun frame(px: IntArray, durationMs: Int) {
        val palette = palette(px)
        val idx = map(px, palette)
        val cs = ((durationMs + 5) / 10).coerceAtLeast(2)
        // Clear before the next frame (disposal 2); colour 255 is see-through.
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x09))
        short(cs)
        out.write(255); out.write(0)
        out.write(0x2C)
        short(0); short(0); short(w); short(h)
        out.write(0x87)
        for (i in 0 until 256) {
            val c = if (i < palette.size) palette[i] else 0
            out.write((c shr 16) and 255); out.write((c shr 8) and 255); out.write(c and 255)
        }
        lzw(idx)
    }

    fun finish() { out.write(0x3B); out.flush() }

    private class Box(val from: Int, val to: Int, val channel: Int, val range: Int)

    /** Up to 255 colours that cover the picture, by splitting the widest group of colours again and again. */
    private fun palette(px: IntArray): IntArray {
        // Count colours at 5 bits each: plenty for picking, and fast.
        val count = IntArray(32768)
        for (c in px) if (c ushr 24 >= 128) count[((c shr 9) and 0x7C00) or ((c shr 6) and 0x3E0) or ((c shr 3) and 31)]++
        val keys = (0 until 32768).filter { count[it] > 0 }.toTypedArray()
        if (keys.isEmpty()) return intArrayOf(0)
        fun ch(k: Int, c: Int) = (k shr (10 - 5 * c)) and 31
        fun box(from: Int, to: Int): Box {
            var best = 0; var range = -1
            for (c in 0..2) {
                var lo = 31; var hi = 0
                for (i in from until to) { val v = ch(keys[i], c); if (v < lo) lo = v; if (v > hi) hi = v }
                if (hi - lo > range) { range = hi - lo; best = c }
            }
            return Box(from, to, best, range)
        }
        val boxes = arrayListOf(box(0, keys.size))
        while (boxes.size < 255) {
            val b = boxes.filter { it.to - it.from > 1 }.maxByOrNull { b ->
                var n = 0L
                for (i in b.from until b.to) n += count[keys[i]]
                (b.range + 1) * Math.sqrt(n.toDouble())
            } ?: break
            java.util.Arrays.sort(keys, b.from, b.to) { x, y -> ch(x, b.channel) - ch(y, b.channel) }
            var total = 0L
            for (i in b.from until b.to) total += count[keys[i]]
            var acc = 0L
            var cut = b.from + 1
            for (i in b.from until b.to - 1) {
                acc += count[keys[i]]
                cut = i + 1
                if (acc * 2 >= total) break
            }
            boxes.remove(b)
            boxes += box(b.from, cut)
            boxes += box(cut, b.to)
        }
        return IntArray(boxes.size) { k ->
            val b = boxes[k]
            var r = 0L; var g = 0L; var bl = 0L; var n = 0L
            for (i in b.from until b.to) {
                val key = keys[i]; val c = count[key].toLong()
                r += ch(key, 0) * c; g += ch(key, 1) * c; bl += ch(key, 2) * c; n += c
            }
            // 0..31 back to 0..255.
            fun up(v: Long) = (v * 255 / (31 * n)).toInt().coerceIn(0, 255)
            (up(r) shl 16) or (up(g) shl 8) or up(bl)
        }
    }

    private val bayer = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

    private fun map(px: IntArray, pal: IntArray): ByteArray {
        val cache = IntArray(32768) { -1 }
        val out = ByteArray(px.size)
        for (i in px.indices) {
            val c = px[i]
            if (c ushr 24 < 128) { out[i] = 255.toByte(); continue }
            val d = bayer[((i / w) and 3) * 4 + ((i % w) and 3)] - 7
            val r = (((c shr 16) and 255) + d).coerceIn(0, 255)
            val g = (((c shr 8) and 255) + d).coerceIn(0, 255)
            val b = ((c and 255) + d).coerceIn(0, 255)
            val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
            var k = cache[key]
            if (k < 0) {
                var best = Int.MAX_VALUE
                for (j in pal.indices) {
                    val p = pal[j]
                    val dr = r - ((p shr 16) and 255); val dg = g - ((p shr 8) and 255); val db = b - (p and 255)
                    val dist = 2 * dr * dr + 4 * dg * dg + 3 * db * db
                    if (dist < best) { best = dist; k = j }
                }
                cache[key] = k
            }
            out[i] = k.toByte()
        }
        return out
    }

    private fun lzw(data: ByteArray) {
        out.write(8)
        val block = ByteArray(255)
        var used = 0
        var acc = 0; var bits = 0
        fun flushBlock() { if (used > 0) { out.write(used); out.write(block, 0, used); used = 0 } }
        fun emit(code: Int, size: Int) {
            acc = acc or (code shl bits); bits += size
            while (bits >= 8) {
                block[used++] = acc.toByte()
                if (used == 255) flushBlock()
                acc = acc ushr 8; bits -= 8
            }
        }
        val clear = 256; val end = 257
        // Open-addressed table: (prefix, byte) -> code.
        val size = 8192
        val keys = IntArray(size) { -1 }
        val codes = IntArray(size)
        var next = 258; var width = 9
        emit(clear, width)
        var prefix = data[0].toInt() and 255
        for (i in 1 until data.size) {
            val b = data[i].toInt() and 255
            val key = (prefix shl 8) or b
            var slot = (key * 0x9E3779B1.toInt()) ushr 19
            while (keys[slot] != -1 && keys[slot] != key) slot = (slot + 1) and (size - 1)
            if (keys[slot] == key) { prefix = codes[slot]; continue }
            emit(prefix, width)
            if (next < 4096) {
                keys[slot] = key; codes[slot] = next
                if (next == (1 shl width) && width < 12) width++
                next++
            } else {
                emit(clear, width)
                keys.fill(-1); next = 258; width = 9
            }
            prefix = b
        }
        emit(prefix, width)
        emit(end, width)
        if (bits > 0) { block[used++] = acc.toByte(); if (used == 255) flushBlock() }
        flushBlock()
        out.write(0)
    }
}

/** Which frames to show, in order, to play forwards then backwards without a jump. */
fun boomerang(count: Int): List<Int> = if (count < 3) List(count) { it } else (0 until count) + (count - 2 downTo 1)
