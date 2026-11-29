package ru.tvoystart.data

import org.json.JSONObject
import ru.tvoystart.model.LawDoc
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

/**
 * Отслеживание нормативных документов по официальным источникам, без своего сервера.
 * Раз в месяц приложение спрашивает портал официального опубликования правовых актов
 * (publication.pravo.gov.ru), какие приказы Минспорта о ЕВСК вышли, и отмечает те, что касаются плавания.
 */
object DocsWatcher {
    private const val API = "http://publication.pravo.gov.ru/api/Documents"
    /** Министерство спорта Российской Федерации в справочнике портала. */
    private const val MINSPORT = "d12c90ee-64ed-4d07-a360-438c1c40b0e2"

    /** Документы, на которых основана встроенная таблица (показываются в настройках). */
    val baseDocs = listOf(
        LawDoc("0001202604230004", LocalDate.of(2026, 3, 10), "201",
            "Об утверждении ЕВСК (виды спорта, включённые в программу Игр Олимпиады) — нормы по плаванию, приложение № 19", 2),
        LawDoc(FederationWatcher.CURRENT_FILE, LocalDate.of(2026, 4, 30), "",
            "ЕВСК (плавание) 2026–2029 — таблица норм в официальном файле ВФП", 2),
        LawDoc("0001202504110008", LocalDate.of(2025, 3, 3), "173", "Об утверждении положения о ЕВСК", 1),
        LawDoc("0001202507220002", LocalDate.of(2025, 7, 9), "510", "О внесении изменений в положение о ЕВСК", 1),
        LawDoc("0001202607280027", LocalDate.of(2026, 7, 28), "562", "О внесении изменений в положение о ЕВСК", 1),
    )

    /** Документы о ЕВСК, опубликованные до выпуска приложения: о них уведомлять не нужно. */
    val baseline = setOf(
        "0001202610060030", "0001202607280027", "0001202606080012", "0001202604230004", "0001202507220002",
        "0001202504110008", "0001202501270022", "0001202409020004", "0001202405290053", "0001202404120013",
    )

    /**
     * 2 — может изменить нормы по плаванию (ЕВСК по олимпийским видам, изменения приказа № 201);
     * 1 — меняет общие правила (положение о ЕВСК); 0 — другие виды спорта.
     */
    fun relevance(name: String): Int {
        val n = name.lowercase().replace('ё', 'е').replace(Regex("\\s+"), " ")
        val olympicSummer = "включенные в программу игр олимпиады" in n && "не включенные" !in n
        return when {
            "плавани" in n -> 2
            Regex("№\\s*201\\b").containsMatchIn(n) || "10 марта 2026" in n -> 2
            olympicSummer -> 2
            "зимних" in n || "военно-прикладные" in n || "не включенные" in n -> 0
            "положени" in n && "классификац" in n -> 1
            else -> 0
        }
    }

    fun parse(json: String): List<LawDoc> {
        val items = JSONObject(json).optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).map { i ->
            val o = items.getJSONObject(i)
            val name = o.optString("name").ifEmpty { o.optString("complexName") }.replace(Regex("\\s+"), " ").trim()
            LawDoc(
                eo = o.getString("eoNumber"),
                date = LocalDate.parse(o.getString("publishDateShort").take(10)),
                number = o.optString("number"),
                name = name,
                relevance = relevance(name),
            )
        }
    }

    /** Последние документы Минспорта со словом «классификации». Вызывать не в главном потоке. */
    fun fetch(): List<LawDoc> {
        val q = "?SignatoryAuthorityId=$MINSPORT&Name=${URLEncoder.encode("классификации", "UTF-8")}" +
            "&PageSize=10&Index=1&SortedBy=4&SortDestination=1" // на 30 записях портал иногда зависает
        return parse(httpGet(API + q, "application/json"))
    }
}

/**
 * Раздел «ЕВСК» на сайте Всероссийской федерации плавания: там публикуется действующая таблица норм
 * (файл .xls) и прежние редакции. Новый файл в разделе — сигнал, что нормы могли измениться.
 */
object FederationWatcher {
    const val PAGE = "https://www.russwimming.ru/documents/players/evsk/"
    private const val SITE = "https://www.russwimming.ru"
    const val CURRENT_FILE = "$SITE/upload/iblock/5c0/y2mwug0j4mqrww002ufhrywnkxtfkx6r/Plavanie_EVSK_2026_2029.xls"

    /** Файлы, которые были в разделе на момент выпуска приложения (30.04.2026 — действующая редакция). */
    val baseline = setOf(
        CURRENT_FILE,
        "$SITE/upload/iblock/454/2p9mhknbbs3fltf01qc1d5lhn5ijb41c/plavanie_dejstvuyut_c_26_noyabrya_2024_g_197d4117d4.xls",
        "$SITE/upload/iblock/f08/h5f450n8uiifjvbxe024btrgkq0y3tn4/plavanie_dejstvuyut_c_23_maya_2024_g_3d2d5d933f.xls",
        "$SITE/upload/iblock/8dd/e8ktlp2jq6lpj13gd5rau540bibfa769/Polozhenie_o_Edinoj_vserossijskoj_sportivnoj_klassifikaczii_dejstvuet_s_27_marta_2023_goda.doc",
        "$SITE/upload/iblock/238/4fp6xqnpno7nebrq3m43v03wybfa3ccc/Plavanie_EVSK2022.xls",
    )

    private val item = Regex(
        "documents__date\">\\s*(\\d{2})\\.(\\d{2})\\.(\\d{4})\\s*</div>.*?documents__title\">([^<]+)</p>.*?documents__download\" href=\"([^\"]+)\"",
        RegexOption.DOT_MATCHES_ALL,
    )

    fun relevance(title: String): Int {
        val t = title.lowercase().replace('ё', 'е')
        return when {
            "положени" in t -> 1
            "евск" in t || "норм" in t || "разряд" in t -> 2
            else -> 0
        }
    }

    fun parse(html: String): List<LawDoc> = item.findAll(html).map { m ->
        val (d, mo, y, title, href) = m.destructured
        val name = title.replace(Regex("\\s+"), " ").trim()
        LawDoc(
            eo = if (href.startsWith("http")) href else SITE + href,
            date = LocalDate.of(y.toInt(), mo.toInt(), d.toInt()),
            number = "", name = name, relevance = relevance(name),
        )
    }.toList()

    /** Вызывать не в главном потоке. */
    fun fetch(): List<LawDoc> = parse(httpGet(PAGE, "text/html"))
}

internal fun httpGet(url: String, accept: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 30_000
    c.readTimeout = 60_000 // портал иногда отвечает медленно
    c.setRequestProperty("Accept", accept)
    c.setRequestProperty("User-Agent", "TvoyStartSwim/1.0 (Android)")
    try {
        if (c.responseCode != 200) throw IllegalStateException("Сайт ответил ${c.responseCode}")
        return c.inputStream.bufferedReader().readText()
    } finally {
        c.disconnect()
    }
}
