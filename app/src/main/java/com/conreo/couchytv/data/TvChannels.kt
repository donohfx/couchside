package com.conreo.couchytv.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.tv.TvContract
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.net.HttpURLConnection
import java.net.URL

@Immutable
data class VideoEntry(
    val id: Long,
    val pkg: String,
    val title: String,
    val subtitle: String,
    val durationMs: Long,
    val posterUri: String?,
    /** width / height of the poster art */
    val aspect: Float,
    val intentUri: String,
)

@Immutable
data class ChannelRow(
    val pkg: String,
    val name: String,
    val videos: List<VideoEntry>,
)

object TvChannels {

    private const val TAG = "CouchyChannels"
    const val YOUTUBE = "com.google.android.youtube.tv"

    // Thumbnails are decoded only for rows on screen; ~24 MB of bitmaps max.
    private val thumbs = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 2
    }

    /**
     * One row per app that publishes home-screen channels (programs only, no
     * images). YouTube uses "Recommended for you"; other apps use their first
     * channel that has programs. Empty without READ_TV_LISTINGS.
     */
    fun loadRows(context: Context, max: Int = 20): Map<String, ChannelRow> {
        if (Build.VERSION.SDK_INT < 26) return emptyMap()
        val cr = context.contentResolver
        val channels = runCatching {
            cr.query(
                TvContract.Channels.CONTENT_URI,
                arrayOf(
                    TvContract.Channels._ID,
                    TvContract.Channels.COLUMN_PACKAGE_NAME,
                    TvContract.Channels.COLUMN_DISPLAY_NAME,
                    TvContract.Channels.COLUMN_TYPE,
                ),
                null, null, null,
            )?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        if (c.getString(3) != TvContract.Channels.TYPE_PREVIEW) continue
                        val pkg = c.getString(1) ?: continue
                        add(Triple(c.getLong(0), pkg, c.getString(2) ?: ""))
                    }
                }
            }
        }.onFailure { Log.w(TAG, "channel query failed", it) }.getOrNull().orEmpty()

        val result = LinkedHashMap<String, ChannelRow>()
        for ((pkg, list) in channels.groupBy { it.second }) {
            val ordered = if (pkg == YOUTUBE) {
                list.sortedBy { (_, _, n) ->
                    when {
                        n.contains("recommend", ignoreCase = true) -> 0
                        listOf("movie", "music", "trend").any { n.contains(it, ignoreCase = true) } -> 2
                        else -> 1
                    }
                }
            } else list
            for ((id, _, name) in ordered) {
                val videos = programs(context, id, pkg, max)
                if (videos.isNotEmpty() && !staleArt(context, videos)) {
                    result[pkg] = ChannelRow(pkg, name, videos)
                    break
                }
            }
        }
        return result
    }

    private fun programs(context: Context, channelId: Long, pkg: String, max: Int): List<VideoEntry> =
        runCatching {
            context.contentResolver.query(
                TvContract.buildPreviewProgramsUriForChannel(channelId),
                arrayOf(
                    TvContract.PreviewPrograms._ID,
                    TvContract.PreviewPrograms.COLUMN_TITLE,
                    TvContract.PreviewPrograms.COLUMN_AUTHOR,
                    TvContract.PreviewPrograms.COLUMN_DURATION_MILLIS,
                    TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI,
                    TvContract.PreviewPrograms.COLUMN_INTENT_URI,
                    TvContract.PreviewPrograms.COLUMN_WEIGHT,
                    TvContract.PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO,
                    TvContract.PreviewPrograms.COLUMN_EPISODE_TITLE,
                ),
                null, null, null,
            )?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val intent = c.getString(5) ?: continue
                        add(
                            c.getInt(6) to VideoEntry(
                                id = c.getLong(0),
                                pkg = pkg,
                                title = c.getString(1) ?: "",
                                subtitle = c.getString(2) ?: c.getString(8) ?: "",
                                durationMs = c.getLong(3),
                                posterUri = c.getString(4),
                                aspect = aspectOf(if (c.isNull(7)) -1 else c.getInt(7)),
                                intentUri = intent,
                            )
                        )
                    }
                }
            }
        }.onFailure { Log.w(TAG, "program query failed for $pkg", it) }
            .getOrNull().orEmpty()
            .sortedByDescending { it.first }
            .take(max)
            .map { it.second }

    /**
     * Apps can leave old rows behind after an update removes the provider their
     * art lives in (Plex did); every poster in such a row is dead, so skip it.
     */
    private fun staleArt(context: Context, videos: List<VideoEntry>): Boolean {
        val uri = videos.firstNotNullOfOrNull { it.posterUri } ?: return false
        if (!uri.startsWith("content://")) return false
        val authority = Uri.parse(uri).authority ?: return true
        return context.packageManager.resolveContentProvider(authority, 0) == null
    }

    private fun aspectOf(code: Int) = when (code) {
        TvContract.PreviewPrograms.ASPECT_RATIO_3_2 -> 3f / 2f
        TvContract.PreviewPrograms.ASPECT_RATIO_4_3 -> 4f / 3f
        TvContract.PreviewPrograms.ASPECT_RATIO_1_1 -> 1f
        TvContract.PreviewPrograms.ASPECT_RATIO_2_3 -> 2f / 3f
        5 -> 1f / 1.441f // TvContractCompat ASPECT_RATIO_MOVIE_POSTER
        else -> 16f / 9f
    }

    /** Opens a program in the app that published it, and only that app. */
    fun open(context: Context, video: VideoEntry) {
        val intent = runCatching { Intent.parseUri(video.intentUri, Intent.URI_INTENT_SCHEME) }
            .getOrNull() ?: return
        intent.selector = null
        intent.component?.let { if (it.packageName != video.pkg) return }
        if (intent.component == null) intent.setPackage(video.pkg)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        runCatching { context.startActivity(intent) }
            .onFailure { Log.w(TAG, "could not open ${video.pkg} program", it) }
    }

    fun cachedThumb(uri: String): ImageBitmap? = thumbs.get(uri)

    /** Blocking; call off the main thread. Accepts https and content URIs. */
    fun loadThumb(context: Context, uri: String, maxWidth: Int = 480): ImageBitmap? {
        thumbs.get(uri)?.let { return it }
        val bytes = runCatching {
            when {
                uri.startsWith("https://") ->
                    (URL(uri).openConnection() as HttpURLConnection).run {
                        connectTimeout = 8000
                        readTimeout = 8000
                        try { inputStream.use { it.readBytes() } } finally { disconnect() }
                    }
                uri.startsWith("content://") || uri.startsWith("android.resource://") ->
                    context.contentResolver.openInputStream(Uri.parse(uri))?.use { it.readBytes() }
                else -> null
            }
        }.onFailure { Log.w(TAG, "thumb failed: $uri", it) }.getOrNull() ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            },
        ) ?: return null
        bmp.prepareToDraw()
        return bmp.asImageBitmap().also { thumbs.put(uri, it) }
    }
}
