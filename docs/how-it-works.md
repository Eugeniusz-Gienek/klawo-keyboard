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

In Ukrainian a lone `ч` becomes `я`, `ф` becomes `і` and `щ` becomes `з`: `я` is 5% of all words, and in 900,000 words of
text there wasn't a single lone `ч` before a space. After a number (`20 ч`) or before a full stop (`ч. 2`) it stays.

The Ukrainian apostrophe has a key of its own, next to `є` and `ї`. It only ever stands between a consonant and a vowel
(`м'ясо`), so in `працю'` and `зна'ш` it was meant to be one of them. That's 96% of the missed `є` and 92% of the missed `ї`
(54 and 37% before). A quotation mark at the end stays if there's one at the start. `жо` is `до` or `що`, the words
before it decide: 96 and 98% right.

`word- ` becomes `word - `, except in languages that write `Vor- und Nachteile` (those with compounds). There it's 614 to
1908 in the German test text, in Ukrainian it's 0 to 4384.

## Aaaah, sooooo, ахахаха

`Expressive.java`: words people stretch or repeat on purpose. No dictionary has all lengths of them, so there are
rules instead, the same for all languages:

- The same letter four times or more, or three times if a real word is behind it: `cooool`, `таааак`, `нііі`
- Little sounds, even with only one doubled letter: `ohh`, `heyy`, `ойй`, `brr`
- Two letters that take turns, with whatever people put around them: `hahahah`, `ахахпхах`, `muahaha`, `ойойой`, `lalala`
- Anything that's there three times: `blablabla`, `rsrsrs`
- `xd`, `xddd`, `хд`

They are never corrected, underlined or offered for the dictionary. The bar offers the plain word, or a longer laugh.
For the words around them, `soooo` counts as `so`, and laughter as the start of something new.

Three in a row may also be a slip. So it's still corrected if two belong there and the word is too long to shout
(`streeet`, `koskaaan`), or if a neighbouring key explains it better (`зробиии` → `зробити`). Of all possible slips in
common words, 0.01 to 0.13% look stretched, and autocorrect fixes at most 0.3 points fewer typos than before. In the test
texts it had changed 12 to 63% of the stretched words, now it's next to none.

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

German, French, Finnish, Spanish and Portuguese (half from Portugal, half from Brazil) are made the same way,
from 280 million words at most, but people download those, see below. French elisions are two words there:
`l'` and `homme`.

Accents are typed on purpose, so in these languages a hint can add a forgotten one, but never takes one
away. Pairs where both are right (`solo` and `sólo`) are left alone, too.

In English a few slips happen all the time, because the keys are neighbours and both words are everywhere: `if` and
`of`, `is` and `us`, `in` and `on`. They need less proof than other slips. Measured on 60,000 of each: slips found for
`if` → `of` went from 73 to 80%, `of` → `if` from 56 to 83%, `is` → `us` from 47 to 85%, `in` → `on` from 13 to 29%,
and at most 0.14% of the right ones are questioned. `form` → `from` and `or` → `of` stay as they were, there it would
be too many. Words people say but rarely write (`c'mon`, `shoulda`) aren't in the statistics, so the check leaves
them and their neighbours alone.

`id`, `ill`, `wed`, `shed` and `shell` are words, but mostly they're `I'd`, `I'll`, `we'd`, `she'd` and `she'll` without
the apostrophe. The words before them tell: 97% of the `id`s that were meant to be `I'd` are corrected as soon as you
press space, while `my id`, `the shell` and `user id` stay.

Subtitles have no IT slang, so for Ukrainian it's put into real sentences in place of other words, and
Galician words learn from their standard twins: `велосипед` → `ровер`.

## A second look

As you press space the keyboard only knows the words before. But often the next word is what shows it: an adjective's
ending depends on the noun after it, and `that us` could still go on in many ways, `that us the` can't. So once the
next word is finished, the keyboard looks at the one before again, and only at that one, and only if there's nothing
but a space or a comma between them:

- a typo is autocorrected once more, with the words on both sides: `сказал вона` → `сказала вона`, `visit him nxt
  week` → `next week`, also when it had left it alone or picked something else at first
- a real word that clearly doesn't fit is put right: `that us the` → `that is the`, `one if the` → `one of the`. Only
  if the other word is at least 10,000 times likelier, slip included, measured to change a right word less than once in
  10,000 words. Less sure, it stays a hint, as before

What was changed shows as `↩ us` on the bar until the sentence ends (or a smiley, a laugh or a new line ends it), for
three more words at most and for four seconds at least: the last word of a sentence may only get changed by its full
stop. One tap brings back what you typed, and then that word is left alone in this field. Names, words of your other languages, words you added yourself, words
in capitals and words you already took back are never changed.

Measured on 6000 typos each (`SecondLookBench.java`): right after the next word 87% instead of 78% for English, 88%
instead of 80% for Polish, 83% instead of 72% for Ukrainian, while the wrong ones stay at about 5%. Of the slips that
make another real word, about one in five is put right by itself (`SureBench.java`).

## Endings

Ukrainian and Polish have so many forms of a word that no text has them all in every combination. The word model only
knows pairs it has seen, so for `вигадала` after `вона` it has nothing to say if nobody wrote that. The endings model
(`*.gram`) knows that `вона` and `-ла` go together, whatever the verb: it's the same kind of statistics, counted on the
same text, but with every word except the 80 most common ones (я, вона, на, у, не...) replaced by its ending: the last
three letters (four for `-ся`, two for words of four or five letters). It adds a bit to what the word model says, for
hints, autocorrect, suggestions and the second look. 7 MB for Ukrainian, 6 for Polish (`tools/context/grammar.sh`).

Of all the forms of a word in a Ukrainian sentence (`нова`, `нову`, `нові`, `нового`), the one that was meant comes
first 76.4% of the time instead of 75.5% while you type, 80.5% instead of 78.1% with the next word. Hints catch one to
four more slips in a hundred at the same number of false ones, typos are autocorrected right a bit more often (Ukrainian
74.2 instead of 72.7%, Polish 79.9 instead of 78.9%) and lost spaces too (Ukrainian `ofthe`: 81 instead of 77%).

## Who did it

The past tense says who: `він зробив`, `вона зробила`, `воно зробило`, `вони зробили` (Polish `on zrobił`, `ona
zrobiła`). If one of these words came shortly before, in the same part of the sentence, the form that fits gets a clear
lead: also `вона вчора прийшла`, where the word model alone preferred `прийшло`. Another such word, `і`, a comma or a
name in between, and it's open again. Where a word before says who it's about, the right form comes first 98% of the
time instead of 86 to 90% (`PastBench.java`).

`я`, `ти` and `ми` don't say whether it's `зробив` or `зробила`, and in Polish the verb itself shows it: `zrobiłem`,
`zrobiłam`. That depends on who you are, and that doesn't change: Settings → Preferences → Writing about yourself.
He / him, she / her, they / them (then neither is preferred), or "Prefer not to say": then the keyboard learns it
from what you write about yourself (`я зробив`, `я вже купила`, `zrobiłam`), a few times are enough. That's two numbers
next to your favourite words, on the phone only, and nothing of it in private mode.

## Private mode

The button at the left of the bar: while it's in colour, nothing you type is learned. Autocorrect, hints and
everything else work as usual, but no favourite words are counted, nothing about who you are, and no touches for
steadier typing. It stays on until you tap it again, also in other apps and after a restart. Apps that ask for it, like
private tabs in a browser, get the same without the button; it shows in colour there, too.

## Commands

`Commands.java`, `commands.txt`: 5,400 commands with their subcommands and options, made from the
[tldr pages](https://github.com/tldr-pages/tldr) by `tools/commands.py`. About 380 are marked as common, by hand, and they come
first. After that it's what you use most often. The line is taken apart like a shell would do it: only what's after the last
`|`, `;` or `&&` counts, `sudo`, `env`, `xargs` and so on are skipped with their options. Then it goes down the tree, `docker` →
`compose` → `up`. As soon as there's something it doesn't know, a file name for example, it's quiet. If nothing starts with what
you typed it offers what's one or two slips away, `sytemctl` → `systemctl`.

`Terminals.java`: Android tells keyboards which app they are typing in. Most terminals also say that their field isn't for text
(input type 0, some add flags), that's how the other fields in these apps stay ordinary ones. Some pretend to be a text field,
but then they can't say where the cursor is or what's in it, because they draw all of that themselves. For apps nobody has
told the keyboard about there's the `>_` button, if "Commands in other apps too" is on. It's remembered for fields of that kind.

`TypedLine.java`: terminals don't tell keyboards what's on the screen, so all it has is what you've typed since the
last Enter. If you move the cursor or press Tab on the keyboard it doesn't know any more and waits for the next Enter. Keys
that the app has itself, like Ctrl or the arrows, go unnoticed. After `sudo` (if it's the first one in 5 minutes), `su`, `ssh`,
`passwd` and a few more the next line may be a password: no suggestions, and it isn't counted.

In other apps commands that autocorrect would change (`cp` → `up`, `htop` → `stop`, and in Polish `node` → `noce`) stay as they are
with that setting, if they are common ones. Four are more often slips of other words (`aws`, `qm`, `nl`, `bg`), they
need to be used in a terminal first. The spell checker knows them as well.

## Science words

`Science.java`, `assets/science/`: 38,000 English words, and 243,000 Polish and 227,000 Ukrainian ones with all their forms, 1.3
MB in the app. They are off by default and then not even in memory: for most people `poly` is a friend or a polygon. No
list says of every word whether it's science, so a small classifier learns it from the ones that are marked in WordNet and
SGJP, and the languages confirm each other: `polymerization`, `polimeryzacja`, `полімеризація` (`tools/science.py`). Compounds,
minerals, medicines, diseases, units and so on also come from Wikidata (`tools/science_wikidata.py`). Of the words in those names
the app then knows 87% in English, 85% in Polish and 92% in Ukrainian, without the science words it's 33, 43 and 72%.

They compete with the ordinary words by how common they are, so without a reason they hardly ever come up: in everyday
sentences, half of a word typed, there's one on the bar in 0.3 to 0.8% of all cases. A science word among the last 14
words makes the next one about 7 times likelier, two make it over 40 times, and then one of the suggestions is always a science word if
one begins like that. Only words that hardly anybody else uses count for that, and only those are in the other colour.

Names of compounds are endless, so they are taken apart: groups like `di`, `chloro`, `methyl`, and at the end a word from the
list that sounds like a compound. So `dichloromethane` and `chloronitrobenzene` are right although they're on no list, and
`dichlorome` can be finished. After `2,4,6-`, `N,N-` or `cis-` words are completed as well, but never corrected there.

Slips in science words of seven letters or more are corrected, however rare the word is. Measured with 68, 62 and 59
words, 7 typos each (`ScienceBench.java`):

| | English | Polish | Ukrainian |
|---|---|---|---|
| science words it knows, off → on | 65 → 91% | 44 → 73% | 92 → 97% |
| typos in them autocorrected right, off → on | 16 → 85% | 8 → 68% | 5 → 67% |
| typos in them made worse, off → on | 5 → 3% | 7 → 6% | 5 → 6% |
| typos in ordinary words autocorrected right, off → on | 78.8 → 78.8% | 80.8 → 80.9% | 75.3 → 75.3% |

The first row is from before anybody had looked at these words. The missing ones were added then, the rest is measured
after that.

On screens at least 700 dp wide there's room for four suggestions instead of two while science words are on.

## Touches

`PointerTracker.java`, `SteadyTouch.java`, `PowerSource.java`. Electrical noise from a charger does three
things to a touch screen: it reports a still finger at jumping positions, it breaks one touch into two, and
it reports touches nobody made.

Always:

- A finger that comes down again within 40 ms and 12.6 dp of where one was just lifted is the same touch, not
  a second one

While charging (Settings → Key press → Steadier typing while charging):

- The position is the median of the last 100 ms, so a few wild ones in between don't matter. That's also
  what counts when the finger is lifted
- A key keeps the finger until it's 8 dp past the edge, instead of 5
- A finger that came down on a letter can slide to another one, but not to Shift, delete or `?123`
- Touches shorter than 10 ms are ignored, that's a single picture of the screen. Real taps can take 15 ms, and the double touch filter reaches 20 dp
- Swiping on space and delete starts after 25 dp, instead of 10

`Touch.java`, `TouchTrace.java`: autocorrect gets the position of every touch, too. Another letter instead of
the typed one gets cheaper the closer its key was, from 1 (far away) down to 0.05 (right at the border).
Words that are right stay as they are, wherever they were touched. With simulated imprecise fingers (standard
deviation of 0.24 key widths), typos fixed right went from 73 to 79% in English, 78 to 86% in Ukrainian and 74
to 82% in German, and fewer got worse.

`Aim.java`, `Aims.java`: on a charger the taps can land beside their keys, always the same way. On the first
phone this was tried with they were pulled to the middle of the keyboard, by 10 dp on the right and 6 dp on the
left. It seems to be more the way the phone stands there than the electricity: another day the charger had stopped
unnoticed, and they landed in the same places. The keyboard fits a straight line to where the finger was and which key was meant (from finished words
that are in the dictionary, after autocorrect) and moves the taps back before looking for the key. One line for
wireless chargers and one for cables, each also for the phone lying sideways. Older taps fade out, and it's
never more than about a third of a key in the middle, half a key at the edges. On that first
phone about half of the wrong letters went away, with the line learned from another day's typing.

`Stance.java`: wireless chargers stop without telling, and then Android says "not charging" while the phone is still
on the stand. So on battery the keyboard compares each finished word with the line it has learned on the wireless
charger: do these taps fit that better than taps that aren't shifted? That's a likelihood ratio (spread of 0.041 half
keyboards, at most a factor of e per tap), added up over the words, with a 1% chance per word that the phone
was moved. From 70% on it counts as on the stand, with everything that's done while charging, except that nothing is
learned from it. When charging stops it starts at 50%, after a break of a minute it's at most that. In the recordings
from the first phone it took three or four words to find out, and in the hands it was wrong for one word of 70.
Always moving the taps back would be a bad idea: in the hands that made 11 wrong letters out of 1.

`Suggester.meant()`: near the border of two keys the dictionary has a say, before the letter is typed. For the
touched letter and the ones around it, it takes the most frequent word that goes on with that letter after what's
there already, and how far the finger was from the middle of the key (a normal distribution, standard deviation of
0.22 key sizes). Another letter needs to be e² times as likely as the touched one, so at most about a fifth of a
key at its edge can go to the neighbour, and only if the touched letter makes little sense there. If no word starts
like that, nothing changes, that's how names and new words stay typable. Personal words count, and so do your
other languages with the same letters. A letter that was deleted isn't decided again: the second time you get
exactly the key you touch. The same goes for long presses. With simulated fingers (0.25 key widths) wrong letters went from 4.9 to 2.5%
in English, 4.2 to 1.9% in Polish and 5.3 to 2.4% in Ukrainian, and words still wrong after autocorrect from 3.9 to 3.0%, 3.2 to
1.9% and 3.1 to 1.6%.

`TouchTestActivity.java`, `TouchTest.java`: the touch test in the settings. It writes down the raw touches of
six given sentences and types them again with the old and the new rules, so the difference is only the rules.
Mistakes count even if they were corrected right away. The keyboard learns the line above from it, too.

## Split keyboard

`SplitKeyboard.java`, `KeyboardSplitter.java`: there are no layouts of its own for that. The finished keyboard is cut in two, each
half gets smaller until its widest row is 330 dp wide (times the setting, at most 45% of the screen) and moves to its edge.
It's the same scale for all rows, so the keys stay where they are to each other. Rows with letters are cut where hands part,
`t|y`, `g|h` and `b|n`, numbers between 5 and 6, all others as close to the middle as possible. The space bar reaches from one half to the
other. Number and phone keyboards stay in one piece. Everything else, like autocorrect with the place of your touch, takes the
keys from where they are now. Only the line for taps on a charger is another one, split and in one piece.

It's possible if the keyboard is at least 600 dp wide and it's remembered for upright and sideways. What's on the bar goes to the
halves too: the word you typed on the left, the suggestions on the right.

## Language files

`LanguageFile.java`, `LanguageFiles.java`. The same models with a 32-byte header in front: `KLAWOLNG`,
format (1 byte), language (3), number (4), length (4), 12 bytes for later. They are attached to the release
"languages", and a page on GitHub Pages (`web/languages/`) shows them in the phone's language. The keyboard
opens that page in the browser and later gets the file through Android's file picker, so it needs neither
internet nor storage permission.

Which files it accepts is in the app: `app/src/main/assets/languages.txt` has the size and the SHA-256 of each.
Everything else is refused, with a reason. A better file for a language gets the next number, the keyboard then
offers it, and the old one works until you get the new one.

`tools/context/build.sh <folder> download` makes the files, `tools/context/language_file.py` puts them on the
list. A new or changed one has to be attached to the release "languages" before the app is released. The workflow
that publishes the page checks that and stops if something is missing.

## Numbers

Everything below is measured on text the app's data wasn't made from, with simulated typos (one random slip
per word or sentence). So take it as a comparison, not as a promise.

### With context: everyday sentences / formal or literary text

| | English | Polish | Ukrainian |
|---|---|---|---|
| neighbouring-key slips that made another real word, right hint | 79% / 58% | 79% / 68% | 82% / 65% |
| skipped long-presses (ze, its), right hint | 87% / 63% | 85% / 71% | 60% / 46% (few) |
| hints on words that were fine, per 1000 words | 0.2 / 0.4 | 1.2 / 0.9 | 0.9 / 1.5 |
| typos autocorrected right, without → with context | 62 → 79% / 63 → 71% | 66 → 80% / 66 → 71% | 56 → 74% / 45 → 53% |
| typos made worse, without → with context | 6 → 5% / 8 → 7% | 7 → 4% / 6 → 5% | 5 → 4% / 9 → 9% |
| typos right once the next word is there (second look) | 87% | 88% | 83% |
| slips that made another real word, put right by itself | 20% | 22% | 22% |

Sentences: [Tatoeba](https://tatoeba.org) / Wikipedia, the European Parliament, Ukrainian novels. Some
"hints on words that were fine" are typos in the test sentences themselves. Tool: `ContextBench.java`.

The downloaded ones, everyday sentences / news and web text:

| | German | French | Finnish | Spanish | Portuguese |
|---|---|---|---|---|---|
| neighbouring-key slips that made another real word, right hint | 63 / 44% | 73 / 74% | 61 / 42% | 78 / 72% | 80 / 63% |
| forgotten accents that made another real word, right hint | 95% / few | 85 / 72% | few | 63 / 40% | 74 / 62% |
| hints on words that were fine, per 1000 words | 0.5 / 0.5 | 0.6 / 0.7 | 0.7 / 0.5 | 1.1 / 0.7 | 0.5 / 0.8 |
| typos autocorrected right, without → with the file | 53 → 72% / 52 → 62% | 59 → 78% / 61 → 74% | 61 → 74% / 57 → 62% | 61 → 77% / 63 → 70% | 62 → 79% / 63 → 71% |
| typos made worse, without → with the file | 9 → 6% / 10 → 9% | 8 → 5% / 7 → 5% | 8 → 5% / 9 → 8% | 7 → 5% / 8 → 7% | 6 → 4% / 8 → 6% |
| no space, no typos: fixed without → with the file | 63 → 86% | 60 → 84% | 36 → 61% | 57 → 86% | 59 → 83% |
| no space, a typo in one word | 7 → 54% | 16 → 66% | 10 → 65% | 9 → 64% | 17 → 62% |
| wrong key instead of space, no typos | 76 → 91% | 81 → 91% | 74 → 87% | 84 → 94% | 84 → 94% |

Finnish looks worse in the row without a space because it glues words together itself: many of those are
words then.

Lost spaces, fixed right (made worse), same kinds of sentences (`SpaceBench.java`):

| | English | Polish | Ukrainian |
|---|---|---|---|
| no space (`ofthe`), no typos | 87% (1%) / 80% (1%) | 80% (3%) / 75% (3%) | 81% (4%) / 55% (6%) |
| no space, a typo in one word | 61% (11%) / 47% (12%) | 60% (8%) / 58% (6%) | 65% (7%) / 39% (7%) |
| no space, typos in both words | 42% (8%) / 28% (8%) | 42% (8%) / 40% (4%) | 52% (7%) / 26% (7%) |
| wrong key (`ofbthe`), no typos | 94% (0%) / 91% (1%) | 90% (1%) / 83% (2%) | 88% (1%) / 72% (3%) |
| wrong key, a typo in one word | 71% (8%) / 57% (8%) | 71% (4%) / 61% (5%) | 68% (9%) / 49% (4%) |
| wrong key, typos in both words | 49% (7%) / 33% (9%) | 47% (6%) / 42% (6%) | 53% (7%) / 26% (5%) |
| right words torn apart, per 1000 | 0.1 / 0.4 | 0.1 / 0.2 | 0.1 / 0.2 |

Without the space finder none of these were fixed, and up to a quarter turned into some wrong word.

Language detection, same kinds of sentences (`LanguageBench.java`):

| | English on the Polish layout | Polish on the English layout |
|---|---|---|
| noticed after 3 / 4 / 5 words | 85 / 96 / 99% | 97 / 99 / 100% |
| texts of 3 sentences in the active language that it got wrong | 0.1% | 0.0% |

With seven languages on at once and the Polish layout active, one sentence each: after 3 words it has noticed
77% (Finnish) to 95% (French) of them, after 5 words 91 to 100%, and it never took one for another. Spanish and Portuguese have
to be clearly apart before it offers one of them, that costs a word now and then.

### Without context: one word at a time

Test sentences from [Universal Dependencies](https://universaldependencies.org), mostly news and web text.
Tool: `WordBench.java`.

| | words it doesn't know | right words changed, per 1000 | typos fixed / made worse | right word on the bar | typed without accents: fixed / made worse |
|---|---|---|---|---|---|
| Bulgarian | 1.5% | 5.5 | 74% / 4% | 97% | – |
| Catalan | 0.6% | 1.9 | 59% / 6% | 95% | 65% / 3% |
| Croatian | 1.0% | 4.2 | 69% / 4% | 96% | 89% / 2% |
| Czech | 0.6% | 4.1 | 64% / 6% | 96% | 73% / 4% |
| Danish | 1.8% | 4.9 | 68% / 5% | 93% | 81% / 3% |
| Dutch | 0.6% | 2.0 | 78% / 3% | 94% | 83% / 0% |
| Estonian | 7.5% | 11.1 | 64% / 5% | 92% | 76% / 3% |
| Finnish | 7.0% | 19.1 | 70% / 4% | 93% | 85% / 2% |
| French | 1.2% | 5.7 | 73% / 5% | 96% | 89% / 1% |
| Galician | 3.2% | 8.1 | 54% / 5% | 96% | 53% / 4% |
| German | 4.5% | 16.6 | 68% / 5% | 94% | 87% / 3% |
| Greek | 0.4% | 1.8 | 79% / 3% | 98% | 93% / 2% |
| Hungarian | 6.8% | 14.8 | 73% / 3% | 95% | 83% / 3% |
| Icelandic | 2.7% | 3.4 | 68% / 5% | 96% | 81% / 2% |
| Italian | 0.5% | 3.0 | 71% / 4% | 96% | 94% / 1% |
| Latvian | 1.7% | 4.6 | 46% / 7% | 92% | 49% / 7% |
| Lithuanian | 3.2% | 7.0 | 54% / 6% | 94% | 59% / 7% |
| Norwegian Bokmål | 2.6% | 5.6 | 69% / 4% | 92% | 83% / 2% |
| Portuguese | 0.9% | 6.0 | 76% / 3% | 97% | 94% / 1% |
| Romanian | 0.7% | 3.6 | 69% / 5% | 96% | 82% / 3% |
| Serbian | 2.4% | 5.1 | 71% / 4% | 96% | 94% / 1% |
| Slovak | 2.1% | 7.4 | 63% / 5% | 96% | 72% / 3% |
| Slovenian | 1.4% | 4.1 | 65% / 5% | 95% | 84% / 2% |
| Spanish | 0.5% | 1.8 | 74% / 4% | 96% | 95% / 1% |
| Swedish | 2.6% | 3.7 | 71% / 4% | 93% | 83% / 2% |
| Turkish | 2.0% | 6.5 | 74% / 5% | 96% | 87% / 2% |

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

Next to the settings there's `#device` (the model) and `#tablet`. Where taps land beside their keys (`pref_aim_…`) is
only imported on the same model, the keyboard's height, its distance from the bottom and how it's split only from phone to
phone or from tablet to tablet. Private mode isn't exported at all. A file can be imported more than once, and in both
directions: words are added, and of two counts the higher one stays.

## Updates from Simple Keyboard

The code keeps its original package names, so its changes can still be merged:
`git remote add upstream https://github.com/rkkr/simple-keyboard`.
