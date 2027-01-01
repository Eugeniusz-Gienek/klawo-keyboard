[![Build](https://github.com/Eugeniusz-Gienek/klawo-keyboard/actions/workflows/build.yml/badge.svg)](https://github.com/Eugeniusz-Gienek/klawo-keyboard/actions/workflows/build.yml)

# Klawo Keyboard

<img src="fastlane/metadata/android/en-US/images/icon.png" width="96" align="right" alt="icon">

A small Android keyboard with no internet permission, and still with proper suggestions, autocorrect
and a spell checker. "Klawo" is Polish slang for "great", and a key is "klawisz". So, yeah.

[<img src=".github/badges/apk.png" alt="Download the APK" height="48" align="middle">](https://github.com/Eugeniusz-Gienek/klawo-keyboard/releases/latest)
[<img src=".github/badges/obtainium.png" alt="Get it on Obtainium" height="48" align="middle">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Eugeniusz-Gienek/klawo-keyboard)
[<img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="72" align="middle">](https://eugeniusz-gienek.github.io/klawo-keyboard/fdroid/repo?fingerprint=AC52C1DB78F688B14253E66425CC2BAC6ECEDFBB19245DE130661B6CCAB75070)

The first button opens the newest release, tap the file ending in `.apk` there. It's for Android 7 or newer. With Obtainium or F-Droid you also get the updates.
After installing, turn it on in Android's settings → on-screen keyboard. [More about that](#download)

It's a fork of [Simple Keyboard](https://github.com/rkkr/simple-keyboard), which I was using before and
liked because it's just a keyboard. What I missed was the spelling part. And I have this habit of not
noticing a typo when it happens to be a real word: you type "if" instead of "of", it looks fine, you
send it. So this one looks back at the last few words and shows a small `if → of`. Tap it, or just
keep typing. Only when it's really sure it puts the word right by itself and then a small `↩` brings yours back.

No ads, no account, no tracking.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="160" alt="Context check: if → of">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="160" alt="Autocorrect">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="160" alt="Polish: ze → że">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="160" alt="Ukrainian, dark theme">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="160" alt="Offers to switch the layout">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="160" alt="Czech without accents">
</p>

## What's in it

- Suggestion bar above the keys: what you typed, the best guess, the second best. When the middle one
  is bold, space will apply it. Backspace right after brings your own word back
- `Aaaah`, `sooooo`, `ахахаха`: stretch words and laugh as long as you like, nobody corrects it. One tap makes the
  laugh longer
- Autocorrect only when it's fairly sure. In doubt the typo stays, because it's easier to notice than a
  wrong word that looks fine. Names in the middle of a sentence and ALL-CAPS are left alone
- Context check: finds real words that don't fit the sentence, `one if the` → `of`. Tap the hint to fix
  it, tap the ✓ to keep your word, or ignore it and it goes away. English, Polish and Ukrainian have it
  built in; German, French, Finnish, Spanish and Portuguese with [one small download](#smarter-suggestions-for-more-languages)
- Suggestions and spell checking in 29 languages: English, German, French, Spanish, Portuguese,
  Italian, Dutch, Polish, Czech, Ukrainian, Turkish, Finnish and so on. The layouts of Simple Keyboard
  for other languages are there too, just without suggestions
- Finds lost spaces: `ofthe` → `of the`, also if you hit a key above the space bar instead (`wantbto` →
  `want to`) or if there are typos on top (`abuotthis` → `about this`)
- Type without accents if you're lazy: `prilis` → `příliš`, `manana` → `mañana`, `cest` → `c'est`,
  `schoen` → `schön`, `zolw` → `żółw`
- Notices when you're typing in another of your languages and offers `→ English`. It can also switch by
  itself, or not at all (Settings → Preferences → Language detection). Works between all languages that
  share their letters and have a context check, also with several of them on at once
- Takes a second look once the next word is there: `that us the` → `that is the`, `visit him nxt week` →
  `next week`. Only when it's very sure and `↩` on the bar brings back what you typed
- Ukrainian and Polish endings: `вона вчора прийшла`, not `прийшло`; `моя нова машина`. And `я зробив` or `я
  зробила`, as you say in the settings or as it learns from what you write
- Words you use a lot come first. It counts them on the phone only, see [Privacy](#privacy)
- Private mode, one tap on the bar: everything works, nothing is learned
- Commands in terminals: in SmoothieSSH, JuiceSSH, Termux, ConnectBot and others the bar suggests `sys` → `systemctl`, then
  `re` → `restart`. Nothing is typed unless you tap it. For Linux, macOS, Windows or Android (Settings → Preferences). If you
  write about commands elsewhere too, switch on "Commands in other apps too": `cp` isn't corrected to `up` any more and a
  `>_` button on the bar suggests commands wherever you are
- Personal dictionary: tap the word you typed, then "+ Add". Nothing gets in there by itself
- System spell checker, so other apps get their red underlines from the same dictionaries. Turn it on in
  Android's settings → Spell checker → Klawo Keyboard
- The Ukrainian dictionary is a big one: 3.4 million word forms, with everyday words that the strict
  dictionaries don't like (`парковка`), IT slang (`задеплоїв`, `запушила`) and Galician words
  (`файна кобіта`, `ровер`, `філіжанка`) because those are words too
- Two layouts for Ukrainian: the usual one with eleven keys in a row, and a fuller one where `ї`, `ґ`
  and the apostrophe have their own keys (Settings → Languages → Ukrainian)
- Swear words can be typed like any other word, but they are suggested only if you turn that on
- Steadier typing while charging: chargers, wireless ones above all, can make the touch screen jumpy. The
  keyboard notices the charger and stops trusting every twitch of the screen. It also learns where your taps
  really land there, and moves them back to their keys (Settings → Key press). If a wireless charger stops
  unnoticed, it recognises the stand by your taps after a few words
- Taps between two keys: if only one of the two letters makes a word, you get that one. `th` and then the
  border of `e` and `r` is `the`. If you did want the `r`, delete and tap again, then you get exactly the key you
  touch. Can be switched off (Settings → Preferences)
- Autocorrect knows where on the key your finger was: an `s` touched right at the edge of the `a` was
  probably an `a`
- Export and import of your words, the favourites it has learned and the settings, encrypted with your
  password. Phone and tablet can swap them both ways, what only fits the other screen is left out
- On a tablet the keys and the bar above them are bigger
- Science words for English, Polish and Ukrainian, if you turn them on: chemistry, physics, biology, medicine, maths, geology,
  astronomy. They are suggested in another colour, more often while you write about science, and never corrected. Names of
  compounds like 2,4,6-trinitrotoluene are put together from their parts. Settings → Preferences → Science words
- Split keyboard: one half at each edge, so your thumbs reach every key while your hands hold the tablet, or the phone
  sideways. One tap on the bar splits it and another one joins it again. How wide the halves are: Settings → Appearance
- And what Simple Keyboard had: number row, height, your own colours, swipe on space to move the
  cursor, swipe on delete to delete more

Not in it: emoji, GIFs, voice typing, swipe typing.

## Smarter suggestions for more languages

The context check needs 12 to 17 MB of data per language. Hardly anyone types in all of them, so only
English, Polish and Ukrainian are in the app. For German, French, Finnish, Spanish and Portuguese you
get a file, once:

1. Settings → Languages → your language → Get smarter suggestions. It opens
   [the download page](https://eugeniusz-gienek.github.io/klawo-keyboard/languages/) in your browser,
   because the keyboard itself can't go online
2. Download the file there, go back and tap "Choose the downloaded file"

That's it. The keyboard takes only the files it knows, byte for byte, and keeps its own copy, so you can
delete the download (it offers that). It switches on the context check, better autocorrect and language
detection for that language. Without the file everything else works as before.

If you don't want them for some language any more, English, Polish and Ukrainian included, there's a switch in
the same place. The file stays, so you can turn them on again later without another download.

## Languages you need only now and then

Say, German for a business trip twice a year. Settings → Languages has a switch next to every language. Turned
off, it's skipped by the globe key, language detection and the spell checker, but it keeps its layouts, its file
and everything else, so it's ready again with one tap. Removing a language really removes it, with its
downloaded file. The keyboard warns you before that.

## How good is it

Tested on everyday sentences it hadn't seen, with made-up typos (a neighbouring key, a missing letter or
one too many), so real life will differ a bit:

| | English | Polish | Ukrainian |
|---|---|---|---|
| real words typed by mistake (neighbouring key) that got the right hint | 79% | 79% | 82% |
| hints on words that were fine, per 1000 words | 0.2 | 1.3 | 1.0 |
| typos autocorrect fixes right / makes worse | 79% / 5% | 79% / 4% | 73% / 4% |
| lost spaces (`ofthe`) it fixes right / makes worse | 87% / 1% | 78% / 4% | 77% / 5% |
| the same with typos in both words | 42% / 8% | 40% / 9% | 47% / 7% |

And the ones with a language file, before and after you get it:

| | German | French | Finnish | Spanish | Portuguese |
|---|---|---|---|---|---|
| typos autocorrect fixes right, without the file | 53% | 59% | 61% | 61% | 62% |
| with the file | 72% | 78% | 74% | 77% | 79% |
| makes worse, without / with | 9% / 6% | 8% / 5% | 8% / 5% | 7% / 5% | 6% / 4% |
| lost spaces it fixes right, without / with | 63% / 86% | 60% / 84% | 36% / 61% | 57% / 86% | 59% / 83% |
| real words typed by mistake that got the right hint | 63% | 73% | 61% | 78% | 80% |
| hints on words that were fine, per 1000 words | 0.5 | 0.6 | 0.7 | 1.1 | 0.5 |

The other languages have no context check, so autocorrect sees just one word at a time. There it fixes
between a half (Latvian, Galician) and three quarters (Greek, Dutch, Portuguese) of the typos and makes
2 to 7% worse. The right word is on the bar for more than 90% of them. More numbers and how it all works:
[docs/how-it-works.md](docs/how-it-works.md).

I can judge only a few of these languages myself. If something is off in yours, please open an
[issue](https://github.com/Eugeniusz-Gienek/klawo-keyboard/issues).

## Download

The buttons are [at the top](#klawo-keyboard). APKs are attached to the [releases](https://github.com/Eugeniusz-Gienek/klawo-keyboard/releases).
Android 7 or newer. [Obtainium](https://github.com/ImranR98/Obtainium) can follow the releases for you
so you don't have to check that page.

There's also an F-Droid repository with the same APKs, for F-Droid and the other apps that read
F-Droid repos. [Open it on your phone](https://eugeniusz-gienek.github.io/klawo-keyboard/fdroid/repo?fingerprint=AC52C1DB78F688B14253E66425CC2BAC6ECEDFBB19245DE130661B6CCAB75070),
or add it in the app under Settings → Repositories:

```
https://eugeniusz-gienek.github.io/klawo-keyboard/fdroid/repo?fingerprint=AC52C1DB78F688B14253E66425CC2BAC6ECEDFBB19245DE130661B6CCAB75070
```

After installing: Android's settings → on-screen keyboard → turn on Klawo Keyboard, then pick it with the
keyboard switch button. Android will warn you that it may collect everything you type. It says that
about every keyboard. This one has nowhere to send it to.

The APK is about 80 MB. That's the words: 29 dictionaries and three context models.

The **Development build** pre-release is whatever is on `main` right now, just for trying things out.
Same signing key as the releases, so you can switch between them without losing your words.

## Checking the APK

To check it with [AppVerifier](https://github.com/soupslurpr/AppVerifier), copy this:

```
io.github.eugeniusz_gienek.klawo
1F:3D:09:0D:C7:12:D9:29:B3:9A:7A:55:EA:5A:59:08:F1:F5:5C:E4:4B:4B:2F:78:00:11:CF:6A:7B:16:38:1C
```

Or on a computer: `apksigner verify --print-certs klawo-keyboard-*.apk` should show the SHA-256 digest
`1f3d090dc712d929b39a7a55ea5a5908f1f55ce44b4b2f780011cf6a7b16381c`.

## Building

JDK 21 and the Android SDK (`ANDROID_HOME` set):

```sh
./gradlew testDebugUnitTest   # tests, in a simulated Android
./gradlew assembleRelease     # unsigned release APK
```

Release signing comes from environment variables (`SIGNING_KEYSTORE`, `SIGNING_STORE_PASSWORD`,
`SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`). Without them you just get an unsigned APK. CI reads them
from repository secrets; the key itself never goes in the repo.

To release: bump `klawoVersionCode` / `klawoVersionName` in `app/build.gradle`, add
`fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, then tag `v<versionName>` and push the
tag (or publish a release with that tag on the Releases page; CI attaches the APK).

The dictionaries and context models are in the repo ready to use. How to rebuild them is described in
[docs/how-it-works.md](docs/how-it-works.md).

## Privacy

Nothing is collected or sent anywhere, the keyboard has no internet access at all. It doesn't look for
suggestions in password, e-mail and web address fields either. Details, also about what it stores on
the phone: [PRIVACY.md](PRIVACY.md).

## Licence

Apache License 2.0, see [LICENSE](LICENSE). Based on Simple Keyboard by Raimondas Rimkus and
contributors, which is based on the AOSP LatinIME keyboard.

The word lists, the list of commands and the context models are data from many other projects and keep their own licences (GPL,
LGPL, MPL, Creative Commons, BSD and so on). Thanks to all the people who made those dictionaries, some of them
for more than twenty years! Who made what, with the licences:
[WORDLISTS.md](app/src/main/assets/licences/WORDLISTS.md).
