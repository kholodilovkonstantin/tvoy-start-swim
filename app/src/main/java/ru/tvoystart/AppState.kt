package ru.tvoystart

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.tvoystart.data.Exchange
import ru.tvoystart.data.NormsRepo
import ru.tvoystart.data.Store
import ru.tvoystart.domain.Qualification
import ru.tvoystart.model.AppData
import ru.tvoystart.model.AppRole
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.Coach
import ru.tvoystart.model.Competition
import ru.tvoystart.model.Entry
import ru.tvoystart.model.Mark
import ru.tvoystart.model.Round
import ru.tvoystart.model.Run
import ru.tvoystart.model.newId
import ru.tvoystart.model.NormsTable
import ru.tvoystart.model.Result
import ru.tvoystart.model.Status
import ru.tvoystart.model.formatTime
import ru.tvoystart.monetization.AdPolicy
import ru.tvoystart.monetization.Ads
import ru.tvoystart.monetization.Billing
import ru.tvoystart.monetization.BuyResult
import ru.tvoystart.monetization.MonetizationConfig
import ru.tvoystart.monetization.NoBilling
import ru.tvoystart.widget.Widgets
import ru.tvoystart.work.Notifier
import java.time.LocalDate

/** Состояние приложения. Все изменения идут через [commit], который сохраняет данные и обновляет виджеты. */
class AppState private constructor(private val context: Context) {
    val store = Store(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var data by mutableStateOf(store.load())
        private set
    var norms by mutableStateOf(NormsRepo.load(context, store))
        private set
    val q: Qualification get() = Qualification(norms)
    var checkingNorms by mutableStateOf(false)
        private set

    val isCoach get() = data.role == AppRole.COACH
    val onboarded get() = (data.role == AppRole.ATHLETE && data.me != null) || (data.role == AppRole.COACH && data.coach != null)
    fun athlete(id: String): Athlete? = data.athletes.firstOrNull { it.id == id }

    // ---------- реклама и покупка «Без рекламы навсегда» ----------
    private val premiumPrefs = context.getSharedPreferences("premium", Context.MODE_PRIVATE)
    val billing: Billing by lazy { Billing.create(context) }
    /** Покупка есть только в сборке с RuStore Pay (аккаунт ИП или юрлица в RuStore). */
    val canBuy get() = billing !== NoBilling

    /** Покупка хранится отдельно от данных: восстановление из копии её не сбрасывает. */
    var adFree by mutableStateOf(premiumPrefs.getBoolean("ad_free", false))
        private set
    var noAdsPrice by mutableStateOf(MonetizationConfig.NO_ADS_PRICE_FALLBACK)
        private set
    var buying by mutableStateOf(false)
        private set

    private val athleteAge: Int? get() = if (isCoach) null else data.me?.ageInYear(LocalDate.now().year)
    val showAds get() = onboarded && AdPolicy.showAds(adFree)

    private fun saveAdFree(value: Boolean) {
        adFree = value
        premiumPrefs.edit().putBoolean("ad_free", value).apply()
    }

    /** При запуске: подтянуть цену из RuStore и восстановить покупку, сделанную на этом устройстве. */
    fun refreshPremium() {
        initAds()
        scope.launch {
            runCatching { billing.priceLabel() }.getOrNull()?.let { noAdsPrice = it }
            if (runCatching { billing.owned() }.getOrNull() == true) saveAdFree(true)
        }
    }

    fun initAds() {
        if (showAds) Ads.init(context, AdPolicy.ageRestricted(!isCoach, athleteAge))
    }

    suspend fun buyNoAds(activity: android.app.Activity): String {
        if (adFree) return "Реклама уже отключена"
        buying = true
        val r = try { billing.buy(activity) } finally { buying = false }
        return when (r) {
            BuyResult.Success -> { saveAdFree(true); "Спасибо! Реклама отключена навсегда" }
            BuyResult.Cancelled -> "Покупка отменена"
            BuyResult.Unavailable -> "Оплата сейчас недоступна: нужен RuStore на телефоне и вход в него"
            is BuyResult.Error -> "Не удалось оплатить: ${r.message}"
        }
    }

    suspend fun restorePurchase(): String = when (runCatching { billing.owned() }.getOrNull()) {
        true -> { saveAdFree(true); "Покупка восстановлена — рекламы больше не будет" }
        false -> "Покупка на этом устройстве не найдена. Войдите в RuStore под тем же VK ID, с которым покупали"
        null -> "Не удалось проверить покупку: нет связи с RuStore"
    }

    // ---------- просьба оценить приложение (один раз) ----------
    private val growthPrefs = context.getSharedPreferences("growth", Context.MODE_PRIVATE).also { p ->
        if (p.getLong("first_use", 0L) == 0L) p.edit().putLong("first_use", System.currentTimeMillis()).apply()
    }
    var askRate by mutableStateOf(false)
        private set

    /** После нового разряда/рекорда — сразу; иначе — через 3 дня использования, если уже есть результаты. */
    fun maybeAskRate(afterAchievement: Boolean) {
        if (growthPrefs.getBoolean("rate_done", false) || !onboarded) return
        val days = (System.currentTimeMillis() - growthPrefs.getLong("first_use", System.currentTimeMillis())) / 86_400_000L
        val results = data.athletes.sumOf { it.results.size }
        if (afterAchievement || (days >= 3 && results >= 2)) askRate = true
    }

    fun rateAnswered() {
        askRate = false
        growthPrefs.edit().putBoolean("rate_done", true).apply()
    }

    init {
        Exchange.storeUrl = ru.tvoystart.ui.AppLinks.store(context)
    }

    private fun commit(change: (AppData) -> Unit) {
        val copy = data.deepCopy()
        change(copy)
        data = copy
        store.save(copy)
        scope.launch { Widgets.updateAll(context) }
    }

    // ---------- профили ----------
    fun setRole(role: AppRole?) = commit { it.role = role }
    fun saveMe(a: Athlete) = commit { it.role = AppRole.ATHLETE; it.me = a }
    fun saveCoach(c: Coach) = commit { it.role = AppRole.COACH; it.coach = c }

    fun upsertAthlete(a: Athlete) = commit { d ->
        if (d.role == AppRole.COACH) {
            val i = d.group.indexOfFirst { it.id == a.id }
            if (i >= 0) d.group[i] = a else d.group += a
        } else d.me = a
    }

    fun setMainDiscipline(athleteId: String, disc: String) = commit { d ->
        d.athletes.firstOrNull { it.id == athleteId }?.mainDiscipline = disc
    }

    fun removeAthlete(id: String) = commit { d ->
        d.group.removeAll { it.id == id }
        d.competitions.forEach { c ->
            c.entries.removeAll { !it.isTeam && it.athleteId == id }
            c.entries.filter { it.isTeam }.forEach { it.team.remove(id) }
        }
    }

    fun resetAll() = commit { d ->
        d.role = null; d.me = null; d.coach = null; d.group.clear(); d.normsBanner = null
    }

    fun dismissBanner() = commit { it.normsBanner = null }

    // ---------- результаты ----------
    fun saveResult(athleteId: String, r: Result) = commit { d ->
        val a = d.athletes.firstOrNull { it.id == athleteId } ?: return@commit
        val i = a.results.indexOfFirst { it.id == r.id }
        if (i >= 0) a.results[i] = r else a.results += r
        a.results.sortByDescending { it.date }
        if (r.discipline !in a.disciplines) a.disciplines += r.discipline
    }

    fun deleteResult(athleteId: String, r: Result) {
        (r.photos + r.videos).forEach(store::deleteMedia)
        commit { d -> d.athletes.firstOrNull { it.id == athleteId }?.results?.removeAll { it.id == r.id } }
    }

    fun setStatus(athleteId: String, resultId: String, status: Status, comment: String? = null) = commit { d ->
        d.athletes.firstOrNull { it.id == athleteId }?.results?.firstOrNull { it.id == resultId }?.let {
            it.status = status
            it.coachComment = comment?.trim()?.ifEmpty { null }
        }
    }

    // ---------- соревнования тренера ----------
    /**
     * Заплывы заявки → подтверждённые результаты в карточках спортсменов.
     * Эстафета: по ЕВСК норматив выполняется только на первом этапе, поэтому результат (время 1-го этапа)
     * получает только спортсмен, стартовавший первым.
     */
    private fun syncEntry(d: AppData, c: Competition, e: Entry) {
        for (run in e.runs) {
            val secs = if (e.isTeam) run.leg1 else run.seconds
            val keep = if (secs != null && run.mark == Mark.NONE) (if (e.isTeam) setOf(e.team.first()) else e.members.toSet()) else emptySet()
            // убрать результаты у тех, кого больше нет в забеге
            run.results.entries.removeAll { (aid, rid) ->
                (aid !in keep).also { gone -> if (gone) d.group.firstOrNull { it.id == aid }?.results?.removeAll { it.id == rid } }
            }
            for (aid in keep) {
                val a = d.group.firstOrNull { it.id == aid } ?: continue
                val r = Result(
                    id = run.results[aid] ?: newId(), discipline = e.discipline, seconds = secs!!, timing = run.timing,
                    track = if (norms.tracksFor(a.sex, e.discipline).isEmpty()) null else c.track,
                    age = a.defaultAgeGroup(c.dayOf(e.discipline).year), water = if (norms.hasWater(a.sex, e.discipline)) true else null,
                    wind = run.wind, competition = c.name, round = run.round.takeIf { it != Round.NONE }?.title,
                    date = c.dayOf(e.discipline), level = c.level, place = run.place, status = Status.CONFIRMED,
                )
                val i = a.results.indexOfFirst { it.id == r.id }
                if (i >= 0) a.results[i] = r.copy(photos = a.results[i].photos, videos = a.results[i].videos) else a.results += r
                a.results.sortByDescending { it.date }
                if (e.discipline !in a.disciplines) a.disciplines += e.discipline
                run.results[aid] = r.id
            }
        }
    }

    private fun dropEntryResults(d: AppData, e: Entry) {
        e.runs.forEach { run -> run.results.forEach { (aid, rid) -> d.group.firstOrNull { it.id == aid }?.results?.removeAll { it.id == rid } } }
    }

    fun competition(id: String) = data.competitions.firstOrNull { it.id == id }

    fun saveCompetition(c: Competition) = commit { d ->
        val i = d.competitions.indexOfFirst { it.id == c.id }
        val comp = c.copy(entries = (if (i >= 0) d.competitions[i].entries else c.entries).toMutableList())
        comp.entries.filter { it.discipline !in comp.disciplines && it.runs.none { r -> r.filled } }.forEach { dropEntryResults(d, it) }
        comp.entries.removeAll { it.discipline !in comp.disciplines && it.runs.none { r -> r.filled } }
        if (i >= 0) d.competitions[i] = comp else d.competitions += comp
        comp.entries.forEach { syncEntry(d, comp, it) } // название, даты, уровень меняются и в карточках
    }

    fun deleteCompetition(id: String) = commit { d -> d.competitions.removeAll { it.id == id } }

    fun addEntries(compId: String, discipline: String, athleteIds: Collection<String>) = commit { d ->
        val c = d.competitions.firstOrNull { it.id == compId } ?: return@commit
        athleteIds.forEach { aid ->
            if (c.entries.none { !it.isTeam && it.athleteId == aid && it.discipline == discipline }) c.entries += Entry(athleteId = aid, discipline = discipline)
        }
    }

    /** Добавить или изменить эстафетную команду. */
    fun saveTeam(compId: String, entry: Entry) = commit { d ->
        val c = d.competitions.firstOrNull { it.id == compId } ?: return@commit
        val i = c.entries.indexOfFirst { it.id == entry.id }
        val e = if (i >= 0) c.entries[i].copy(team = entry.team.toMutableList(), teamName = entry.teamName) else entry
        if (i >= 0) c.entries[i] = e else c.entries += e
        syncEntry(d, c, e)
    }

    fun removeEntry(compId: String, entryId: String) = commit { d ->
        val c = d.competitions.firstOrNull { it.id == compId } ?: return@commit
        val e = c.entries.firstOrNull { it.id == entryId } ?: return@commit
        dropEntryResults(d, e)
        c.entries.remove(e)
    }

    /** Сохранить забеги заявки (удалённые забеги убирают свои результаты из карточек). */
    fun setRuns(compId: String, entryId: String, runs: List<Run>) = commit { d ->
        val c = d.competitions.firstOrNull { it.id == compId } ?: return@commit
        val e = c.entries.firstOrNull { it.id == entryId } ?: return@commit
        val keepIds = runs.map { it.id }.toSet()
        e.runs.filter { it.id !in keepIds }.forEach { old ->
            old.results.forEach { (aid, rid) -> d.group.firstOrNull { it.id == aid }?.results?.removeAll { it.id == rid } }
        }
        e.runs = runs.map { r -> r.copy(results = (e.runs.firstOrNull { it.id == r.id }?.results ?: mutableMapOf()).toMutableMap()) }.toMutableList()
        syncEntry(d, c, e)
    }

    val pendingCount get() = data.group.sumOf { a -> a.results.count { it.status == Status.PENDING } }

    /** Вставка кода из мессенджера. Возвращает текст для пользователя. */
    fun importCode(text: String): String {
        val (type, o) = Exchange.parse(text) ?: return "Код не найден. Скопируйте сообщение целиком."
        when (type) {
            "P1", "R1" -> {
                if (!isCoach) return "Этот код предназначен для тренера."
                val incoming = Athlete.fromJson(if (type == "P1") o else o.getJSONObject("a"))
                val r = if (type == "R1") Result.fromJson(o.getJSONObject("r")).copy(status = Status.PENDING) else null
                var name = incoming.name
                commit { d ->
                    val a = d.group.firstOrNull { it.id == incoming.id } ?: incoming.also { it.coachConfirms = true; d.group += it }
                    a.name = incoming.name; a.sex = incoming.sex; a.birthYear = incoming.birthYear
                    a.disciplines = (a.disciplines + incoming.disciplines).distinct().toMutableList()
                    if (r != null) {
                        val i = a.results.indexOfFirst { it.id == r.id }
                        if (i >= 0) a.results[i] = r else a.results += r
                        a.results.sortByDescending { it.date }
                    }
                    name = a.name
                }
                return if (r == null) "$name в вашей группе."
                else "Результат: $name, ${norms.disciplineName(r.discipline)} ${formatTime(r.seconds)} — ждёт подтверждения."
            }
            "C1" -> {
                val me = data.me
                if (isCoach || me == null) return "Этот код предназначен для спортсмена."
                if (o.getString("aid") != me.id) return "Этот код относится к другому спортсмену."
                val res = me.results.firstOrNull { it.id == o.getString("rid") } ?: return "Результат не найден на этом телефоне."
                val st = Status.of(o.getString("st"))
                val cc = if (o.isNull("cc")) null else o.getString("cc")
                setStatus(me.id, res.id, st, cc)
                return if (st == Status.CONFIRMED) "Тренер подтвердил результат ${formatTime(res.seconds)}."
                else "Тренер вернул результат на исправление${cc?.let { ": $it" } ?: ""}."
            }
        }
        return "Неизвестный код."
    }

    // ---------- нормативы ----------
    fun checkNormsIfDue() { if (NormsRepo.isDue(data)) scope.launch { checkNorms() } }

    suspend fun checkNorms(): String {
        if (checkingNorms) return "Проверка уже идёт"
        checkingNorms = true
        return try {
            val work = data.deepCopy()
            val out = withContext(Dispatchers.IO) { NormsRepo.monthlyCheck(store, work, norms) }
            out.table?.let { norms = it }
            commit { d ->
                d.lastNormsCheck = work.lastNormsCheck
                d.knownDocs = work.knownDocs
                d.docAlerts = work.docAlerts
                d.normsBanner = work.normsBanner
            }
            out.notification?.let { Notifier.normsChanged(context, it) }
            out.summary
        } catch (_: Exception) {
            "Нет связи с порталом правовой информации. Проверим позже."
        } finally {
            checkingNorms = false
        }
    }

    fun dismissDoc(eo: String) = commit { d -> d.docAlerts.removeAll { it.eo == eo } }

    /** Загрузить таблицу нормативов из файла. */
    fun importNorms(uri: Uri): String = try {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: error("Файл не прочитан")
        val upd = NormsRepo.importTable(store, text, norms, data.athletes)
        norms = upd.table
        commit { it.normsBanner = upd.message }
        upd.message
    } catch (e: Exception) {
        "Не удалось загрузить: ${e.message ?: "файл не подходит"}"
    }

    fun restore(uri: Uri): Boolean {
        val d = store.restore(uri) ?: return false
        data = d
        scope.launch { Widgets.updateAll(context) }
        return true
    }

    companion object {
        @Volatile private var instance: AppState? = null
        fun get(context: Context): AppState =
            instance ?: synchronized(this) { instance ?: AppState(context.applicationContext).also { instance = it } }

        /** Только для тестов: начать с чистого состояния. */
        fun resetForTests() { instance = null }
    }
}
