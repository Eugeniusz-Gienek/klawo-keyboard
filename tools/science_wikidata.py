#!/usr/bin/env python3
"""
Names of compounds, elements, units, minerals, diseases and so on from Wikidata (CC0), in English, Polish and Ukrainian, for
science.py. Writes lines with a language, a word, in how many Wikipedias there's something about it, and "name" if it's
the whole name of something or "part" if it's from a longer one.

    python3 tools/science_wikidata.py wikidata.tsv      (takes 10 to 20 minutes, the server has a time limit)
"""
import collections, json, re, sys, time, urllib.parse, urllib.request

AGENT = "KlawoKeyboard-wordlists/1.0 (https://github.com/Eugeniusz-Gienek/klawo-keyboard)"
KINDS = {
    "element": "Q11344", "unit": "Q47574", "quantity": "Q107715", "reaction": "Q36534", "class of compounds": "Q47154513",
    "material": "Q214609", "particle": "Q22675015", "mineral": "Q12089225", "rock": "Q8063", "disease": "Q12136",
    "instrument": "Q3099911", "meter": "Q2041172", "cell type": "Q189118", "organelle": "Q5058355", "medication": "Q12140",
    "astronomical object": "Q17444909", "imaging": "Q931309", "theorem": "Q65943", "mathematical object": "Q246672",
    "isotope": "Q25276", "microscopy": "Q1074953", "science": "Q11862829",
}
FORMULAS = 1600000  # things with a chemical formula, in portions
PORTION = 100000
LANGS = {"en": "[a-z]+", "pl": "[a-ząćęłńóśźż]+", "uk": "[а-щьюяєіїґ]+(?:'[а-щьюяєіїґ]+)?"}
AT_LEAST = 6  # Wikipedias
# phthalic acid, kwas ftalowy, фталева кислота: that's as good as a name of its own
ACID = re.compile("([a-z]+) acid|kwas ([a-ząćęłńóśźż]+wy)|([а-щьюяєіїґ']+а) кислота")


def ask(query):
    for _ in range(3):
        try:
            data = urllib.parse.urlencode({"query": query, "format": "json"}).encode()
            r = urllib.request.Request("https://query.wikidata.org/sparql", data, {"User-Agent": AGENT})
            with urllib.request.urlopen(r, timeout=75) as f:
                return [{k: v["value"] for k, v in b.items()} for b in json.load(f)["results"]["bindings"]]
        except (OSError, ValueError) as e:  # too slow: then the answer just stops somewhere
            print("  again:", e, file=sys.stderr)
            time.sleep(8)
    return []


def things():
    """id → (how many Wikipedias, kinds)"""
    found = {}
    plain = 'hint:Query hint:optimizer "None" . '
    rare = f"?x wikibase:sitelinks ?s FILTER(?s >= {AT_LEAST})"
    asked = [(k, f"{plain} ?x {p} wd:{q} . {rare}") for k, q in KINDS.items() for p in ("wdt:P279*", "wdt:P31")]
    asked += [("compound", f"{plain} {{ SELECT ?x WHERE {{ ?x wdt:P274 ?f }} LIMIT {PORTION} OFFSET {i} }} {rare}")
              for i in range(0, FORMULAS, PORTION)]
    for kind, body in asked:
        answer = ask(f"SELECT DISTINCT ?x ?s WHERE {{ {body} }}")
        print(kind, len(answer), file=sys.stderr)
        for a in answer:
            x = found.setdefault(a["x"].rsplit("/", 1)[1], (int(a["s"]), set()))
            x[1].add(kind)
    return found


def main(out):
    found = things()
    ids = sorted(found)
    words = collections.defaultdict(lambda: [0, "part"])
    for i in range(0, len(ids), 350):
        these = " ".join("wd:" + x for x in ids[i:i + 350])
        for a in ask(f'SELECT ?x ?l (LANG(?l) AS ?g) WHERE {{ VALUES ?x {{ {these} }} ?x rdfs:label ?l '
                     f'FILTER(LANG(?l) IN ("en", "pl", "uk")) }}'):
            links, kinds = found[a["x"].rsplit("/", 1)[1]]
            label = a["l"].replace("’", "'").replace("ʼ", "'")
            for m in re.finditer(r"[^\W\d_]+(?:'[^\W\d_]+)*", label):
                w = m.group(0)
                # a name: Planck, London. Only the first word may have a capital letter for no reason
                if w != w.lower() and (a["g"] == "en" or m.start() > 0 or w[1:] != w[1:].lower()):
                    continue
                w = w.lower()
                if len(w) < 4 or not re.fullmatch(LANGS[a["g"]], w):
                    continue
                e = words[a["g"], w]
                e[0] = max(e[0], links)
                # sciences are all kinds of things, from biophysics to heraldry
                acid = ACID.fullmatch(label.lower())
                if (w == label.lower() or (acid and w in acid.groups())) and kinds - {"science"}:
                    e[1] = "name"
    with open(out, "w", encoding="utf-8") as f:
        for (lang, w), (links, kind) in sorted(words.items()):
            f.write(f"{lang}\t{w}\t{links}\t{kind}\n")
    print(len(words), "words", file=sys.stderr)


if __name__ == "__main__":
    main(sys.argv[1])
