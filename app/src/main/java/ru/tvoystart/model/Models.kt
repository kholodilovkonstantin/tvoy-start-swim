package ru.tvoystart.model

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

enum class AppRole { ATHLETE, COACH }

enum class Sex(val code: String) { M("m"), F("f");
    companion object { fun of(s: String?) = if (s == "f") F else M }
}

enum class Timing { AUTO, HAND }

/** Уровень соревнований — по возрастанию. */
enum class Level(val title: String, val hint: String) {
    DISTRICT("Районный", "район, школа"),
    CITY("Городской", "город, муниципалитет"),
    OBLAST("Областной", "субъект РФ: область, край, республика"),
    REGIONAL("Региональный", "федеральный округ, межрегиональные"),
    RUSSIAN("Российский", "всероссийские, чемпионат и первенство России"),
    INTERNATIONAL("Международный", "международные");

    companion object {
        fun of(s: String?) = entries.firstOrNull { it.name.equals(s, true) } ?: CITY
    }
}

enum class Status(val title: String) {
    OWN("Внесён спортсменом"),
    PENDING("Ждёт подтверждения"),
    CONFIRMED("Подтверждён тренером"),
    RETURNED("Возвращён на исправление"),
    DECLARED("Известное достижение");

    companion object {
        fun of(s: String?) = entries.firstOrNull { it.name.equals(s, true) } ?: OWN
    }
}

fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

data class Result(
    val id: String = newId(),
    var discipline: String,
    var seconds: Double,
    var timing: Timing = Timing.AUTO,
    /** Не используется в плавании: бассейн входит в дисциплину (free100_25, free100_50). */
    var track: Int? = null,
    var age: String = "adult",
    var water: Boolean? = null,
    var wind: Double? = null,
    var competition: String = "",
    var date: LocalDate = LocalDate.now(),
    var level: Level = Level.CITY,
    var place: Int? = null,
    var photos: MutableList<String> = mutableListOf(),
    var videos: MutableList<String> = mutableListOf(),
    var status: Status = Status.OWN,
    var coachComment: String? = null,
    /** Раунд на соревновании: «Забег», «Полуфинал», «Финал» (если внесён тренером). */
    var round: String? = null,
) {
    val competitionTitle get() = competition + (round?.let { " · $it" } ?: "")

    fun toJson(withMedia: Boolean = true): JSONObject = JSONObject().apply {
        put("id", id); put("d", discipline); put("s", seconds); put("t", timing.name)
        put("tr", track ?: JSONObject.NULL); put("a", age); put("w", water ?: JSONObject.NULL)
        put("wind", wind ?: JSONObject.NULL); put("c", competition); put("date", date.toString())
        put("lvl", level.name); put("pl", place ?: JSONObject.NULL); put("st", status.name)
        put("cc", coachComment ?: JSONObject.NULL)
        put("rd", round ?: JSONObject.NULL)
        if (withMedia) { put("ph", JSONArray(photos)); put("vd", JSONArray(videos)) }
    }

    companion object {
        fun fromJson(j: JSONObject) = Result(
            id = j.getString("id"),
            discipline = j.getString("d"),
            seconds = j.getDouble("s"),
            timing = if (j.optString("t") == "HAND") Timing.HAND else Timing.AUTO,
            track = j.optIntOrNull("tr"),
            age = j.optString("a", "adult"),
            water = if (j.isNull("w") || !j.has("w")) null else j.getBoolean("w"),
            wind = j.optDoubleOrNull("wind"),
            competition = j.optString("c", ""),
            date = LocalDate.parse(j.getString("date")),
            level = Level.of(j.optString("lvl")),
            place = j.optIntOrNull("pl"),
            photos = j.optJSONArray("ph").strings(),
            videos = j.optJSONArray("vd").strings(),
            status = Status.of(j.optString("st")),
            coachComment = j.optStringOrNull("cc"),
            round = j.optStringOrNull("rd"),
        )
    }
}

data class Athlete(
    val id: String = newId(),
    var name: String,
    var sex: Sex,
    var birthYear: Int,
    var disciplines: MutableList<String> = mutableListOf(),
    var mainDiscipline: String? = null,
    var photo: String? = null,
    var coachConfirms: Boolean = false,
    var coachName: String? = null,
    var results: MutableList<Result> = mutableListOf(),
) {
    fun ageInYear(year: Int) = year - birthYear

    /** В плавании нормы одни для всех возрастов — возраст проверяется отдельно (rankMinAge). */
    @Suppress("UNUSED_PARAMETER")
    fun defaultAgeGroup(year: Int): String = "adult"

    fun toJson(withResults: Boolean = true, withMedia: Boolean = true): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("sex", sex.code); put("by", birthYear)
        put("disc", JSONArray(disciplines)); put("main", mainDiscipline ?: JSONObject.NULL)
        if (withMedia) put("photo", photo ?: JSONObject.NULL)
        put("cc", coachConfirms); put("coach", coachName ?: JSONObject.NULL)
        if (withResults) put("res", JSONArray(results.map { it.toJson(withMedia) }))
    }

    companion object {
        fun fromJson(j: JSONObject) = Athlete(
            id = j.getString("id"),
            name = j.getString("name"),
            sex = Sex.of(j.optString("sex")),
            birthYear = j.getInt("by"),
            disciplines = j.optJSONArray("disc").strings(),
            mainDiscipline = j.optStringOrNull("main"),
            photo = j.optStringOrNull("photo"),
            coachConfirms = j.optBoolean("cc", false),
            coachName = j.optStringOrNull("coach"),
            results = j.optJSONArray("res")?.let { a -> (0 until a.length()).map { Result.fromJson(a.getJSONObject(it)) }.toMutableList() }
                ?: mutableListOf(),
        )
    }
}

data class Coach(var name: String, var organization: String = "", var city: String = "", var photo: String? = null) {
    fun toJson() = JSONObject().apply {
        put("name", name); put("org", organization); put("city", city); put("photo", photo ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(j: JSONObject) = Coach(j.getString("name"), j.optString("org"), j.optString("city"), j.optStringOrNull("photo"))
    }
}

data class AppData(
    var role: AppRole? = null,
    var me: Athlete? = null,
    var coach: Coach? = null,
    var group: MutableList<Athlete> = mutableListOf(),
    var lastNormsCheck: LocalDate? = null,
    var normsBanner: String? = null,
    /** Документы Минспорта о ЕВСК, которые приложение уже видело (номера опубликования). */
    var knownDocs: MutableSet<String> = mutableSetOf(),
    /** Новые документы, которые могут изменить нормативы, — пока пользователь их не отметил. */
    var docAlerts: MutableList<LawDoc> = mutableListOf(),
    /** Соревнования тренера: предстоящие и прошедшие. */
    var competitions: MutableList<Competition> = mutableListOf(),
) {
    val athletes: List<Athlete> get() = if (role == AppRole.COACH) group else listOfNotNull(me)

    fun toJson() = JSONObject().apply {
        put("role", role?.name ?: JSONObject.NULL)
        put("me", me?.toJson() ?: JSONObject.NULL)
        put("coach", coach?.toJson() ?: JSONObject.NULL)
        put("group", JSONArray(group.map { it.toJson() }))
        put("lnc", lastNormsCheck?.toString() ?: JSONObject.NULL)
        put("nb", normsBanner ?: JSONObject.NULL)
        put("kd", JSONArray(knownDocs.toList()))
        put("da", JSONArray(docAlerts.map { it.toJson() }))
        put("comp", JSONArray(competitions.map { it.toJson() }))
    }

    fun deepCopy(): AppData = fromJson(JSONObject(toJson().toString()))

    companion object {
        fun fromJson(j: JSONObject) = AppData(
            role = j.optStringOrNull("role")?.let { r -> AppRole.entries.firstOrNull { it.name == r } },
            me = j.optJSONObject("me")?.let(Athlete::fromJson),
            coach = j.optJSONObject("coach")?.let(Coach::fromJson),
            group = j.optJSONArray("group")?.let { a -> (0 until a.length()).map { Athlete.fromJson(a.getJSONObject(it)) }.toMutableList() }
                ?: mutableListOf(),
            lastNormsCheck = j.optStringOrNull("lnc")?.let(LocalDate::parse),
            normsBanner = j.optStringOrNull("nb"),
            knownDocs = j.optJSONArray("kd").strings().toMutableSet(),
            docAlerts = j.optJSONArray("da")?.let { a -> (0 until a.length()).map { LawDoc.fromJson(a.getJSONObject(it)) }.toMutableList() }
                ?: mutableListOf(),
            competitions = j.optJSONArray("comp")?.let { a -> (0 until a.length()).map { Competition.fromJson(a.getJSONObject(it)) }.toMutableList() }
                ?: mutableListOf(),
        )
    }
}

// ---------- JSON helpers ----------
fun JSONObject.optStringOrNull(k: String): String? = if (!has(k) || isNull(k)) null else getString(k)
fun JSONObject.optIntOrNull(k: String): Int? = if (!has(k) || isNull(k)) null else getInt(k)
fun JSONObject.optDoubleOrNull(k: String): Double? = if (!has(k) || isNull(k)) null else getDouble(k)
fun JSONArray?.strings(): MutableList<String> =
    if (this == null) mutableListOf() else (0 until length()).map { getString(it) }.toMutableList()

// ---------- время ----------
/** 10.94 → «10,94», 114.74 → «1:54,74». В плавании время всегда в сотых, и при ручном хронометраже тоже. */
@Suppress("UNUSED_PARAMETER")
fun formatTime(value: Double, hand: Boolean = false): String {
    val digits = 2
    val neg = value < 0
    val s = abs(value)
    val factor = 100.0
    val rounded = Math.round(s * factor) / factor
    val m = (rounded / 60).toInt()
    val rest = rounded - m * 60
    var sec = String.format(Locale.US, "%.${digits}f", rest)
    if (m > 0 && rest < 10) sec = "0$sec"
    val out = (if (m > 0) "$m:$sec" else sec).replace('.', ',')
    return if (neg) "−$out" else out
}

/** «10,94», «10.94», «1:54,74», «1.54,74», «1,54,74», «1.54.74» — на цифровой клавиатуре часто нет двоеточия. */
fun parseTime(input: String): Double? {
    var s = input.trim().replace(" ", "")
    if (s.isEmpty()) return null
    s = s.replace(',', '.')
    if (!s.contains(':')) {
        // Несколько разделителей: последний — сотые, остальные отделяют минуты (и часы).
        val parts = s.split('.')
        if (parts.size >= 3) s = parts.dropLast(1).joinToString(":") + "." + parts.last()
    }
    var total = 0.0
    for (p in s.split(':')) {
        val v = p.toDoubleOrNull() ?: return null
        total = total * 60 + v
    }
    return if (total > 0) total else null
}

fun formatDate(d: LocalDate): String = "%02d.%02d.%d".format(d.dayOfMonth, d.monthValue, d.year)

/** Документ с портала официального опубликования (publication.pravo.gov.ru). */
data class LawDoc(val eo: String, val date: LocalDate, val number: String, val name: String, val relevance: Int) {
    /** Документ с сайта ВФП: вместо номера опубликования хранится адрес файла. */
    val isFederation get() = eo.startsWith("http")
    val url get() = if (isFederation) eo else "http://publication.pravo.gov.ru/document/$eo"
    val title get() = if (isFederation) "Всероссийская федерация плавания, ${formatDate(date)}"
        else "Приказ Минспорта России от ${formatDate(date)} № $number"

    fun toJson() = JSONObject().put("eo", eo).put("d", date.toString()).put("n", number).put("name", name).put("r", relevance)

    companion object {
        fun fromJson(j: JSONObject) = LawDoc(j.getString("eo"), LocalDate.parse(j.getString("d")), j.optString("n"), j.optString("name"), j.optInt("r"))
    }
}

/** Возрастные группы соревнований по плаванию (условия ЕВСК, приложение № 19) — по возрасту в году соревнований. */
enum class AgeGroup(val code: String, val title: String, val maxAge: Int) {
    A8("a8", "8 лет и младше", 8), A9("a9", "9 лет", 9), A11("a11", "10–11 лет", 11),
    A13("a13", "12–13 лет", 13), A15("a15", "14–15 лет", 15), A18("a18", "Юниоры 16–18 лет", 18),
    ADULT("adult", "Взрослые", 200);

    /** Годы рождения группы для года соревнований: «2011–2012 г. р.». */
    fun years(year: Int): String {
        val min = entries.getOrNull(ordinal - 1)?.maxAge?.plus(1) ?: 0
        return when {
            this == ADULT -> "${year - min} г. р. и старше"
            ordinal == 0 -> "${year - maxAge} г. р. и моложе"
            min == maxAge -> "${year - maxAge} г. р."
            else -> "${year - maxAge}–${year - min} г. р."
        }
    }

    companion object {
        fun of(age: Int) = entries.first { age <= it.maxAge }
        fun ofCode(c: String) = entries.firstOrNull { it.code == c }
    }
}

/** Отметка вместо времени. */
enum class Mark(val short: String, val title: String) {
    NONE("", ""), DNS("н/с", "Не стартовал"), DNF("сход", "Сошёл с дистанции"), DQ("дискв.", "Дисквалифицирован");
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: NONE }
}

enum class Round(val title: String) {
    NONE("Результат"), HEAT("Предварительный заплыв"), SEMI("Полуфинал"), FINAL("Финал");
    companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: NONE }
}

/** Один заплыв (раунд) заявки. */
data class Run(
    val id: String = newId(),
    var round: Round = Round.NONE,
    var seconds: Double? = null,
    var timing: Timing = Timing.AUTO,
    var place: Int? = null,
    var wind: Double? = null,
    var mark: Mark = Mark.NONE,
    /** Эстафета: время первого этапа — по нему выполняется норматив спортсмена, стартовавшего первым. */
    var leg1: Double? = null,
    /** Результаты в карточках спортсменов, созданные из этого забега: athleteId → resultId. */
    var results: MutableMap<String, String> = mutableMapOf(),
) {
    val filled get() = seconds != null || mark != Mark.NONE

    fun toJson() = JSONObject().apply {
        put("id", id); put("rd", round.name); put("s", seconds ?: JSONObject.NULL); put("t", timing.name)
        put("pl", place ?: JSONObject.NULL); put("w", wind ?: JSONObject.NULL); put("m", mark.name)
        put("l1", leg1 ?: JSONObject.NULL)
        put("res", JSONObject(results as Map<*, *>))
    }

    companion object {
        fun fromJson(j: JSONObject) = Run(
            id = j.optString("id", newId()), round = Round.of(j.optStringOrNull("rd")), seconds = j.optDoubleOrNull("s"),
            timing = if (j.optString("t") == "HAND") Timing.HAND else Timing.AUTO, place = j.optIntOrNull("pl"),
            wind = j.optDoubleOrNull("w"), mark = Mark.of(j.optStringOrNull("m")), leg1 = j.optDoubleOrNull("l1"),
            results = j.optJSONObject("res")?.let { o -> o.keys().asSequence().associateWith { o.getString(it) }.toMutableMap() } ?: mutableMapOf(),
        )
    }
}

/** Заявка: один спортсмен или эстафетная команда (участники по этапам) на дистанцию. */
data class Entry(
    val id: String = newId(),
    var athleteId: String = "",
    val discipline: String,
    var team: MutableList<String> = mutableListOf(),
    var teamName: String = "",
    var runs: MutableList<Run> = mutableListOf(),
) {
    val isTeam get() = team.isNotEmpty()
    val members get() = if (isTeam) team else listOf(athleteId)
    val filled get() = runs.isNotEmpty() && runs.all { it.filled }
    val best get() = runs.filter { it.seconds != null && it.mark == Mark.NONE }.minByOrNull { it.seconds!! }
    /** Итоговое место: в финале, иначе лучшее из указанных. */
    val place get() = runs.firstOrNull { it.round == Round.FINAL }?.place ?: runs.mapNotNull { it.place }.minOrNull()

    fun toJson() = JSONObject().apply {
        put("id", id); put("a", athleteId); put("d", discipline); put("team", JSONArray(team)); put("tn", teamName)
        put("runs", JSONArray(runs.map { it.toJson() }))
    }

    companion object {
        fun fromJson(j: JSONObject): Entry {
            val runs = j.optJSONArray("runs")?.let { a -> (0 until a.length()).map { Run.fromJson(a.getJSONObject(it)) }.toMutableList() }
                ?: run {
                    // Данные версии 1.2: результат хранился прямо в заявке
                    val s = j.optDoubleOrNull("s"); val m = Mark.of(j.optStringOrNull("m"))
                    if (s == null && m == Mark.NONE) mutableListOf() else mutableListOf(Run(
                        seconds = s, timing = if (j.optString("t") == "HAND") Timing.HAND else Timing.AUTO,
                        place = j.optIntOrNull("pl"), wind = j.optDoubleOrNull("w"), mark = m,
                        results = j.optStringOrNull("r")?.let { mutableMapOf(j.getString("a") to it) } ?: mutableMapOf(),
                    ))
                }
            return Entry(
                id = j.optString("id").ifEmpty { newId() }, athleteId = j.optString("a"), discipline = j.getString("d"),
                team = j.optJSONArray("team").strings(), teamName = j.optString("tn"), runs = runs,
            )
        }
    }
}

data class Competition(
    val id: String = newId(),
    var name: String,
    var level: Level = Level.CITY,
    var date: LocalDate,
    /** Последний день, если соревнование многодневное. */
    var dateTo: LocalDate? = null,
    var place: String = "",
    /** Длина бассейна: 50 или 25 м. */
    var track: Int = 50,
    var disciplines: MutableList<String> = mutableListOf(),
    /** День проведения дистанции (для многодневных). */
    var discDays: MutableMap<String, LocalDate> = mutableMapOf(),
    var ages: MutableList<String> = mutableListOf(),
    var entries: MutableList<Entry> = mutableListOf(),
) {
    val endDate get() = dateTo?.takeIf { it.isAfter(date) } ?: date
    val multiDay get() = endDate.isAfter(date)
    val days: List<LocalDate> get() = generateSequence(date) { it.plusDays(1) }.takeWhile { !it.isAfter(endDate) }.toList()
    fun dayOf(discipline: String) = discDays[discipline]?.takeIf { !it.isBefore(date) && !it.isAfter(endDate) } ?: date
    val allFilled get() = entries.isNotEmpty() && entries.all { it.filled }
    /** Результаты у всех заявленных и последний день наступил — соревнование в «Прошедших». */
    fun finished(today: LocalDate = LocalDate.now()) = allFilled && !today.isBefore(endDate)
    val filledCount get() = entries.count { it.filled }
    val datesTitle get() = if (multiDay) "${formatDate(date)}–${formatDate(endDate)}" else formatDate(date)

    fun toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("lvl", level.name); put("date", date.toString())
        put("to", dateTo?.toString() ?: JSONObject.NULL); put("place", place)
        put("tr", track); put("disc", JSONArray(disciplines)); put("ages", JSONArray(ages))
        put("days", JSONObject(discDays.mapValues { it.value.toString() } as Map<*, *>))
        put("e", JSONArray(entries.map { it.toJson() }))
    }

    companion object {
        fun fromJson(j: JSONObject) = Competition(
            id = j.getString("id"), name = j.getString("name"), level = Level.of(j.optString("lvl")),
            date = LocalDate.parse(j.getString("date")), dateTo = j.optStringOrNull("to")?.let(LocalDate::parse),
            place = j.optString("place"), track = j.optInt("tr", 50),
            disciplines = j.optJSONArray("disc").strings(), ages = j.optJSONArray("ages").strings(),
            discDays = j.optJSONObject("days")?.let { o -> o.keys().asSequence().associateWith { LocalDate.parse(o.getString(it)) }.toMutableMap() }
                ?: mutableMapOf(),
            entries = j.optJSONArray("e")?.let { a -> (0 until a.length()).map { Entry.fromJson(a.getJSONObject(it)) }.toMutableList() }
                ?: mutableListOf(),
        )
    }
}
