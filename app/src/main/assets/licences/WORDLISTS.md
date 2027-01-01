# Where the words come from

The word lists (`assets/dicts/`) and the context models (`assets/context/`) are data, separate from
the app's code, and they keep the licences of the sources they were made from. How they are made:
`tools/` in https://github.com/Eugeniusz-Gienek/klawo-keyboard

**How often words are used**, all languages: FrequencyWords by Hermit Dave,
https://github.com/hermitdave/FrequencyWords, made from OpenSubtitles 2018, content CC BY-SA 4.0.
Ukrainian: OpenSubtitles 2024 and ParaCrawl 9 (https://paracrawl.eu, CC0).

**Context models** (English, Polish, Ukrainian, and the language files to download) and the **endings models**
(Polish, Ukrainian): statistics of
OpenSubtitles 2018 and 2024 from OPUS,
https://opus.nlpl.eu/OpenSubtitles, originally from http://www.opensubtitles.org/

**Commands** (`assets/commands.txt`): names, subcommands and options from the tldr pages by the tldr-pages team and
contributors, https://github.com/tldr-pages/tldr, CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/). Reduced to a list,
sorted by how common they are and with a few added.

**Science words** (`assets/science/`): which ones are, in English, from Open English WordNet
(https://github.com/globalwordnet/english-wordnet, CC BY 4.0, https://creativecommons.org/licenses/by/4.0/, based on Princeton
WordNet) and the scientific word list by John Petrie, as in https://github.com/streetsidesoftware/cspell-dicts (MIT). In Polish from
SGJP with Morfeusz 2 (http://sgjp.pl, BSD, see `SGJP.txt`) and the spelling dictionary below, in Ukrainian from the spelling
dictionary below. In all three also names from Wikidata (https://www.wikidata.org, CC0). How common they are: wordfreq by Robyn Speer (https://github.com/rspeer/wordfreq, CC BY-SA 4.0) for English
and Polish, the same as above for Ukrainian. Changed: selected and sorted automatically, some words added.

**Which words are right**: spelling dictionaries, all from
https://github.com/LibreOffice/dictionaries except the Finnish one. In some languages they also gave
the word forms that no text had. Where several licences are listed, any of them can be chosen.

| | Spelling dictionary | Licence |
|---|---|---|
| Bulgarian | bg_BG, Anton Zinoviev and others | GPL 2 |
| Catalan | Softcatalà and others | LGPL 2.1+, GPL 2+ |
| Croatian | hr-hunspell, Krunoslav Šebetić and others | GPL 2, LGPL 2.1, MPL 1.1 |
| Czech | Petr Kolář, Miroslav Pošta and others | GPL 2 |
| Danish | Stavekontrolden | GPL 2, LGPL 2.1, MPL 1.1 |
| Dutch | OpenTaal | BSD, CC BY 3.0 |
| English | SCOWL by Kevin Atkinson (US); David Bartlett, Marco A.G. Pinto and others (GB) | BSD-like (US), LGPL (GB) |
| Estonian | Jaak Pruulmann, from the word list of the Institute of the Estonian Language | LGPL 2.1 |
| Finnish | Voikko, Hannu Väisänen, Harri Pitkänen and others | GPL 2+ |
| French | Dicollecte / Grammalecte, Olivier R. | MPL 2.0 |
| Galician | hunspell-gl, Proxecto Trasno | GPL 3 |
| German | igerman98 by Björn Jacke, with Franz Michael Baumann's additions | GPL 2, GPL 3 |
| Greek | elspell, Steve Stavropoulos and others | MPL 1.1, GPL 2, LGPL 2.1 |
| Hungarian | Magyar Ispell, László Németh, Ferenc Godó | MPL 2.0, LGPL 3+ |
| Icelandic | Orðabók Háskólans; Icelandic Wiktionary | public domain; CC BY-SA 3.0 |
| Italian | LibreItalia, Marina Latini and others | GPL 3 |
| Latvian | Jānis Eisaks | LGPL 2.1+ |
| Lithuanian | ispell-lt, Albertas Agejevas and contributors | BSD |
| Norwegian Bokmål | Ordbanken, Nasjonalbiblioteket; CLARINO Bergen; packaged by Lars Bungum | CC BY 4.0; CLARIN PUB +BY; affix rules GPL 2 |
| Polish | sjp.pl, Marek Futrega | GPL, LGPL, MPL, Apache 2.0, CC SA 1.0 |
| Portuguese | Universidade do Minho (PT); Raimundo Moura and others (BR) | GPL 2, LGPL 2.1, MPL 1.1 (PT); LGPL 3, MPL (BR) |
| Romanian | Rospell | GPL 2+, LGPL 2.1+, MPL 1.1 |
| Serbian | Milutin Smiljanić | LGPL 3+, MPL 2+, GPL 3+ |
| Slovak | sk-spell, Zdenko Podobný and others | GPL 2, LGPL 2.1, MPL 1.1 |
| Slovenian | Amebis, Tomaž Erjavec, Aleš Košir, Primož Peterlin | LGPL, GPL |
| Spanish | RLA-ES | GPL 3+, LGPL 3+, MPL 1.1+ |
| Swedish | Göran Andersson | LGPL 3 |
| Turkish | hunspell-tr, Turkish Data Depository | MPL 2.0 |
| Ukrainian | dict_uk, Andriy Rysin and others, https://github.com/brown-uk/dict_uk | MPL 1.1 |

The full licence texts are in this folder. `SCOWL.txt`, `OpenTaal.txt`, `SGJP.txt` and `ispell-lt.txt` are the
notices of the US English and Dutch dictionaries, SGJP and the Lithuanian dictionary.
