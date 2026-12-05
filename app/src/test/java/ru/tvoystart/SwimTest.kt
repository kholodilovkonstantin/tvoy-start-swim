package ru.tvoystart

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.tvoystart.data.DocsWatcher
import ru.tvoystart.data.FederationWatcher
import ru.tvoystart.data.Store
import ru.tvoystart.domain.Qualification
import ru.tvoystart.model.AgeGroup
import ru.tvoystart.model.AppData
import ru.tvoystart.model.AppRole
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.Coach
import ru.tvoystart.model.Competition
import ru.tvoystart.model.Entry
import ru.tvoystart.model.Level
import ru.tvoystart.model.NormsTable
import ru.tvoystart.model.Result
import ru.tvoystart.model.Round
import ru.tvoystart.model.Run
import ru.tvoystart.model.Sex
import ru.tvoystart.model.Timing
import ru.tvoystart.model.formatTime
import ru.tvoystart.model.parseTime
import java.io.File
import java.time.LocalDate

/** Расчёт по таблице ЕВСК (плавание), условия выполнения, эстафеты, сезон, официальные источники. */
@RunWith(RobolectricTestRunner::class)
class SwimTest {
    private val norms = NormsTable(File("src/main/assets/norms.json").readText())
    private val q = Qualification(norms)
    private val day = LocalDate.of(2026, 11, 15)

    private fun rank(sex: Sex, d: String, s: Double, level: Level = Level.REGIONAL, by: Int = 2005, timing: Timing = Timing.AUTO): String? {
        val a = Athlete(name = "T", sex = sex, birthYear = by)
        val r = Result(discipline = d, seconds = s, level = level, timing = timing, date = day)
        return q.evaluate(a, r).rankIndex?.let { norms.ranks[it] }
    }

    @Test fun table() {
        assertEquals(86, norms.events.size)
        assertTrue(norms.events.all { it.pool == 25 || it.pool == 50 })
        assertTrue(norms.events.all { it.norms.size == 9 && it.norms.all { n -> n != null } })
        assertEquals(listOf("МСМК", "МС"), norms.electronicRanks.toList())
        // 100 м комплекс — только в бассейне 25 м; эстафета 4×50 — тоже
        assertTrue(norms.variants(Sex.M, "medley100_25").isNotEmpty())
        assertTrue(norms.variants(Sex.M, "medley100_50").isEmpty())
        assertEquals(25, norms.poolOf("relay_free4x50_25"))
    }

    @Test fun ranksByTable() {
        // 100 м в/с, бассейн 50 м, мужчины: МС 51,50 · КМС 54,90 · I 58,30
        assertEquals("КМС", rank(Sex.M, "free100_50", 54.90))
        assertEquals("I", rank(Sex.M, "free100_50", 54.91))
        assertEquals("МС", rank(Sex.M, "free100_50", 51.40))
        // те же 54,90 в бассейне 25 м — только I (КМС там 53,30)
        assertEquals("I", rank(Sex.M, "free100_25", 54.90))
        // женщины, 50 м в/с, бассейн 25 м: МС 25,75
        assertEquals("МС", rank(Sex.F, "free50_25", 25.75))
        // исправленная опечатка официального файла: III юн. = 2:10,60
        assertEquals(130.6, norms.variants(Sex.M, "fly100_50").single().norms[8]!!, 1e-9)
        assertNull(rank(Sex.M, "free50_50", 70.0))
    }

    @Test fun conditions() {
        // МС только с электронным хронометражем
        assertEquals("КМС", rank(Sex.M, "free100_50", 51.40, timing = Timing.HAND))
        // МС с 12 лет: в 2026 году спортсмену 2015 г. р. 11 лет → КМС (с 10 лет)
        assertEquals("КМС", rank(Sex.M, "free100_50", 51.40, by = 2015))
        // уровень: КМС — межрегиональные, I — субъект РФ, городские → II
        assertEquals("II", rank(Sex.M, "free100_50", 54.90, level = Level.CITY))
        assertEquals("I", rank(Sex.M, "free100_50", 54.90, level = Level.OBLAST))
        // юношеские разряды — с 8 лет
        assertNull(rank(Sex.M, "free50_50", 50.0, by = 2019, level = Level.DISTRICT))
        assertEquals("II юн.", rank(Sex.M, "free50_50", 45.0, by = 2018, level = Level.DISTRICT))
    }

    @Test fun seasonAndAges() {
        assertEquals("сезон 2026/27", Qualification.seasonTitle(day))
        assertTrue(Qualification.season(LocalDate.of(2026, 8, 31)) != Qualification.season(LocalDate.of(2026, 9, 1)))
        assertEquals(AgeGroup.A11, AgeGroup.of(11))
        assertEquals("2015–2016 г. р.", AgeGroup.A11.years(2026))
        assertEquals("2017 г. р.", AgeGroup.A9.years(2026))
        assertEquals("2018 г. р. и моложе", AgeGroup.A8.years(2026))
    }

    @Test fun time() {
        assertEquals(125.7, parseTime("2:05,70")!!, 1e-9)
        assertEquals(125.7, parseTime("2,05,70")!!, 1e-9)   // клавиатура без двоеточия
        assertEquals(125.7, parseTime("2.05.70")!!, 1e-9)
        assertEquals(125.7, parseTime("2.05,70")!!, 1e-9)
        assertEquals(28.45, parseTime("28,45")!!, 1e-9)
        assertEquals(63.5, parseTime("63,50")!!, 1e-9)
        assertEquals("2:05,70", formatTime(125.7))
        assertEquals("58,30", formatTime(58.3, hand = true))   // в плавании всегда сотые
    }

    @Test fun officialSources() {
        val html = """<li class="documents__item"><div class="documents__info"><img src="x"><div class="documents__date">15.01.2027</div>
            </div><div class="documents__content"><p class="documents__title">ЕВСК (плавание) — изменения 2027</p></div>
            <a class="documents__download" href="/upload/iblock/abc/new_EVSK.xls" target="_blank"></a></li>"""
        val d = FederationWatcher.parse(html).single()
        assertEquals("https://www.russwimming.ru/upload/iblock/abc/new_EVSK.xls", d.eo)
        assertEquals(LocalDate.of(2027, 1, 15), d.date)
        assertEquals(2, d.relevance)
        assertTrue(d.isFederation)
        assertEquals(2, DocsWatcher.relevance("О внесении изменений в нормы по виду спорта «плавание»"))
        assertEquals(1, DocsWatcher.relevance("О внесении изменений в положение о Единой всероссийской спортивной классификации"))
        assertEquals(0, DocsWatcher.relevance("Об утверждении ЕВСК (виды спорта, включенные в программу Олимпийских зимних игр)"))
    }
}

@RunWith(RobolectricTestRunner::class)
class SwimCompetitionTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var st: AppState
    private val past = LocalDate.of(2026, 11, 7)

    @Before fun setUp() {
        AppState.resetForTests()
        val g = mutableListOf(
            Athlete(id = "a1", name = "Иванов", sex = Sex.M, birthYear = 2008, disciplines = mutableListOf("free100_50")),
            Athlete(id = "m2", name = "Сидоров", sex = Sex.M, birthYear = 2008),
            Athlete(id = "m3", name = "Кузнецов", sex = Sex.M, birthYear = 2009),
            Athlete(id = "m4", name = "Орлов", sex = Sex.M, birthYear = 2009),
        )
        Store(ctx).save(AppData(role = AppRole.COACH, coach = Coach("Тренер"), group = g))
        st = AppState.get(ctx)
    }

    @Test fun heatsAndFinal() {
        st.saveCompetition(Competition(id = "c1", name = "Первенство области", level = Level.OBLAST, date = past, track = 50,
            disciplines = mutableListOf("free100_50")))
        st.addEntries("c1", "free100_50", listOf("a1"))
        val e = st.competition("c1")!!.entries.single()
        st.setRuns("c1", e.id, listOf(Run(round = Round.HEAT, seconds = 59.10, place = 3), Run(round = Round.FINAL, seconds = 58.20, place = 1)))
        val rs = st.athlete("a1")!!.results
        assertEquals(2, rs.size)
        assertEquals(setOf("Предварительный заплыв", "Финал"), rs.map { it.round }.toSet())
        assertEquals("I", st.q.forDiscipline(st.athlete("a1")!!, "free100_50").rank)
    }

    @Test fun relayCountsOnlyFirstLeg() {
        val d = "relay_free4x100_50"
        st.saveCompetition(Competition(id = "c2", name = "Эстафеты", level = Level.OBLAST, date = past, disciplines = mutableListOf(d)))
        st.saveTeam("c2", Entry(discipline = d, team = mutableListOf("a1", "m2", "m3", "m4"), teamName = "СШОР-1"))
        val e = st.competition("c2")!!.entries.single()
        st.setRuns("c2", e.id, listOf(Run(seconds = 235.40, leg1 = 57.90)))
        val r = st.athlete("a1")!!.results.single()
        assertEquals(d, r.discipline); assertEquals(57.90, r.seconds, 1e-9)
        assertEquals("I", st.q.forDiscipline(st.athlete("a1")!!, d).rank)
        listOf("m2", "m3", "m4").forEach { assertTrue(st.athlete(it)!!.results.isEmpty()) }
        // поменяли первый этап — результат переходит к новому спортсмену первого этапа
        st.saveTeam("c2", e.copy(team = mutableListOf("m2", "a1", "m3", "m4")))
        assertTrue(st.athlete("a1")!!.results.isEmpty())
        assertEquals(1, st.athlete("m2")!!.results.size)
    }
}
