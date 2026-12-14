package com.gravol.hermesclone.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * vc152: inline images in the chat transcript. The Hermes desktop/WebUI deliver files
 * with a `MEDIA:/abs/path` line (the same convention ArtifactExtractor already scans
 * for); Hermex renders those lines in-place as images instead of raw text — an INTENDED
 * custom addition (official mobile shows the artifact chip only, verified 2026-12-14).
 *
 * Parsing is character-walked, never regex (vc150 ANR lesson: ICU regex calls per line
 * in the render hot path). Caching is a small insertion-order LRU — chat images are
 * ephemeral, and the cap keeps memory flat across long sessions.
 */
object InlineMedia {

    /** Gateway handle for image fetches — set by AppViewModel.connect(). Null while
     *  disconnected; fetchBitmap then returns null and the card shows "unavailable". */
    @Volatile
    var gateway: com.gravol.hermesclone.net.GatewayClient? = null

    /** vc159: true when the MEDIA path looks like an image we can inline-render.
     *  Anything else renders as a tap-to-download file card. */
    fun isImageExt(path: String): Boolean {
        val i = path.lastIndexOf('.')
        if (i < 0 || i == path.length - 1) return false
        return when (path.substring(i + 1).lowercase()) {
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif" -> true
            else -> false
        }
    }

    /** vc159: raw bytes for a non-image file (no bitmap caching — these are saved as-is). */
    suspend fun fetchBytes(path: String): ByteArray? {
        val g = gateway ?: return null
        return g.mediaBytes(path)
    }

    /** Cache-or-fetch one image. Null on any failure (gateway down, 404, bad bytes). */
    suspend fun fetchBitmap(path: String): android.graphics.Bitmap? {
        peek(path)?.let { return it }
        val g = gateway ?: return null
        val bytes = g.mediaBytes(path) ?: return null
        val bmp = decodeSampled(bytes) ?: return null // null decode -> noise bytes, not ours to show
        put(path, bmp)
        return bmp
    }

    /** Pull the path out of a `MEDIA:<path>` line. Null when it isn't one. */
    fun pathOf(line: String): String? {
        var l = line.trim()
        // tolerate a wrapping tick/quote (mirrors ArtifactExtractor's capture groups)
        while (l.isNotEmpty() && (l[0] == '`' || l[0] == '"' || l[0] == '\'')) l = l.drop(1).trimStart()
        if (!l.startsWith("MEDIA:")) return null
        var i = 5 + 1 // len("MEDIA:")
        // skip wrapping tokenizers sometimes add: space, backtick, quotes
        while (i < l.length && (l[i] == ' ' || l[i] == '\t' || l[i] == '`' || l[i] == '"' || l[i] == '\'')) i++
        val start = i
        while (i < l.length && !l[i].isWhitespace() && l[i] != '`' && l[i] != '"' && l[i] != '\'') i++
        var end = i
        // strip sentence punctuation after the token ("...see MEDIA:/a/b.jpg.")
        while (end > start && (l[end - 1] == '.' || l[end - 1] == ',' || l[end - 1] == ';' ||
                l[end - 1] == ':' || l[end - 1] == '!' || l[end - 1] == '?')) end--
        if (end <= start) return null
        val path = l.substring(start, end)
        // must look like a path — stops prose like "MEDIA:some idea" becoming a fetch
        return if (path[0] == '/' || path[0] == '~' || path[0] == '.') path else null
    }

    private const val MAX_CACHED = 40
    private val order = ArrayDeque<String>()
    private val cache = HashMap<String, Bitmap>()

    @Synchronized
    fun peek(path: String): Bitmap? = cache[path]

    @Synchronized
    fun put(path: String, bmp: Bitmap) {
        cache[path] = bmp
        order.addLast(path)
        while (order.size > MAX_CACHED) {
            val old = order.removeFirst()
            if (old != path) cache.remove(old) // never evict the one we just added
        }
    }

    /** Decode gateway bytes with a size cap — a 50MP photo must not OOM the transcript. */
    fun decodeSampled(bytes: ByteArray, maxDim: Int = 1600): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) sample *= 2
        if (sample > 1) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        } else {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }.getOrNull()
}