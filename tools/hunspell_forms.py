#!/usr/bin/env python3
"""
Every form of every word in a Hunspell dictionary. The Ukrainian one has 350,000 base words, which
make more than 3 million forms (робота, роботи, роботі, роботу...), far more than any text contains.

    from hunspell_forms import Hunspell
    Hunspell("uk_UA").forms()                   all of them
    Hunspell("uk_UA").like("парковка", "зупинка")   парковка declined like зупинка

Suffixes and prefixes with conditions, also suffixes on suffixes; no compounds. Rarer rules (forms
that are forbidden, or only good inside a compound) aren't understood: where a dictionary has those,
run the result through the hunspell command.
"""
import re


class Hunspell:
    def __init__(self, base):
        self.rules = {}  # flag → [prefix?, combines with prefixes?, longest condition, [(strip, add, more flags, condition)]]
        self.stems = []  # (word, flags)
        self._by_word = None
        self._cache = {}
        self._kind = "char"
        with open(base + ".aff", "rb") as f:
            raw = f.read()
        found = re.search(rb"^SET[ \t]+(\S+)", raw, re.M)
        encoding = found.group(1).decode().replace("ISO8859-", "iso8859_") if found else "latin-1"
        aliases = []
        lines = raw.decode(encoding, "replace").lstrip("\ufeff").splitlines()
        for line in lines:
            p = line.split()
            if len(p) > 1 and p[0] == "FLAG":
                self._kind = p[1].lower()
            elif len(p) > 1 and p[0] == "AF":
                aliases.append(p[1])
        self._aliases = aliases[1:]  # the first one is their number
        for line in lines:
            p = line.split()
            if len(p) < 4 or p[0] not in ("SFX", "PFX"):
                continue
            prefix = p[0] == "PFX"
            if p[1] not in self.rules:
                self.rules[p[1]] = [prefix, p[2] == "Y", 0, []]
                continue
            add, _, more = p[3].partition("/")
            strip, cond = "" if p[2] == "0" else p[2], p[4] if len(p) > 4 else "."
            rule = self.rules[p[1]]
            length = max(len(re.sub(r"\[[^\]]*\]", ".", cond)), len(strip))
            rule[2] = max(rule[2], length)
            try:
                rx = re.compile("^" + cond if prefix else cond + "$")
            except re.error:
                continue
            rule[3].append((strip, "" if add == "0" else add, tuple(self.split(more)), rx))
        with open(base + ".dic", encoding=encoding, errors="replace") as f:
            next(f)
            for line in f:
                word, _, flags = re.split(r"[\t ]", line.rstrip("\r\n"), maxsplit=1)[0].partition("/")
                if word:
                    self.stems.append((word, tuple(self.split(flags))))

    def split(self, flags):
        """The flags in "ABC", "AaBb" or "12,34", whatever the dictionary uses."""
        if self._aliases and flags.isdigit():
            flags = self._aliases[int(flags) - 1]
        if self._kind == "num":
            return [f for f in flags.split(",") if f]
        if self._kind == "long":
            return [flags[i:i + 2] for i in range(0, len(flags) - 1, 2)]
        return list(flags)

    def _endings(self, flag, tail):
        """(letters to drop, letters to add, flags for more) for a word that ends (or starts) like this"""
        key = flag, tail
        if key not in self._cache:
            prefix, _, _, rules = self.rules[flag]
            fits = tail.startswith if prefix else tail.endswith
            self._cache[key] = [(len(s), a, more) for s, a, more, rx in rules if fits(s) and rx.search(tail)]
        return self._cache[key]

    def expand(self, word, flags, again=True):
        out, stems = [word], [word]
        prefixes = [f for f in flags if f in self.rules and self.rules[f][0]]
        for f in flags:
            rule = self.rules.get(f)
            if not rule or rule[0]:
                continue
            for drop, add, more in self._endings(f, word[-rule[2]:] if rule[2] else ""):
                form = word[:len(word) - drop] + add
                out.append(form)
                if rule[1]:
                    stems.append(form)
                if more and again:
                    extra = self.expand(form, more, False)[1:]
                    out.extend(extra)
                    if rule[1]:
                        stems.extend(extra)
        for f in prefixes:
            rule = self.rules[f]
            for s in stems if rule[1] else [word]:
                for drop, add, _ in self._endings(f, s[:rule[2]]):
                    out.append(add + s[drop:])
        return out

    def forms(self, prefixes=True, chains=True):
        """chains: also suffixes on suffixes. Galician hangs whole rows of pronouns on its verbs that way."""
        for word, flags in self.stems:
            if not prefixes:
                flags = [f for f in flags if f in self.rules and not self.rules[f][0]]
            yield from self.expand(word, flags, chains)

    def flags(self, word):
        """The flags of each entry for a base word. There can be several: замок, замок."""
        if self._by_word is None:
            self._by_word = {}
            for w, f in self.stems:
                self._by_word.setdefault(w, []).append(f)
        return self._by_word.get(word, [])

    def like(self, word, model):
        """The forms of a word the dictionary doesn't have, declined like one it has."""
        if not self.flags(model):
            raise KeyError(f"{model} (for {word}) isn't in the dictionary")
        return self.expand(word, self.flags(model)[0])


if __name__ == "__main__":
    import sys
    h = Hunspell(sys.argv[1])
    for w in (h.like(*sys.argv[2:4]) if len(sys.argv) > 3 else h.forms()):
        print(w)
