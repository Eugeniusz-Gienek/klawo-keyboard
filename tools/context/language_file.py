#!/usr/bin/env python3
"""
Turns a context model into a language file for downloading, and enters it into the keyboard's list:

    language_file.py fr 1 fr.ctx /folder/for/the/file

The keyboard takes only files that are on the list (app/src/main/assets/languages.txt), byte for byte.
A better model for a language gets the next number. Lines of older ones stay on the list.

Format: "KLAWOLNG", u8 format (1), 3 bytes language, u32 number of the file, u32 length of the model,
12 bytes for later, then the model itself (see ContextModel.java). All big-endian.
"""
import hashlib, os, struct, sys

NAMES = {"de": "german", "fr": "french", "fi": "finnish", "es": "spanish", "pt": "portuguese"}
LIST = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main/assets/languages.txt")

lang, number, model, folder = sys.argv[1], int(sys.argv[2]), sys.argv[3], sys.argv[4]
data = open(model, "rb").read()
assert data[:4] == b"SKL1", "not a context model"
data = struct.pack(">8sB3sII12x", b"KLAWOLNG", 1, lang.encode(), number, len(data)) + data
name = f"klawo-{NAMES[lang]}-{number}.lang"
with open(os.path.join(folder, name), "wb") as f:
    f.write(data)

head, lines = [], []
if os.path.exists(LIST):
    for line in open(LIST, encoding="utf-8").read().splitlines():
        (head if line.startswith("#") else lines).append(line)
lines = [l for l in lines if l and l.split()[:2] != [lang, str(number)]]
lines.append(f"{lang} {number} {len(data)} {hashlib.sha256(data).hexdigest()} {name}")
lines.sort(key=lambda l: (l.split()[0], int(l.split()[1])))
head = head or ["# Language files the keyboard accepts: language, number, size, SHA-256, name.",
                "# Written by tools/context/language_file.py; the download page is made from it, too."]
with open(LIST, "w", encoding="utf-8") as f:
    f.write("\n".join(head + lines) + "\n")
print(name, len(data))
