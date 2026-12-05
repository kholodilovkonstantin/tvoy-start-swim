package ru.tvoystart.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.tvoystart.AppState
import ru.tvoystart.domain.Qualification
import ru.tvoystart.model.AgeGroup
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.Competition
import ru.tvoystart.model.Entry
import ru.tvoystart.model.Level
import ru.tvoystart.model.Mark
import ru.tvoystart.model.Result
import ru.tvoystart.model.Round
import ru.tvoystart.model.Run
import ru.tvoystart.model.Sex
import ru.tvoystart.model.Status
import ru.tvoystart.model.Timing
import ru.tvoystart.model.formatDate
import ru.tvoystart.model.formatTime
import ru.tvoystart.model.groupTitles
import ru.tvoystart.model.parseTime
import ru.tvoystart.ui.AppCard
import ru.tvoystart.ui.C
import ru.tvoystart.ui.Choice
import ru.tvoystart.ui.LocalApp
import ru.tvoystart.ui.LocalNav
import ru.tvoystart.ui.Picker
import ru.tvoystart.ui.Pill
import ru.tvoystart.ui.RankBadge
import ru.tvoystart.ui.Route
import ru.tvoystart.ui.SectionTitle
import ru.tvoystart.ui.shareText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

fun plural(n: Int, one: String, few: String, many: String): String {
    val m10 = n % 10; val m100 = n % 100
    return when { m10 == 1 && m100 != 11 -> one; m10 in 2..4 && m100 !in 12..14 -> few; else -> many }
}

private fun isRelay(st: AppState, d: String) = st.norms.events.any { it.discipline == d && it.group == "relay" }
private fun isMixed(d: String) = d.endsWith("mix")
private fun shortDate(d: LocalDate) = "%02d.%02d".format(d.dayOfMonth, d.monthValue)

// ---------------- Списки ----------------

@Composable
fun UpcomingCompetitions() {
    val st = LocalApp.current
    val nav = LocalNav.current
    val list = st.data.competitions.filter { !it.finished() }.sortedBy { it.date }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.fillMaxSize()) {
            TopBar("Предстоящие соревнования", onBack = null)
            if (list.isEmpty()) Text(
                "Добавьте соревнование кнопкой «＋ Соревнование»: название, уровень, даты, место, дистанции и возраста. " +
                    "Затем заявите спортсменов и эстафетные команды. Когда соревнование закончится и результаты будут у всех, " +
                    "оно перейдёт в «Прошедшие».",
                color = C.Muted, modifier = Modifier.padding(24.dp),
            )
            LazyColumn {
                items(list, key = { it.id }) { CompetitionCard(it) { nav.go(Route.CompDetail(it.id)) } }
                item { Spacer(Modifier.height(100.dp)) }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd)) { Fab("Соревнование") { nav.go(Route.CompEdit(null)) } }
    }
}

@Composable
fun PastCompetitions() {
    val st = LocalApp.current
    val nav = LocalNav.current
    val past = st.data.competitions.filter { it.finished() }
    val byYear = past.sortedByDescending { it.date }.groupBy { it.date.year }
    val summary = st.q.seasonSummary(st.data.group, past.map { it.date })
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        TopBar("Прошедшие соревнования", onBack = null)
        LazyColumn {
            item { SeasonCard(summary) }
            if (byYear.isEmpty()) item {
                Text("Здесь будут соревнования, по которым внесены результаты всех заявленных спортсменов.",
                    color = C.Muted, modifier = Modifier.padding(24.dp))
            }
            byYear.forEach { (year, list) ->
                item { SectionTitle("$year · ${list.size} ${plural(list.size, "соревнование", "соревнования", "соревнований")}") }
                items(list, key = { it.id }) { CompetitionCard(it) { nav.go(Route.CompDetail(it.id)) } }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun SeasonCard(s: Qualification.SeasonSummary) {
    var open by remember { mutableStateOf(false) }
    AppCard(onClick = { open = !open }) {
        Text("Итоги сезона · ${s.title}", fontWeight = FontWeight.ExtraBold, color = C.Navy, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Row {
            SummaryStat("${s.competitions}", "соревнований")
            SummaryStat("${s.starts}", "стартов")
            SummaryStat("${s.pbs}", "личных рекордов")
            SummaryStat("${s.newRanks.size}", "новых разрядов")
        }
        if (s.newRanks.isNotEmpty()) {
            Text(if (open) "Новые разряды:" else "Новые разряды — нажмите, чтобы раскрыть", fontSize = 12.sp, color = C.Muted,
                modifier = Modifier.padding(top = 8.dp))
            if (open) s.newRanks.forEach { Text("★ $it", fontSize = 13.sp) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.SummaryStat(value: String, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Black, color = C.Red)
        Text(label, fontSize = 11.sp, color = C.Muted, maxLines = 2)
    }
}

@Composable
private fun CompetitionCard(c: Competition, onClick: () -> Unit) {
    val st = LocalApp.current
    val today = LocalDate.now()
    val days = ChronoUnit.DAYS.between(today, c.date)
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.name, fontWeight = FontWeight.ExtraBold, color = C.Navy, fontSize = 17.sp)
                Text("${c.datesTitle} · ${c.place.ifBlank { "место не указано" }} · ${c.level.title}", color = C.Muted, fontSize = 13.sp)
            }
            if (!c.finished()) Text(
                when {
                    days > 1 -> "через $days дн."; days == 1L -> "завтра"
                    !today.isAfter(c.endDate) -> "идёт"; else -> "внесите результаты"
                },
                color = if (today.isAfter(c.endDate) || days <= 3) C.Red else C.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            )
        }
        Text(c.disciplines.joinToString(" · ") { st.norms.disciplineName(it) }, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp))
        if (c.ages.isNotEmpty()) Text(c.ages.joinToString(", ") { AgeGroup.ofCode(it)?.title ?: it }, fontSize = 12.sp, color = C.Muted)
        Spacer(Modifier.height(8.dp))
        val people = c.entries.flatMap { it.members }.distinct().size
        Text("Заявлено: $people ${plural(people, "спортсмен", "спортсмена", "спортсменов")}, ${c.entries.size} ${plural(c.entries.size, "старт", "старта", "стартов")} · внесено: ${c.filledCount} из ${c.entries.size}",
            fontSize = 12.sp, color = C.Navy)
        if (c.entries.isNotEmpty()) LinearProgressIndicator(
            progress = { c.filledCount.toFloat() / c.entries.size }, color = C.Green, trackColor = C.Line,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
        )
    }
}

// ---------------- Создание / редактирование ----------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CompetitionForm(id: String?) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val orig = id?.let { st.competition(it) }
    var name by remember { mutableStateOf(orig?.name ?: "") }
    var level by remember { mutableStateOf(orig?.level ?: Level.CITY) }
    var date by remember { mutableStateOf(orig?.date ?: LocalDate.now().plusDays(7)) }
    var dateTo by remember { mutableStateOf(orig?.dateTo) }
    var place by remember { mutableStateOf(orig?.place ?: "") }
    var track by remember { mutableStateOf(orig?.track?.takeIf { it == 25 || it == 50 } ?: 50) }
    val disc = remember { mutableStateListOf<String>().apply { addAll(orig?.disciplines ?: emptyList()) } }
    val discDays = remember { mutableStateMapOf<String, LocalDate>().apply { putAll(orig?.discDays ?: emptyMap()) } }
    val ages = remember { mutableStateListOf<String>().apply { addAll(orig?.ages ?: emptyList()) } }
    var pickDate by remember { mutableStateOf<String?>(null) } // "from" / "to"
    var confirmDelete by remember { mutableStateOf(false) }
    val all = (st.norms.disciplinesFor(Sex.M) + st.norms.disciplinesFor(Sex.F)).distinctBy { it.id }.filter { it.pool == null || it.pool == track }
    val end = dateTo?.takeIf { it.isAfter(date) } ?: date
    val days = generateSequence(date) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()

    Column(Modifier.fillMaxSize().background(C.Bg)) {
        TopBar(if (orig == null) "Новое соревнование" else "Соревнование", onBack = { nav.back() }) {
            if (orig != null) Text("Удалить", color = Color.White, fontSize = 13.sp, modifier = Modifier.clickable { confirmDelete = true }.padding(12.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp, 8.dp, 16.dp, 40.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Название") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Picker("Уровень", level, Level.entries, { "${it.title} · ${it.hint}" }, Modifier.fillMaxWidth()) { level = it }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    OutlinedTextField(formatDate(date), {}, readOnly = true, label = { Text("Начало") }, modifier = Modifier.fillMaxWidth())
                    Box(Modifier.matchParentSize().clickable { pickDate = "from" })
                }
                Box(Modifier.weight(1f)) {
                    OutlinedTextField(dateTo?.let(::formatDate) ?: "один день", {}, readOnly = true, label = { Text("Окончание") }, modifier = Modifier.fillMaxWidth())
                    Box(Modifier.matchParentSize().clickable { pickDate = "to" })
                }
            }
            if (dateTo != null) TextButton({ dateTo = null }) { Text("Сделать однодневным") }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(place, { place = it }, label = { Text("Место проведения") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Choice(listOf(50 to "Бассейн 50 м", 25 to "Бассейн 25 м"), track) { p ->
                track = p
                disc.removeAll { d -> st.norms.poolOf(d).let { it != null && it != p } }
            }

            SectionTitle("Возраста")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AgeGroup.entries.forEach { g ->
                    FilterChip(selected = g.code in ages, onClick = { if (g.code in ages) ages.remove(g.code) else ages.add(g.code) },
                        label = { Text("${g.title} (${g.years(date.year)})") })
                }
            }
            SectionTitle("Дистанции")
            all.groupBy { it.group }.forEach { (g, list) ->
                Text(groupTitles[g] ?: g, color = C.Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { d ->
                        FilterChip(selected = d.id in disc, onClick = { if (d.id in disc) disc.remove(d.id) else disc.add(d.id) },
                            label = { Text(d.shortName) })
                    }
                }
            }
            if (days.size > 1 && disc.isNotEmpty()) {
                SectionTitle("Дни дистанций")
                val order = all.map { it.id }
                disc.sortedBy { order.indexOf(it) }.forEach { d ->
                    val cur = discDays[d]?.takeIf { it in days } ?: date
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(st.norms.disciplineName(d), Modifier.weight(1f))
                        Picker("День", cur, days, { "день ${days.indexOf(it) + 1} · ${shortDate(it)}" }, Modifier.width(170.dp)) { discDays[d] = it }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Сохранить") {
                when {
                    name.isBlank() -> toast(ctx, "Укажите название")
                    disc.isEmpty() -> toast(ctx, "Выберите хотя бы одну дистанцию")
                    else -> {
                        val order = all.map { it.id }
                        val c = (orig ?: Competition(name = "", date = date)).copy(
                            name = name.trim(), level = level, date = date, dateTo = dateTo?.takeIf { it.isAfter(date) },
                            place = place.trim(), track = track,
                            disciplines = disc.sortedBy { order.indexOf(it) }.toMutableList(),
                            discDays = discDays.filterKeys { it in disc }.filterValues { it in days }.toMutableMap(),
                            ages = ages.sortedBy { AgeGroup.ofCode(it)?.ordinal ?: 99 }.toMutableList(),
                        )
                        st.saveCompetition(c)
                        nav.back()
                        if (orig == null) nav.go(Route.CompDetail(c.id))
                    }
                }
            }
        }
    }
    pickDate?.let { which ->
        val init = if (which == "from") date else (dateTo ?: date.plusDays(1))
        val state = rememberDatePickerState(initialSelectedDateMillis = init.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = null },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let {
                        val d = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        if (which == "from") { date = d; if (dateTo != null && !dateTo!!.isAfter(d)) dateTo = null }
                        else dateTo = d.takeIf { x -> x.isAfter(date) }
                    }
                    pickDate = null
                }) { Text("Готово") }
            },
        ) { DatePicker(state) }
    }
    if (confirmDelete && orig != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Удалить соревнование?") },
        text = { Text("Заявки удалятся. Уже внесённые результаты останутся в карточках спортсменов.") },
        confirmButton = { TextButton({ confirmDelete = false; st.deleteCompetition(orig.id); nav.back(); nav.back() }) { Text("Удалить") } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Отмена") } },
    )
}

// ---------------- Карточка соревнования ----------------

private fun inAges(c: Competition, a: Athlete): Boolean {
    if (c.ages.isEmpty()) return true
    return AgeGroup.of(a.ageInYear(c.date.year)).code in c.ages
}

@Composable
fun CompetitionDetail(id: String) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val c = st.competition(id) ?: return
    var addFor by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().background(C.Bg)) {
        TopBar(c.name, onBack = { nav.back() }) {
            Text("✎", color = Color.White, fontSize = 20.sp, modifier = Modifier.clickable { nav.go(Route.CompEdit(c.id)) }.padding(12.dp))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                AppCard {
                    Text("${c.datesTitle} · ${c.place.ifBlank { "место не указано" }}", fontWeight = FontWeight.Bold, color = C.Navy)
                    Text("${c.level.title} · бассейн ${c.track} м", color = C.Muted, fontSize = 13.sp)
                    if (c.ages.isNotEmpty()) Text("Возраста: " + c.ages.joinToString(", ") { code ->
                        AgeGroup.ofCode(code)?.let { "${it.title} (${it.years(c.date.year)})" } ?: code
                    }, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            c.finished() -> "✓ Все результаты внесены — соревнование в «Прошедших»"
                            c.allFilled -> "Результаты внесены. Соревнование перейдёт в «Прошедшие» после ${formatDate(c.endDate)}."
                            else -> "Внесено: ${c.filledCount} из ${c.entries.size}. Когда соревнование закончится и данные будут у всех, оно перейдёт в «Прошедшие»."
                        },
                        fontSize = 12.sp, color = if (c.finished()) C.Green else C.Muted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedButton({ shareText(ctx, startList(st, c)) }, Modifier.weight(1f)) { Text("Заявка", fontSize = 13.sp) }
                        OutlinedButton({ shareText(ctx, protocol(st, c)) }, Modifier.weight(1f)) { Text("Протокол", fontSize = 13.sp) }
                    }
                }
            }
            val byDay = c.disciplines.groupBy { c.dayOf(it) }.toSortedMap()
            byDay.forEach { (day, ds) ->
                if (c.multiDay) item(key = "day$day") {
                    Text("День ${c.days.indexOf(day) + 1} · ${formatDate(day)}", fontWeight = FontWeight.ExtraBold, color = C.Sky, fontSize = 15.sp,
                        modifier = Modifier.padding(start = 20.dp, top = 16.dp))
                }
                ds.forEach { d ->
                    val relay = isRelay(st, d)
                    val entries = c.entries.filter { it.discipline == d }
                    item(key = "h$d") {
                        SectionTitle("${st.norms.disciplineName(d)} · ${entries.size}") {
                            Text(if (relay) "＋ Команда" else "＋ Спортсмен", color = C.Sky, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                modifier = Modifier.clickable { if (relay) nav.go(Route.TeamEdit(c.id, d, null)) else addFor = d }.padding(8.dp))
                        }
                    }
                    if (entries.isEmpty()) item(key = "e$d") {
                        Text(if (relay) "Нет заявленных команд" else "Нет заявленных спортсменов", color = C.Muted, fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 24.dp))
                    }
                    items(entries.sortedWith(compareBy({ it.place ?: 999 }, { it.best?.seconds ?: 1e9 })), key = { it.id }) { e ->
                        EntryRow(c, e) { nav.go(Route.EntryEdit(c.id, e.id)) }
                    }
                }
            }
            item { Spacer(Modifier.height(40.dp)) }
        }
    }
    addFor?.let { d -> AddAthletesDialog(c, d) { addFor = null } }
}

/** Результат-рекорд из лучшего забега (для одиночной заявки). */
private fun bestResult(st: AppState, e: Entry): Pair<Athlete, Result>? {
    if (e.isTeam) return null
    val a = st.athlete(e.athleteId) ?: return null
    val run = e.best ?: return null
    val r = run.results[a.id]?.let { rid -> a.results.firstOrNull { it.id == rid } } ?: return null
    return a to r
}

@Composable
private fun EntryRow(c: Competition, e: Entry, onClick: () -> Unit) {
    val st = LocalApp.current
    val best = e.best
    val br = bestResult(st, e)
    val rank = br?.let { (a, r) -> st.q.evaluate(a, r).rankIndex?.let { st.norms.ranks[it] } }
    val pb = br?.let { (a, r) -> st.q.isPb(a, r) } == true
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(Color.White)
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (e.isTeam) {
                Text(e.teamName.ifBlank { "Команда" }, fontWeight = FontWeight.Bold)
                Text(e.team.mapIndexed { i, id -> "${i + 1}. ${st.athlete(id)?.name ?: "—"}" }.joinToString("  "), fontSize = 12.sp, color = C.Muted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            } else {
                val a = st.athlete(e.athleteId)
                Text(a?.name ?: "—", fontWeight = FontWeight.Bold)
                if (a != null) Text("${a.birthYear} г. р." + if (!inAges(c, a)) " · ⚠ не в заявленных возрастах" else "", fontSize = 12.sp,
                    color = if (inAges(c, a)) C.Muted else C.Alert)
            }
            if (e.runs.size > 1) Text(e.runs.joinToString(" · ") { r -> "${r.round.title}: " + (r.seconds?.let { formatTime(it, r.timing == Timing.HAND) } ?: r.mark.short.ifEmpty { "—" }) },
                fontSize = 11.sp, color = C.Navy, maxLines = 2)
        }
        when {
            best != null -> {
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (pb) { Pill("PB", C.Red); Spacer(Modifier.width(4.dp)) }
                        Text(formatTime(best.seconds!!, best.timing == Timing.HAND), fontWeight = FontWeight.Black, color = C.Navy, fontSize = 17.sp)
                    }
                    e.place?.let { Text("$it место", fontSize = 12.sp, color = C.Red) }
                }
                if (!e.isTeam) { Spacer(Modifier.width(8.dp)); RankBadge(rank, 34.dp) }
            }
            e.runs.any { it.mark != Mark.NONE } -> Text(e.runs.first { it.mark != Mark.NONE }.mark.short, color = C.Muted, fontWeight = FontWeight.Bold)
            else -> Text("внести", color = C.Sky, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AddAthletesDialog(c: Competition, discipline: String, onClose: () -> Unit) {
    val st = LocalApp.current
    val already = c.entries.filter { it.discipline == discipline && !it.isTeam }.map { it.athleteId }.toSet()
    val candidates = st.data.group.filter { st.norms.variants(it.sex, discipline).isNotEmpty() && it.id !in already }
        .sortedWith(compareBy({ !inAges(c, it) }, { it.name }))
    val picked = remember { mutableStateListOf<String>() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("${st.norms.disciplineName(discipline)}: заявить") },
        text = {
            if (candidates.isEmpty()) Text("Все подходящие спортсмены группы уже заявлены или в группе нет спортсменов.")
            else Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                candidates.forEach { a ->
                    Row(Modifier.fillMaxWidth().clickable { if (a.id in picked) picked.remove(a.id) else picked.add(a.id) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(a.id in picked, { if (it) picked.add(a.id) else picked.remove(a.id) })
                        Column {
                            Text(a.name)
                            val g = AgeGroup.of(a.ageInYear(c.date.year))
                            Text("${a.birthYear} г. р. · ${g.title}" + if (!inAges(c, a)) " · не в заявленных возрастах" else "",
                                fontSize = 12.sp, color = if (inAges(c, a)) C.Muted else C.Alert)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ st.addEntries(c.id, discipline, picked); onClose() }, enabled = picked.isNotEmpty()) { Text("Добавить (${picked.size})") } },
        dismissButton = { TextButton(onClose) { Text("Отмена") } },
    )
}

// ---------------- Эстафетная команда ----------------

@Composable
fun TeamScreen(compId: String, discipline: String, entryId: String?) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val c = st.competition(compId) ?: return
    val orig = entryId?.let { id -> c.entries.firstOrNull { it.id == id } }
    val mixed = isMixed(discipline)
    var sex by remember { mutableStateOf(orig?.team?.firstOrNull()?.let { st.athlete(it)?.sex } ?: Sex.M) }
    var name by remember { mutableStateOf(orig?.teamName ?: "Команда ${c.entries.count { it.discipline == discipline } + 1}") }
    val legs = remember { mutableStateListOf<String?>().apply { addAll((orig?.team ?: emptyList<String>()) + List(4) { null }); while (size > 4) removeAt(lastIndex) } }
    val pool = st.data.group.filter { mixed || it.sex == sex }.sortedBy { it.name }
    val none = Athlete(id = "", name = "— не выбран —", sex = Sex.M, birthYear = 0)

    Column(Modifier.fillMaxSize().background(C.Bg)) {
        TopBar(st.norms.disciplineName(discipline), onBack = { nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp, 12.dp, 16.dp, 40.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Название команды") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (!mixed) {
                Spacer(Modifier.height(8.dp))
                Choice(listOf(Sex.M to "Мужская", Sex.F to "Женская"), sex) { sex = it; for (i in legs.indices) if (legs[i] != null && st.athlete(legs[i]!!)?.sex != it) legs[i] = null }
            } else Text("Смешанная эстафета: 2 мужчины и 2 женщины", fontSize = 12.sp, color = C.Muted, modifier = Modifier.padding(top = 6.dp))
            SectionTitle("Этапы")
            Text(
                "По ЕВСК норматив в эстафете выполняет только спортсмен 1-го этапа" +
                    (if (discipline.startsWith("relay_medley")) " (плывёт на спине)." else "."),
                fontSize = 12.sp, color = C.Muted, modifier = Modifier.padding(bottom = 4.dp),
            )
            for (i in 0 until 4) {
                val cur = legs[i]?.let { id -> pool.firstOrNull { it.id == id } } ?: none
                Picker("${i + 1}-й этап", cur, listOf(none) + pool.filter { it.id !in legs || it.id == legs[i] },
                    { if (it.id.isEmpty()) it.name else "${it.name}, ${it.birthYear}" }, Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    legs[i] = it.id.ifEmpty { null }
                }
            }
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Сохранить") {
                val team = legs.filterNotNull()
                when {
                    team.size < 4 -> toast(ctx, "Выберите спортсменов на все 4 этапа")
                    mixed && team.count { st.athlete(it)?.sex == Sex.M } != 2 -> toast(ctx, "В смешанной эстафете — 2 мужчины и 2 женщины")
                    else -> {
                        st.saveTeam(c.id, (orig ?: Entry(discipline = discipline)).copy(team = team.toMutableList(), teamName = name.trim()))
                        nav.back()
                    }
                }
            }
            if (orig != null) TextButton({ st.removeEntry(c.id, orig.id); nav.back() }, Modifier.padding(top = 8.dp)) { Text("Снять команду с заявки", color = C.Alert) }
        }
    }
}

// ---------------- Забеги заявки ----------------

private class RunDraft(r: Run) {
    val id = r.id
    var round by mutableStateOf(r.round)
    var time by mutableStateOf(r.seconds?.let { formatTime(it, r.timing == Timing.HAND) } ?: "")
    var timing by mutableStateOf(r.timing)
    var place by mutableStateOf(r.place?.toString() ?: "")
    var wind by mutableStateOf(r.wind?.toString()?.replace('.', ',') ?: "")
    var mark by mutableStateOf(r.mark)
    var leg1 by mutableStateOf(r.leg1?.let { formatTime(it) } ?: "")
    fun toRun() = Run(
        id = id, round = round, seconds = if (mark == Mark.NONE) parseTime(time) else null, timing = timing,
        place = place.toIntOrNull(), wind = wind.replace(',', '.').replace("+", "").replace("−", "-").toDoubleOrNull(), mark = mark,
        leg1 = if (mark == Mark.NONE) parseTime(leg1) else null,
    )
}

@Composable
fun EntryScreen(compId: String, entryId: String) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val c = st.competition(compId) ?: return
    val e = c.entries.firstOrNull { it.id == entryId } ?: return
    val members = e.members.mapNotNull { st.athlete(it) }
    val first = members.firstOrNull() ?: return
    val runs = remember { mutableStateListOf<RunDraft>().apply { addAll(e.runs.ifEmpty { listOf(Run()) }.map(::RunDraft)) } }
    val timingChoice = st.norms.timingChoice(first.sex, e.discipline)
    val wind400 = st.norms.hasWind(first.sex, e.discipline) && c.track == 400
    val day = c.dayOf(e.discipline)

    Column(Modifier.fillMaxSize().background(C.Bg)) {
        TopBar(st.norms.disciplineName(e.discipline), onBack = { nav.back() }) {
            if (e.isTeam) Text("Состав", color = Color.White, fontSize = 13.sp,
                modifier = Modifier.clickable { nav.go(Route.TeamEdit(c.id, e.discipline, e.id)) }.padding(12.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp, 12.dp, 16.dp, 40.dp)) {
            if (e.isTeam) {
                Text(e.teamName.ifBlank { "Команда" }, fontWeight = FontWeight.ExtraBold, color = C.Navy, fontSize = 18.sp)
                members.forEachIndexed { i, a -> Text("${i + 1}-й этап: ${a.name}", fontSize = 13.sp) }
            } else {
                Text(first.name, fontWeight = FontWeight.ExtraBold, color = C.Navy, fontSize = 18.sp)
                Text("${first.birthYear} г. р.", color = C.Muted, fontSize = 13.sp)
            }
            Text("${c.name} · ${formatDate(day)}", color = C.Muted, fontSize = 13.sp)

            runs.forEachIndexed { idx, r ->
                val secs = parseTime(if (e.isTeam) r.leg1 else r.time)
                val preview = if (secs != null && r.mark == Mark.NONE) st.q.evaluate(first, Result(
                    id = "preview", discipline = e.discipline, seconds = secs, timing = r.timing,
                    track = if (st.norms.tracksFor(first.sex, e.discipline).isEmpty()) null else c.track,
                    age = first.defaultAgeGroup(day.year), wind = r.wind.replace(',', '.').toDoubleOrNull(), date = day, level = c.level,
                    status = Status.CONFIRMED,
                )) else null
                Column(
                    Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(Color.White)
                        .border(1.dp, C.Line, RoundedCornerShape(16.dp)).padding(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Заплыв ${idx + 1}", fontWeight = FontWeight.Bold, color = C.Navy, modifier = Modifier.weight(1f))
                        if (runs.size > 1) Text("Удалить", color = C.Alert, fontSize = 13.sp, modifier = Modifier.clickable { runs.removeAt(idx) }.padding(6.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Round.entries.forEach { rd -> FilterChip(selected = r.round == rd, onClick = { r.round = rd }, label = { Text(rd.title, fontSize = 12.sp) }) }
                    }
                    OutlinedTextField(r.time, { r.time = it; if (it.isNotBlank()) r.mark = Mark.NONE }, label = { Text(if (e.isTeam) "Время команды" else "Время") }, singleLine = true,
                        placeholder = { Text("28,45 или 2,05,40") },
                        textStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Black, color = C.Navy),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    if (e.isTeam) OutlinedTextField(r.leg1, { r.leg1 = it; if (it.isNotBlank()) r.mark = Mark.NONE },
                        label = { Text("1-й этап: ${first.name}") }, singleLine = true,
                        supportingText = { Text("По этому времени считается норматив спортсмена 1-го этапа") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    if (timingChoice) Choice(listOf(Timing.AUTO to "Электронный", Timing.HAND to "Ручной"), r.timing) { r.timing = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(r.place, { r.place = it.filter(Char::isDigit).take(4) }, label = { Text("Место") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                        if (wind400) OutlinedTextField(r.wind, { r.wind = it }, label = { Text("Ветер, м/с") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    preview?.let { ev ->
                        Text(ev.rankIndex?.let { "Соответствует: ${st.norms.ranks[it]}" } ?: "Ниже норматива III юн.",
                            fontWeight = FontWeight.Bold, color = C.Navy, modifier = Modifier.padding(top = 6.dp))
                        ev.warnings.forEach { Text("⚠ $it", fontSize = 12.sp, color = C.Alert) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Отметка:", fontSize = 12.sp, color = C.Muted)
                        listOf(Mark.DNS, Mark.DNF, Mark.DQ).forEach { m ->
                            FilterChip(selected = r.mark == m, onClick = { r.mark = if (r.mark == m) Mark.NONE else m; if (r.mark != Mark.NONE) r.time = "" },
                                label = { Text(m.short) })
                        }
                    }
                }
            }
            OutlinedButton({
                runs += RunDraft(Run(round = if (runs.any { it.round == Round.HEAT }) Round.FINAL else Round.HEAT, timing = runs.last().timing))
                if (runs.size == 2 && runs[0].round == Round.NONE) runs[0].round = Round.HEAT
            }, Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("＋ Ещё заплыв (полуфинал, финал)") }
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Сохранить") {
                if (runs.any { (it.time.isNotBlank() && parseTime(it.time) == null) || (it.leg1.isNotBlank() && parseTime(it.leg1) == null) }) {
                    toast(ctx, "Время в формате 28,45 или 2,05,40"); return@PrimaryButton
                }
                st.setRuns(c.id, e.id, runs.map { it.toRun() }.filter { it.filled || runs.size == 1 }.ifEmpty { emptyList() })
                nav.back()
            }
            if (!e.isTeam) TextButton({ st.removeEntry(c.id, e.id); nav.back() }, Modifier.padding(top = 8.dp)) { Text("Снять с заявки", color = C.Alert) }
            Text("Результаты заплывов попадают в карточки спортсменов как подтверждённые тренером. " +
                "В эстафете норматив засчитывается только по времени 1-го этапа — его получает спортсмен, стартовавший первым.",
                fontSize = 11.sp, color = C.Muted, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

// ---------------- Тексты для отправки ----------------

private fun header(c: Competition) =
    "${c.name}\n${c.datesTitle}, ${c.place.ifBlank { "—" }} · ${c.level.title} · бассейн ${c.track} м" +
        (if (c.ages.isNotEmpty()) "\nВозраста: " + c.ages.joinToString(", ") { AgeGroup.ofCode(it)?.title ?: it } else "")

private fun discTitle(st: AppState, c: Competition, d: String) =
    st.norms.disciplineName(d) + if (c.multiDay) " (${formatDate(c.dayOf(d))})" else ""

private fun startList(st: AppState, c: Competition): String = buildString {
    append("ЗАЯВКА\n").append(header(c)).append("\nТренер: ${st.data.coach?.name ?: ""}\n")
    c.disciplines.sortedBy { c.dayOf(it) }.forEach { d ->
        val es = c.entries.filter { it.discipline == d }
        if (es.isEmpty()) return@forEach
        append("\n").append(discTitle(st, c, d)).append(":\n")
        es.forEachIndexed { i, e ->
            if (e.isTeam) append("${i + 1}. ${e.teamName}: ${e.team.mapNotNull { st.athlete(it)?.name }.joinToString(", ")}\n")
            else st.athlete(e.athleteId)?.let { append("${i + 1}. ${it.name}, ${it.birthYear} г. р.\n") }
        }
    }
}

private fun protocol(st: AppState, c: Competition): String = buildString {
    append("РЕЗУЛЬТАТЫ\n").append(header(c)).append("\n")
    c.disciplines.sortedBy { c.dayOf(it) }.forEach { d ->
        val es = c.entries.filter { it.discipline == d }
        if (es.isEmpty()) return@forEach
        append("\n").append(discTitle(st, c, d)).append(":\n")
        es.sortedWith(compareBy({ it.place ?: 999 }, { it.best?.seconds ?: 1e9 })).forEach { e ->
            val who = if (e.isTeam) "${e.teamName} (${e.team.mapNotNull { st.athlete(it)?.name }.joinToString(", ")})"
            else st.athlete(e.athleteId)?.let { "${it.name} (${it.birthYear})" } ?: "—"
            val runsText = e.runs.joinToString("; ") { r ->
                val label = if (e.runs.size > 1 || r.round != Round.NONE) "${r.round.title}: " else ""
                label + when {
                    r.mark != Mark.NONE -> r.mark.title.lowercase()
                    r.seconds != null -> formatTime(r.seconds!!, r.timing == Timing.HAND) +
                        (r.leg1?.let { " (1-й этап ${formatTime(it)})" } ?: "") + (r.place?.let { " · $it место" } ?: "")
                    else -> "нет результата"
                }
            }.ifEmpty { "нет результата" }
            val extra = bestResult(st, e)?.let { (a, r) ->
                listOfNotNull(st.q.evaluate(a, r).rankIndex?.let { st.norms.ranks[it] }, if (st.q.isPb(a, r)) "PB" else null).joinToString(", ")
            }?.takeIf { it.isNotEmpty() }?.let { " [$it]" } ?: ""
            append("$who — $runsText$extra\n")
        }
    }
}
