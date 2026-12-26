#!/usr/bin/env python3
"""
Lists the words of a bundled dictionary, without the ones that are in none of the texts, and the
little words that lean on the next one (the l' of l'homme):

    words.py app/src/main/assets/dicts/en.dict.gz
"""
import gzip, os, re, struct, sys

d = gzip.open(sys.argv[1]).read()
size = d[4]
alphabet = struct.unpack(f">{size}H", d[5:5 + 2 * size])
base = 5 + 2 * size + 4
stack = [(0, "")]
while stack:
    node, word = stack.pop()
    _, info, _, children, first = struct.unpack(">BBBBI", d[base + 8 * node:base + 8 * node + 8])
    if info & 0x7F > 1:
        print(word)
    for k in range(first, first + children):
        stack.append((k, word + chr(alphabet[d[base + 8 * k]])))

languages = os.path.join(os.path.dirname(__file__), "../../app/src/main/java/rkr/simplekeyboard/inputmethod/latin/suggest/Languages.java")
lang = os.path.basename(sys.argv[1]).split(".")[0]
elisions = re.search(r'ELISIONS\.put\("%s", Arrays\.asList\((.*?)\)\)' % lang, open(languages, encoding="utf-8").read(), re.S)
if elisions:
    print("\n".join(re.findall(r'"([^"]+)"', elisions.group(1))))
