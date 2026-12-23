#!/usr/bin/env python3
"""
Builds the dictionaries of the European languages other than English, Polish and Ukrainian (those
have build_dict.py). Same idea and same file format: words and how common they are come from
FrequencyWords (film subtitles), and the language's spelling dictionary sorts out the typos.

    tools/europe.py <FrequencyWords 2018 folder> <LibreOffice dictionaries folder> <out folder> [languages]

Needs the hunspell command, and libvoikko with python3-libvoikko for Finnish.
"""
import collections, os, re, subprocess, sys, unicodedata

import build_dict
from build_dict import capitalised
from hunspell_forms import Hunspell

LATIN = "abcdefghijklmnopqrstuvwxyz"
Language = collections.namedtuple("Language", "counts spelling letters extra fix")


def language(spelling, letters, extra="", counts=None, fix=None):
    return Language(counts, spelling.split(), letters, extra.split(), fix or (lambda w: w))


CYRILLIC_SR = dict(zip("абвгдђежзијклмнопрстћуфхцчш", "abvgdđežzijklmnoprstćufhcčš"), љ="lj", њ="nj", џ="dž")
EVERYWHERE = "ok okay wow hey wifi app email sms tv whatsapp google".split()


def icelandic(w):
    """The subtitles were saved with the wrong code page: ūađ → það"""
    return w.replace("ū", "þ").replace("đ", "ð").replace("ķ", "ó")


LANGUAGES = {
    "de": language("de/de_DE_frami", LATIN + "äöüß", """naja sowas nee nö moin tschüss jep boah äh ähm hab wär wärs
        gibts gehts wirds hats ists machts nem ner nen aufm ausm vorm übers fürs unterm überm hinterm grad ne na
        handy wlan mail selfie emoji lol hallöchen servus grüß grüezi"""),
    "fr": language("fr_FR/dictionaries/fr", LATIN + "'àâäæçéèêëîïôöœùûüÿ", """ouais nan bah ben hein euh mdr ptdr svp stp
        mail appli coucou bisous bisou coeur soeur soeurs oeil oeuf oeufs oeuvre oeuvres boeuf noeud voeux
        c'est c'était j'ai j'avais j'étais j'aime j'en j'y j'aurais n'est n'a n'ai n'y n'en n'était s'il s'ils qu'il
        qu'ils qu'elle qu'on qu'est qu'un qu'une d'accord d'un d'une d'abord d'ailleurs l'on m'a t'es t'as t'ai s'est
        aujourd'hui quelqu'un quelqu'une jusqu'à jusqu'au jusqu'ici lorsqu'il puisqu'il presqu'île"""),
    "es": language("es/es_ES es/es_MX es/es_AR", LATIN + "áéíóúüñ", """papi mami guay finde porfa jaja jajaja vámonos ey
        uf buf tele cole profe compu celu bici"""),
    "pt": language("pt_PT/pt_PT pt_BR/pt_BR", LATIN + "áàâãçéêíóôõúü", """tá pra pro né cê tô cadê oi tchau beleza valeu zap
        kkk kkkk rsrs vc vcs tb pq abs bjs mãe pai ei""", counts=("pt", "pt_br")),
    "it": language("it_IT/it_IT", LATIN + "'àèéìíîòóù", """boh mah uffa cmq nn haha ahah
        c'è c'era c'erano c'eravamo cos'è cos'ha com'è com'era dov'è dov'era quand'è quant'è anch'io d'accordo d'altronde
        nient'altro qualcos'altro qualcun'altro tutt'altro senz'altro l'ho l'ha l'hai l'hanno m'ha t'ho un'altra
        nessun'altra po'"""),
    "nl": language("nl_NL/nl_NL", LATIN + "'áàéèêëíïóöúü", "oké oke hoi doei euh hmm ff idd zo'n z'n m'n d'r foto's auto's"),
    "cs": language("cs_CZ/cs_CZ", LATIN + "áčďéěíňóřšťúůýž", """okej jo jojo nene seš jseš bejt vem vemte bysme bysem abysme
        kdybysme jdem můžem chcem nashle kámo kámoš brácho mejl appka čau čus ségra brácha"""),
    "sk": language("sk_SK/sk_SK", LATIN + "áäčďéíĺľňóôŕšťúýž", "okej jo kámo kamoš mejl appka čau čaute"),
    "sv": language("sv_SE/dictionaries/sv_SE", LATIN + "åäöéà", "okej tjena hejsan mejl mobilen nåt nån sån sånt nåra dej mej sej"),
    "da": language("da_DK/da_DK", LATIN + "æøåé", "okay hejsa mobilen nån sgu ik lige"),
    "nb": language("no/nb_NO", LATIN + "æøåéèòóôà", "okei heisann mobilen noe noen ikkje altså", counts=("no",)),
    "fi": language("voikko", LATIN + "äöåšž", """okei joo juu eiku emmä mä sä mun sun mulle sulle mulla sulla musta susta mua
        sua oon oot ollu tuu meen tuun moi moikka heippa kännykkä sähköposti kiitti"""),
    "hu": language("hu_HU/hu_HU", LATIN + "áéíóöőúüű", "oké okés szia sziasztok szió puszi hali mobil naa hát"),
    "ro": language("ro/ro_RO", LATIN + "ăâîșț", "bre măi pa mersi ăla aia ăsta asta ăștia",
                   fix=lambda w: w.replace("ş", "ș").replace("ţ", "ț")),
    "hr": language("hr_HR/hr_HR", LATIN + "čćđšž", "okej ej bok ajde hajde mob poruka"),
    "sl": language("sl_SI/sl_SI", LATIN + "čšž", "okej živjo adijo ej kul fejst mejl zdajle"),
    "sr": language("sr/sr-Latn", LATIN + "čćđšž", "okej ej ajde hajde ćao mob poruka"),
    "bg": language("bg_BG/bg_BG", "абвгдежзийклмнопрстуфхцчшщъьюяѝ", "ок окей чао айде бе ма мерси супер имейл приложение уау ей"),
    "el": language("el_GR/el_GR", "αβγδεζηθικλμνξοπρσςτυφχψωάέήίόύώϊϋΐΰ", "οκ οκέι γεια ρε ουάου εμ μέιλ"),
    "et": language("et_EE/et_EE", LATIN + "äöõüšž", "okei jah jep noh tere tsau"),
    "lt": language("lt_LT/lt", LATIN + "ąčęėįšųūž", "okei labas sveikas čiau ačiū"),
    "lv": language("lv_LV/lv_LV", LATIN + "āčēģīķļņšūž", "okei čau sveiki paldies jā"),
    "ca": language("ca/dictionaries/ca", LATIN + "'àéèíïóòúüç", "adéu sisplau apa ei d'acord d'aquí n'hi l'altre s'ha m'ha"),
    "gl": language("gl/gl_ES", LATIN + "áéíóúüñï", "veña ola adeus vale"),
    "is": language("is/is", LATIN + "áéíóúýþæöð", "ókei hæ bæ jæja", fix=icelandic),
    "tr": language("tr_TR/tr_TR", LATIN + "çğıöşüâîû", "tamam selam slm nbr mrb evet hayır ya abi abla"),
}
# Rarer words are correct (the spelling dictionary says so), but come last.
MIN_COUNT = 5
MOST_WORDS = 400000
# Where the subtitles miss too many forms, all the spelling dictionary can make are added as rare ones.
# "-": without prefixes, those would make tens of millions. "?": its rules are special, so ask hunspell.
# "1": one suffix per word, without the rows of pronouns behind Galician verbs.
ALL_FORMS = dict(bg="", ca="-", cs="", el="", es="", gl="-?1", hr="", it="", lt="-", lv="-?", pt="", ro="", sk="?",
                 sl="", **{"is": ""})
# How often a word must be in a million to count although the spelling dictionary refuses it.
FREQUENT_REJECT = 3


def plain(w):
    """without accents: příliš → prilis"""
    w = w.replace("ß", "ss").replace("ø", "o").replace("đ", "d").replace("ı", "i").replace("æ", "ae").replace("œ", "oe")
    return "".join(c for c in unicodedata.normalize("NFD", w) if not unicodedata.combining(c))


def refused(words, base):
    """the words a spelling dictionary refuses"""
    if base == "voikko":
        import libvoikko
        v = libvoikko.Voikko("fi")
        return {w for w in words if not v.spell(w)}
    out = subprocess.run(["hunspell", "-i", "utf-8", "-d", base, "-l"], input="\n".join(words) + "\n",
                         capture_output=True, text=True, check=True).stdout
    return set(out.split("\n"))


def one_edit(w, letters):
    for i in range(len(w) + 1):
        if i < len(w):
            yield w[:i] + w[i + 1:]
            for c in letters:
                yield w[:i] + c + w[i + 1:]
            if i + 1 < len(w):
                yield w[:i] + w[i + 1] + w[i] + w[i + 2:]
        for c in letters:
            yield w[:i] + c + w[i:]


def spoken_czech(w, good):
    """Everybody says dobrej, velkýho, můžem; the dictionary only has dobrý, velkého, můžeme."""
    for a, options in (("ejch", ("ých",)), ("ejm", ("ým",)), ("ej", ("ý", "é", "í")), ("ýho", ("ého",)), ("ýmu", ("ému",)),
                       ("ý", ("é",)), ("ama", ("ami",)), ("em", ("eme",))):
        if w.endswith(a) and len(w) > len(a) + 2 and any(w[:-len(a)] + b in good for b in options):
            return True
    return False


def all_forms(L, rx, base, how, names, good):
    out = {}
    for w in Hunspell(base).forms("-" not in how, "1" not in how):
        lower = L.fix(w.lower())
        # dell'acqua: the keyboard looks at both parts by itself, see Languages.java
        if 1 < len(w) <= 40 and "'" not in lower and rx.match(lower):
            out[lower] = out.get(lower, True) and w != lower
    if "?" in how:
        words = sorted(out)
        bad = refused([capitalised(w) if out[w] else w for w in words], base)
        out = {w: out[w] for w in words if (capitalised(w) if out[w] else w) not in bad}
    names.update(w for w, name in out.items() if name and w not in good)
    return set(out)


def load(lang, counts_folder, spelling_folder):
    L = LANGUAGES[lang]
    rx = re.compile("[" + L.letters.replace("'", "") + "]+(?:'[" + L.letters.replace("'", "") + "]+)?'?$")
    counts, total = collections.Counter(), 0
    for g in L.counts or (lang,):
        for line in open(f"{counts_folder}/{g}/{g}_full.txt", encoding="utf-8"):
            w, _, n = line.rstrip("\n").rpartition(" ")
            w, n = L.fix(w.replace("’", "'")), int(n)
            total += n
            if rx.match(w) and len(w) <= 40 and not w.endswith("'"):
                counts[w] += n
    # Languages with endless compounds: the rarest ones are mostly typos, and checking takes ages.
    if lang not in ALL_FORMS:
        counts = {w: n for w, n in counts.items() if n >= MIN_COUNT or lang in ("fr", "sr", "tr")}
    # letters on their own: only the really common ones are words
    counts = {w: n for w, n in counts.items() if len(w) > 1 or n > total / 3000}

    good, names, left = {}, set(), sorted(counts)
    for name in (False, True):
        for base in L.spelling:
            path = base if base == "voikko" else os.path.join(spelling_folder, base)
            bad = refused([capitalised(w) for w in left] if name else left, path)
            for w in left:
                if (capitalised(w) if name else w) not in bad:
                    good[w] = counts[w]
                    if name:
                        names.add(w)
            left = [w for w in left if w not in good]

    rare = {w for w, n in good.items() if n < MIN_COUNT}
    good = {w: n for w, n in good.items() if n >= MIN_COUNT}
    left = [w for w in left if counts[w] >= MIN_COUNT]
    if lang in ALL_FORMS:
        rare |= all_forms(L, rx, os.path.join(spelling_folder, L.spelling[0]), ALL_FORMS[lang], names, good)

    without_accents = {plain(w) for w in good}
    known = {}  # words the dictionary refuses but people use: never wrong, never pushed
    for w in left:
        n = counts[w]
        if lang == "cs" and spoken_czech(w, good):
            good[w] = n
        elif (n >= FREQUENT_REJECT * total / 1e6 and len(w) > 2 and w not in without_accents
                and not (w[0] == "l" and "i" + w[1:] in good)  # lch: a scanning error
                and all(good.get(x, 0) < 3 * n for x in one_edit(w, L.letters))):
            known[w] = n
    if lang == "nl":  # the subtitle tokenizer cut off the 's
        plurals = {w + "'s": n // 10 for w, n in good.items() if w[-1] in "aiouy" and n >= 100 and w not in names}
        bad = refused(sorted(plurals), os.path.join(spelling_folder, L.spelling[0]))
        good.update((w, n) for w, n in plurals.items() if w not in bad)
    for w in L.extra + EVERYWHERE:
        if rx.match(w) or w.isascii():
            good[w] = max(good.get(w, 0), round(total * 3e-5))
            names.discard(w)
    if lang in ("fr", "it", "ca"):  # c'est, c'è, n'hi: the tokenizer cut them in two, but they're everywhere
        for w in L.extra:
            if "'" in w:
                good[w] = max(good.get(w, 0), min(good.get(w.split("'")[1], 0), round(total * 1e-3)))
    if lang == "de":  # in Switzerland there's no ß
        for w in [w for w in good if "ß" in w]:
            if w.replace("ß", "ss") not in good:
                known[w.replace("ß", "ss")] = 1
                if w in names:
                    names.add(w.replace("ß", "ss"))
    if lang == "sr":  # everything comes twice here, so leave out the rarest
        rare = set()
        good = {w: good[w] for w in sorted(good, key=lambda w: (-good[w], w))[:200000]}
    for w in rare:
        known.setdefault(w, 1)
    if lang == "sr":  # both alphabets, letter by letter the same
        pairs = sorted(((lat, cyr) for cyr, lat in CYRILLIC_SR.items()), key=lambda p: -len(p[0]))
        for d in (good, known):
            for w, n in list(d.items()):
                c = w
                for lat, cyr in pairs:
                    c = c.replace(lat, cyr)
                if not re.search("[a-z]", c):
                    d[c] = n
                    if w in names:
                        names.add(c)

    best = sorted(good, key=lambda w: (-good[w], w))[:MOST_WORDS]
    top = max(good.values())
    words = {w: (build_dict.bucket(good[w], top), w in names) for w in best}
    for w in known:
        words.setdefault(w, (1, w in names))
    print(f"{lang}: {total / 1e6:.0f} million words read, {len(good)} good ones, {len(known)} known, "
          f"{' '.join(sorted(known, key=lambda w: -known[w])[:40])}")
    return words


if __name__ == "__main__":
    counts_folder, spelling_folder, out = sys.argv[1:4]
    for lang in sys.argv[4:] or LANGUAGES:
        build_dict.build(lang, load(lang, counts_folder, spelling_folder), f"{out}/{lang}.dict.gz")
