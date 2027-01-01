#!/usr/bin/env python3
"""
Builds the science words, app/src/main/assets/science/*.dict.gz: chemistry, physics, biology, medicine, maths, geology,
astronomy. Same format as the dictionaries, see build_dict.py.

No list says for every word whether it's science, so a small classifier (groups of letters, logistic regression)
learns it from the ones that are marked and looks at all others:

- English: what hangs below "chemical compound", "physical phenomenon", "unit of measurement" and so on in Open English
  WordNet. Then the scientific word list by John Petrie, as far as people use the words at all (wordfreq)
- Polish: all words of the spelling dictionary. SGJP (Morfeusz 2) marks some as chem., fiz., biol., and relatives of the
  English ones are science, too: polymerization, polimeryzacja. Their forms come from SGJP
- Ukrainian: the same with its spelling dictionary and the relatives in both: полімеризація
- All three: names of compounds, minerals, medicines, diseases... from Wikidata, see science_wikidata.py. Those that no
  dictionary has get the endings of a word that ends the same way: semaglutyd like peptyd

    pip install wordfreq morfeusz2 scikit-learn pyyaml
    git clone --depth 1 https://github.com/globalwordnet/english-wordnet
    python3 tools/science_wikidata.py wikidata.tsv
    python3 tools/science.py english-wordnet petrie.txt pl_PL_words.txt uk_UA uk.counts,ukweb.counts wikidata.tsv [out folder]

petrie.txt: the words in @cspell/dict-scientific-terms-us (npm), pl_PL_words.txt: those in @cspell/dict-pl_pl, both
unpacked with cspell-trie-lib. uk_UA: the Ukrainian Hunspell dictionary. The counts: see context/build.sh.
"""
import bisect, collections, glob, json, math, os, re, sys, warnings

import numpy as np
import yaml
from sklearn.feature_extraction.text import HashingVectorizer
from sklearn.linear_model import LogisticRegression
from wordfreq import get_frequency_dict, zipf_frequency

from build_dict import build
from hunspell_forms import Hunspell
from science_extra import EXTRA, NOT

warnings.filterwarnings("ignore")
HERE = os.path.dirname(os.path.abspath(__file__))
DICTS = HERE + "/../app/src/main/assets/dicts/"

# what's below these in WordNet...
BELOW = """chemical compound;chemical element;polymer;elementary particle;subatomic particle;molecule;ion;
alloy;mineral;enzyme;protein;chemical process;chemical reaction;physical phenomenon;physical property;unit of measurement;
natural science;mathematics;organelle;microorganism;scientific instrument;measuring instrument;mathematical function;geometry;
electricity;reagent;solvent;organic process;statistics;genetics;endocrine;law of nature;electronics;spectroscopy;
chemical analysis;chemical bond;isotope;chemical group;free radical;geological phenomenon;geological time;
chemical phenomenon;biological science;chemical science;natural philosophy;uranology;geology;medical specialty;disease;
scientific theory;medical procedure""".replace("\n", "").split(";")
# ...and what belongs to these
TOPICS = """chemical science;biological science;natural philosophy;mathematics;phytology;statistics;medical specialty;
genetics;general anatomy;geology;uranology;zoology;physiology;pathology;electronics;meteorology""".replace("\n", "").split(";")
NO_SCIENCE = ["monetary unit", "drug of abuse"]
# Polish subject marks
MARKS = {"chem.", "fiz.", "biol.", "med.", "anat.", "mat.", "astron.", "geol.", "meteor.", "farm."}
NO_MARKS = {"przest.", "gwar.", "pot.", "wulg.", "daw.", "reg.", "rub.", "żart.", "etn."}
# species: half of Petrie's list, and nobody types them without looking them up
# from this bucket on a word isn't worth a note
EVERYDAY = 44
SPECIAL = 0.9
QUITE_RARE = 28
OF_MINE = 60  # the same for those in science_extra.py
SPECIES = re.compile("(us|a|um|is|ii|ae|i|ensis)$")


# ------------------------------------------------------------------ relatives in other languages

UK = dict(zip("абвгґдежзийклмнопрстуфхцшчюяєіїщь", "a b v g g d e s s i i k l m n o p r s t u f x c s c u a e i i s".split() + [""]))
REPLACE = {
    "pl": "ch=X cz=c sz=s rz=r dz=d ą=on ę=en ł=l ó=o ś=s ć=c ń=n ż=s ź=s z=s y=i j=i w=v h=g X=x",
    "en": "sch=sx ph=f th=t rh=r ch=X ck=k qu=kv ae=e oe=e ce=Ce ci=Ci cy=Cy c=k C=c x=ks z=s y=i j=i w=v h=g X=x",
}
ENDINGS = {
    "en": "isation ation ition tion sion icity ivity abiliti iti ikali ikal iks ik ous ive al ism ist ies ium um us is ia ei i e a "
          "ar ari s",
    "pl": "isacia acia icia cia sia icnosc ivnosc nosc osc icni icnie ni ovi ism ista ium um us ia iia a i e o",
    "uk": "isacia acia icia cia sia icnist ivnist nist ist icnii nii ovii ism ii ia iia a i e o um us ium",
}


def root(lang, word):
    """polymerization, polimeryzacja and полімеризація → polimer"""
    if lang == "uk":
        s = "".join(UK.get(c, "") for c in word)
    else:
        s = word
        for pair in REPLACE[lang].split():
            a, b = pair.split("=")
            s = s.replace(a, b)
    s = re.sub(r"(.)\1+", r"\1", s)
    for e in sorted(ENDINGS[lang].split(), key=len, reverse=True):
        if s.endswith(e) and len(s) - len(e) >= 4:
            return s[:-len(e)]
    return s


class Classifier:
    def __init__(self, science, others):
        self.hash = HashingVectorizer(analyzer="char_wb", ngram_range=(2, 6), n_features=2 ** 20)
        science, others = sorted(science), sorted(set(others) - set(science))
        print(f"  learns from {len(science)} + {len(others)}", file=sys.stderr)
        y = np.r_[np.ones(len(science)), np.zeros(len(others))]
        self.model = LogisticRegression(C=8, max_iter=300, class_weight="balanced").fit(self.hash.transform(science + others), y)

    def __call__(self, words):
        words = sorted(words)
        return dict(zip(words, map(float, self.model.predict_proba(self.hash.transform(words))[:, 1])))


class Rhymes:
    """Which of these words ends most like another one: peptyd for semaglutyd."""

    def __init__(self, words):
        self.reversed = sorted(w[::-1] for w in words)

    def __call__(self, word, at_least=3):
        back = word[::-1]
        i = bisect.bisect_left(self.reversed, back)
        near = [(len(os.path.commonprefix([back, r])), r) for r in self.reversed[max(0, i - 1):i + 1]]
        best = max(near, default=(0, ""))
        return best[1][::-1] if best[0] >= at_least else None


def read_wikidata(path):
    """language → word → (how many Wikipedias, is it a whole name?)"""
    out = collections.defaultdict(dict)
    with open(path, encoding="utf-8") as f:
        for line in f:
            lang, w, links, kind = line.rstrip("\n").split("\t")
            out[lang][w] = int(links), kind == "name"
    return out


def every(words, n):
    """n of them, always the same ones"""
    words = sorted(words)
    return words[::max(1, len(words) // n)]


def read(path):
    """The words in one of our dictionaries → frequency bucket."""
    import gzip, struct
    d = gzip.open(path).read()
    letters = [chr(struct.unpack_from(">H", d, 5 + 2 * i)[0]) for i in range(d[4])]
    base = 5 + 2 * d[4] + 4
    out = {}

    def walk(node, word):
        _, _, _, n, first = struct.unpack_from(">BBBBI", d, base + 8 * node)
        for child in range(first, first + n):
            ch, info = d[base + 8 * child], d[base + 8 * child + 1]
            if info & 127:
                out[word + letters[ch]] = info & 127
            walk(child, word + letters[ch])

    walk(0, "")
    return out


# ------------------------------------------------------------------ English

def english(wordnet, petrie, abroad, wiki):
    """science words → how sure, and everything that could be one. abroad: roots of Polish and Ukrainian words"""
    synsets = {}
    loader = getattr(yaml, "CSafeLoader", yaml.SafeLoader)
    for f in glob.glob(wordnet + "/src/yaml/*.yaml"):
        if "entries" not in f and "frames" not in f:
            with open(f, encoding="utf-8") as y:
                synsets.update(yaml.load(y, Loader=loader))
    below, named = collections.defaultdict(list), collections.defaultdict(list)
    for k, v in synsets.items():
        for h in v.get("hypernym", []) + v.get("instance_hypernym", []):
            below[h].append(k)
        for m in v["members"]:
            named[m.lower()].append(k)

    def down(names):
        seen, todo = set(), [k for n in names for k in named[n] if k.endswith("n")]
        while todo:
            k = todo.pop()
            if k not in seen:
                seen.add(k)
                todo += below[k]
        return seen

    topics = {k for n in TOPICS for k in named[n]}
    science = down(BELOW) | {k for k, v in synsets.items() if topics & set(v.get("domain_topic", []))}
    science -= down(NO_SCIENCE)
    marked = collections.Counter(m for k in science for m in synsets[k]["members"] if re.fullmatch("[a-z]{3,}", m))
    use = get_frequency_dict("en", wordlist="large")
    marked = {w for w, n in marked.items() if n >= len(named[w]) / 2 and zipf_frequency(w, "en", "large") < 4.5}
    marked |= {w for w, (_, name) in wiki.items() if name and zipf_frequency(w, "en", "large") < 3.5}

    lines = {line.strip().lstrip("~").rstrip("*+!") for line in open(petrie, encoding="utf-8")}
    small = {w for w in lines if re.fullmatch("[a-z]{4,}", w)}
    names = {w.lower() for w in lines if re.fullmatch("[A-Z][a-z]{3,}", w)} - small
    other = {m for m in named if re.fullmatch("[a-z]{3,}", m) and m not in marked}
    other |= set(every(names & set(use), 20000)) | set(every({w for w in use if re.fullmatch("[a-z]{4,}", w)} - small, 60000))
    sure = Classifier({w for w in marked if len(w) > 3}, other)((small & set(use)) | marked | set(wiki))
    out = {w: max(p, SPECIAL) if w in marked else p for w, p in sure.items() if w in marked or p > (0.93 if SPECIES.search(w) else 0.6)
           # the same word in Polish or Ukrainian (phonon, фонон): then it's no species, no surname and no slip
           or ((p > 0.25 or len(root("en", w)) > 6) and len(root("en", w)) > 4 and root("en", w) in abroad and not SPECIES.search(w))}
    candidates = {root("en", w) for w in small & set(use) if len(root("en", w)) > 4}
    # polymers, polymeric, polymerized: as far as they're in use or on Petrie's list
    for w in list(out):
        stem = w[:-1] if w[-1] in "ey" else w
        for e in "s es ies ed ing er ic ical ically al ally ous ity ize izes ized izing ization ise ised ising isation".split():
            if stem + e not in out and (stem + e in use or stem + e in small) and len(stem) > 4:
                out[stem + e] = out[w]
        plural = w + "s"
        if plural not in out and re.search("(ene|ane|ine|ide|ate|ite|ase|ose|ol|one|er|on|gen|ion|ism|oid)$", w) and len(w) > 5:
            out[plural] = out[w]
    return out, candidates


# ------------------------------------------------------------------ Polish

def like(form, model, word):
    """A form of the model → the same one of the word: benzenu → grafenu, rurce → nanorurce"""
    if word.endswith(model):
        return word[:-len(model)] + form
    same = len(os.path.commonprefix([word[::-1], model[::-1]]))
    return word[:len(word) - same] + form[len(model) - same:]


def polish(words, wiki):
    import morfeusz2
    look = morfeusz2.Morfeusz(generate=False, expand_tags=False)
    known = read(DICTS + "pl.dict.gz")
    marks, strangers, nouns = collections.defaultdict(set), [], set()
    for line in open(words, encoding="utf-8"):
        w = line.strip()
        if not re.fullmatch("[a-ząćęłńóśźż]{4,}", w):
            continue
        found = [a[2] for a in look.analyse(w)]
        if any(f[2] == "ign" for f in found):
            strangers.append(w)
        for f in found:
            if f[0] == w and f[2] != "ign" and not f[1].startswith("nie"):
                marks[f[1].split(":")[0]] |= {x for q in f[4] for x in q.split(",")}
                if w == f[1].split(":")[0] and re.match(r"subst:sg:nom\S*:(m3|f|n)", f[2]):
                    nouns.add(w)
    roots = {root("pl", w) for w in marks}
    relatives, strong, candidates = yield roots
    science = {w for w, q in marks.items() if q & MARKS or (len(root("pl", w)) > 5 and root("pl", w) in relatives and known.get(w, 0) < 60)}
    science |= {w for w in marks if wiki.get(w, (0, False))[1] and known.get(w, 0) < 44}
    other = {w for w, q in marks.items() if w not in science and (q & NO_MARKS or known.get(w, 0) > 61)}
    sure = Classifier(science, other | set(every(set(marks) - science, 20000)))
    special = {w for w, q in marks.items() if q & MARKS or wiki.get(w, (0, False))[1]} | {w for w in science if root("pl", w) in strong}
    lemmas = {w: max(p, SPECIAL) if w in special else p for w, p in sure(marks).items() if w in science or p > 0.6 or (p > 0.3 and root("pl", w) in candidates)}
    make = morfeusz2.Morfeusz(analyse=False, expand_tags=True)
    out = {}
    for w, p in lemmas.items():
        for form, lemma, tag, *_ in make.generate(w):
            if re.fullmatch("[a-ząćęłńóśźż]+", form) and not form.startswith("nie") and not re.search("sup|com|impt|neg|aglt", tag):
                out[form] = max(out.get(form, 0), p)
    # dichlorometan: SGJP doesn't have it, so its forms are what the list has with the same beginning
    strangers = sorted(w for w in strangers if not w.startswith("nie"))

    def same_start(w):
        k = bisect.bisect_left(strangers, w[:-1])
        while k < len(strangers) and strangers[k].startswith(w[:-1]):
            if len(strangers[k]) <= len(w) + 4:
                yield strangers[k]
            k += 1

    everything = relatives | candidates
    for w, p in sure(strangers).items():
        if p > 0.9 or (p > 0.4 and len(root("pl", w)) > 5 and root("pl", w) in everything):
            for form in same_start(w):
                out.setdefault(form, p)
    rhymes = Rhymes(w for w in lemmas if w in nouns)
    acids = Rhymes(w for w in lemmas if w.endswith("owy"))
    left = {w for w in wiki if w not in out and w not in known and w not in marks}
    for w, p in sure(left).items():
        if not wiki[w][1]:
            if p > 0.6:
                out[w] = p
            continue
        out[w] = max(p, SPECIAL)
        model = (acids if w.endswith("owy") else rhymes)(w)
        for form in {f[0] for f in make.generate(model) if re.fullmatch("[a-ząćęłńóśźż]+", f[0])} if model else ():
            out.setdefault(like(form, model, w), max(p, SPECIAL))
    for line in EXTRA["pl"].split():
        w, _, model = line.partition("=")
        forms = {f[0] for f in make.generate(model or w) if re.fullmatch("[a-ząćęłńóśźż]+", f[0]) and not f[0].startswith("nie")}
        if model:  # grafen, grafenu like benzen, benzenu; nanorurka, nanorurce like rurka, rurce
            forms = {like(f, model, w) for f in forms} if model in marks else set()
        elif w not in marks:
            forms = set(same_start(w))
            if re.search("[nc]ie$", w):  # a noun made of a verb
                forms |= {w[:-1] + e for e in ("e", "a", "u", "em", "om", "ami", "ach")}
        out.update(dict.fromkeys(forms | {w}, 1))
        if not forms:
            print(f"  pl: {line} isn't in the dictionary", file=sys.stderr)
    yield out, set(lemmas)


# ------------------------------------------------------------------ Ukrainian

def ukrainian(hunspell, wiki):
    grammar = Hunspell(hunspell)
    known = read(DICTS + "uk.dict.gz")
    stems = collections.defaultdict(set)
    for w, flags in grammar.stems:
        if re.fullmatch("[а-щьюяєіїґ']{4,}", w) and not w.startswith(("не", "най")):
            stems[w] |= set(flags)
    relatives, strong, candidates = yield {root("uk", w) for w in stems}
    science = {w for w in stems if len(root("uk", w)) > 5 and root("uk", w) in relatives and known.get(w, 0) < 60}
    science |= {w for w in stems if wiki.get(w, (0, False))[1] and known.get(w, 0) < 44}
    other = {w for w in stems if w not in science and known.get(w, 0) > 58}
    sure = Classifier(science, other | set(every(set(stems) - science, 25000)))
    out = {}
    lemmas = set()
    for w, p in sure(stems).items():
        if w in science or p > 0.6 or (p > 0.3 and root("uk", w) in candidates):
            lemmas.add(w)
            if w in science and (root("uk", w) in strong or wiki.get(w, (0, False))[1]):
                p = max(p, SPECIAL)
            for form in grammar.expand(w, sorted(stems[w])):
                if re.fullmatch("[а-щьюяєіїґ']+", form) and not form.startswith(("не", "най")) and form in known:
                    out[form] = max(out.get(form, 0), p)
    rhymes = Rhymes(w for w in lemmas if w in science)
    for w, p in sure({w for w in wiki if w not in out and w not in known}).items():
        if not wiki[w][1]:
            if p > 0.6:
                out[w] = p
            continue
        if re.search("[еєо]ва$", w) and not rhymes(w, 5):
            w = w[:-1] + "ий"  # фталева кислота
        model = rhymes(w)
        forms = grammar.like(w, model) if model else [w]
        out.update((f, max(p, SPECIAL)) for f in forms if not f.startswith(("не", "най")))
    for line in EXTRA["uk"].split():
        w, _, model = line.partition("=")
        if model and w.endswith(model):
            forms = [like(f, model, w) for f in grammar.like(model, model)]
        elif model:
            forms = grammar.like(w, model)
        else:
            forms = [f for flags in grammar.flags(w) for f in grammar.expand(w, flags)]
        out.update((f, 1) for f in forms if not f.startswith(("не", "най")))
        if not forms:
            print(f"  uk: {line} isn't in the dictionary", file=sys.stderr)
    yield out, lemmas


# ------------------------------------------------------------------ how common they are

def scale(main, counts):
    """log10 of a count → bucket in our dictionary"""
    pairs = [(math.log10(counts[w]), f) for w, f in main.items() if 20 < f < 90 and counts.get(w, 0) > 0]
    x, y = np.array(pairs).T
    a = y.std() / x.std()  # both are inexact, a regression would be too flat
    b = y.mean() - a * x.mean()
    print(f"  bucket = {a:.1f} log10(count) + {b:.1f}, from {len(pairs)}", file=sys.stderr)
    return lambda c: a * math.log10(c) + b


def buckets(words, main, counts, default):
    """Nobody counted it: then it's about as rare as its English relative, or the rarest there is."""
    f = scale(main, counts)
    return {w: (max(2, min(100, round(f(counts[w]) if counts.get(w, 0) > 0 else default(w)))), False) for w in words}


def main(wordnet, petrie, pl_words, uk_hunspell, uk_counts, wikidata, out=HERE + "/../app/src/main/assets/science"):
    os.makedirs(out, exist_ok=True)
    wiki = read_wikidata(wikidata)
    pl, uk = polish(pl_words, wiki["pl"]), ukrainian(uk_hunspell, wiki["uk"])
    en, candidates = english(wordnet, petrie, next(pl) | next(uk), wiki["en"])
    en.update(dict.fromkeys(EXTRA["en"].split(), 1))
    relatives = {root("en", w) for w in en}
    strong = {root("en", w) for w, p in en.items() if p >= SPECIAL}
    for lang in ("en", "pl", "uk"):
        if lang == "en":
            words = en
        else:
            words, lemmas = (pl if lang == "pl" else uk).send((relatives, strong, candidates))
            relatives |= {root(lang, w) for w in lemmas}
        for w in NOT[lang].split():
            words.pop(w, None)
        main_words = read(DICTS + lang + ".dict.gz")
        # water and light are science, too, but everybody knows them
        words = {w: p for w, p in words.items() if (len(w) > 4 or p == 1 or main_words.get(w, 0) > 1) and len(w) > 2 and main_words.get(w, 0) < (EVERYDAY if p < 1 else OF_MINE)}
        if lang == "uk":
            counts = collections.Counter()
            for name in uk_counts.split(","):
                for line in open(name, encoding="utf-8"):
                    w, _, n = line.rstrip("\n").rpartition(" ")
                    counts[w] += int(n)
        else:
            counts = {w: f * 1e9 for w, f in get_frequency_dict(lang, wordlist="large").items()}
        found = buckets(words, main_words, counts, lambda w: 2)
        # nobody counted it, but how many Wikipedias have it says something, too
        for w, (links, _) in wiki[lang].items():
            if w in found and found[w][0] < 4 + links // 3:
                found[w] = min(30, 4 + links // 3), False
        if lang == "en":
            english_bucket = {}
            for w in found:
                english_bucket[root("en", w)] = max(english_bucket.get(root("en", w), 0), found[w][0])
        else:
            found = {w: (b if b > 2 else max(2, english_bucket.get(root(lang, w), 2) - 20), c) for w, (b, c) in found.items()}
        # the bit for names says here which words hardly anybody else uses
        found = {w: (b, words[w] >= SPECIAL and (words[w] == 1 or main_words.get(w, 0) < QUITE_RARE)) for w, (b, _) in found.items()}
        build(lang, found, f"{out}/{lang}.dict.gz")
        if "SHOW" in os.environ:  # SHOW=folder: the words with their buckets here and in the dictionary, and how sure
            with open(f"{os.environ['SHOW']}/{lang}.txt", "w", encoding="utf-8") as f:
                for w, (b, _) in sorted(found.items(), key=lambda x: (-x[1][0], x[0])):
                    f.write(f"{w} {b} {main_words.get(w, 0)} {words[w]:.2f} {found[w][1]}\n")


if __name__ == "__main__":
    main(*sys.argv[1:])
