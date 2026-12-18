package com.example.dynamicisland.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dynamicisland.core.IslandBus
import kotlinx.coroutines.delay
import java.util.Locale

/** وقت elapsedRealtime بيتحدث كل period. */
@Composable
fun rememberNow(period: Long = 1000L): State<Long> {
    val st = remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(period) {
        while (true) {
            st.value = SystemClock.elapsedRealtime()
            delay(period)
        }
    }
    return st
}

/** الوقت الفعلي (للصلاة). */
@Composable
fun rememberWall(period: Long = 1000L): State<Long> {
    val st = remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(period) {
        while (true) {
            st.value = System.currentTimeMillis()
            delay(period)
        }
    }
    return st
}

fun fmt(ms: Long): String {
    val t = ms.coerceAtLeast(0) / 1000
    val h = t / 3600
    val m = (t % 3600) / 60
    val s = t % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

@Composable
fun Pill(label: String, bg: Color = Color(0xFF2C2C2E), fg: Color = Color.White, onClick: () -> Unit) {
    Text(
        label, color = fg, fontSize = 13.sp, maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
fun BigBtn(label: String, bg: Color, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 15.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 9.dp)
    )
}

@Composable
fun CtrlBtn(label: String, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 22.sp,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 2.dp)
    )
}

@Composable
fun Thumb(bmp: Bitmap?, size: Dp, corner: Dp) {
    if (bmp != null) {
        val img = remember(bmp) { bmp.asImageBitmap() }
        Image(
            bitmap = img, contentDescription = null,
            modifier = Modifier.size(size).clip(RoundedCornerShape(corner))
        )
    } else {
        Box(Modifier.size(size).clip(RoundedCornerShape(corner)).background(Color(0xFF333333)))
    }
}

/** موجات الصوت: حقيقية من Visualizer لو متاح، وإلا أنيميشن بديل. */
@Composable
fun Bars(active: Boolean, color: Color = Color(0xFF1DB954)) {
    val bands by IslandBus.bands.collectAsState()
    val t = rememberInfiniteTransition(label = "bars")
    Row(
        Modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(4) { i ->
            val f by t.animateFloat(
                initialValue = 0.3f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(380 + i * 130, easing = LinearEasing), RepeatMode.Reverse),
                label = "bar$i"
            )
            val b = bands
            val frac = when {
                !active -> 0.25f
                b != null -> (0.2f + b[i.coerceAtMost(b.size - 1)] * 0.8f).coerceIn(0.1f, 1f)
                else -> f
            }
            Box(
                Modifier.width(3.dp).fillMaxHeight(frac)
                    .clip(RoundedCornerShape(2.dp)).background(color)
            )
        }
    }
}
