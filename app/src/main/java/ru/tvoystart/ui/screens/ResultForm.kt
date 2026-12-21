package ru.tvoystart.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.tvoystart.data.Exchange
import ru.tvoystart.model.Level
import ru.tvoystart.model.Result
import ru.tvoystart.model.Status
import ru.tvoystart.model.Timing
import ru.tvoystart.model.formatDate
import ru.tvoystart.model.formatTime
import ru.tvoystart.model.parseTime
import ru.tvoystart.ui.Achievement
import ru.tvoystart.ui.AchievementDialog
import ru.tvoystart.ui.C
import ru.tvoystart.ui.Choice
import ru.tvoystart.ui.LocalApp
import ru.tvoystart.ui.LocalNav
import ru.tvoystart.ui.Picker
import ru.tvoystart.ui.RankBadge
import ru.tvoystart.ui.SectionTitle
import ru.tvoystart.ui.openFile
import ru.tvoystart.ui.rememberBitmap
import ru.tvoystart.ui.shareText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Фиксация результата после соревнований. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultForm(athleteId: String, resultId: String?, presetDiscipline: String?) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val a = st.athlete(athleteId) ?: return
    val orig = resultId?.let { id -> a.results.firstOrNull { it.id == id } }
    val norms = st.norms

    var disc by remember { mutableStateOf(orig?.discipline ?: presetDiscipline ?: a.mainDiscipline ?: a.disciplines.first()) }
    var time by remember { mutableStateOf(orig?.let(::t) ?: "") }
    var timing by remember { mutableStateOf(orig?.timing ?: Timing.AUTO) }
    var track by remember { mutableStateOf(orig?.track ?: 400) }
    var age by remember { mutableStateOf(orig?.age ?: a.defaultAgeGroup(LocalDate.now().year)) }
    var water by remember { mutableStateOf(orig?.water ?: true) }
    var wind by remember { mutableStateOf(orig?.wind?.toString()?.replace('.', ',') ?: "") }
    var comp by remember { mutableStateOf(orig?.competition ?: "") }
    var date by remember { mutableStateOf(orig?.date ?: LocalDate.now()) }
    var level by remember { mutableStateOf(orig?.level ?: Level.CITY) }
    var place by remember { mutableStateOf(orig?.place?.toString() ?: "") }
    val photos = remember { mutableStateListOf<String>().apply { addAll(orig?.photos ?: emptyList()) } }
    val videos = remember { mutableStateListOf<String>().apply { addAll(orig?.videos ?: emptyList()) } }
    var showDate by remember { mutableStateOf(false) }
    var askSend by remember { mutableStateOf<Result?>(null) }
    var achievement by remember { mutableStateOf<Achievement?>(null) }
    var celebrated by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Result?>(null) }

    fun finish() {
        if (celebrated) st.maybeAskRate(afterAchievement = true)
        nav.back()
    }

    fun afterSave() {
        val r = saved ?: return finish()
        if (!st.isCoach && a.coachConfirms && r.status == Status.OWN) askSend = r else finish()
    }

    val tracks = norms.tracksFor(a.sex, disc)
    val ages = norms.agesFor(a.sex, disc)
    val hasHand = norms.hasHand(a.sex, disc)
    val hasAuto = norms.hasAuto(a.sex, disc)
    val timingChoice = norms.timingChoice(a.sex, disc)
    if (!hasAuto) timing = Timing.HAND
    if (!hasHand && !timingChoice) timing = Timing.AUTO
    if (age !in ages) age = if ("adult" in ages) "adult" else ages.firstOrNull() ?: "adult"
    val windApplies = norms.hasWind(a.sex, disc) && (tracks.isEmpty() || track == 400)

    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        uris.forEach { u -> st.store.importMedia(u, "results")?.let(photos::add) }
    }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) st.store.importMedia(u, "results")?.let(videos::add)
    }

    fun draft() = Result(
        id = orig?.id ?: ru.tvoystart.model.newId(),
        discipline = disc, seconds = parseTime(time) ?: 0.0, timing = timing,
        track = if (tracks.isEmpty()) null else track, age = age,
        water = if (norms.hasWater(a.sex, disc)) water else null,
        wind = wind.replace(',', '.').replace("−", "-").replace("+", "").toDoubleOrNull(),
        competition = comp.trim(), date = date, level = level, place = place.toIntOrNull(),
        photos = photos.toMutableList(), videos = videos.toMutableList(),
        status = orig?.status ?: Status.OWN, coachComment = orig?.coachComment,
    )

    fun save() {
        if (comp.isBlank()) return toast(ctx, "Укажите название соревнований")
        if (parseTime(time) == null) return toast(ctx, "Время в формате 12,34 или 2,05,40")
        val r = draft()
        val changed = orig != null && (orig.seconds != r.seconds || orig.discipline != r.discipline)
        when {
            st.isCoach -> r.status = Status.CONFIRMED
            orig == null || (changed && orig.status != Status.DECLARED) -> r.status = Status.OWN
        }
        (orig?.photos.orEmpty() + orig?.videos.orEmpty()).filter { it !in photos && it !in videos }.forEach(st.store::deleteMedia)
        val ach = if (orig == null || changed) Achievement.detect(st.q, norms, a, r) else null
        st.saveResult(a.id, r)
        saved = r
        if (ach != null) { celebrated = true; achievement = ach } else afterSave()
    }

    Column(Modifier.fillMaxSize().background(C.Bg)) {
        TopBar(if (orig == null) "Новый результат" else "Результат", onBack = { nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp, 0.dp, 16.dp, 40.dp)) {
            if (st.isCoach) Text(a.name, fontWeight = FontWeight.ExtraBold, color = C.Navy, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp))
            SectionTitle("Соревнование")
            OutlinedTextField(comp, { comp = it }, label = { Text("Название соревнований") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    OutlinedTextField(formatDate(date), {}, readOnly = true, label = { Text("Дата") }, modifier = Modifier.fillMaxWidth())
                    Box(Modifier.matchParentSize().clickable { showDate = true })
                }
                Spacer(Modifier.width(12.dp))
                OutlinedTextField(place, { place = it.filter(Char::isDigit).take(4) }, label = { Text("Место") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(110.dp))
            }
            Spacer(Modifier.height(12.dp))
            Picker("Уровень", level, Level.entries, { "${it.title} · ${it.hint}" }, Modifier.fillMaxWidth()) { level = it }

            SectionTitle("Дисциплина и время")
            Picker("Дисциплина", disc, (a.disciplines + disc).distinct(), norms::disciplineName, Modifier.fillMaxWidth()) {
                disc = it; age = a.defaultAgeGroup(date.year)
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                time, { time = it }, label = { Text("Время") }, placeholder = { Text("12,34 или 2,05,40") }, singleLine = true,
                textStyle = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Black, color = C.Navy),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
            )
            if (timingChoice) {
                Spacer(Modifier.height(10.dp))
                Choice(listOf(Timing.AUTO to "Электронный", Timing.HAND to "Ручной"), timing) { timing = it }
                Text("Хронометраж. Для МСМК и МС — только электронный", fontSize = 11.sp, color = C.Muted)
            }
            if (tracks.size > 1) {
                Spacer(Modifier.height(6.dp))
                Choice(listOf(400 to "Стадион (круг 400 м)", 200 to "Манеж (круг 200 м)"), track) { track = it }
            }
            if (ages.size > 1) {
                Spacer(Modifier.height(10.dp))
                Picker("Возрастная группа", age, ages, { norms.ageCondition(a.sex, disc, it) }, Modifier.fillMaxWidth()) { age = it }
            }
            if (norms.hasWater(a.sex, disc)) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("С ямой с водой", Modifier.weight(1f)); Switch(water, { water = it })
                }
            }
            if (windApplies) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(wind, { wind = it }, label = { Text("Ветер, м/с (необязательно)") }, placeholder = { Text("+1,2 или −0,5") },
                    supportingText = { Text("Для МС и МСМК — не более +2,0 м/с") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            if (parseTime(time) != null) Preview(a, draft())

            SectionTitle("Фото и видео")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                photos.forEach { p -> MediaThumb(p, false, onOpen = { openFile(ctx, st.store.abs(p), "image/*") }) { photos.remove(p) } }
                videos.forEach { p -> MediaThumb(p, true, onOpen = { openFile(ctx, st.store.abs(p), "video/*") }) { videos.remove(p) } }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton({ pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f)) { Text("＋ Фото") }
                OutlinedButton({ pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }, Modifier.weight(1f)) { Text("＋ Видео") }
            }
            Text("Файлы хранятся в архиве приложения на телефоне. Копию можно сохранить в Яндекс Диск, Облако Mail или Google Диск через меню результата «⋮».",
                fontSize = 11.sp, color = C.Muted, modifier = Modifier.padding(top = 6.dp))
            orig?.coachComment?.let { Text("Комментарий тренера: $it", color = C.Alert, modifier = Modifier.padding(top = 12.dp)) }
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Сохранить") { save() }
        }
    }

    if (showDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showDate = false
                }) { Text("Готово") }
            },
            dismissButton = { TextButton({ showDate = false }) { Text("Отмена") } },
        ) { DatePicker(state) }
    }

    achievement?.let { ach ->
        AchievementDialog(ach) { achievement = null; afterSave() }
    }

    askSend?.let { r ->
        AlertDialog(
            onDismissRequest = { askSend = null; finish() },
            title = { Text("Отправить тренеру?") },
            text = { Text("Результат попадёт в квалификацию после подтверждения тренером.") },
            confirmButton = {
                TextButton({
                    st.setStatus(a.id, r.id, Status.PENDING)
                    shareText(ctx, Exchange.message(
                        "${a.name}: ${norms.disciplineName(r.discipline)} — ${formatTime(r.seconds)}, ${r.competition}, ${formatDate(r.date)}. Прошу подтвердить.",
                        Exchange.resultCode(a, r.copy(status = Status.PENDING))))
                    askSend = null; finish()
                }) { Text("Отправить") }
            },
            dismissButton = { TextButton({ askSend = null; finish() }) { Text("Позже") } },
        )
    }
}

@Composable
private fun Preview(a: ru.tvoystart.model.Athlete, r: Result) {
    val st = LocalApp.current
    val ev = st.q.evaluate(a, r)
    val rank = ev.rankIndex?.let { st.norms.ranks[it] }
    var next = ""
    ev.event?.let { e ->
        for (i in ((ev.rankIndex ?: e.norms.size) - 1) downTo 0) {
            val n = e.norms[i] ?: continue
            next = "До ${st.norms.ranks[i]} (${formatTime(n)}): −${formatTime(r.seconds - n)} с"
            break
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(16.dp)).background(C.Navy).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RankBadge(rank, 50.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(rank?.let { "Соответствует: $it" } ?: "Ниже норматива III юн.", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            if (next.isNotEmpty()) Text(next, color = Color.White.copy(alpha = .75f))
            ev.warnings.forEach { Text("⚠ $it", color = Color(0xFFFFC2A8), fontSize = 12.sp) }
        }
    }
}

@Composable
private fun MediaThumb(rel: String, video: Boolean, onOpen: () -> Unit, onRemove: () -> Unit) {
    val st = LocalApp.current
    val bmp = if (video) null else rememberBitmap(st.store.abs(rel), 300)
    Box(Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).background(if (video) C.Navy else C.Line).clickable(onClick = onOpen)) {
        if (bmp != null) Image(bmp, null, Modifier.size(96.dp), contentScale = ContentScale.Crop)
        if (video) Text("▶", color = Color.White, fontSize = 30.sp, modifier = Modifier.align(Alignment.Center))
        Text("✕", color = Color.White, fontSize = 14.sp, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
            .clip(RoundedCornerShape(10.dp)).background(Color(0x88000000)).clickable(onClick = onRemove).padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** Вставка кода из мессенджера (от спортсмена или тренера). */
@Composable
fun PasteCodeDialog(onClose: () -> Unit) {
    val st = LocalApp.current
    val ctx = LocalContext.current
    val clip = remember {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""
    }
    var text by remember { mutableStateOf(if (clip.contains("СТАРТ:")) clip else "") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Вставить код") },
        text = {
            Column {
                Text(if (st.isCoach) "Скопируйте сообщение спортсмена из мессенджера целиком." else "Скопируйте ответ тренера из мессенджера целиком.")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(text, { text = it }, placeholder = { Text("СТАРТ:…") }, minLines = 3, maxLines = 5, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton({ toast(ctx, st.importCode(text)); onClose() }) { Text("Применить") } },
        dismissButton = { TextButton(onClose) { Text("Отмена") } },
    )
}
