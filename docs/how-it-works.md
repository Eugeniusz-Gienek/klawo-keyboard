# How it works

Notes for whoever wants to look under the hood, or rebuild the data. The code is in
`app/src/main/java/rkr/simplekeyboard/inputmethod/latin/suggest/`, everything else is Simple Keyboard.

## Dictionaries

`app/src/main/assets/dicts/*.dict.gz`: a compact trie per language (`TrieDictionary.java` reads it, the
format is described in `tools/build_dict.py`). Equal endings are stored once, that's how 3.4 million
Ukrainian forms fit into 3 MB.

- Words and how common they are come from [FrequencyWords](https://github.com/hermitdave/FrequencyWords)
  (film subtitles). Subtitles are full of typos, so every word is checked against the language's
  spelling dictionary
- Languages with lots of endings also get every other form their spelling dictionary allows
  (`tools/hunspell_forms.py`), marked as rare. Rare words are left alone, but never pushed
- Languages that glue words together (German, Dutch, Swedish, Danish, Norwegian, Finnish, Estonian,
  Hungarian, Icelandic) accept compounds of known words
- Ukrainian has too little text there, so its counts come from OpenSubtitles 2024 and ParaCrawl, plus
  everyday words, IT slang and Galician words (`tools/uk_everyday.py`, `uk_slang.py`, `uk_galician.py`)

`tools/europe.py` builds most languages, `tools/build_dict.py` English and Polish, and
`tools/context/build.sh` the Ukrainian one together with the context models.

The typo search is cheap for things people really do: missing accents, neighbouring keys, swapped and
doubled letters, missing apostrophes. Autocorrect needs one word to win clearly.

## Lost spaces

`SpaceFinder.java`: when something isn't a word, it tries every place where a space may be missing, or
where one of the keys above the space bar was hit instead. Both halves may have typos. The best pair is
weighed against the best single word, and a few things decide whether it's applied, only offered or
dropped: how well the words fit after each other, how far ahead of the second best pair they are, and how
long they are (two long words don't happen by chance). The weights are fitted to real sentences.

Real words are split only if they're rare, both halves are typed right and the sentence speaks for it:
`i want togo` → `to go`, but Togo stays Togo. After a prefix (`nie`, `ponad`, `out`) it has to be a pair the
context model has seen: `niewiem` → `nie wiem`, but `niedemokratyczny` stays.

## Context models

`app/src/main/assets/context/*.ctx` say which words usually stand next to each other: 3-gram statistics
(Kneser-Ney, pruned) of a few hundred million words of subtitles for English and Polish, 60 million for
Ukrainian. About 14 MB per language, memory-mapped straight from the APK. They are fixed, nothing typed
is ever added. It's not an AI model, just counting, so it's quick.

Subtitles have no IT slang, so for Ukrainian it's put into real sentences in place of other words, and
Galician words learn from their standard twins: `велосипед` → `ровер`.

## Numbers

Everything below is measured on text the app's data wasn't made from, with simulated typos (one random slip
per word or sentence). So take it as a comparison, not as a promise.

### With context: everyday sentences / formal or literary text

| | English | Polish | Ukrainian |
|---|---|---|---|
| neighbouring-key slips that made another real word, right hint | 79% / 58% | 79% / 68% | 82% / 65% |
| skipped long-presses (ze, its), right hint | 87% / 63% | 85% / 71% | 60% / 46% (few) |
| hints on words that were fine, per 1000 words | 0.2 / 0.4 | 1.3 / 0.9 | 1.0 / 1.6 |
| typos autocorrected right, without → with context | 62 → 79% / 63 → 71% | 66 → 79% / 66 → 71% | 57 → 73% / 45 → 53% |
| typos made worse, without → with context | 7 → 5% / 8 → 7% | 7 → 4% / 6 → 5% | 5 → 4% / 9 → 10% |

Sentences: [Tatoeba](https://tatoeba.org) / Wikipedia, the European Parliament, Ukrainian novels. Some
"hints on words that were fine" are typos in the test sentences themselves. Tool: `ContextBench.java`.

Lost spaces, fixed right (made worse), same kinds of sentences (`SpaceBench.java`):

| | English | Polish | Ukrainian |
|---|---|---|---|
| no space (`ofthe`), no typos | 88% (1%) / 80% (1%) | 78% (4%) / 74% (3%) | 82% (2%) / 56% (6%) |
| no space, a typo in one word | 61% (12%) / 48% (11%) | 57% (10%) / 57% (6%) | 63% (7%) / 41% (8%) |
| no space, typos in both words | 42% (8%) / 29% (8%) | 39% (9%) / 38% (4%) | 48% (5%) / 25% (4%) |
| wrong key (`ofbthe`), no typos | 93% (1%) / 92% (0%) | 90% (1%) / 84% (1%) | 91% (1%) / 75% (1%) |
| wrong key, a typo in one word | 71% (7%) / 57% (7%) | 70% (5%) / 61% (4%) | 68% (5%) / 49% (5%) |
| wrong key, typos in both words | 48% (7%) / 32% (9%) | 48% (5%) / 44% (5%) | 47% (4%) / 26% (5%) |
| right words torn apart, per 1000 | 0.1 / 0.4 | 0.1 / 0.2 | 0.1 / 0.2 |

Without the space finder none of these were fixed, and up to a quarter turned into some wrong word.

Language detection, same kinds of sentences (`LanguageBench.java`):

| | English on the Polish layout | Polish on the English layout |
|---|---|---|
| noticed after 3 / 4 / 5 words | 85 / 96 / 99% | 97 / 99 / 100% |
| texts of 3 sentences in the active language that it got wrong | 0.1% | 0.0% |

### Without context: one word at a time

Test sentences from [Universal Dependencies](https://universaldependencies.org), mostly news and web text.
Tool: `WordBench.java`.

| | words it doesn't know | right words changed, per 1000 | typos fixed / made worse | right word on the bar | typed without accents: fixed / made worse |
|---|---|---|---|---|---|
| Bulgarian | 1.5% | 5.6 | 74% / 4% | 97% | – |
| Catalan | 0.6% | 2.4 | 59% / 6% | 95% | 65% / 3% |
| Croatian | 1.0% | 4.3 | 69% / 4% | 96% | 89% / 2% |
| Czech | 0.6% | 5.5 | 64% / 6% | 96% | 73% / 4% |
| Danish | 1.8% | 5.1 | 68% / 5% | 93% | 81% / 3% |
| Dutch | 0.6% | 2.9 | 78% / 3% | 94% | 83% / 0% |
| Estonian | 7.4% | 11.5 | 64% / 5% | 92% | 76% / 3% |
| Finnish | 7.1% | 20.7 | 70% / 4% | 93% | 85% / 2% |
| French | 1.2% | 6.4 | 73% / 5% | 96% | 89% / 1% |
| Galician | 3.2% | 9.6 | 54% / 5% | 96% | 53% / 4% |
| German | 4.5% | 16.7 | 68% / 5% | 94% | 87% / 3% |
| Greek | 0.4% | 2.9 | 79% / 3% | 98% | 93% / 2% |
| Hungarian | 6.8% | 15.6 | 73% / 3% | 95% | 83% / 3% |
| Icelandic | 2.7% | 3.9 | 68% / 5% | 96% | 81% / 2% |
| Italian | 0.5% | 3.9 | 71% / 4% | 96% | 94% / 1% |
| Latvian | 1.7% | 6.1 | 47% / 7% | 92% | 50% / 7% |
| Lithuanian | 3.2% | 7.4 | 54% / 6% | 94% | 59% / 7% |
| Norwegian Bokmål | 2.6% | 5.9 | 69% / 4% | 93% | 83% / 2% |
| Portuguese | 0.9% | 6.5 | 76% / 3% | 97% | 94% / 1% |
| Romanian | 0.7% | 4.1 | 69% / 5% | 96% | 82% / 3% |
| Serbian | 2.4% | 5.5 | 71% / 4% | 96% | 94% / 1% |
| Slovak | 2.1% | 7.9 | 63% / 5% | 96% | 72% / 3% |
| Slovenian | 1.4% | 4.1 | 65% / 5% | 95% | 84% / 2% |
| Spanish | 0.5% | 2.4 | 74% / 4% | 96% | 95% / 1% |
| Swedish | 2.6% | 4.2 | 71% / 4% | 93% | 83% / 2% |
| Turkish | 2.0% | 7.2 | 74% / 5% | 96% | 87% / 2% |

Lost spaces without context: from 15% (Hungarian) to 76% (Greek) are fixed if both words are typed right, 1
to 15% are made worse. With typos it mostly just offers the pair on the bar.

German, Hungarian, Estonian and Finnish look worse in the first two columns than they feel: part of it is
names, old spelling in the test texts and endless compounds.

How to run the tools: [tools/context/README.md](../tools/context/README.md).

## Export file

`Backup.java`. A text file (words, counts, settings), gzipped, then encrypted with AES-256-GCM. The key
comes from the password through PBKDF2-HMAC-SHA256, 600,000 rounds, random salt. Layout:
`KLAWO1\n`, rounds (4 bytes), salt (16), nonce (12), encrypted data. The header is authenticated too, so a
changed file or a wrong password is refused instead of importing garbage.

## Updates from Simple Keyboard

The code keeps its original package names, so its changes can still be merged:
`git remote add upstream https://github.com/rkkr/simple-keyboard`.
