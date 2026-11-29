package ru.tvoystart.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.tvoystart.data.Exchange
import ru.tvoystart.domain.DisciplineQual
import ru.tvoystart.domain.Qualification
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.Result
import ru.tvoystart.model.Sex
import ru.tvoystart.model.Status
import ru.tvoystart.model.Timing
import ru.tvoystart.model.formatDate
import ru.tvoystart.model.formatTime
import ru.tvoystart.model.poolTitle
import ru.tvoystart.ui.AppCard
import ru.tvoystart.ui.Avatar
import ru.tvoystart.ui.C
import ru.tvoystart.ui.Choice
import ru.tvoystart.ui.GapBar
import ru.tvoystart.ui.LanesHeader
import ru.tvoystart.ui.LocalApp
import ru.tvoystart.ui.LocalNav
import ru.tvoystart.ui.Pill
import ru.tvoystart.ui.ProgressChart
import ru.tvoystart.ui.RankBadge
import ru.tvoystart.ui.Route
import ru.tvoystart.ui.SectionTitle
import ru.tvoystart.ui.StatusLine
import ru.tvoystart.ui.shareFiles
import ru.tvoystart.ui.shareText
import java.time.LocalDate

fun t(r: Result) = formatTime(r.seconds, r.timing == Timing.HAND)
fun gapText(q: DisciplineQual) = q.gap?.let { if (it <= 0) "выполнено" else "−${formatTime(it)} с" }

@Composable
fun Fab(text: String, onClick: () -> Unit) {
    ExtendedFloatingActionButton(onClick = onClick, containerColor = C.Red, contentColor = Color.White,
        modifier = Modifier.padding(16.dp)) { Text("＋  $text", fontWeight = FontWeight.Bold) }
}

@Composable
fun AthleteDashboard(athleteId: String, standalone: Boolean) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val a = st.athlete(athleteId) ?: return
    val q = st.q
    val quals = q.all(a)
    val main = q.main(a)
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                LanesHeader(250.dp) {
                    Column(Modifier.fillMaxSize()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (standalone) Text("←", color = Color.White, fontSize = 24.sp, modifier = Modifier.clickable { nav.back() }.padding(end = 12.dp))
                            Avatar(a.photo?.let(st.store::abs), a.name, 52.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${if (a.sex == Sex.M) "муж." else "жен."} · ${a.birthYear} г. р.", color = Color.White.copy(alpha = .7f))
                            }
                            if (standalone) {
                                Text("✎", color = Color.White, fontSize = 22.sp, modifier = Modifier.clickable {
                                    nav.go(Route.EditAthlete(AthleteFormMode.EDIT, a.id))
                                }.padding(8.dp))
                                Text("☰", color = Color.White, fontSize = 22.sp, modifier = Modifier.clickable { nav.go(Route.Results(a.id)) }.padding(8.dp))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Row(verticalAlignment = Alignment.Bottom) {
                            RankBadge(main?.rank, 72.dp)
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(main?.name ?: "Нет дисциплин", color = Color.White.copy(alpha = .75f), fontWeight = FontWeight.SemiBold)
                                Text(main?.rank?.let { "Квалификация: $it" } ?: "Без разряда", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                                main?.nextRank?.let { Text("Ориентир $it: ${formatTime(main.nextTarget!!)}", color = Color.White, fontSize = 15.sp) }
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                }
            }
            val banner = st.data.normsBanner
            if (!standalone && banner != null) item { NormsBanner(banner) { st.dismissBanner() } }
            item { SectionTitle(if (standalone) "Дисциплины" else "Мои дисциплины") }
            items(quals, key = { it.discipline }) { qd ->
                QualCard(a, qd, qd.discipline == main?.discipline)
            }
            item {
                Text(
                    "Нормативы ЕВСК по плаванию: приказ Минспорта России № 201 от 10.03.2026, приложение № 19. Расчёт справочный — разряд присваивается " +
                        "официально по документам соревнований. Долгое нажатие на дисциплину делает её главной для виджета.",
                    fontSize = 11.sp, color = C.Muted, modifier = Modifier.padding(20.dp, 12.dp, 20.dp, 100.dp),
                )
            }
        }
        Box(Modifier.align(Alignment.BottomEnd)) { Fab("Результат") { nav.go(Route.ResultEdit(a.id)) } }
    }
}

@Composable
fun NormsBanner(text: String, onClose: () -> Unit) {
    AppCard {
        Row {
            Text("📣  $text", fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("✕", color = C.Muted, modifier = Modifier.clickable(onClick = onClose).padding(start = 8.dp))
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun QualCard(a: Athlete, qd: DisciplineQual, isMain: Boolean) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val best = qd.best?.result
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = { nav.go(Route.Discipline(a.id, qd.discipline)) },
                onLongClick = { st.setMainDiscipline(a.id, qd.discipline); toast(ctx, "«${qd.name}» — главная дисциплина для виджета") },
            ),
    ) {
        Column(
            Modifier.fillMaxWidth().background(Color.White).then(
                if (isMain) Modifier.background(C.Red.copy(alpha = .04f)) else Modifier,
            ).padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RankBadge(qd.rank, 46.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(qd.name + if (isMain) "  📌" else "", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = C.Navy)
                    Text(best?.let { "Лучший зачётный: ${t(it)}${if (it.timing == Timing.HAND) " (р/х)" else ""}" } ?: "Нет зачётных результатов", color = C.Muted)
                }
                Column(horizontalAlignment = Alignment.End) {
                    qd.pb?.let { Pill("PB ${t(it)}", C.Red) }
                    qd.sb?.let { Spacer(Modifier.height(4.dp)); Pill("SB ${t(it)}", C.Amber) }
                }
            }
            if (qd.nextRank != null) {
                Spacer(Modifier.height(14.dp))
                GapBar(qd.progress, qd.rank ?: "старт", "${qd.nextRank} · ${formatTime(qd.nextTarget!!)}", gapText(qd))
            }
            qd.best?.warnings?.forEach { Text("⚠ $it", fontSize = 12.sp, color = C.Alert) }
        }
    }
}

@Composable
fun DisciplineScreen(athleteId: String, disc: String) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val a = st.athlete(athleteId) ?: return
    val qd = st.q.forDiscipline(a, disc)
    val all = a.results.filter { it.discipline == disc && it.status != Status.RETURNED }
    val hasBoth = all.any { it.timing == Timing.HAND } && all.any { it.timing == Timing.AUTO }
    var timing by remember { mutableStateOf(all.firstOrNull()?.timing ?: Timing.AUTO) }
    val shown = all.filter { it.timing == timing }
    val pbT = shown.minByOrNull { it.seconds }
    val sbT = shown.filter { Qualification.season(it.date) == Qualification.season(LocalDate.now()) }.minByOrNull { it.seconds }
    val ev = qd.event
    val targets = buildList {
        if (ev != null) {
            qd.rankIndex?.let { i -> ev.norms[i]?.let { add(qd.rank!! to it) } }
            if (qd.nextRank != null && qd.nextTarget != null) add(qd.nextRank to qd.nextTarget)
        }
    }
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        TopBar(qd.name, onBack = { nav.back() })
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                AppCard {
                    Row {
                        Stat("Разряд", qd.rank ?: "—", C.Navy)
                        Stat("PB", qd.pb?.let(::t) ?: "—", C.Red)
                        Stat("SB · ${Qualification.seasonTitle(LocalDate.now())}", qd.sb?.let(::t) ?: "—", C.Amber)
                    }
                }
            }
            if (qd.nextRank != null) item {
                AppCard {
                    Text("Ориентир: ${qd.nextRank} — ${formatTime(qd.nextTarget!!)}", fontWeight = FontWeight.ExtraBold, color = C.Navy, fontSize = 16.sp)
                    if (ev != null && ev.condition.isNotEmpty()) Text(ev.condition, fontSize = 12.sp, color = C.Muted)
                    Spacer(Modifier.height(10.dp))
                    GapBar(qd.progress, qd.rank ?: "старт", qd.nextRank, gapText(qd) ?: "нет зачётного результата")
                    st.norms.conditions[qd.nextRank]?.let { Spacer(Modifier.height(8.dp)); Text(it, fontSize = 12.sp, color = C.Muted) }
                }
            }
            item { SectionTitle("График прогресса") }
            if (hasBoth) item {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    Choice(listOf(Timing.AUTO to "Электронный", Timing.HAND to "Ручной"), timing) { timing = it }
                }
            }
            item { AppCard { ProgressChart(shown, pbT, sbT, targets) } }
            item { Text("★ PB — личный рекорд · ◯ SB — лучший результат сезона · пунктир — нормативы", fontSize = 11.sp, color = C.Muted, modifier = Modifier.padding(horizontal = 20.dp)) }
            if (ev != null) item {
                AppCard {
                    Text("Таблица нормативов", fontWeight = FontWeight.Bold)
                    Text("${poolTitle(ev.pool)} · МСМК и МС — только электронный хронометраж", fontSize = 12.sp, color = C.Muted)
                    Spacer(Modifier.height(6.dp))
                    st.norms.ranks.forEachIndexed { i, rk ->
                        val n = ev.norms[i] ?: return@forEachIndexed
                        Row(
                            Modifier.fillMaxWidth().background(if (i == qd.rankIndex) C.Sky.copy(alpha = .12f) else Color.Transparent).padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RankBadge(rk, 30.dp); Spacer(Modifier.width(12.dp))
                            Text(rk, Modifier.weight(1f))
                            Text(formatTime(n, ev.timing == Timing.HAND), fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = C.Line)
                    }
                }
            }
            item { SectionTitle("Результаты") }
            items(a.results.filter { it.discipline == disc }, key = { it.id }) { ResultTile(a, it) }
            item { Spacer(Modifier.height(32.dp).navigationBarsPadding()) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Stat(label: String, value: String, color: Color) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Black, color = color)
        Text(label, fontSize = 11.sp, color = C.Muted)
    }
}

@Composable
fun ResultsScreen(athleteId: String, standalone: Boolean) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val a = st.athlete(athleteId) ?: return
    var paste by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            TopBar(if (standalone) a.name else "Мои результаты", onBack = if (standalone) ({ nav.back() }) else null) {
                if (!st.isCoach) Text("Вставить код", color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.clickable { paste = true }.padding(12.dp))
            }
            if (a.results.isEmpty()) {
                Text("Здесь будут результаты после соревнований.\nНажмите «Новый старт».", color = C.Muted,
                    modifier = Modifier.fillMaxWidth().padding(32.dp))
            }
            LazyColumn(Modifier.fillMaxSize()) {
                a.results.groupBy { it.date.year }.toSortedMap(compareByDescending { it }).forEach { (y, list) ->
                    item { SectionTitle("$y") }
                    items(list, key = { it.id }) { ResultTile(a, it) }
                }
                item { Spacer(Modifier.height(100.dp)) }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd)) { Fab("Новый старт") { nav.go(Route.ResultEdit(a.id)) } }
    }
    if (paste) PasteCodeDialog { paste = false }
}

@Composable
fun ResultTile(a: Athlete, r: Result) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val ev = st.q.evaluate(a, r)
    val rank = ev.rankIndex?.let { st.norms.ranks[it] }
    val counted = st.q.counts(a, r)
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val media = r.photos.size + r.videos.size
    AppCard(onClick = { nav.go(Route.ResultEdit(a.id, r.id)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.alpha(if (counted) 1f else .45f)) { RankBadge(rank, 42.dp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t(r), fontSize = 20.sp, fontWeight = FontWeight.Black, color = C.Navy)
                    Text(st.norms.disciplineName(r.discipline), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                    r.place?.let { Text("$it место", color = C.Red, fontWeight = FontWeight.Bold) }
                    if (r.status != Status.RETURNED && st.q.isPb(a, r)) Pill("PB", C.Red)
                }
                Text(
                    "${r.competitionTitle.ifEmpty { "Без названия" }} · ${formatDate(r.date)}${if (r.status == Status.DECLARED) "" else " · ${r.level.title}"}",
                    color = C.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusLine(r.status)
                    if (media > 0) Text("   🖼 $media", fontSize = 12.sp, color = C.Sky)
                }
                r.coachComment?.let { Text("Тренер: $it", fontSize = 12.sp, fontStyle = FontStyle.Italic) }
            }
            Box {
                Text("⋮", fontSize = 24.sp, modifier = Modifier.clickable { menu = true }.padding(horizontal = 10.dp))
                DropdownMenu(menu, { menu = false }) {
                    if (!st.isCoach && a.coachConfirms && r.status != Status.CONFIRMED) DropdownMenuItem(text = { Text("Отправить тренеру") }, onClick = {
                        menu = false
                        st.setStatus(a.id, r.id, Status.PENDING)
                        shareText(ctx, Exchange.message("${a.name}: ${st.norms.disciplineName(r.discipline)} — ${formatTime(r.seconds)}, ${r.competition}, ${formatDate(r.date)}. Прошу подтвердить.",
                            Exchange.resultCode(a, r.copy(status = Status.PENDING))))
                    })
                    if (media > 0) DropdownMenuItem(text = { Text("Сохранить фото/видео в облако") }, onClick = {
                        menu = false
                        shareFiles(ctx, (r.photos + r.videos).map(st.store::abs).filter { it.exists() }, "${r.competition} ${formatDate(r.date)}")
                    })
                    DropdownMenuItem(text = { Text("Изменить") }, onClick = { menu = false; nav.go(Route.ResultEdit(a.id, r.id)) })
                    DropdownMenuItem(text = { Text("Удалить") }, onClick = { menu = false; confirmDelete = true })
                }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Удалить результат?") },
        text = { Text("Фото и видео этого старта тоже будут удалены с телефона.") },
        confirmButton = { TextButton({ confirmDelete = false; st.deleteResult(a.id, r) }) { Text("Удалить") } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Отмена") } },
    )
}
