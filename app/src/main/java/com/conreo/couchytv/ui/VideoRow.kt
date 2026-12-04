package com.conreo.couchytv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.conreo.couchytv.data.TvChannels
import com.conreo.couchytv.data.VideoEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A sideways row of program cards; every card shares [cardHeight]. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun VideoRow(
    videos: List<VideoEntry>,
    accent: Color,
    cardHeight: Dp,
    gap: Dp,
    firstFocus: FocusRequester? = null,
    onOpen: (VideoEntry) -> Unit,
) {
    val padPx = with(androidx.compose.ui.platform.LocalDensity.current) { 44.dp.toPx() }
    val pivotSpec = remember(padPx) {
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) =
                offset - padPx
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides pivotSpec
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 44.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            items(videos.size, key = { videos[it].pkg + videos[it].id }) { i ->
                VideoCard(
                    videos[i], accent, cardHeight,
                    if (i == 0 && firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier,
                ) { onOpen(videos[i]) }
            }
        }
    }
}

@Composable
private fun VideoCard(
    video: VideoEntry,
    accent: Color,
    height: Dp,
    focusModifier: Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val shape = SmoothCornerShape(LocalCornerRadius.current)
    // Wide cards keep 16:9; posters are narrower so the row height stays even.
    val width = height * video.aspect.coerceIn(0.5f, 16f / 9f)
    val poster by produceState<ImageBitmap?>(
        initialValue = video.posterUri?.let { TvChannels.cachedThumb(it) },
        video.posterUri,
    ) {
        val uri = video.posterUri ?: return@produceState
        if (value == null) value = withContext(Dispatchers.IO) { TvChannels.loadThumb(context, uri) }
    }
    Column(Modifier.width(width)) {
        Surface(
            onClick = onClick,
            modifier = focusModifier.width(width).height(height),
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color(0xFF202020),
                focusedContainerColor = Color(0xFF202020),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
            glow = ClickableSurfaceDefaults.glow(
                focusedGlow = Glow(elevationColor = Color.Black.copy(alpha = 0.5f), elevation = 8.dp)
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, accent), shape = shape)
            ),
        ) {
            Box(Modifier.fillMaxSize()) {
                poster?.let {
                    Image(
                        bitmap = it,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer { },
                    )
                }
                if (video.durationMs > 0) {
                    Text(
                        text = formatDuration(video.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Text(
            text = video.title,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
        )
        if (video.subtitle.isNotEmpty()) {
            Text(
                text = video.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 2.dp, end = 2.dp),
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
