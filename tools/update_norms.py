#!/usr/bin/env python3
"""
Обновление таблицы нормативов ЕВСК (плавание) из официального источника.

Источник — раздел «ЕВСК» на сайте Всероссийской федерации плавания:
https://www.russwimming.ru/documents/players/evsk/ — там публикуется действующая редакция
норм (приложение к приказу Минспорта) в виде файла .xls.

Скрипт берёт самую свежую редакцию, переводит таблицу норм в формат приложения (norms.json)
и сравнивает с предыдущей. Если нормы изменились — пишет новый файл с новой версией.

  python tools/update_norms.py --out docs/norms/latest.json --previous docs/norms/latest.json \
      --fallback app/src/main/assets/norms.json
  python tools/update_norms.py --check app/src/main/assets/norms.json   # сверка встроенной таблицы

Код выхода: 0 — нет изменений / совпадает, 10 — таблица обновлена, 1 — ошибка, 2 — расхождение (--check).
"""
import argparse
import datetime as dt
import io
import json
import re
import sys
import urllib.request

SITE = "https://www.russwimming.ru"
PAGE = SITE + "/documents/players/evsk/"
UA = {"User-Agent": "TvoyStartSwim-norms-bot/1.0"}
RANKS = ["МСМК", "МС", "КМС", "I", "II", "III", "I юн.", "II юн.", "III юн."]

STROKES = [
    (r"^Вольный стиль", "free", "вольный стиль"),
    (r"^На спине", "back", "на спине"),
    (r"^Брасс", "breast", "брасс"),
    (r"^Баттерфляй", "fly", "баттерфляй"),
    (r"^Комплексное", "medley", "комплексное плавание"),
]

ITEM = re.compile(
    r'documents__date">\s*(\d{2})\.(\d{2})\.(\d{4})\s*</div>.*?documents__title">([^<]+)</p>.*?documents__download" href="([^"]+)"',
    re.S,
)


def get(url: str) -> bytes:
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as r:
        return r.read()


def latest_document():
    html = get(PAGE).decode("utf-8", "replace")
    docs = []
    for d, m, y, title, href in ITEM.findall(html):
        t = " ".join(title.split())
        if "плаван" in t.lower() and re.search(r"\.xlsx?$", href, re.I):
            docs.append((dt.date(int(y), int(m), int(d)), t, href if href.startswith("http") else SITE + href))
    if not docs:
        raise RuntimeError("На странице ЕВСК не найдено ни одного файла .xls с нормами по плаванию")
    docs.sort(key=lambda x: x[0], reverse=True)
    return docs[0]


def rows_from_file(data: bytes, url: str):
    """Все строки всех листов как списки строк."""
    if url.lower().endswith(".xlsx"):
        import openpyxl
        wb = openpyxl.load_workbook(io.BytesIO(data), read_only=True, data_only=True)
        for ws in wb.worksheets:
            for row in ws.iter_rows(values_only=True):
                yield [cell_text(v) for v in row]
    else:
        import xlrd
        wb = xlrd.open_workbook(file_contents=data)
        for sh in wb.sheets():
            for i in range(sh.nrows):
                yield [cell_text(v) for v in sh.row_values(i)]


def cell_text(v) -> str:
    if v is None:
        return ""
    if isinstance(v, float):
        return f"{v:.2f}"
    return str(v)


def parse_time(s: str):
    s = s.strip()
    if s in ("", "-", "—"):
        return None
    m = re.fullmatch(r"(\d+),(\d\d),(\d\d)", s)  # опечатка вида «2,10,60» = 2:10,60
    if m:
        s = f"{m.group(1)}:{m.group(2)},{m.group(3)}"
    s = s.replace(",", ".")
    total = 0.0
    for part in s.split(":"):
        total = total * 60 + float(part)
    return round(total, 2)


def build_events(rows):
    pool = None
    events = []
    for r in rows:
        r = (r + [""] * 21)[:21]
        head = re.sub(r"\s+", "", r[0])
        if head.startswith("Бассейн25"):
            pool = 25
            continue
        if head.startswith("Бассейн50"):
            pool = 50
            continue
        if pool is None or not re.fullmatch(r"\d+(\.0+)?", r[0].strip()):
            continue
        name = " ".join(r[1].split())
        if name.startswith("Эстафета"):
            m = re.search(r"4\s*[хx]\s*(\d+)\s*м\s*-\s*(вольный стиль|комбинированная)", name)
            if not m:
                raise RuntimeError(f"Не распознана эстафета: {name}")
            dist, kind = m.group(1), m.group(2)
            sid = "free" if kind == "вольный стиль" else "medley"
            did = f"relay_{sid}4x{dist}_{pool}"
            disp = f"Эстафета 4×{dist} м " + ("в/с" if sid == "free" else "комбинированная") + f" ({pool} м)"
            group = "relay"
            cond = "Норматив выполняется на первом этапе эстафеты" + (" (на спине)" if sid == "medley" else "") + \
                " — время спортсмена, стартующего первым."
        else:
            st = next((s for s in STROKES if re.search(s[0], name)), None)
            dm = re.search(r"(\d+)\s*м", name)
            if not st or not dm:
                raise RuntimeError(f"Не распознана дисциплина: {name}")
            dist = dm.group(1)
            did = f"{st[1]}{dist}_{pool}"
            disp = f"{dist} м {st[2]} ({pool} м)"
            group = st[1]
            cond = ""
        vals = [parse_time(x) for x in r[3:21]]
        for sex, off in (("m", 0), ("f", 1)):
            events.append({
                "id": f"{sex}_{did}", "sex": sex, "discipline": did, "name": disp, "group": group, "pool": pool,
                "age": "adult", "condition": cond, "timing": "auto", "track": None, "water": None, "windRule": False,
                "norms": vals[off::2],
            })
    # Проверки здравого смысла: иначе файл не публикуется
    if len(events) < 60:
        raise RuntimeError(f"Слишком мало дисциплин: {len(events)}")
    for e in events:
        n = e["norms"]
        if len(n) != 9 or any(x is None for x in n) or any(n[i] > n[i + 1] for i in range(8)):
            raise RuntimeError(f"Подозрительная строка норм: {e['id']} {n}")
    return events


def norms_key(events):
    return sorted((e["id"], tuple(e["norms"])) for e in events)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out")
    ap.add_argument("--previous")
    ap.add_argument("--fallback", help="таблица, с которой сравнивать, если --previous ещё нет")
    ap.add_argument("--check", help="сверить с этим norms.json и выйти")
    a = ap.parse_args()

    date, title, url = latest_document()
    print(f"Официальный документ: {date} «{title}»\n{url}")
    events = build_events(list(rows_from_file(get(url), url)))
    print(f"Дисциплин в таблице: {len(events)}")

    if a.check:
        ref = json.load(open(a.check, encoding="utf-8"))
        if norms_key(ref["events"]) == norms_key(events):
            print("Встроенная таблица совпадает с официальным файлом.")
            return 0
        old = dict(norms_key(ref["events"]))
        for k, v in norms_key(events):
            if old.get(k) != v:
                print(f"Расхождение: {k}: в приложении {old.get(k)}, в официальном файле {v}")
        return 2

    prev = None
    for p in (a.previous, a.fallback):
        if p:
            try:
                prev = json.load(open(p, encoding="utf-8"))
                break
            except FileNotFoundError:
                continue
    if prev is not None and norms_key(prev["events"]) == norms_key(events):
        print("Нормы не изменились — публиковать нечего.")
        return 0

    base = prev or {}
    doc = {
        "version": dt.date.today().strftime("%Y.%m.%d") + "-vfp",
        "generatedAt": dt.date.today().isoformat(),
        "source": f"Всероссийская федерация плавания, раздел «ЕВСК»: «{title}» от {date:%d.%m.%Y}",
        "sourceUrl": PAGE,
        "sourceFile": url,
        "verified": True,
        "ranks": RANKS,
        "conditions": base.get("conditions", {}),
        "rankMinLevel": base.get("rankMinLevel", {}),
        "rankMinAge": base.get("rankMinAge", {}),
        "windRanks": [],
        "electronicRanks": base.get("electronicRanks", ["МСМК", "МС"]),
        "notes": ["Таблица собрана автоматически из официального файла ВФП. "
                  "Условия выполнения (возраст, уровень, хронометраж) перенесены из предыдущей версии — "
                  "сверьте их с новым приказом."],
        "events": events,
    }
    with open(a.out, "w", encoding="utf-8") as f:
        json.dump(doc, f, ensure_ascii=False, indent=1)
    print(f"Нормы изменились — записан {a.out}, версия {doc['version']}")
    return 10


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as e:  # noqa: BLE001
        print(f"Ошибка: {e}", file=sys.stderr)
        sys.exit(1)
