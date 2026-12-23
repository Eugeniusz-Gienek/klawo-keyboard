# Context models

- `build.sh` rebuilds `app/src/main/assets/context/*.ctx` from scratch.
- `tokenize.cpp` cleans the subtitles: drops lines in the wrong language, with stripped Polish
  diacritics or typical scanning errors, and repeated lines.
- `pack.cpp` turns the ARPA model from KenLM into the compact tables `ContextModel.java` reads.
- `slang_text.py` shows the Ukrainian model how IT slang (`../uk_slang.py`) and Galician words
  (`../uk_galician.py`) are used, by swapping them into real sentences in the same grammatical form.
- `WordBench.java` measures the dictionaries without context, `ContextBench.java` hints and autocorrect,
  `SpaceBench.java` lost spaces, `LanguageBench.java` language detection and
  `UsageBench.java` what word counts are good for. From the repository root:

```sh
S=app/src/main/java/rkr/simplekeyboard/inputmethod/latin/suggest
javac -d /tmp/bench $S/ContextModel.java $S/ContextChecker.java $S/LanguageDetector.java \
    $S/Languages.java $S/WordCounts.java \
    $S/Rude.java $S/Suggester.java $S/SpaceFinder.java $S/TrieDictionary.java $S/CostModel.java $S/UserDictionary.java \
    tools/context/*Bench.java
java -cp /tmp/bench rkr.simplekeyboard.inputmethod.latin.suggest.ContextBench en \
    app/src/main/assets/dicts/en.dict.gz app/src/main/assets/context/en.ctx sentences.txt 12000 show
```

Everyday test sentences: `https://object.pouta.csc.fi/OPUS-Tatoeba/v2023-04-12/mono/en.txt.gz`.
