package ru.tvoystart.domain

import ru.tvoystart.model.Athlete
import ru.tvoystart.model.NormEvent
import ru.tvoystart.model.NormsTable
import ru.tvoystart.model.Result
import ru.tvoystart.model.Status
import ru.tvoystart.model.Timing
import java.time.LocalDate

class Evaluation(
    val result: Result,
    val event: NormEvent?,
    val rankIndex: Int?,      // засчитанный разряд с учётом условий
    val rawRankIndex: Int?,   // разряд только по времени
    val warnings: List<String>,
)

class DisciplineQual(
    val discipline: String,
    val name: String,
    val best: Evaluation? = null,
    val rankIndex: Int? = null,
    val rank: String? = null,
    val nextRank: String? = null,
    val nextTarget: Double? = null,
    val gap: Double? = null,
    val progress: Float = 0f,
    val pb: Result? = null,
    val sb: Result? = null,
    val event: NormEvent? = null,
)

class Qualification(val norms: NormsTable) {

    fun counts(a: Athlete, r: Result) = when (r.status) {
        Status.CONFIRMED, Status.DECLARED -> true
        Status.OWN -> !a.coachConfirms
        Status.PENDING, Status.RETURNED -> false
    }

    fun evaluate(a: Athlete, r: Result): Evaluation {
        val e = norms.eventFor(a.sex, r) ?: return Evaluation(r, null, null, null, listOf("Для этих условий норматив не найден"))
        val raw = e.norms.indices.firstOrNull { i -> e.norms[i]?.let { r.seconds <= it + 1e-9 } == true }
        val warnings = mutableListOf<String>()
        var rank: Int? = null
        if (raw != null) {
            val windy = e.windRule && (r.track ?: 400) == 400 && (r.wind ?: 0.0) > 2.0
            val age = a.ageInYear(r.date.year)
            for (i in raw until e.norms.size) {
                if (e.norms[i] == null) continue
                val rk = norms.ranks[i]
                val minLevel = norms.rankMinLevel[rk]
                // У «известных достижений» из анкеты уровень соревнований не указан — его не проверяем.
                if (minLevel != null && r.status != Status.DECLARED && r.level.ordinal < minLevel.ordinal) {
                    warnings += "$rk: норматив выполнен, но нужен уровень не ниже «${minLevel.title}» (${minLevel.hint})"
                    continue
                }
                val minAge = norms.rankMinAge[rk]
                if (minAge != null && age < minAge) {
                    warnings += "$rk: выполняется с $minAge лет"
                    continue
                }
                if (r.timing == Timing.HAND && rk in norms.electronicRanks) {
                    warnings += "$rk: нужен электронный хронометраж"
                    continue
                }
                if (windy && rk in norms.windRanks) {
                    warnings += "$rk: попутный ветер больше +2,0 м/с — не засчитывается"
                    continue
                }
                rank = i
                break
            }
        }
        return Evaluation(r, e, rank, raw, warnings)
    }

    fun forDiscipline(a: Athlete, d: String, today: LocalDate = LocalDate.now()): DisciplineQual {
        val all = a.results.filter { it.discipline == d }
        val name = norms.disciplineName(d)
        var pb: Result? = null
        var sb: Result? = null
        for (r in all) {
            if (r.status == Status.RETURNED) continue
            if (pb == null || r.seconds < pb.seconds) pb = r
            if (season(r.date) == season(today) && (sb == null || r.seconds < sb.seconds)) sb = r
        }
        var best: Evaluation? = null
        for (r in all.filter { counts(a, it) }) {
            val ev = evaluate(a, r)
            val b = best
            if (b == null) { best = ev; continue }
            val bi = b.rankIndex ?: 999
            val ei = ev.rankIndex ?: 999
            if (ei < bi || (ei == bi && r.seconds < b.result.seconds)) best = ev
        }
        val ev = best?.event ?: norms.eventFor(
            a.sex,
            Result(discipline = d, seconds = 0.0, date = today, age = a.defaultAgeGroup(today.year),
                timing = if (norms.hasAuto(a.sex, d)) Timing.AUTO else Timing.HAND),
        ) ?: return DisciplineQual(d, name, pb = pb, sb = sb)

        val cur = best?.rankIndex
        val next = ((cur ?: ev.norms.size) - 1 downTo 0).firstOrNull { ev.norms[it] != null }
        val target = next?.let { ev.norms[it] }
        val time = best?.result?.seconds
        var gap: Double? = null
        var progress = 0f
        if (target != null && time != null) {
            gap = (time - target).coerceAtLeast(0.0)
            val lower = cur?.let { ev.norms[it] }
            val from = lower ?: (target * 1.15)
            val span = from - target
            progress = if (span <= 0) 0f else ((from - time) / span).coerceIn(0.0, 1.0).toFloat()
        }
        return DisciplineQual(
            discipline = d, name = name, best = best, rankIndex = cur, rank = cur?.let { norms.ranks[it] },
            nextRank = next?.let { norms.ranks[it] }, nextTarget = target, gap = gap, progress = progress,
            pb = pb, sb = sb, event = ev,
        )
    }

    fun all(a: Athlete) = a.disciplines.map { forDiscipline(a, it) }

    /** Главная дисциплина для виджета: выбранная пользователем или с наивысшим разрядом. */
    fun main(a: Athlete): DisciplineQual? {
        val list = all(a)
        if (list.isEmpty()) return null
        return list.firstOrNull { it.discipline == a.mainDiscipline } ?: list.minByOrNull { it.rankIndex ?: 999 }
    }

    /** Результат — личный рекорд на свою дату (в той же дисциплине и при том же хронометраже). */
    fun isPb(a: Athlete, r: Result, needEarlier: Boolean = false): Boolean {
        val same = a.results.filter { it.id != r.id && it.discipline == r.discipline && it.timing == r.timing && it.status != Status.RETURNED }
        val beaten = same.any { o -> o.seconds <= r.seconds && (o.date.isBefore(r.date) || (o.date == r.date && o.seconds < r.seconds)) }
        if (beaten) return false
        return !needEarlier || same.any { it.date.isBefore(r.date) || (it.date == r.date && it.seconds > r.seconds) }
    }

    class SeasonSummary(val title: String, val competitions: Int, val starts: Int, val pbs: Int, val newRanks: List<String>)

    /** Итоги текущего сезона для тренера: старты, личные рекорды, повышения разряда. */
    fun seasonSummary(group: List<Athlete>, competitionDates: List<LocalDate>, today: LocalDate = LocalDate.now()): SeasonSummary {
        val key = season(today)
        val start = seasonStart(today)
        var starts = 0
        var pbs = 0
        val newRanks = mutableListOf<String>()
        for (a in group) {
            val inSeason = a.results.filter { season(it.date) == key && it.status != Status.DECLARED && it.status != Status.RETURNED }
            starts += inSeason.size
            pbs += inSeason.count { isPb(a, it, needEarlier = true) }
            for (d in a.disciplines) {
                fun bestRank(rs: List<Result>) = rs.filter { it.discipline == d && counts(a, it) }.mapNotNull { evaluate(a, it).rankIndex }.minOrNull()
                val before = bestRank(a.results.filter { it.date.isBefore(start) })
                val now = bestRank(inSeason) ?: continue
                if (before == null || now < before) {
                    newRanks += "${a.name} — ${norms.disciplineName(d)}: ${before?.let { norms.ranks[it] } ?: "без разряда"} → ${norms.ranks[now]}"
                }
            }
        }
        return SeasonSummary(seasonTitle(today), competitionDates.count { season(it) == key }, starts, pbs, newRanks)
    }

    companion object {
        /** Плавательный сезон — с 1 сентября по 31 августа. */
        fun seasonStart(d: LocalDate): LocalDate = LocalDate.of(if (d.monthValue >= 9) d.year else d.year - 1, 9, 1)

        fun season(d: LocalDate): String = "S${seasonStart(d).year}"

        fun seasonTitle(d: LocalDate): String {
            val y = seasonStart(d).year
            return "сезон $y/${(y + 1) % 100}"
        }
    }
}
