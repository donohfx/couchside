package com.conreo.couchytv.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import com.conreo.couchytv.data.ConfigStore
import com.conreo.couchytv.data.LauncherConfig
import com.conreo.couchytv.data.WeatherSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

@Composable
fun DreamScreen() {
    val context = LocalContext.current
    val config by produceState<LauncherConfig?>(initialValue = null) {
        value = ConfigStore(context.applicationContext).flow.first()
    }
    val cfg = config ?: return
    val wallpaper by produceState<ImageBitmap?>(initialValue = null, cfg.useCustomWallpaper) {
        if (!cfg.useCustomWallpaper) return@produceState
        value = withContext(Dispatchers.IO) {
            val f = File(context.filesDir, "wallpaper.jpg")
            if (!f.exists()) null
            else runCatching {
                BitmapFactory.decodeFile(f.absolutePath)?.also { it.prepareToDraw() }?.asImageBitmap()
            }.getOrNull()
        }
    }
    val locale = Locale.getDefault()
    val time by produceState("", cfg.h24) {
        val fmt = SimpleDateFormat(if (cfg.h24) "HH:mm" else "h:mm", locale)
        while (true) {
            value = fmt.format(Date())
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50L)
        }
    }
    val date by produceState("") {
        val fmt = SimpleDateFormat("EEEE, MMMM d", locale)
        while (true) {
            value = fmt.format(Date())
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50L)
        }
    }
    val weather by produceState(WeatherSource.cached(cfg.weatherLat, cfg.weatherLon)) {
        while (true) {
            value = withContext(Dispatchers.IO) { WeatherSource.get(cfg.weatherLat, cfg.weatherLon) }
            delay(20 * 60_000L)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        // Wallpaper: dimmed, slightly zoomed, panning back and forth over
        // ~3 minutes so no pixel holds the same value for long.
        val pan by rememberInfiniteTransition(label = "pan").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(180_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "panX",
        )
        val layer = Modifier.fillMaxSize().graphicsLayer {
            scaleX = 1.12f
            scaleY = 1.12f
            translationX = (pan - 0.5f) * size.width * 0.08f
            translationY = (0.5f - pan) * size.height * 0.05f
            alpha = 0.5f
        }
        val img = wallpaper
        if (img != null) {
            Image(img, contentDescription = null, contentScale = ContentScale.Crop, modifier = layer)
        } else {
            val preset = WALLPAPERS[cfg.wallpaper.coerceIn(0, WALLPAPERS.size - 1)]
            Box(layer.background(preset.brush()))
        }

        // Clock block: fade in, hold a minute, fade out, reappear elsewhere.
        var spot by remember { mutableStateOf(Offset(0.06f, 0.08f)) }
        val fade = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            while (true) {
                fade.animateTo(1f, tween(2000))
                delay(58_000)
                fade.animateTo(0f, tween(2000))
                spot = Offset(Random.nextFloat() * 0.56f + 0.04f, Random.nextFloat() * 0.46f + 0.05f)
            }
        }
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        ClockOverlay(
            time = time,
            date = date,
            weather = weather,
            modifier = Modifier
                .offset { IntOffset((spot.x * w).toInt(), (spot.y * h).toInt()) }
                .graphicsLayer { alpha = fade.value * 0.75f },
        )
    }
}
