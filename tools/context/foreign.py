#!/usr/bin/env python3
"""
Lists words that give away text in another language: valid there, but not here.

    foreign.py <dictionary here> <dictionary there> counts.txt... > uk.foreign

Words are Hunspell dictionaries (needs the hunspell command), counts are "word count" lines.
"""
import os, re, subprocess, sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import uk_everyday, uk_galician, uk_slang
from hunspell_forms import Hunspell

here, there = sys.argv[1:3]
rx = re.compile(r"^[а-яєіїґё']+$")


def bad(words, dictionary):
    out = subprocess.run(["hunspell", "-i", "utf-8", "-d", "./" + dictionary, "-l"], input="\n".join(words) + "\n",
                         capture_output=True, text=True, check=True).stdout
    return set(out.split("\n"))


words = {line.split()[0] for name in sys.argv[3:] for line in open(name, encoding="utf-8")}
# too short to be sure, except for a few
words = sorted(w for w in words if rx.match(w) and "'" not in w and (len(w) >= 3 or w in ("и", "их", "ни", "ли", "со")))
rejected = sorted(bad(words, here))
rejected = [w for w in rejected if w]
no_name = bad([w[0].upper() + w[1:] for w in rejected], here)
rejected = [w for w in rejected if w[0].upper() + w[1:] in no_name]
unknown_there = bad(rejected, there)
# fine in everyday Ukrainian, whatever the dictionary says
grammar = Hunspell(here)
fine = {"диви", "коп"} | set(uk_everyday.words(grammar)) | set(uk_galician.words(grammar)) | set(uk_slang.words())
fine -= {"пока", "короче", "ваще", "норма"}  # slang here, but every other sentence there
print("\n".join(w for w in rejected if w not in unknown_there and w not in fine))
