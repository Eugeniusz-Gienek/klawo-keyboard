#!/usr/bin/env python3
"""
Subtitles don't talk about deployments. To show the context model how Ukrainian IT slang is used,
this takes real sentences and swaps an ordinary word for a slang one in the same grammatical form:
"я відправив файл" → "я запушив файл", "я відправив коміт". The same goes for Galician words, which
have twins in standard Ukrainian: "я купив велосипед" → "я купив ровер".

    slang_text.py uk_UA < uk.txt > uk-slang.txt     (one tokenised sentence per line, see tokenize.cpp)
"""
import os, random, sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import uk_galician, uk_slang
from hunspell_forms import Hunspell

DONE = "відправ и,перевір и,виправ и,зроб и,постав и,закінч и,запуст и,підготу у".split(",")
DOING = "роб и,готу у,трим а,чит а,працю у".split(",")
THINGS = "файл проект план звіт документ фільм телефон".split()
PEOPLE = "адвокат агент начальник офіцер директор клієнт президент".split()
FEMININE = "робота:робіт справа:справ проблема:проблем програма:програм машина:машин".split()
FIXED = "кіно метро інтерв'ю відео фото".split()
ADJECTIVES = "нов чудов важлив останн головн".split()
# sentences per word, by its count in uk_slang.py
PER_WORD = 5
PER_GALICIAN_FORM = 60

random.seed(1)
stand_ins = {}  # ordinary form → (kind, slot)
for kind, verbs in (("done", DONE), ("doing", DOING)):
    for v in verbs:
        for slot, form in uk_slang.conjugate(*v.split()).items():
            stand_ins.setdefault(form, (kind, slot))
for kind, cls, nouns in (("m", "m", THINGS), ("ma", "ma", PEOPLE), ("0", "0", FIXED)):
    for n in nouns:
        for slot, form in uk_slang.decline(n, cls).items():
            stand_ins.setdefault(form, (kind, slot))
for n in FEMININE:
    word, plural = n.split(":")
    for slot, form in uk_slang.decline(word, "f:" + plural).items():
        stand_ins.setdefault(form, ("f", slot))
for a in ADJECTIVES:
    for slot, form in uk_slang.adjective(a).items():
        stand_ins.setdefault(form, ("adj", slot))

pools = {}  # kind → [(slot → form, how often)]
fine = uk_slang.words()
for prefix, forms, _, count in uk_slang.verbs():
    done = prefix or forms["inf"].endswith("нути")
    pools.setdefault("done" if done else "doing", []).append((forms, count))
for _, cls, forms, count in uk_slang.nouns():
    pools.setdefault(cls.split(":")[0], []).append((forms, count))
for forms, count in uk_slang.adjectives():
    pools.setdefault("adj", []).append((forms, count))

twins = uk_galician.twins(Hunspell(sys.argv[1]))
standard = {k: [] for k in twins}  # form → sentences with it, a random few
seen = dict.fromkeys(twins, 0)

found = {k: [] for k in pools}
for line in sys.stdin:
    t = line.split()
    if not 3 <= len(t) <= 9:
        continue
    for i, w in enumerate(t):
        if w in twins:
            seen[w] += 1
            if len(standard[w]) < 1000:
                standard[w].append((t, i))
            elif random.random() < 1000 / seen[w]:
                standard[w][random.randrange(1000)] = (t, i)
        s = stand_ins.get(w)
        if s:
            found[s[0]].append((t, i, s[1]))
for kind, sentences in found.items():
    if not sentences:
        continue
    for forms, count in pools[kind]:
        for _ in range(int(count * PER_WORD)):
            t, i, slot = random.choice(sentences)
            w = forms.get(slot)
            if w in fine:
                print(" ".join(t[:i] + [w] + t[i + 1:]))
for form, galician in sorted(twins.items()):
    for w in sorted(galician):
        for t, i in random.sample(standard[form], min(PER_GALICIAN_FORM, len(standard[form]))):
            print(" ".join(t[:i] + [w] + t[i + 1:]))
print({k: len(v) for k, v in found.items()}, "Galician:", sum(bool(v) for v in standard.values()), file=sys.stderr)
