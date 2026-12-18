package ca.danielpower.jstudy.ui

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.ChapterArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The art the app ships (#2187): chapter thumbnails and story covers, by their asset path ([ca.danielpower.jstudy.core.ChapterArt]).
 * A path with no file is never an error: [has] says so before anything is drawn, and its slot isn't drawn at all.
 */
interface ArtSource {
    fun has(path: String): Boolean

    /** The image at [path], decoded no larger than about [widthPx] wide, or null. Called off the main thread. */
    fun load(path: String, widthPx: Int): ImageBitmap?
}

/** No art at all: the default outside the app. */
object NoArt : ArtSource {
    override fun has(path: String) = false
    override fun load(path: String, widthPx: Int): ImageBitmap? = null
}

/**
 * The app's own art, in its assets. Each folder is listed once, so asking after a missing file costs nothing after
 * the first ([warm] lists them off the main thread at launch); each image is decoded at the size drawn
 * ([BitmapFactory.Options.inSampleSize]), so a 48 dp row never holds a 480 px bitmap, and up to [CACHE_BYTES] of them
 * are kept for scrolling back.
 */
class AssetArt(private val assets: AssetManager) : ArtSource {
    private val listed = HashMap<String, Set<String>>()
    private val decoded = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        // RGB_565, two bytes a pixel.
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 2
    }

    override fun has(path: String) = path.substringAfterLast('/') in listing(path.substringBeforeLast('/', ""))

    private fun listing(dir: String): Set<String> = synchronized(listed) {
        listed.getOrPut(dir) { runCatching { assets.list(dir)?.toSet() }.getOrNull().orEmpty() }
    }

    /** Lists the art's folders, so the first screen's [has] reads a set rather than the APK. */
    fun warm() {
        // A chapter's file is in its story's folder (art/chapter/arrival/narita.webp), so those are listed too.
        for (dir in listOf(ChapterArt.CHAPTER_DIR, ChapterArt.STORY_DIR)) {
            for (sub in listing(dir)) if ('.' !in sub) listing("$dir/$sub")
        }
    }

    override fun load(path: String, widthPx: Int): ImageBitmap? {
        if (!has(path)) return null
        val key = "$path@${sampleFor(path, widthPx)}"
        decoded.get(key)?.let { return it }
        return runCatching {
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleFor(path, widthPx)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            assets.open(path).use { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
        }.getOrNull()?.also { decoded.put(key, it) }
    }

    private val widths = HashMap<String, Int>()

    /** The largest power of two that still leaves the image at least [widthPx] wide. */
    private fun sampleFor(path: String, widthPx: Int): Int {
        val full = synchronized(widths) {
            widths.getOrPut(path) {
                runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
                    bounds.outWidth
                }.getOrDefault(0)
            }
        }
        var sample = 1
        while (full / (sample * 2) >= widthPx && widthPx > 0) sample *= 2
        return sample
    }

    private companion object {
        /** About a dozen of the Read tab's covers at full width; rows' tiles are far smaller. */
        const val CACHE_BYTES = 8 * 1024 * 1024
    }
}

/** The art the screens draw from: the app's assets in the app, a test's own in tests. */
val LocalArt = staticCompositionLocalOf<ArtSource> { NoArt }

/** Whether pictures show at all: at text size 1.3 and up the description takes their place (docs/art, principle 2). */
@Composable
internal fun artShown(): Boolean = !largeText()

/** The image card, for tests: drawn only for a shipped file (or a locked chapter's blank tile). */
internal const val ART_TILE = "art-tile"

/** 90% brightness in the dark theme, so a paper-white picture doesn't dazzle at night (style guide, "Themes"). */
private val DIMMED = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(0.9f, 0.9f, 0.9f, 1f) })

/**
 * Whether [path]'s picture is drawn: at text size 1.0, with its file in the app. The art ships in the APK, so this is
 * known on the first frame and never changes while the app runs; a slot without a file is left out, not kept empty
 * (#2187, docs/art "In the app"), and nothing moves.
 */
@Composable
internal fun artShipped(path: String?): Boolean {
    val art = LocalArt.current
    return artShown() && path != null && remember(path, art) { art.has(path) }
}

/**
 * One image card, [width] × [height], cropped from the middle of the picture to fit (a square tile, a 2:1 banner).
 * With no file it draws nothing and takes no space ([artShipped]); with one, its space is kept while the picture
 * decodes, so the picture arriving moves nothing. A [blank] one is a locked chapter's, a plain sand tile in place
 * of a picture that would give it away. Decorative: TalkBack skips it, as the description beside it is read as text.
 */
@Composable
internal fun ArtTile(path: String?, width: Dp, height: Dp, modifier: Modifier = Modifier, blank: Boolean = false) {
    val art = LocalArt.current
    val px = with(LocalDensity.current) { width.roundToPx() }
    // A missing file is found from its folder's listing, read once, so it starts no work at all.
    val shipped = !blank && path != null && remember(path, art) { art.has(path) }
    if (!shipped && !blank) return
    // Whether the decode has finished, and what it gave.
    val (done, image) = if (!shipped) true to null else produceState<Pair<Boolean, ImageBitmap?>>(false to null, path, px, art) {
        val loaded = withContext(Dispatchers.IO) { art.load(path!!, px) }
        // Set on the main thread: the effect's own context isn't always it (under the tests' clock it resumed on the
        // IO worker, and Compose applied the state there, #1377).
        withContext(Dispatchers.Main) { value = true to loaded }
    }.value
    // A file that won't decode is treated as missing, not left as a hole.
    if (done && image == null && !blank) return
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Box(
        modifier
            .size(width, height)
            .testTag(ART_TILE)
            .clearAndSetSemantics {}
            .let { m ->
                when {
                    blank -> m.clip(WashiShape).background(MaterialTheme.colorScheme.surfaceVariant, WashiShape)
                    image != null && dark -> m.border(1.dp, MaterialTheme.colorScheme.outlineVariant, WashiShape).clip(WashiShape)
                    else -> m.clip(WashiShape)
                }
            },
    ) {
        if (image != null) {
            Image(
                image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = if (dark) DIMMED else null,
                modifier = Modifier.size(width, height),
            )
        }
    }
}
