package ru.tvoystart.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.tvoystart.MainActivity
import ru.tvoystart.data.NormsRepo
import ru.tvoystart.data.Store
import ru.tvoystart.domain.DisciplineQual
import ru.tvoystart.domain.Qualification
import ru.tvoystart.model.AppRole
import ru.tvoystart.model.Status
import ru.tvoystart.model.Timing
import ru.tvoystart.model.formatTime
import java.time.LocalDate

private val Navy = Color(0xFF0B1F5E)
private val Sky = Color(0xFF5AA8FF)
/** Главный акцент — ярко-синий (имя оставлено от исходного приложения). */
private val Red = Color(0xFF1E78FF)
private val Amber = Color(0xFFF2A23A)
private val Salmon = Color(0xFF9CC8FF)

private fun c(color: Color) = ColorProvider(day = color, night = color)
private fun t(r: ru.tvoystart.model.Result) = formatTime(r.seconds, r.timing == Timing.HAND)
private fun gapText(q: DisciplineQual) = q.gap?.let { if (it <= 0) "выполнено" else "−${formatTime(it)} с" } ?: ""

object Widgets {
    suspend fun updateAll(context: Context) {
        runCatching { AthleteWidget().updateAll(context) }
        runCatching { CoachWidget().updateAll(context) }
    }
}

// ---------------- Спортсмен ----------------

internal class AthleteData(
    val ready: Boolean,
    val rank: String = "—",
    val disc: String = "Твой старт",
    val rankFull: String = "Откройте приложение",
    val pbsb: String = "",
    val next: String = "",
    val gap: String = "",
    val progress: Float = 0f,
    val others: List<String> = emptyList(),
)

internal fun loadAthlete(context: Context): AthleteData {
    val store = Store(context)
    val data = store.load()
    val me = data.me
    if (data.role != AppRole.ATHLETE || me == null) return AthleteData(false)
    val q = Qualification(NormsRepo.load(context, store))
    val m = q.main(me) ?: return AthleteData(true, disc = "Добавьте дисциплину", rankFull = me.name)
    val others = q.all(me).filter { it.discipline != m.discipline }.take(2).map { x ->
        "${x.name} · ${x.rank ?: "—"}" + (x.nextRank?.let { " · до $it ${gapText(x)}" } ?: "")
    }
    return AthleteData(
        ready = true,
        rank = m.rank?.replace(" юн.", "ю") ?: "—",
        disc = m.name,
        rankFull = m.rank?.let { "Квалификация: $it" } ?: "Без разряда",
        pbsb = listOfNotNull(m.pb?.let { "PB ${t(it)}" }, m.sb?.let { "SB ${t(it)}" }).joinToString(" · "),
        next = m.nextRank?.let { "Ориентир $it: ${formatTime(m.nextTarget!!)}" } ?: "Высшая ступень",
        gap = gapText(m),
        progress = m.progress,
        others = others,
    )
}

class AthleteWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = withContext(Dispatchers.IO) { loadAthlete(context) }
        provideContent { AthleteContent(d) }
    }
}

class AthleteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AthleteWidget()
}

/** Полоса из коротких штрихов в фирменном стиле: от бледных к ярким. */
@Composable
private fun Lanes() {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        listOf(0x33, 0x4D, 0x66, 0x80, 0x99, 0xB3, 0xCC, 0xE6, 0xFF).forEach { a ->
            Box(GlanceModifier.defaultWeight().height(5.dp).cornerRadius(3.dp).background(Color(0x1E78FF or (a shl 24)))) {}
            Spacer(GlanceModifier.width(4.dp))
        }
    }
}

@Composable
private fun AthleteContent(d: AthleteData) {
    val size = LocalSize.current
    val compact = size.height < 150.dp
    Column(
        GlanceModifier.fillMaxSize().background(Navy).cornerRadius(22.dp).padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                GlanceModifier.size(50.dp).cornerRadius(25.dp).background(Red),
                contentAlignment = Alignment.Center,
            ) {
                Text(d.rank, style = TextStyle(color = c(Color.White), fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center), maxLines = 1)
            }
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text(d.disc, style = TextStyle(color = c(Color(0xB3FFFFFF)), fontSize = 12.sp), maxLines = 1)
                Text(d.rankFull, style = TextStyle(color = c(Color.White), fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                if (d.pbsb.isNotEmpty()) Text(d.pbsb, style = TextStyle(color = c(Salmon), fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            }
        }
        if (d.ready && d.next.isNotEmpty()) {
            Spacer(GlanceModifier.height(8.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(d.next, style = TextStyle(color = c(Color.White), fontSize = 13.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Text(d.gap, style = TextStyle(color = c(Color(0xFF8CC0FF)), fontSize = 14.sp, fontWeight = FontWeight.Bold))
            }
            Spacer(GlanceModifier.height(4.dp))
            LinearProgressIndicator(
                progress = d.progress,
                modifier = GlanceModifier.fillMaxWidth().height(8.dp),
                color = c(Red),
                backgroundColor = c(Color(0x40FFFFFF)),
            )
        }
        if (!compact) {
            if (d.others.isNotEmpty()) {
                Spacer(GlanceModifier.height(8.dp))
                d.others.forEach { Text(it, style = TextStyle(color = c(Color(0xD9FFFFFF)), fontSize = 12.sp), maxLines = 1) }
            }
            Spacer(GlanceModifier.defaultWeight())
            Lanes()
        }
    }
}

// ---------------- Тренер ----------------

internal class CoachData(val title: String, val lines: List<String>, val pending: String, val month: String)

internal fun loadCoach(context: Context): CoachData {
    val store = Store(context)
    val data = store.load()
    if (data.role != AppRole.COACH) return CoachData("Моя группа", listOf("Откройте приложение"), "", "")
    val q = Qualification(NormsRepo.load(context, store))
    val monthAgo = LocalDate.now().minusDays(30)
    var pending = 0
    var fresh = 0
    val items = mutableListOf<Pair<String, DisciplineQual>>()
    for (a in data.group) {
        pending += a.results.count { it.status == Status.PENDING }
        val m = q.main(a) ?: continue
        if (m.gap != null) items += a.name to m
        for (x in q.all(a)) {
            val b = x.best?.result
            if (b != null && x.rank != null && b.date.isAfter(monthAgo) && b.status != Status.DECLARED) fresh++
        }
    }
    val lines = items.sortedBy { it.second.gap }.take(3).map { (n, m) ->
        "$n · ${m.name} · ${m.rank ?: "—"} → ${m.nextRank} " + if ((m.gap ?: 1.0) <= 0) "✓" else "−${formatTime(m.gap!!)}"
    }
    return CoachData(
        title = "Моя группа · ${data.group.size}",
        lines = lines.ifEmpty { listOf("Добавьте спортсменов в группу") },
        pending = if (pending == 0) "✓ Все результаты подтверждены" else "⏳ Ждут подтверждения: $pending",
        month = if (fresh == 0) "За 30 дней новых разрядов нет" else "★ Разряды за 30 дней: $fresh",
    )
}

class CoachWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = withContext(Dispatchers.IO) { loadCoach(context) }
        provideContent { CoachContent(d) }
    }
}

class CoachWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CoachWidget()
}

@Composable
private fun CoachContent(d: CoachData) {
    Column(
        GlanceModifier.fillMaxSize().background(Navy).cornerRadius(22.dp).padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Text(d.title, style = TextStyle(color = c(Color.White), fontSize = 15.sp, fontWeight = FontWeight.Bold))
        Text("Ближе всех к следующему разряду", style = TextStyle(color = c(Color(0xB3FFFFFF)), fontSize = 12.sp))
        Spacer(GlanceModifier.height(6.dp))
        d.lines.forEach {
            Text(it, style = TextStyle(color = c(Color.White), fontSize = 13.sp), maxLines = 1)
            Spacer(GlanceModifier.height(3.dp))
        }
        Spacer(GlanceModifier.defaultWeight())
        Lanes()
        Spacer(GlanceModifier.height(4.dp))
        Text(d.pending, style = TextStyle(color = c(Amber), fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(d.month, style = TextStyle(color = c(Color(0xD9FFFFFF)), fontSize = 12.sp), maxLines = 1)
    }
}
