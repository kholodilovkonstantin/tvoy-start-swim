package ru.tvoystart.model

import org.json.JSONObject

class NormEvent(j: JSONObject) {
    val id: String = j.getString("id")
    val sex: Sex = Sex.of(j.getString("sex"))
    val discipline: String = j.getString("discipline")
    val name: String = j.getString("name")
    val group: String = j.getString("group")
    val age: String = j.getString("age")
    val condition: String = j.optString("condition", "")
    val timing: Timing = if (j.getString("timing") == "hand") Timing.HAND else Timing.AUTO
    val track: Int? = j.optIntOrNull("track")
    val water: Boolean? = if (j.isNull("water")) null else j.getBoolean("water")
    val windRule: Boolean = j.optBoolean("windRule", false)
    /** Длина бассейна, 25 или 50 м. */
    val pool: Int? = j.optIntOrNull("pool")
    val norms: List<Double?> = j.getJSONArray("norms").let { a ->
        (0 until a.length()).map { if (a.isNull(it)) null else a.getDouble(it) }
    }
}

data class DisciplineInfo(val id: String, val name: String, val group: String, val pool: Int? = null) {
    /** Название без бассейна: «100 м вольный стиль». */
    val shortName get() = name.substringBefore(" (").removePrefix("Эстафета ")
}

val groupTitles = mapOf(
    "free" to "Вольный стиль", "back" to "На спине", "breast" to "Брасс", "fly" to "Баттерфляй",
    "medley" to "Комплексное плавание", "relay" to "Эстафеты (норматив — на 1-м этапе)",
)

fun poolTitle(pool: Int?) = if (pool == null) "" else "Бассейн $pool м"

val ageTitles = mapOf("adult" to "Все возрасты")

class NormsTable(val json: String) {
    private val j = JSONObject(json)
    val version: String = j.getString("version")
    val source: String = j.optString("source")
    val verified: Boolean = j.optBoolean("verified", false)
    val ranks: List<String> = j.getJSONArray("ranks").strings()
    val conditions: Map<String, String> = j.optJSONObject("conditions")?.let { o -> o.keys().asSequence().associateWith { o.getString(it) } } ?: emptyMap()
    val rankMinLevel: Map<String, Level> = j.optJSONObject("rankMinLevel")?.let { o -> o.keys().asSequence().associateWith { Level.of(o.getString(it)) } } ?: emptyMap()
    val rankMinAge: Map<String, Int> = j.optJSONObject("rankMinAge")?.let { o -> o.keys().asSequence().associateWith { o.getInt(it) } } ?: emptyMap()
    val windRanks: Set<String> = j.optJSONArray("windRanks")?.strings()?.toSet() ?: setOf("МСМК", "МС")
    /** Разряды, для которых обязателен электронный хронометраж. */
    val electronicRanks: Set<String> = j.optJSONArray("electronicRanks")?.strings()?.toSet() ?: emptySet()
    val events: List<NormEvent> = j.getJSONArray("events").let { a -> (0 until a.length()).map { NormEvent(a.getJSONObject(it)) } }

    fun disciplinesFor(sex: Sex): List<DisciplineInfo> =
        events.filter { it.sex == sex }.distinctBy { it.discipline }.map { DisciplineInfo(it.discipline, it.name, it.group, it.pool) }

    fun poolOf(d: String): Int? = events.firstOrNull { it.discipline == d }?.pool

    /** Показывать выбор «электронный / ручной»: в плавании от хронометража зависят МСМК и МС. */
    fun timingChoice(sex: Sex, d: String) = (hasHand(sex, d) && hasAuto(sex, d)) || electronicRanks.isNotEmpty()

    fun disciplineName(id: String): String = events.firstOrNull { it.discipline == id }?.name ?: id

    fun variants(sex: Sex, d: String) = events.filter { it.sex == sex && it.discipline == d }
    fun tracksFor(sex: Sex, d: String) = variants(sex, d).mapNotNull { it.track }.distinct().sortedDescending()
    fun agesFor(sex: Sex, d: String) = variants(sex, d).map { it.age }.distinct()
    fun hasHand(sex: Sex, d: String) = variants(sex, d).any { it.timing == Timing.HAND }
    fun hasAuto(sex: Sex, d: String) = variants(sex, d).any { it.timing == Timing.AUTO }
    fun hasWater(sex: Sex, d: String) = variants(sex, d).any { it.water != null }
    fun hasWind(sex: Sex, d: String) = variants(sex, d).any { it.windRule }
    fun ageCondition(sex: Sex, d: String, age: String) =
        variants(sex, d).firstOrNull { it.age == age }?.condition?.takeIf { it.isNotEmpty() } ?: ageTitles[age] ?: age

    /** Строка норматива для результата. */
    fun eventFor(sex: Sex, r: Result): NormEvent? {
        val all = variants(sex, r.discipline)
        // В плавании нормы одни для любого хронометража; ограничение МСМК/МС проверяется в расчёте разряда.
        var c = all.filter { it.timing == r.timing }.ifEmpty { if (electronicRanks.isNotEmpty()) all else emptyList() }
        if (c.isEmpty()) return null
        if (c.map { it.age }.distinct().size > 1) {
            c = c.filter { it.age == r.age }.ifEmpty { c.filter { it.age == "adult" } }
        }
        if (c.any { it.track != null }) c = c.filter { it.track == (r.track ?: 400) }.ifEmpty { c }
        if (c.any { it.water != null }) c = c.filter { it.water == (r.water ?: true) }.ifEmpty { c }
        return c.firstOrNull()
    }
}
