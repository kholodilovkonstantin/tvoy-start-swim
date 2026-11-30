package ru.tvoystart.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.tvoystart.data.DocsWatcher
import ru.tvoystart.data.FederationWatcher
import ru.tvoystart.data.Exchange
import ru.tvoystart.model.AgeGroup
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.Level
import ru.tvoystart.model.Result
import ru.tvoystart.model.Status
import ru.tvoystart.model.Timing
import ru.tvoystart.model.formatDate
import ru.tvoystart.model.formatTime
import ru.tvoystart.model.parseTime
import ru.tvoystart.ui.AppCard
import ru.tvoystart.ui.Avatar
import ru.tvoystart.ui.C
import ru.tvoystart.ui.Choice
import ru.tvoystart.ui.GapBar
import ru.tvoystart.ui.LanesHeader
import ru.tvoystart.ui.LocalApp
import ru.tvoystart.ui.LocalNav
import ru.tvoystart.ui.Picker
import ru.tvoystart.ui.RankBadge
import ru.tvoystart.ui.Route
import ru.tvoystart.ui.SectionTitle
import ru.tvoystart.ui.shareFiles
import ru.tvoystart.ui.shareText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoachGroup() {
    val st = LocalApp.current
    val nav = LocalNav.current
    val coach = st.data.coach ?: return
    var paste by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf<Athlete?>(null) }
    val rows = st.data.group.map { it to st.q.main(it) }.sortedBy { it.second?.gap ?: Double.MAX_VALUE }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                LanesHeader(180.dp) {
                    Column(Modifier.fillMaxSize()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(coach.photo?.let(st.store::abs), coach.name)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(coach.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                Text(listOf(coach.organization, coach.city).filter { it.isNotBlank() }.joinToString(" · "), color = Color.White.copy(alpha = .7f))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text("В группе: ${st.data.group.size} · ждут подтверждения: ${st.pendingCount}", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(22.dp))
                    }
                }
            }
            st.data.normsBanner?.let { b -> item { NormsBanner(b) { st.dismissBanner() } } }
            item {
                SectionTitle("Ближе всех к разряду") {
                    Text("Вставить код", color = C.Sky, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { paste = true }.padding(8.dp))
                    Text("＋", color = C.Navy, fontSize = 22.sp, modifier = Modifier.clickable { nav.go(Route.EditAthlete(AthleteFormMode.COACH_ADD)) }.padding(8.dp))
                }
            }
            if (rows.isEmpty()) item {
                Text("Добавьте спортсмена кнопкой «＋» или вставьте код, который спортсмен прислал из приложения.", color = C.Muted,
                    modifier = Modifier.padding(32.dp))
            }
            val year = LocalDate.now().year
            rows.groupBy { AgeGroup.of(it.first.ageInYear(year)) }.toSortedMap(compareBy { it.ordinal }).forEach { (g, list) ->
            item(key = "age-${g.code}") {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.title, fontWeight = FontWeight.ExtraBold, color = C.Sky, fontSize = 15.sp)
                    Text("  ${g.years(year)}", color = C.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("${list.size}", color = C.Navy, fontWeight = FontWeight.Bold)
                }
            }
            items(list, key = { it.first.id }) { (a, q) ->
                val pending = a.results.count { it.status == Status.PENDING }
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(Color.White)
                        .combinedClickable(onClick = { nav.go(Route.Dashboard(a.id)) }, onLongClick = { remove = a }).padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(a.photo?.let(st.store::abs), a.name, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.name, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = C.Navy)
                            Text("${q?.name ?: "—"} · ${a.birthYear} г. р.", color = C.Muted, fontSize = 13.sp)
                        }
                        if (pending > 0) Text("⏳$pending", color = C.Amber, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 8.dp))
                        RankBadge(q?.rank, 40.dp)
                    }
                    if (q?.nextRank != null && q.gap != null) {
                        Spacer(Modifier.height(10.dp))
                        GapBar(q.progress, q.rank ?: "старт", "${q.nextRank} · ${formatTime(q.nextTarget!!)}", gapText(q))
                    }
                }
            }
            }
            item { Spacer(Modifier.height(100.dp)) }
        }
    }
    if (paste) PasteCodeDialog { paste = false }
    remove?.let { a ->
        AlertDialog(
            onDismissRequest = { remove = null },
            title = { Text("Убрать ${a.name} из группы?") },
            text = { Text("Результаты спортсмена на этом телефоне будут удалены.") },
            confirmButton = { TextButton({ st.removeAthlete(a.id); remove = null }) { Text("Убрать") } },
            dismissButton = { TextButton({ remove = null }) { Text("Отмена") } },
        )
    }
}

@Composable
fun CoachQueue() {
    val st = LocalApp.current
    val ctx = LocalContext.current
    var paste by remember { mutableStateOf(false) }
    var returning by remember { mutableStateOf<Pair<Athlete, Result>?>(null) }
    val items = st.data.group.flatMap { a -> a.results.filter { it.status == Status.PENDING }.map { a to it } }.sortedByDescending { it.second.date }

    fun send(a: Athlete, r: Result) {
        val code = Exchange.decisionCode(a.id, r)
        shareText(ctx, Exchange.message(
            "${if (r.status == Status.CONFIRMED) "✅ Подтверждаю" else "↩ Возвращаю на исправление"}: ${st.norms.disciplineName(r.discipline)} ${formatTime(r.seconds)}, ${r.competition}${r.coachComment?.let { ". $it" } ?: ""}",
            code))
    }

    Column(Modifier.fillMaxSize().background(C.Bg)) {
        TopBar("Подтверждение", onBack = null) {
            Text("Вставить код", color = Color.White, fontSize = 13.sp, modifier = Modifier.clickable { paste = true }.padding(12.dp))
        }
        if (items.isEmpty()) Text(
            "Новых результатов нет.\nСпортсмен присылает результат кнопкой «Отправить тренеру» — скопируйте сообщение и нажмите «Вставить код».",
            color = C.Muted, modifier = Modifier.padding(32.dp),
        )
        LazyColumn {
            items(items, key = { it.second.id }) { (a, r) ->
                val ev = st.q.evaluate(a, r)
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RankBadge(ev.rankIndex?.let { st.norms.ranks[it] }, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(a.name, fontWeight = FontWeight.ExtraBold, color = C.Navy)
                            Text("${st.norms.disciplineName(r.discipline)} — ${t(r)}${if (r.timing == Timing.HAND) " (р/х)" else ""}", fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Text(
                                "${r.competition} · ${formatDate(r.date)} · ${r.level.title}" + (r.place?.let { " · $it место" } ?: "") +
                                    if (r.timing == Timing.HAND) " · ручной хронометраж" else "",
                                color = C.Muted, fontSize = 13.sp,
                            )
                            ev.warnings.forEach { Text("⚠ $it", fontSize = 12.sp, color = C.Alert) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton({ returning = a to r }, Modifier.weight(1f)) { Text("Вернуть") }
                        Button(
                            { st.setStatus(a.id, r.id, Status.CONFIRMED); send(a, r.copy(status = Status.CONFIRMED)) },
                            Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = C.Green),
                        ) { Text("Подтвердить") }
                    }
                }
            }
        }
    }
    if (paste) PasteCodeDialog { paste = false }
    returning?.let { (a, r) ->
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { returning = null },
            title = { Text("Что исправить?") },
            text = { OutlinedTextField(comment, { comment = it }, placeholder = { Text("Например: был ручной хронометраж") }) },
            confirmButton = {
                TextButton({
                    st.setStatus(a.id, r.id, Status.RETURNED, comment)
                    send(a, r.copy(status = Status.RETURNED, coachComment = comment.trim().ifEmpty { null }))
                    returning = null
                }) { Text("Вернуть") }
            },
            dismissButton = { TextButton({ returning = null }) { Text("Отмена") } },
        )
    }
}

@Composable
fun Settings() {
    val st = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val me = st.data.me
    var pickMain by remember { mutableStateOf(false) }
    var reset by remember { mutableStateOf(false) }
    val importNorms = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) toast(ctx, st.importNorms(uri))
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) toast(ctx, if (st.restore(uri)) "Данные восстановлены" else "Файл не подходит")
    }
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        TopBar("Профиль", onBack = null)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SectionTitle("Профиль")
            AppCard {
                Item("✎", if (st.isCoach) "Профиль тренера" else "Анкета спортсмена", if (st.isCoach) st.data.coach?.name ?: "" else me?.name ?: "") {
                    nav.go(if (st.isCoach) Route.EditCoach else Route.EditAthlete(AthleteFormMode.EDIT, me?.id))
                }
                if (!st.isCoach && me != null) {
                    HorizontalDivider(color = C.Line)
                    Item("📌", "Дисциплина для виджета", me.mainDiscipline?.let(st.norms::disciplineName) ?: "—") { pickMain = true }
                    HorizontalDivider(color = C.Line)
                    Item("📤", "Отправить профиль тренеру", "Тренер добавит вас в группу") {
                        shareText(ctx, Exchange.message("${me.name} — профиль спортсмена для группы.", Exchange.profileCode(me)))
                    }
                }
            }
            NoAdsSection()
            SectionTitle("Нормативы ЕВСК")
            AppCard {
                Item("⚖", "Таблица ${st.norms.version}", st.norms.source) {}
                HorizontalDivider(color = C.Line)
                Item("🌐", "Раздел «ЕВСК» на сайте ВФП", "Официальная таблица норм и прежние редакции") { openUrl(ctx, FederationWatcher.PAGE) }
                HorizontalDivider(color = C.Line)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Item("⟳", "Проверить сейчас",
                            "Приложение само раз в месяц проверяет официальные источники: приказы Минспорта на портале правовой информации " +
                                "и раздел «ЕВСК» на сайте Всероссийской федерации плавания. " +
                                "Последняя проверка: ${st.data.lastNormsCheck?.let(::formatDate) ?: "ещё не было"}") {
                            scope.launch { toast(ctx, st.checkNorms()) }
                        }
                    }
                    if (st.checkingNorms) CircularProgressIndicator(Modifier.padding(8.dp))
                }
                HorizontalDivider(color = C.Line)
                Item("⤒", "Загрузить таблицу нормативов из файла", "Если вам прислали обновлённую таблицу (.json)") { importNorms.launch(arrayOf("*/*")) }
            }
            if (st.data.docAlerts.isNotEmpty()) {
                SectionTitle("Новые официальные документы")
                st.data.docAlerts.sortedByDescending { it.date }.forEach { d ->
                    AppCard(border = if (d.relevance == 2) C.Alert else C.Amber) {
                        Text(d.title, fontWeight = FontWeight.Bold, color = C.Navy)
                        Text("«${d.name}»", fontSize = 13.sp)
                        Text(
                            if (d.relevance == 2) "Может изменить нормативы по плаванию. Пока расчёт идёт по таблице ${st.norms.version}."
                            else "Меняет общие правила присвоения разрядов (положение о ЕВСК).",
                            fontSize = 12.sp, color = C.Muted,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                            OutlinedButton({ openUrl(ctx, d.url) }, Modifier.weight(1f)) { Text("Открыть") }
                            OutlinedButton({ st.dismissDoc(d.eo) }, Modifier.weight(1f)) { Text("Понятно") }
                        }
                    }
                }
            }
            SectionTitle("Документы-основания")
            AppCard {
                DocsWatcher.baseDocs.forEachIndexed { i, d ->
                    if (i > 0) HorizontalDivider(color = C.Line)
                    Item("📄", d.title, d.name) { openUrl(ctx, d.url) }
                }
            }
            SectionTitle("Данные")
            AppCard {
                Item("☁", "Резервная копия", "Сохраните файл в Яндекс Диск / Облако Mail / Google Диск / мессенджер") {
                    shareFiles(ctx, listOf(st.store.backupFile()), "Резервная копия «Твой старт · Плавание»")
                }
                HorizontalDivider(color = C.Line)
                Item("⤓", "Восстановить из копии", "Выберите файл tvoy_start_swim_backup_….json") { restore.launch(arrayOf("*/*")) }
                HorizontalDivider(color = C.Line)
                Item("⇄", "Сменить роль / начать заново", "Все данные на телефоне будут удалены") { reset = true }
            }
            Text(
                "Независимое приложение. Расчёт квалификации справочный: спортивные разряды и звания присваиваются официально в порядке, установленном Положением о ЕВСК.",
                fontSize = 11.sp, color = C.Muted, modifier = Modifier.padding(20.dp),
            )
        }
    }
    if (pickMain && me != null) AlertDialog(
        onDismissRequest = { pickMain = false },
        title = { Text("Дисциплина для виджета") },
        text = {
            Column {
                me.disciplines.forEach { d ->
                    Text(st.norms.disciplineName(d), fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable {
                        st.setMainDiscipline(me.id, d); pickMain = false
                    }.padding(vertical = 10.dp))
                }
            }
        },
        confirmButton = { TextButton({ pickMain = false }) { Text("Закрыть") } },
    )
    if (reset) AlertDialog(
        onDismissRequest = { reset = false },
        title = { Text("Удалить все данные?") },
        text = { Text("Сначала сделайте резервную копию, если данные нужны.") },
        confirmButton = { TextButton({ reset = false; st.resetAll() }) { Text("Удалить") } },
        dismissButton = { TextButton({ reset = false }) { Text("Отмена") } },
    )
}

@Composable
private fun Item(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 20.sp, color = C.Navy, modifier = Modifier.width(36.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotEmpty()) Text(subtitle, fontSize = 12.sp, color = C.Muted)
        }
    }
}

fun openUrl(ctx: android.content.Context, url: String) {
    try {
        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) { toast(ctx, "Нет браузера для открытия ссылки") }
}

/** Карточка «Без рекламы навсегда» в профиле. */
@Composable
private fun NoAdsSection() {
    val st = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Сборка без RuStore Pay (аккаунт физлица): покупки нет — карточку показываем только детям и купившим.
    if (!st.canBuy && !st.adFree && !st.isChildProfile) return
    SectionTitle("Реклама")
    AppCard(border = if (st.adFree) C.Sky else null) {
        when {
            st.adFree -> Item("✓", "Без рекламы навсегда", "Покупка активна. Спасибо, что поддерживаете приложение!") {}
            st.isChildProfile -> Item("🛡", "Рекламы нет", "В профилях детей младше 14 лет реклама не показывается") {}
            else -> {
                Text("Без рекламы навсегда — ${st.noAdsPrice}", fontWeight = FontWeight.Bold, color = C.Navy, fontSize = 16.sp)
                Text(
                    "Один платёж на весь срок владения приложением, без продления и списаний. " +
                        "Покупка привязана к вашему аккаунту RuStore и восстанавливается после переустановки.",
                    fontSize = 13.sp, color = C.Muted, modifier = Modifier.padding(top = 4.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            val activity = ctx.findActivity() ?: return@Button
                            scope.launch { toast(ctx, st.buyNoAds(activity)) }
                        },
                        enabled = !st.buying,
                        colors = ButtonDefaults.buttonColors(containerColor = C.Red),
                        modifier = Modifier.weight(1f),
                    ) { Text("Купить за ${st.noAdsPrice}") }
                    OutlinedButton({ scope.launch { toast(ctx, st.restorePurchase()) } }, Modifier.weight(1f)) { Text("Восстановить") }
                }
                if (st.buying) CircularProgressIndicator(Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally))
            }
        }
    }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
