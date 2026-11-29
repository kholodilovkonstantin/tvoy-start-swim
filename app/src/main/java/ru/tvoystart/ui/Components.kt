package ru.tvoystart.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.tvoystart.model.Status
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

// ---------------- Цвета и тема ----------------
/** Фирменный стиль: глубокий тёмно-синий фон и ярко-синие диагональные штрихи. */
object C {
    val Navy = Color(0xFF0B1F5E)
    val NavyDark = Color(0xFF06143F)
    /** Светло-синий — второстепенные акценты, юношеские разряды. */
    val Sky = Color(0xFF5AA8FF)
    /** Главный акцент (кнопки, PB, отставание) — ярко-синий. Имя оставлено от исходного приложения. */
    val Red = Color(0xFF1E78FF)
    /** Предупреждения и удаление. */
    val Alert = Color(0xFFE5452F)
    val Bg = Color(0xFFEFF4FB)
    val Green = Color(0xFF1E9E63)
    val Amber = Color(0xFFF2A23A)
    val Muted = Color(0xFF5E6B8C)
    val Line = Color(0xFFD9E2F0)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.Navy, onPrimary = Color.White, secondary = C.Sky, tertiary = C.Red,
            background = C.Bg, surface = Color.White, secondaryContainer = Color(0xFFD6ECF6),
        ),
        content = content,
    )
}

// ---------------- Шапка ----------------
/**
 * Анимированная шапка в фирменном стиле: тёмно-синий фон, поле ярко-синих косых штрихов,
 * густеющее к правому нижнему углу, и лёгкая волна у нижнего края.
 */
@Composable
fun LanesHeader(height: Dp, content: @Composable BoxScope.() -> Unit) {
    val tr = rememberInfiniteTransition(label = "waves")
    val phase by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Box(Modifier.fillMaxWidth().height(height)) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.linearGradient(listOf(C.Navy, C.NavyDark), Offset.Zero, Offset(size.width, size.height)))
            val step = 24.dp.toPx()
            val len = 13.dp.toPx()
            val th = 4.5.dp.toPx()
            val drift = phase * step
            var y = -step
            var row = 0
            while (y < size.height + step) {
                var x = -step * 2 + (row % 2) * step / 2 + drift
                while (x < size.width + step) {
                    val k = ((x / size.width) * .75f + (y / size.height) * .65f - .45f).coerceIn(0f, 1f)
                    val a = k * k
                    if (a > .03f) {
                        val p = Path().apply {
                            moveTo(x, y + len); lineTo(x + len * .75f, y); lineTo(x + len * .75f + th, y); lineTo(x + th, y + len); close()
                        }
                        drawPath(p, C.Red.copy(alpha = a))
                    }
                    x += step
                }
                y += step * .8f
                row++
            }
            val w = size.width
            val h = size.height
            val shift = sin(phase * 2 * PI).toFloat() * 6f
            val wave = Path().apply {
                moveTo(-10f, h * .93f + shift)
                cubicTo(w * .25f, h * .86f - shift, w * .5f, h * 1.0f + shift, w * .75f, h * .92f - shift)
                cubicTo(w * .88f, h * .88f, w * .95f, h * .9f, w + 10f, h * .89f + shift)
            }
            drawPath(wave, C.Sky.copy(alpha = .55f), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
        Box(Modifier.matchParentSize().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), content = content)
    }
}

// ---------------- Элементы ----------------
fun rankColor(rank: String?) = when {
    rank == null -> C.Muted
    rank == "МСМК" || rank == "МС" -> C.Red
    rank == "КМС" -> C.Navy
    rank.contains("юн") -> C.Sky
    else -> Color(0xFF3557C9)
}

@Composable
fun RankBadge(rank: String?, size: Dp = 52.dp) {
    val label = rank?.replace(" юн.", "ю") ?: "—"
    Box(
        Modifier.size(size).clip(CircleShape).background(rankColor(rank)).border(3.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.Black, fontSize = (size.value * if (label.length > 3) .22f else .32f).sp)
    }
}

/** Шкала «сколько осталось до следующего разряда». */
@Composable
fun GapBar(progress: Float, left: String, right: String, gap: String?) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFE3E8F3))) {
            Box(
                Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp))
                    .background(Brush.horizontalGradient(listOf(C.Sky, C.Red))),
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(left, fontSize = 12.sp, color = C.Muted)
            Spacer(Modifier.weight(1f))
            if (gap != null) Text(gap, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = C.Red)
            Spacer(Modifier.weight(1f))
            Text(right, fontSize = 12.sp, color = C.Muted)
        }
    }
}

@Composable
fun StatusLine(s: Status) {
    val color = when (s) {
        Status.CONFIRMED -> C.Green; Status.PENDING -> C.Amber; Status.RETURNED -> C.Alert
        Status.DECLARED -> C.Sky; Status.OWN -> C.Muted
    }
    val mark = when (s) {
        Status.CONFIRMED -> "✓"; Status.PENDING -> "⏳"; Status.RETURNED -> "↩"; Status.DECLARED -> "◷"; Status.OWN -> "•"
    }
    Text("$mark ${s.title}", fontSize = 12.sp, color = color, fontWeight = FontWeight.SemiBold)
}

@Composable
fun SectionTitle(text: String, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(18.dp).background(C.Red))
        Spacer(Modifier.width(8.dp))
        Text(text.uppercase(), fontWeight = FontWeight.ExtraBold, color = C.Navy, fontSize = 13.sp, letterSpacing = .8.sp, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, border: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
        .let { if (border != null) it.border(2.dp, border, RoundedCornerShape(18.dp)) else it }
    Card(
        modifier = m.clip(RoundedCornerShape(18.dp)).let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
    ) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
fun Pill(text: String, color: Color) {
    Text(
        text, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = .12f)).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Загрузка картинки из файла с уменьшением (без сторонних библиотек). */
@Composable
fun rememberBitmap(file: File?, maxSize: Int = 600): ImageBitmap? {
    val v by produceState<ImageBitmap?>(null, file?.path) {
        value = if (file == null || !file.exists()) null else withContext(Dispatchers.IO) {
            runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, o)
                var s = 1
                while (o.outWidth / s > maxSize * 2 || o.outHeight / s > maxSize * 2) s *= 2
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })?.asImageBitmap()
            }.getOrNull()
        }
    }
    return v
}

@Composable
fun Avatar(file: File?, name: String, size: Dp = 56.dp) {
    val bmp = rememberBitmap(file, 300)
    Box(Modifier.size(size).clip(CircleShape).background(C.Sky), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.size(size), contentScale = ContentScale.Crop)
        else Text(name.trim().take(1).uppercase().ifEmpty { "?" }, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * .4f).sp)
    }
}

/** Простой выпадающий список (поле только для чтения + меню). */
@Composable
fun <T> Picker(label: String, value: T, options: List<T>, text: (T) -> String, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = text(value), onValueChange = {}, readOnly = true, label = { Text(label) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            trailingIcon = { Text("▾", fontSize = 18.sp, color = C.Navy) },
        )
        Box(Modifier.matchParentSize().clickable { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(text = { Text(text(o), maxLines = 2, overflow = TextOverflow.Ellipsis) }, onClick = { open = false; onPick(o) })
            }
        }
    }
}

/** Ряд взаимоисключающих вариантов. */
@Composable
fun <T> Choice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, label) ->
            FilterChip(selected = v == selected, onClick = { onSelect(v) }, label = { Text(label) })
        }
    }
}

// ---------------- Поделиться ----------------
fun shareText(context: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(i, "Отправить").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun uriFor(context: Context, f: File) = FileProvider.getUriForFile(context, "${context.packageName}.files", f)

fun shareFiles(context: Context, files: List<File>, text: String? = null) {
    if (files.isEmpty()) return
    val uris = ArrayList(files.map { uriFor(context, it) })
    val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    i.setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    i.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    if (text != null) i.putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(i, "Сохранить или отправить").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun openFile(context: Context, f: File, mime: String) {
    val i = Intent(Intent.ACTION_VIEW).setDataAndType(uriFor(context, f), mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    try { context.startActivity(i) } catch (_: ActivityNotFoundException) {}
}

@Composable
fun OnceEffect(block: suspend () -> Unit) { LaunchedEffect(Unit) { block() } }
