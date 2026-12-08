package io.github.mzainkh.alfaaz.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.CancellationSignal
import android.os.OperationCanceledException
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.palette.graphics.Palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.buffer
import okio.source
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.atomic.AtomicReference

private const val PHONE_PX = 512
private const val BACKDROP_PX = 32
private const val BLUR_RADIUS = 2
private const val MAX_BYTES = 8L * 1024 * 1024
private const val CONTENT_TIMEOUT_MS = 10_000L

/** Pictures with more pixels than this are not decoded. */
private const val MAX_SOURCE_PIXELS = 100_000_000L
private const val MAX_DECODED_PIXELS = 4_000_000L

/**
 * One track's album art, prepared once. Compared by identity, so screens that see the same object
 * never redraw or resend it.
 */
class Artwork(
    val trackKey: String,
    /** At most [PHONE_PX] on its longest side. */
    val image: Bitmap,
    /** A tiny blurred copy; drawn enlarged with smoothing it gives a soft background. */
    val backdrop: Bitmap,
    /** The art's most vivid colour, or its main one; the screen builds its colours from it. */
    val seed: Int?,
)

/** Turns the player's art into an [Artwork]. Runs off the main thread. */
class ArtworkProcessor(
    private val context: Context,
    http: OkHttpClient,
    private val artHttp: OkHttpClient = artworkClient(http),
) {
    private val access = ArtAccess(context)

    suspend fun process(request: ArtRequest<ArtSource<Bitmap>>): Artwork? = withContext(Dispatchers.Default) {
        val source = when (val from = request.source) {
            is ArtSource.Image -> from.image.software()
            is ArtSource.Link -> download(request.player, from.uri)?.let(::decode)
        } ?: return@withContext null
        val image = scaled(source, PHONE_PX, Bitmap.Config.ARGB_8888).apply { prepareToDraw() }
        Artwork(
            trackKey = request.trackKey,
            image = image,
            backdrop = blurred(image),
            seed = Palette.from(image).generate().let { it.vibrantSwatch ?: it.dominantSwatch }?.rgb,
        )
    }

    private suspend fun download(player: String, link: String): ByteArray? {
        val uri = try {
            link.toUri()
        } catch (e: RuntimeException) {
            return null
        }
        return when (uri.scheme?.lowercase()) {
            "https" -> {
                if (!access.mayDownload(player)) return null
                val call = try {
                    artHttp.newCall(Request.Builder().url(link).build())
                } catch (e: IllegalArgumentException) {
                    return null
                }
                call.readCapped(MAX_BYTES)
            }
            else -> open(player, uri)
        }
    }

    /**
     * A player's own provider may never answer, so the read is given [CONTENT_TIMEOUT_MS]. On timeout or
     * cancellation the open is cancelled and the stream closed, which frees the blocked thread.
     */
    private suspend fun open(player: String, uri: Uri): ByteArray? {
        if (!access.mayOpen(player, uri)) return null
        val signal = CancellationSignal()
        val stream = AtomicReference<InputStream?>()
        return withTimeoutOrNull(CONTENT_TIMEOUT_MS) {
            coroutineScope {
                val read = async(Dispatchers.IO) { read(uri, signal, stream) }
                try {
                    read.await()
                } catch (e: CancellationException) {
                    signal.cancel()
                    runCatching { stream.get()?.close() }
                    throw e
                }
            }
        }
    }

    private fun read(uri: Uri, signal: CancellationSignal, stream: AtomicReference<InputStream?>): ByteArray? = try {
        context.contentResolver.openAssetFileDescriptor(uri, "r", signal)?.createInputStream()?.use { input ->
            stream.set(input)
            // Cancelled before the stream could be closed from outside.
            if (signal.isCanceled) null else input.source().buffer().capped(MAX_BYTES)
        }
    } catch (e: OperationCanceledException) {
        null
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        // Another app's content link that this app was not granted.
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val sample = decodeSampleSize(bounds.outWidth, bounds.outHeight, PHONE_PX, MAX_SOURCE_PIXELS, MAX_DECODED_PIXELS)
            ?: return null
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    /** Hardware bitmaps cannot be drawn into a software canvas or read by Palette. */
    private fun Bitmap.software(): Bitmap =
        if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this

    private fun scaled(source: Bitmap, maxSide: Int, config: Bitmap.Config): Bitmap {
        val (width, height) = fitWithin(source.width, source.height, maxSide)
        if (width == source.width && height == source.height && source.config == config) return source
        return createBitmap(width, height, config).also {
            Canvas(it).drawBitmap(source, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }

    private fun blurred(source: Bitmap): Bitmap {
        val small = scaled(source, BACKDROP_PX, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        val blurred = boxBlur(boxBlur(pixels, small.width, small.height, BLUR_RADIUS), small.width, small.height, BLUR_RADIUS)
        return Bitmap.createBitmap(blurred, small.width, small.height, Bitmap.Config.ARGB_8888)
    }
}
