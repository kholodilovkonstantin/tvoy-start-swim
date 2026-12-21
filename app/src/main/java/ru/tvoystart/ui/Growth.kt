package ru.tvoystart.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import ru.tvoystart.domain.Qualification
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.NormsTable
import ru.tvoystart.model.Result
import ru.tvoystart.model.Status
import ru.tvoystart.model.formatDate
import ru.tvoystart.model.formatTime
import java.io.File

/** Ссылки на приложение в RuStore. */
object AppLinks {
    fun store(ctx: Context) = "https://www.rustore.ru/catalog/app/${ctx.packageName}"
    fun appName(ctx: Context) = ctx.applicationInfo.loadLabel(ctx.packageManager).toString()

    fun openStore(ctx: Context) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(store(ctx))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(i) } catch (_: ActivityNotFoundException) {}
    }
}

/** Достижение, которым стоит поделиться: новый разряд или личный рекорд. */
class Achievement(val headline: String, val big: String, val discipline: String, val time: String, val details: String) {
    companion object {
        /** [a] — спортсмен до сохранения [r]. */
        fun detect(q: Qualification, norms: NormsTable, a: Athlete, r: Result): Achievement? {
            if (r.status == Status.DECLARED || r.status == Status.RETURNED) return null
            val disc = norms.disciplineName(r.discipline)
            val time = formatTime(r.seconds)
            val details = listOf(r.competition, formatDate(r.date)).filter { it.isNotBlank() }.joinToString(" · ")
            val rank = q.evaluate(a, r).rankIndex
            val before = a.results
                .filter { it.id != r.id && it.discipline == r.discipline && it.status != Status.RETURNED }
                .mapNotNull { q.evaluate(a, it).rankIndex }.minOrNull()
            if (rank != null && (before == null || rank < before)) {
                return Achievement("НОРМАТИВ ВЫПОЛНЕН", norms.ranks[rank], disc, time, details)
            }
            if (q.isPb(a, r, needEarlier = true)) return Achievement("ЛИЧНЫЙ РЕКОРД", time, disc, time, details)
            return null
        }
    }
}

@Composable
fun AchievementDialog(ach: Achievement, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val title = if (ach.headline == "ЛИЧНЫЙ РЕКОРД") "🎉 Новый личный рекорд!" else "🎉 Норматив выполнен: ${ach.big}"
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Text("${ach.discipline} — ${ach.time}. Поделитесь успехом с родными, друзьями и командой.") },
        confirmButton = { TextButton({ shareAchievement(ctx, ach); onClose() }) { Text("Поделиться") } },
        dismissButton = { TextButton(onClose) { Text("Позже") } },
    )
}

/** Просьба оценить приложение — показывается один раз. */
@Composable
fun RateDialog(onDone: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Нравится «${AppLinks.appName(ctx)}»?") },
        text = { Text("Оцените приложение в RuStore — это займёт полминуты и поможет другим спортсменам найти его. Больше спрашивать не будем.") },
        confirmButton = { TextButton({ AppLinks.openStore(ctx); onDone() }) { Text("Оценить") } },
        dismissButton = { TextButton(onDone) { Text("Не сейчас") } },
    )
}

/** Картинка 1080×1350 с достижением → системное меню «Поделиться». */
fun shareAchievement(ctx: Context, ach: Achievement) {
    runCatching {
        val f = File(ctx.cacheDir, "share/achievement.png").apply { parentFile?.mkdirs() }
        val bmp = renderCard(ctx, ach)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        val text = "${ach.headline.lowercase().replaceFirstChar { it.uppercase() }}: ${ach.big}! ${ach.discipline} — ${ach.time}.\n" +
            "Считаю разряды в приложении «${AppLinks.appName(ctx)}»: ${AppLinks.store(ctx)}"
        shareFiles(ctx, listOf(f), text)
    }
}

private fun renderCard(ctx: Context, ach: Achievement): Bitmap {
    val w = 1080
    val h = 1350
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(0xFF0B1F5E.toInt())
    // Фирменные косые полосы.
    val stripe = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5AA8FF.toInt() }
    for (i in 0 until 4) {
        val x = 640f + i * 110f
        c.drawPath(Path().apply { moveTo(x, 0f); lineTo(x + 60f, 0f); lineTo(x - 140f, 260f); lineTo(x - 200f, 260f); close() },
            stripe.apply { alpha = 255 - i * 50 })
    }
    val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    fun paint(size: Float, color: Int, face: Typeface = bold) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; typeface = face; textAlign = Paint.Align.CENTER
    }
    fun fit(p: Paint, text: String, max: Float = w - 140f): Paint { while (p.measureText(text) > max && p.textSize > 20f) p.textSize -= 4f; return p }
    val white = 0xFFFFFFFF.toInt()
    val soft = 0xCCFFFFFF.toInt()
    val cx = w / 2f
    c.drawText(ach.headline, cx, 470f, fit(paint(78f, 0xFF7FD3F5.toInt()), ach.headline))
    c.drawText(ach.big, cx, 720f, fit(paint(230f, white), ach.big))
    c.drawText(ach.discipline, cx, 850f, fit(paint(64f, white), ach.discipline))
    if (ach.big != ach.time) c.drawText(ach.time, cx, 940f, fit(paint(60f, soft), ach.time))
    if (ach.details.isNotBlank()) c.drawText(ach.details, cx, 1020f, fit(paint(40f, soft, Typeface.DEFAULT), ach.details))
    val line = Paint().apply { color = 0x33FFFFFF; strokeWidth = 3f }
    c.drawLine(120f, 1130f, w - 120f, 1130f, line)
    val name = AppLinks.appName(ctx)
    c.drawText(name, cx, 1210f, fit(paint(56f, white), name))
    c.drawText("Разряды и прогресс — приложение в RuStore", cx, 1275f, fit(paint(36f, soft, Typeface.DEFAULT), "Разряды и прогресс — приложение в RuStore"))
    return bmp
}
