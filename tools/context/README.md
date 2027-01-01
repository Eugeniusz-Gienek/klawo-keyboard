# Context models

- `build.sh` rebuilds `app/src/main/assets/context/*.ctx` from scratch.
- `tokenize.cpp` cleans the subtitles: drops lines in the wrong language, with stripped Polish
  diacritics or typical scanning errors, and repeated lines.
- `pack.cpp` turns the ARPA model from KenLM into the compact tables `ContextModel.java` reads.
- `grammar.sh` builds the endings models (`*.gram`, Ukrainian and Polish) from the same text: `grammar.cpp` replaces
  every word but the 80 most common ones by its ending, and the statistics are counted on that.
- `slang_text.py` shows the Ukrainian model how IT slang (`../uk_slang.py`) and Galician words
  (`../uk_galician.py`) are used, by swapping them into real sentences in the same grammatical form.
- `WordBench.java` measures the dictionaries without context, `ContextBench.java` hints and autocorrect,
  `SpaceBench.java` lost spaces, `LanguageBench.java` language detection,
  `UsageBench.java` what word counts are good for, `SecondLookBench.java` the second look at a word once the next
  one is there, `SureBench.java` when a real word may be changed by itself and `PastBench.java` the past tense
  (він зробив, вона зробила). `ScienceBench.java` measures what the science words (`../science.py`) do in ordinary
  sentences and with science words. From the repository root:

```sh
S=app/src/main/java/rkr/simplekeyboard/inputmethod/latin/suggest
javac -d /tmp/bench $S/ContextModel.java $S/GrammarModel.java $S/ContextChecker.java $S/LanguageDetector.java \
    $S/Languages.java $S/WordCounts.java \
    $S/Rude.java $S/Science.java $S/Suggester.java $S/SpaceFinder.java $S/TrieDictionary.java $S/CostModel.java $S/UserDictionary.java \
    tools/context/*Bench.java
java -cp /tmp/bench rkr.simplekeyboard.inputmethod.latin.suggest.ContextBench en \
    app/src/main/assets/dicts/en.dict.gz app/src/main/assets/context/en.ctx sentences.txt 12000 show
java -cp /tmp/bench rkr.simplekeyboard.inputmethod.latin.suggest.SecondLookBench uk \
    app/src/main/assets/dicts/uk.dict.gz app/src/main/assets/context/uk.ctx app/src/main/assets/context/uk.gram \
    sentences.txt 6000
```

`ContextBench` and `SpaceBench` take the endings model with `-Dgrammar=app/src/main/assets/context/uk.gram`.

Everyday test sentences: `https://object.pouta.csc.fi/OPUS-Tatoeba/v2023-04-12/mono/en.txt.gz`.
