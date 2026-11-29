package ru.tvoystart.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.tvoystart.model.AppRole
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.Coach
import ru.tvoystart.model.Result
import ru.tvoystart.model.Sex
import ru.tvoystart.model.Status
import ru.tvoystart.model.Timing
import ru.tvoystart.model.groupTitles
import ru.tvoystart.model.parseTime
import ru.tvoystart.model.poolTitle
import ru.tvoystart.ui.AppCard
import ru.tvoystart.ui.Avatar
import ru.tvoystart.ui.C
import ru.tvoystart.ui.LanesHeader
import ru.tvoystart.ui.LocalApp
import ru.tvoystart.ui.LocalNav
import ru.tvoystart.ui.Picker
import ru.tvoystart.ui.SectionTitle
import java.time.LocalDate

@Composable
fun RoleSelect() {
    val st = LocalApp.current
    Column(Modifier.fillMaxSize().background(C.Bg).verticalScroll(rememberScrollState())) {
        LanesHeader(300.dp) {
            Column {
                Text("Твой старт", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Black)
                Text("ПЛАВАНИЕ", color = C.Sky, fontSize = 16.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Spacer(Modifier.height(6.dp))
                Text("Учёт достижений в плавании\nпо нормативам ЕВСК", color = Color.White.copy(alpha = .75f), fontSize = 16.sp)
            }
        }
        Text("Кто вы?", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = C.Navy, modifier = Modifier.padding(24.dp, 20.dp, 24.dp, 8.dp))
        RoleCard("🏊", C.Red, "Спортсмен", "Мои результаты, разряд и ориентир на следующую ступень") { st.setRole(AppRole.ATHLETE) }
        RoleCard("👥", C.Sky, "Тренер", "Группа спортсменов, подтверждение их результатов") { st.setRole(AppRole.COACH) }
        Text(
            "Данные хранятся только на этом телефоне. Регистрация не нужна.",
            color = C.Muted, fontSize = 12.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(24.dp).navigationBarsPadding(),
        )
    }
}

@Composable
private fun RoleCard(icon: String, color: Color, title: String, text: String, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(color), contentAlignment = Alignment.Center) {
                Text(icon, fontSize = 26.sp)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = C.Navy)
                Text(text, color = C.Muted)
            }
            Text("›", fontSize = 28.sp, color = C.Navy)
        }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(C.Navy).statusBarsPadding().height(56.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) Text("←", color = Color.White, fontSize = 24.sp, modifier = Modifier.clickable(onClick = onBack).padding(12.dp))
        else Spacer(Modifier.width(12.dp))
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
        actions()
    }
}

enum class AthleteFormMode { ONBOARDING, EDIT, COACH_ADD }

private class Known { var time by mutableStateOf(""); var hand by mutableStateOf(false); var year by mutableStateOf(LocalDate.now().year) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AthleteForm(mode: AthleteFormMode, athleteId: String?) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val orig = athleteId?.let { st.athlete(it) }
    val isNew = orig == null
    var name by remember { mutableStateOf(orig?.name ?: "") }
    var sex by remember { mutableStateOf(orig?.sex ?: Sex.M) }
    var year by remember { mutableStateOf(orig?.birthYear?.toString() ?: "") }
    val disc = remember { mutableStateListOf<String>().apply { addAll(orig?.disciplines ?: emptyList()) } }
    var photo by remember { mutableStateOf(orig?.photo) }
    var coachConfirms by remember { mutableStateOf(orig?.coachConfirms ?: (mode == AthleteFormMode.COACH_ADD)) }
    var coachName by remember { mutableStateOf(orig?.coachName ?: "") }
    var consent by remember { mutableStateOf(false) }
    val known = remember { mutableStateMapOf<String, Known>() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) st.store.importMedia(uri, "avatars")?.let { photo = it }
    }
    val by = year.toIntOrNull()
    val isChild = by != null && LocalDate.now().year - by < 14
    val norms = st.norms

    fun save() {
        val now = LocalDate.now().year
        when {
            name.trim().length < 2 -> return toast(ctx, "Укажите имя")
            by == null || by < now - 90 || by > now - 5 -> return toast(ctx, "Укажите год рождения")
            disc.isEmpty() -> return toast(ctx, "Выберите хотя бы одну дисциплину")
            mode == AthleteFormMode.ONBOARDING && !consent ->
                return toast(ctx, if (isChild) "Для детей младше 14 лет приложение ведут родители — отметьте галочку" else "Отметьте галочку")
        }
        val a = orig?.copy() ?: Athlete(name = "", sex = sex, birthYear = by!!)
        a.name = name.trim(); a.sex = sex; a.birthYear = by!!; a.disciplines = disc.toMutableList(); a.photo = photo
        a.coachConfirms = coachConfirms; a.coachName = coachName.trim().ifEmpty { null }
        if (a.mainDiscipline == null || a.mainDiscipline !in a.disciplines) a.mainDiscipline = a.disciplines.first()
        if (isNew) {
            for ((d, k) in known) {
                if (d !in disc) continue
                val s = parseTime(k.time) ?: continue
                val date = LocalDate.of(k.year, 7, 1)
                a.results += Result(
                    discipline = d, seconds = s, timing = if (k.hand || !norms.hasAuto(sex, d)) Timing.HAND else Timing.AUTO,
                    age = a.defaultAgeGroup(date.year), track = if (norms.tracksFor(sex, d).isEmpty()) null else 400,
                    water = if (norms.hasWater(sex, d)) true else null, date = date, competition = "Известное достижение",
                    status = if (mode == AthleteFormMode.COACH_ADD) Status.CONFIRMED else Status.DECLARED,
                )
            }
            a.results.sortByDescending { it.date }
        }
        when (mode) {
            AthleteFormMode.ONBOARDING -> st.saveMe(a)
            else -> { st.upsertAthlete(a); nav.back() }
        }
    }

    Column(Modifier.fillMaxSize().background(C.Bg)) {
        TopBar(
            when (mode) { AthleteFormMode.ONBOARDING -> "Анкета спортсмена"; AthleteFormMode.EDIT -> "Профиль спортсмена"; else -> "Новый спортсмен" },
            onBack = { if (mode == AthleteFormMode.ONBOARDING) st.setRole(null) else nav.back() },
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
            Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Avatar(photo?.let(st.store::abs), name, 96.dp)
                    Box(Modifier.align(Alignment.BottomEnd).size(30.dp).clip(RoundedCornerShape(15.dp)).background(C.Red), contentAlignment = Alignment.Center) {
                        Text("📷", fontSize = 14.sp)
                    }
                }
            }
            Field { OutlinedTextField(name, { name = it }, label = { Text("Фамилия и имя") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            Field {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Sex.M to "Мужской", Sex.F to "Женский").forEach { (v, l) ->
                        FilterChip(selected = sex == v, onClick = {
                            sex = v
                            val allowed = norms.disciplinesFor(v).map { it.id }.toSet()
                            disc.removeAll { it !in allowed }
                        }, label = { Text(l) })
                    }
                }
            }
            Field {
                OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("Год рождения") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            }
            if (mode == AthleteFormMode.ONBOARDING) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 0.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (isChild) C.Alert.copy(alpha = .08f) else Color.White)
                        .border(1.dp, if (isChild) C.Alert else C.Line, RoundedCornerShape(12.dp)).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(consent, { consent = it }, colors = CheckboxDefaults.colors(checkedColor = C.Red))
                    Text(
                        "Если спортсмену меньше 14 лет, приложение ведут родители (законные представители). " +
                            "Подтверждаю, что я родитель или спортсмену 14 лет и больше.",
                        fontSize = 13.sp,
                    )
                }
            }
            SectionTitle("Дисциплины")
            Text("Нормы для бассейнов 25 м и 50 м разные — отметьте дистанции в тех бассейнах, где выступаете.",
                color = C.Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp))
            norms.disciplinesFor(sex).groupBy { it.pool }.toSortedMap(compareByDescending { it ?: 0 }).forEach { (pool, byPool) ->
                Text(poolTitle(pool), color = C.Navy, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.padding(20.dp, 14.dp, 20.dp, 0.dp))
                byPool.groupBy { it.group }.forEach { (g, list) ->
                    Text(groupTitles[g] ?: g, color = C.Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(20.dp, 6.dp, 20.dp, 4.dp))
                    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEach { d ->
                            FilterChip(selected = d.id in disc, onClick = { if (d.id in disc) disc.remove(d.id) else disc.add(d.id) },
                                label = { Text(d.shortName) })
                        }
                    }
                }
            }
            if (isNew && disc.isNotEmpty()) {
                SectionTitle("Уже известные достижения")
                Text("Лучший результат — можно оставить пустым. Формат: 12,34 или 2:05,40.", color = C.Muted, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp))
                disc.forEach { d ->
                    val k = known.getOrPut(d) { Known() }
                    Row(Modifier.padding(16.dp, 10.dp, 16.dp, 0.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(k.time, { k.time = it }, label = { Text(norms.disciplineName(d)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Picker("Год", k.year, (LocalDate.now().year downTo LocalDate.now().year - 6).toList(), { "$it" }, Modifier.width(96.dp)) { k.year = it }
                        if (norms.hasHand(sex, d) && norms.hasAuto(sex, d)) {
                            Text(if (k.hand) "р/х" else "э/х", color = if (k.hand) C.Amber else C.Sky, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { k.hand = !k.hand }.padding(10.dp))
                        }
                    }
                }
                Text("р/х — ручной хронометраж, э/х — электронный (нажмите, чтобы переключить)", color = C.Muted, fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            }
            SectionTitle("Тренер")
            if (mode != AthleteFormMode.COACH_ADD) {
                Field { OutlinedTextField(coachName, { coachName = it }, label = { Text("Тренер (необязательно)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            }
            Row(Modifier.fillMaxWidth().padding(20.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Результаты подтверждает тренер", fontWeight = FontWeight.SemiBold)
                    Text("В квалификацию идут только подтверждённые результаты", color = C.Muted, fontSize = 12.sp)
                }
                Switch(coachConfirms, { coachConfirms = it })
            }
            Field { PrimaryButton(if (isNew) "Готово" else "Сохранить") { save() } }
        }
    }
}

@Composable
fun CoachForm(onboarding: Boolean) {
    val st = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val c = st.data.coach
    var name by remember { mutableStateOf(c?.name ?: "") }
    var org by remember { mutableStateOf(c?.organization ?: "") }
    var city by remember { mutableStateOf(c?.city ?: "") }
    var photo by remember { mutableStateOf(c?.photo) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) st.store.importMedia(uri, "avatars")?.let { photo = it }
    }
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        TopBar("Профиль тренера", onBack = { if (onboarding) st.setRole(null) else nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
            Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Avatar(photo?.let(st.store::abs), name, 96.dp)
                }
            }
            Field { OutlinedTextField(name, { name = it }, label = { Text("ФИО") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            Field { OutlinedTextField(org, { org = it }, label = { Text("Организация (СШ, СШОР, клуб)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            Field { OutlinedTextField(city, { city = it }, label = { Text("Город / регион") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            Text(
                "Спортсменов можно добавить вручную или получить от них код из приложения: спортсмен нажимает " +
                    "«Отправить тренеру», пересылает сообщение в мессенджере, вы копируете его и нажимаете «Вставить код».",
                fontSize = 13.sp,
                modifier = Modifier.padding(16.dp).clip(RoundedCornerShape(12.dp)).background(C.Sky.copy(alpha = .1f)).padding(14.dp),
            )
            Field {
                PrimaryButton(if (onboarding) "Готово" else "Сохранить") {
                    if (name.trim().length < 2) { toast(ctx, "Укажите ФИО"); return@PrimaryButton }
                    st.saveCoach(Coach(name.trim(), org.trim(), city.trim(), photo))
                    if (!onboarding) nav.back()
                }
            }
        }
    }
}

@Composable
fun Field(content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 0.dp)) { content() }

@Composable
fun PrimaryButton(text: String, color: Color = C.Red, onClick: () -> Unit) {
    Button(
        onClick, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

fun toast(ctx: android.content.Context, text: String) = Toast.makeText(ctx, text, Toast.LENGTH_LONG).show()
