#!/usr/bin/env python3
"""
Makes the download page for the language files (https://eugeniusz-gienek.github.io/klawo-keyboard/languages/):

    build.py /folder/of/the/site/languages

The files come from the keyboard's own list, app/src/main/assets/languages.txt, and are attached to the
release "languages". What the page and the keyboard both say comes from the keyboard's strings.
"""
import glob, html, json, os, re, shutil, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "../..")
FILES = "https://github.com/Eugeniusz-Gienek/klawo-keyboard/releases/download/languages/"
NAMES = {"de": "Deutsch", "fr": "Français", "fi": "Suomi", "es": "Español", "pt": "Português"}
SHARED = {"smart": "klawo_smart", "about": "klawo_smart_about",
          "download": "klawo_smart_download", "pick": "klawo_smart_choose"}


def strings(tag):
    folder = "values" if tag == "en" else "values-" + tag.replace("-", "-r")
    text = open(f"{ROOT}/app/src/main/res/{folder}/klawo_strings.xml", encoding="utf-8").read()
    out = {}
    for name, key in SHARED.items():
        s = re.search(f'<string name="{key}">(.*?)</string>', text).group(1)
        out[name] = html.unescape(s).replace("\\'", "'")
    out["download"] = re.sub(r"\s*[(（]%1\$s[)）]", "", out["download"])  # the size has its own place here
    return out


def main(target):
    files = []
    for line in open(f"{ROOT}/app/src/main/assets/languages.txt", encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        lang, number, size, _, name = line.split()
        files.append({"lang": lang, "number": int(number), "size": int(size), "name": NAMES[lang], "url": FILES + name})
    files.sort(key=lambda f: (f["name"], f["number"]))
    texts = json.load(open(f"{HERE}/texts.json", encoding="utf-8"))
    for tag in texts:
        texts[tag].update(strings(tag))
    newest = {f["lang"]: f for f in files}
    links = "\n".join(f'<a class="key" data-lang="{f["lang"]}" href="{f["url"]}">{f["name"]}</a>' for f in newest.values())
    as_js = lambda x: json.dumps(x, ensure_ascii=False, separators=(",", ":")).replace("</", "<\\/")
    page = open(f"{HERE}/page.html", encoding="utf-8").read()
    for mark, value in (("<!-- LINKS -->", links), ("/*FILES*/[]", as_js(files)), ("/*TEXTS*/{}", as_js(texts))):
        assert page.count(mark) == 1, mark
        page = page.replace(mark, value)
    os.makedirs(target, exist_ok=True)
    with open(f"{target}/index.html", "w", encoding="utf-8") as f:
        f.write(page)
    shutil.copy(f"{ROOT}/fastlane/metadata/android/en-US/images/icon.png", f"{target}/icon.png")


main(sys.argv[1])
