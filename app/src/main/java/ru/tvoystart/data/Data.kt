package ru.tvoystart.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import ru.tvoystart.domain.Qualification
import ru.tvoystart.model.AppData
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.LawDoc
import ru.tvoystart.model.NormsTable
import ru.tvoystart.model.Result
import ru.tvoystart.model.formatTime
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Настройки публикации. */
object Config {
    /**
     * Откуда раз в месяц берётся актуальная таблица нормативов: GitHub Pages и запасной CDN.
     * Файл docs/norms/latest.json обновляет ежемесячный workflow из официального файла ВФП
     * (.github/workflows/norms-monthly.yml, tools/update_norms.py).
     */
    val normsUrls = listOf(
        "https://kholodilovkonstantin.github.io/tvoy-start-swim/norms/latest.json",
        "https://cdn.jsdelivr.net/gh/kholodilovkonstantin/tvoy-start-swim@main/docs/norms/latest.json",
    )
    val normsSourceConfigured get() = !normsUrls.first().contains("<user>")
    const val CHECK_DAYS = 30L
}

/** Хранение на телефоне: data.json, media/, norms.json. */
class Store(private val context: Context) {
    private val dir: File get() = context.filesDir
    private val dataFile get() = File(dir, "data.json")
    val normsFile get() = File(dir, "norms.json")

    fun load(): AppData = try {
        if (dataFile.exists()) AppData.fromJson(JSONObject(dataFile.readText())) else AppData()
    } catch (_: Exception) {
        dataFile.copyTo(File(dir, "data.broken.${System.currentTimeMillis()}.json"), overwrite = true)
        AppData()
    }

    @Synchronized
    fun save(data: AppData) {
        val tmp = File(dir, "data.tmp")
        tmp.writeText(data.toJson().toString())
        tmp.renameTo(dataFile)
    }

    /** Копирует выбранный файл (фото/видео) в папку приложения, возвращает относительный путь. */
    fun importMedia(uri: Uri, folder: String): String? = try {
        val ext = context.contentResolver.getType(uri)?.substringAfter('/')?.take(5) ?: "bin"
        val target = File(dir, "media/$folder").apply { mkdirs() }
        val name = "${System.currentTimeMillis()}_${(1000..9999).random()}.$ext"
        context.contentResolver.openInputStream(uri)?.use { input ->
            File(target, name).outputStream().use { input.copyTo(it) }
        }
        "media/$folder/$name"
    } catch (_: Exception) { null }

    fun abs(rel: String) = File(dir, rel)

    fun deleteMedia(rel: String) { abs(rel).delete() }

    fun backupFile(): File {
        val f = File(context.cacheDir, "share/tvoy_start_swim_backup_${LocalDate.now()}.json")
        f.parentFile?.mkdirs()
        f.writeText(if (dataFile.exists()) dataFile.readText() else "{}")
        return f
    }

    fun restore(uri: Uri): AppData? = try {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: return null
        AppData.fromJson(JSONObject(text)).also { save(it) }
    } catch (_: Exception) { null }
}

class NormsUpdate(val table: NormsTable, val message: String)

/** Итог ежемесячной проверки. */
class CheckOutcome(
    val table: NormsTable?,       // новая таблица, если скачана
    val notification: String?,    // текст уведомления, если есть что сообщить
    val summary: String,          // короткий итог для пользователя
)

object NormsRepo {
    fun load(context: Context, store: Store = Store(context)): NormsTable {
        val bundled = NormsTable(context.assets.open("norms.json").bufferedReader().readText())
        return try {
            if (store.normsFile.exists()) {
                val local = NormsTable(store.normsFile.readText())
                if (local.version >= bundled.version) local else bundled
            } else bundled
        } catch (_: Exception) { bundled }
    }

    fun isDue(data: AppData) =
        data.lastNormsCheck == null || ChronoUnit.DAYS.between(data.lastNormsCheck, LocalDate.now()) >= Config.CHECK_DAYS

    /** Скачивает таблицу. null — изменений нет. Исключение — сеть недоступна. Вызывать не в главном потоке. */
    fun check(store: Store, current: NormsTable, athletes: List<Athlete>): NormsUpdate? {
        if (!Config.normsSourceConfigured) return null
        var body: String? = null
        for (u in Config.normsUrls) {
            try {
                val c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 15000
                if (c.responseCode == 200) { body = c.inputStream.bufferedReader().readText(); break }
            } catch (_: Exception) { /* следующий адрес */ }
        }
        if (body == null) throw IllegalStateException("Источник нормативов недоступен")
        val fresh = NormsTable(body)
        if (fresh.events.isEmpty() || fresh.events.any { it.pool == null } || fresh.version <= current.version) return null
        store.normsFile.writeText(body)
        return NormsUpdate(fresh, describeImpact(current, fresh, athletes))
    }

    /**
     * Ежемесячная проверка: новые приказы Минспорта на портале официального опубликования
     * и (если подключён источник) новая таблица нормативов. Меняет [data]; сохраняет вызывающий.
     * Исключение — ни один источник не ответил.
     */
    fun monthlyCheck(
        store: Store, data: AppData, current: NormsTable,
        fetchDocs: () -> List<LawDoc> = DocsWatcher::fetch,
        fetchFederation: () -> List<LawDoc> = FederationWatcher::fetch,
    ): CheckOutcome {
        var reached = false
        val newDocs = mutableListOf<LawDoc>()
        if (data.knownDocs.isEmpty()) data.knownDocs.addAll(DocsWatcher.baseline)
        if (data.knownDocs.none { it.startsWith("http") }) data.knownDocs.addAll(FederationWatcher.baseline)
        // Два официальных источника: портал правовой информации (приказы Минспорта)
        // и раздел «ЕВСК» на сайте Всероссийской федерации плавания (таблица норм).
        for (fetch in listOf(fetchDocs, fetchFederation)) {
            try {
                val docs = fetch()
                reached = true
                for (d in docs) {
                    if (d.eo in data.knownDocs) continue
                    data.knownDocs += d.eo
                    if (d.relevance > 0 && d.eo !in DocsWatcher.baseline && d.eo !in FederationWatcher.baseline) newDocs += d
                }
            } catch (_: Exception) { /* источник недоступен — проверим в следующий раз */ }
        }
        data.docAlerts.addAll(newDocs.filter { n -> data.docAlerts.none { it.eo == n.eo } })

        var upd: NormsUpdate? = null
        if (Config.normsSourceConfigured) {
            try { upd = check(store, current, data.athletes); reached = true } catch (_: Exception) {}
        }
        if (!reached) throw IllegalStateException("Нет связи")
        data.lastNormsCheck = LocalDate.now()

        val docsText = newDocs.sortedByDescending { it.relevance }.joinToString("\n") { "• ${it.title}: «${it.name}»" }
        val notification = when {
            upd != null -> upd.message + if (docsText.isNotEmpty()) "\n$docsText" else ""
            newDocs.any { it.relevance == 2 } ->
                "Вышел официальный документ, который может изменить нормативы по плаванию:\n$docsText\n" +
                    "Пока расчёт идёт по таблице ${current.version}. Подробнее: Профиль → Нормативы ЕВСК."
            newDocs.isNotEmpty() ->
                "Изменились общие правила ЕВСК (положение о присвоении разрядов):\n$docsText\nПодробнее: Профиль → Нормативы ЕВСК."
            else -> null
        }
        if (notification != null) data.normsBanner = notification
        val summary = when {
            upd != null -> upd.message
            newDocs.isNotEmpty() -> "Найдены новые официальные документы: ${newDocs.size}. Подробности — в разделе «Нормативы ЕВСК»."
            else -> "Новых документов Минспорта и ВФП о ЕВСК нет. Таблица ${current.version} актуальна."
        }
        return CheckOutcome(upd?.table, notification, summary)
    }

    /** Загрузка таблицы из файла (например, присланной обновлённой). */
    fun importTable(store: Store, text: String, current: NormsTable, athletes: List<Athlete>): NormsUpdate {
        val t = NormsTable(text)
        require(t.events.size > 50 && t.ranks.size == current.ranks.size && t.events.all { it.pool != null }) { "Это не таблица нормативов по плаванию" }
        store.normsFile.writeText(text)
        return NormsUpdate(t, describeImpact(current, t, athletes))
    }

    fun describeImpact(oldT: NormsTable, newT: NormsTable, athletes: List<Athlete>): String {
        val qo = Qualification(oldT)
        val qn = Qualification(newT)
        val lines = mutableListOf<String>()
        for (a in athletes) for (d in a.disciplines) {
            val o = qo.forDiscipline(a, d)
            val n = qn.forDiscipline(a, d)
            val who = if (athletes.size > 1) "${a.name}, " else ""
            if (o.rank != n.rank) lines += "$who${n.name}: разряд ${o.rank ?: "—"} → ${n.rank ?: "—"}"
            else if (o.nextTarget != n.nextTarget && n.nextTarget != null)
                lines += "$who${n.name}: ориентир ${n.nextRank} ${o.nextTarget?.let { formatTime(it) + " → " } ?: ""}${formatTime(n.nextTarget)}"
        }
        val head = "Нормативы ЕВСК обновлены (версия ${newT.version})."
        return if (lines.isEmpty()) "$head Квалификация и ориентиры не изменились." else head + "\n" + lines.joinToString("\n")
    }
}

/**
 * Обмен между спортсменом и тренером без сервера: текстовый код пересылается в мессенджере.
 * СТАРТ:P1 — профиль, СТАРТ:R1 — результат на подтверждение, СТАРТ:C1 — решение тренера.
 */
object Exchange {
    // Префикс кодов — как в «Твой старт» (лёгкая атлетика); дисциплины плавания там не распознаются, и наоборот.
    private fun pack(type: String, o: JSONObject) =
        "СТАРТ:$type:" + Base64.encodeToString(o.toString().toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP)

    fun profileCode(a: Athlete) = pack("P1", a.toJson(withResults = false, withMedia = false))
    fun resultCode(a: Athlete, r: Result) = pack("R1", JSONObject().put("a", a.toJson(false, false)).put("r", r.toJson(false)))
    fun decisionCode(athleteId: String, r: Result) = pack("C1", JSONObject().put("aid", athleteId).put("rid", r.id)
        .put("st", r.status.name).put("cc", r.coachComment ?: JSONObject.NULL))

    /** Ссылка на приложение в RuStore (задаётся при запуске), чтобы получатель мог его установить. */
    var storeUrl: String = ""

    fun message(human: String, code: String) =
        "$human\n\nСкопируйте это сообщение целиком и вставьте в приложении «Твой старт · Плавание»:\n$code" +
            (if (storeUrl.isNotBlank()) "\n\nНет приложения? Скачайте его в RuStore: $storeUrl" else "")

    fun parse(text: String): Pair<String, JSONObject>? {
        val m = Regex("СТАРТ:(P1|R1|C1):([A-Za-z0-9_\\-=]+)").find(text) ?: return null
        return try {
            m.groupValues[1] to JSONObject(String(Base64.decode(m.groupValues[2], Base64.URL_SAFE)))
        } catch (_: Exception) { null }
    }
}
