#!/usr/bin/env python3
"""
Builds Klawo Keyboard dictionaries.

Words and frequencies come from FrequencyWords (OpenSubtitles 2018,
https://github.com/hermitdave/FrequencyWords, content CC BY-SA 4.0). Subtitles contain typos,
words written without diacritics and words from other languages, so every word is checked
against the LibreOffice Hunspell dictionary for the language and dropped if Hunspell rejects it.

FrequencyWords has very little Ukrainian (it's from 2018), so those counts come from the newer
OpenSubtitles 2024 and ParaCrawl instead, see tools/context/build.sh. Its spelling dictionary also
refuses a lot of everyday words (see uk_everyday.py), and Ukrainian has so many forms of every word
that no text contains them all, so the rest of the 3.4 million is added as "obscure": bucket 1.

    pip install spylls                 (or have the much faster "hunspell" command installed)
    python3 tools/build_dict.py <lang> <counts> <hunspell bases, e.g. en_US,en_GB> <out.dict.gz>

<counts> is a file with "word count" lines, or several with weights: subtitles.txt,web.txt:0.5

Binary format (big-endian), read by latin/suggest/TrieDictionary.java:
    "SKD1"                      magic
    u8   alphabet size A
    u16  x A                    alphabet (UTF-16 code units), index 0 unused
    u32  node count N
    N x 8-byte nodes, node 0 = root, children of a node are contiguous:
        u8  char index (into alphabet)
        u8  word info: 0 = no word ends here, else bits 0-6 frequency bucket (2..127, log scale;
            1 = correct, but not in the texts) and bit 7 set if the word is normally capitalised (a name: London, Warszawa, Київ)
        u8  highest frequency bucket at or below this node
        u8  child count
        u32 index of first child
    Equal groups of children are stored once, so several nodes may point to the same first child.
"""
import gzip, math, re, shutil, struct, subprocess, sys

import uk_everyday, uk_galician, uk_slang
from hunspell_forms import Hunspell

LANGS = {
    # alphabet, word pattern, minimum corpus count
    "en": ("'abcdefghijklmnopqrstuvwxyz", r"^[a-z]+(?:'[a-z]+)?$", 5),
    "pl": ("abcdefghijklmnopqrstuvwxyząćęłńóśźż", r"^[a-ząćęłńóśźż]+$", 3),
    "uk": ("'абвгґдеєжзиіїйклмнопрстуфхцчшщьюя", r"^[а-щьюяєіїґ]+(?:'[а-щьюяєіїґ]+)?$", 3),
}
# Words Hunspell rejects are still kept if they're this common in the corpus (names, "okay",
# "mmm"...). Not for Polish and Ukrainian, where common rejects lack diacritics or aren't theirs.
KEEP_FREQUENT = {"en": 3000}
# single letters that are real words; other one-letter entries are noise
SINGLE = {"en": set("ai"), "pl": set("aiouwz"), "uk": set("авзоуійяєжб")}

# The English subtitle tokenizer split contractions ("don" + "'t"), so add them back with
# rough corpus-like counts.
EN_CONTRACTIONS = {
    "don't": 1500000, "can't": 600000, "won't": 300000, "didn't": 500000, "doesn't": 300000,
    "isn't": 250000, "wasn't": 200000, "aren't": 120000, "weren't": 60000, "haven't": 200000,
    "hasn't": 70000, "hadn't": 50000, "wouldn't": 150000, "couldn't": 150000,
    "shouldn't": 80000, "mustn't": 10000, "needn't": 5000, "ain't": 50000,
    "i'm": 3000000, "you're": 1000000, "we're": 700000, "they're": 400000,
    "i'll": 1000000, "you'll": 300000, "we'll": 300000, "he'll": 100000, "she'll": 60000,
    "it'll": 60000, "they'll": 100000, "that'll": 40000, "there'll": 10000,
    "i've": 600000, "you've": 300000, "we've": 200000, "they've": 100000,
    "would've": 30000, "could've": 20000, "should've": 20000, "might've": 5000,
    "i'd": 300000, "you'd": 150000, "he'd": 70000, "she'd": 50000, "we'd": 70000,
    "they'd": 60000, "it'd": 20000, "that'd": 20000, "who'd": 10000,
    "it's": 3000000, "that's": 2000000, "what's": 1000000, "he's": 1000000, "she's": 600000,
    "there's": 700000, "here's": 200000, "let's": 800000, "who's": 200000, "where's": 150000,
    "how's": 60000, "everyone's": 10000, "somebody's": 10000, "someone's": 10000,
    "o'clock": 50000, "ma'am": 80000, "y'all": 20000,
    # the way people talk
    "c'mon": 60000, "y'know": 10000, "d'you": 8000, "what'll": 8000, "this'll": 3000, "how'll": 500,
    "who've": 3000, "what've": 3000, "who're": 4000, "why're": 1000, "when'd": 1000, "how've": 1000,
    "there've": 1000, "those're": 300, "these're": 300, "one'll": 300, "nobody'd": 300,
    "somebody'd": 300, "everybody'd": 300, "mightn't": 500, "oughtn't": 500, "daren't": 300,
    "i'd've": 300, "you'd've": 300, "it'd've": 300, "couldn't've": 300, "wouldn't've": 300,
    "shouldn't've": 300, "g'day": 3000, "s'pose": 2000, "coulda": 4000, "shoulda": 5000, "woulda": 4000,
}
# Chat words subtitles don't have (or Hunspell rejects), so autocorrect leaves them alone.
EXTRA = {
    "en": {w: 5000 for w in "ok okay thx pls plz lol btw imo imho omg idk tbh np ty brb afk asap fyi "
                             "aka wtf lmao dm gg app apps wifi email emails online offline".split()},
    "pl": {w: 5000 for w in "ok spoko siema elo nara xd".split()},
}
# Not worth a place in the word list: щоякнайпунктуальніший and the like.
SILLY = {"uk": ("щоякнай",)}
# subtitles without a space, so common that they passed for words
GLUED = {"en": ("ofthe", "ifyou")}


class Hunspells:
    def __init__(self, bases):
        self.bases = bases
        self.known = {}
        self.dicts = None

    def warm_up(self, words):
        """Checks many words at once with the hunspell command, if there is one."""
        words = sorted(set(words) - set(self.known))
        if not words or not shutil.which("hunspell"):
            return
        p = subprocess.run(["hunspell", "-i", "utf-8", "-d", self.bases, "-l"], input="\n".join(words) + "\n",
                           capture_output=True, text=True, check=True)
        bad = set(p.stdout.split("\n"))
        self.known.update((w, w not in bad) for w in words)

    def lookup(self, w):
        if w not in self.known:
            if self.dicts is None:
                from spylls.hunspell import Dictionary
                self.dicts = [Dictionary.from_files(b) for b in self.bases.split(",")]
            self.known[w] = any(d.lookup(w) for d in self.dicts)
        return self.known[w]


def capitalised(w):
    return w[0].upper() + w[1:]


def classify(h, w):
    """None = invalid, False = valid lowercase, True = valid only capitalised (a name)."""
    if h.lookup(w):
        return False
    if h.lookup(capitalised(w)):
        return True
    return None


def all_forms(lang, grammar):
    """every form of every word in the spelling dictionary → is it a name?"""
    rx = re.compile(LANGS[lang][1])
    out = {}
    for w in grammar.forms():
        lower = w.lower()
        if 1 < len(w) <= 40 and rx.match(lower) and not lower.startswith(SILLY[lang]):
            out[lower] = out.get(lower, True) and w != lower
    return out


def load(lang, path, hunspell_base):
    alphabet, pattern, min_count = LANGS[lang]
    rx = re.compile(pattern)
    counts = {}
    for source in path.split(","):
        name, _, weight = source.partition(":")
        for line in open(name, encoding="utf-8"):
            parts = line.rstrip("\n").split(" ")
            if len(parts) != 2:
                continue
            w, c = parts[0].replace("’", "'").replace("ʼ", "'"), int(parts[1]) * float(weight or 1)
            if not rx.match(w) or len(w) > 40:
                continue
            if len(w) == 1 and w not in SINGLE[lang]:
                continue
            counts[w] = counts.get(w, 0) + c

    counts = {w: round(c) for w, c in counts.items() if c >= min_count}

    everyday, forms, quiet = {}, {}, set()
    if lang == "uk":
        grammar = Hunspell(hunspell_base)
        everyday = uk_everyday.words(grammar)
        for w, c in uk_galician.words(grammar).items():
            everyday[w] = max(everyday.get(w, 0), c)
        forms = all_forms(lang, grammar)
        # south-western: "південно" is only a word in front of a hyphen, but that's typed as a word, too
        parts = {part for w, _ in grammar.stems if "-" in w for part in w.split("-") if len(part) > 2}
        parts = {w for w in parts if rx.match(w) and w not in everyday and w not in forms}
        everyday.update(dict.fromkeys(parts, 1))
        quiet = parts - set(uk_slang.words())

    h = Hunspells(hunspell_base)
    h.warm_up(counts)
    rejected = [w for w in counts if not h.known.get(w, True)]
    h.warm_up(capitalised(w) for w in rejected)
    if lang in ("uk", "en"):
        # one level of "is it just the apostrophe that's missing?"
        cands = {w[:k] + "'" + w[k:] for w in rejected if "'" not in w and len(w) > 2 for k in range(1, len(w))}
        h.warm_up(cands)
        h.warm_up(capitalised(w) for w in cands if not h.known.get(w, True))
    keep_frequent = KEEP_FREQUENT.get(lang)
    kept, caps, dropped, restored = {}, set(), 0, 0
    for i, (w, c) in enumerate(counts.items()):
        if i % 50000 == 0:
            print(f"  {lang}: checked {i}/{len(counts)}", file=sys.stderr)
        cls = classify(h, w)
        if cls is None and w in everyday:
            cls = False
        if cls is None and lang in ("uk", "en") and "'" not in w and len(w) > 2:
            # written without the apostrophe? (пять → п'ять, мясо → м'ясо, dont → don't)
            fixed = False
            for k in range(1, len(w)):
                cand = w[:k] + "'" + w[k:]
                ccls = classify(h, cand)
                if ccls is not None:
                    kept[cand] = kept.get(cand, 0) + c
                    if ccls:
                        caps.add(cand)
                    restored += 1
                    fixed = True
                    break
            if fixed:
                dropped += 1
                continue
        if cls is None and keep_frequent and c >= keep_frequent:
            cls = False
        if cls is None:
            dropped += 1
            continue
        kept[w] = kept.get(w, 0) + c
        if cls:
            caps.add(w)
    for w, c in EXTRA.get(lang, {}).items():
        kept[w] = max(kept.get(w, 0), c)
    if lang == "uk":
        for extra in (everyday, uk_slang.words()):
            for w, c in extra.items():
                kept[w] = max(kept.get(w, 0), c)
                caps.discard(w)
        for w in quiet:
            kept[w] = min(kept[w], uk_everyday.QUIET)
    if lang == "en":
        for w, c in EN_CONTRACTIONS.items():
            kept[w] = max(kept.get(w, 0), c)
        caps.update(w for w in kept if w == "i" or w.startswith("i'"))
    print(f"  {lang}: kept {len(kept)}, dropped {dropped}, restored apostrophe {restored}", file=sys.stderr)

    max_count = max(kept.values())
    words = {}
    for w, c in kept.items():
        words[w] = (bucket(c, max_count), w in caps)
    for w, cap in forms.items():
        words.setdefault(w, (1, cap))
    return words


def bucket(count, most):
    """How common a word is, 1 to 127; 17 more is 10 times as common."""
    return min(127, 1 + round(126 * math.log(max(count, 1)) / math.log(most)))


def build(lang, words, out):
    """
    Writes the trie from its leaves up. Identical groups of children are stored once and shared:
    Ukrainian has a few hundred sets of endings and millions of words that use them.
    """
    alphabet = "\0" + (LANGS[lang][0] if lang in LANGS else "".join(sorted(set("".join(words)))))
    index = {ch: i for i, ch in enumerate(alphabet)}
    body = bytearray(8)  # node 0 is the root, filled in at the end
    groups = {(): 0}  # nodes of a group → index of its first node

    def close(children):
        packed = tuple(children)
        if packed not in groups:
            groups[packed] = len(body) // 8
            for node in packed:
                body.extend(node)
        return groups[packed]

    def node(ch, info, own, children):
        best = max([own] + [c[2] for c in children])
        return struct.pack(">BBBBI", index[ch], info, best, len(children), close(children))

    path = [["\0", 0, 0, []]]  # letter, info, frequency, finished children; one entry per letter of the last word
    last = ""
    for w in sorted(words) + [""]:
        same = 0
        while same < len(w) and same < len(last) and w[same] == last[same]:
            same += 1
        while len(path) > same + 1:
            done = path.pop()
            path[-1][3].append(node(*done))
        for ch in w[same:]:
            path.append([ch, 0, 0, []])
        if w:
            f, cap = words[w]
            path[-1][1:3] = [f | (0x80 if cap else 0), f]
        last = w
    body[0:8] = node(*path[0])

    header = b"SKD1" + struct.pack(">B", len(alphabet))
    header += b"".join(struct.pack(">H", ord(c)) for c in alphabet)
    header += struct.pack(">I", len(body) // 8)
    with gzip.open(out, "wb", compresslevel=9) as f:
        f.write(header + bytes(body))
    print(f"{lang}: {len(words)} words, {len(body) // 8} nodes, {len(header) + len(body)} bytes raw")


if __name__ == "__main__":
    lang, src, hunspell_base, out = sys.argv[1:5]
    build(lang, load(lang, src, hunspell_base), out)
