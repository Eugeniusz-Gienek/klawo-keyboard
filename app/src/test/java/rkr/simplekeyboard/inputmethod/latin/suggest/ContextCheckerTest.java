package rkr.simplekeyboard.inputmethod.latin.suggest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/** The real models and dictionaries: does the look-back catch slips and leave good text alone? */
public class ContextCheckerTest {
    private Suggester mSuggester;
    private ContextChecker mChecker;

    private void load(final String lang) throws IOException {
        try (InputStream in = new GZIPInputStream(new FileInputStream("src/main/assets/dicts/" + lang + ".dict.gz"));
                FileChannel ch = FileChannel.open(Paths.get("src/main/assets/context/" + lang + ".ctx"))) {
            mSuggester = new Suggester(lang, TrieDictionary.read(in), new UserDictionary(null, new Locale(lang)));
            GrammarModel grammar = null;
            if (Languages.WITH_GRAMMAR.contains(lang)) {
                try (FileChannel g = FileChannel.open(Paths.get("src/main/assets/context/" + lang + ".gram"))) {
                    grammar = new GrammarModel(g.map(FileChannel.MapMode.READ_ONLY, 0, g.size()), lang);
                }
            }
            mChecker = new ContextChecker(mSuggester,
                    new ContextModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size())), grammar);
        }
    }

    /** What the second look makes of {@code typed} (now {@code now}) between these, or null. */
    private String secondLook(final String before, final String typed, final String now, final String after) {
        return mChecker.secondLook(before, typed, now, after);
    }

    private String hints(final String text) {
        final StringBuilder sb = new StringBuilder();
        for (ContextChecker.Hint h : mChecker.checkAll(text)) {
            assertEquals(h.typed, text.substring(h.start, h.end));
            if (sb.length() > 0) sb.append(' ');
            sb.append(h.typed).append('→').append(h.suggestion);
        }
        return sb.toString();
    }

    private String autoCorrect(final String before, final String typed) {
        return mSuggester.suggest(typed, 3, mChecker.contextAfter(before)).autoCorrection;
    }

    @Test
    public void english() throws IOException {
        load("en");
        assertEquals("if→of", hints("This is one if the best things. "));
        assertEquals("form→from", hints("I got a message form my brother. "));
        assertEquals("your→you're", hints("I hope your having fun. "));
        assertEquals("", hints("Let me know if the meeting works for you. "));
        assertEquals("", hints("Most of the time it's fine, but I don't know if it helps. "));
        assertEquals("if→of", hints("Not end if the world but not ideal. "));
        assertEquals("if→of", hints("It's not the end if the world. "));
        assertEquals("of→if", hints("I don't know of you can come. "));
        assertEquals("us→is", hints("What us the matter? "));
        assertEquals("", hints("What if the world ends? The end is near if the world gets hotter. "));
        assertEquals("", hints("Tell us if one of us is late. "));
        for (String w : "Yay Wow Whoa Nope Yep Hi Hey Pls Gee Ha Oops xDddd".split(" ")) {
            for (String next : "i it we you that the guess nice works".split(" ")) assertEquals("", hints(w + " " + next + " "));
        }
        // not in the statistics, so nothing to say about it or its neighbours
        assertEquals("", hints("Oh, c'mon, who've you seen? C'mon man, you shoulda come. "));
        // still being typed: no opinion yet
        assertEquals("", hints("one if"));
        // names, addresses and acronyms are left alone
        assertEquals("", hints("Look at if.example.com or IF you like. "));
    }

    /** Once the next word is there: put right what's clearly wrong, and only that. */
    @Test
    public void secondLook() throws IOException {
        load("en");
        assertEquals("is", secondLook("The main text says to turn the key, but which click if that ", "us", "us", " the "));
        assertEquals("of", secondLook("This is one ", "if", "if", " the "));
        assertEquals("is", secondLook("Well, it ", "us", "us", " the "));
        // fine as it is
        assertNull(secondLook("They gave ", "us", "us", " the "));
        assertNull(secondLook("Tell ", "us", "us", " the "));
        assertNull(secondLook("Let ", "us", "us", " know "));
        assertNull(secondLook("Let me know ", "if", "if", " the "));
        // not sure enough: only a hint
        assertNull(secondLook("It's not the end ", "if", "if", " the "));
        assertEquals("if→of", hints("It's not the end if the world. "));
        // the next word isn't there yet
        assertNull(secondLook("which click if that ", "us", "us", " "));
        // typos: autocorrect may get them right only now
        assertEquals("next", secondLook("She'll visit him ", "nxt", "not", " week."));
        assertEquals("them", secondLook("Show ", "thm", "thm", " that "));
        assertEquals("will", secondLook("You ", "wll", "all", " not "));
        assertNull(secondLook("One of ", "teh", "the", " best "));
    }

    /** What ends a sentence, and with it the offer to take a change back. */
    @Test
    public void sentenceEnds() {
        for (String over : new String[] {"that is the key.", "is the key. ", "is the key. And", "the key!", "the key?! ", "the key…",
                "the key\n", "the key :)", "the key:)", "the key ;-) and", "the key :D", "the key 🙂", "the key ☺", "the key haha ",
                "it's 5.", "you and I."}) {
            assertTrue(over, ContextChecker.sentenceEnded(over, 0));
        }
        for (String goesOn : new String[] {"", "that is the key", "that is the key, ", "e.g.", "e.g. this", "i.e. ", "np. tak", "3.5 kg",
                "example.com", "http://example.com/?q=1 ", "well... maybe", "(the key) ", "a: D ", "one:Dutch ", "the key - "}) {
            assertFalse(goesOn, ContextChecker.sentenceEnded(goesOn, 0));
        }
        // the one before doesn't count
        assertFalse(ContextChecker.sentenceEnded("Next week. Then ", 15));
        assertTrue(ContextChecker.sentenceEnded("Next week. Then go.", 15));
        assertFalse(ContextChecker.sentenceEnded("Short", 15));
    }

    /** він ... зробив, вона ... зробила, even with words between them. */
    @Test
    public void whoDidIt() throws IOException {
        load("uk");
        for (String[] t : new String[][] {{"Вона вчора ", "прийшла", "прийшло", "прийшов"}, {"Він вчора ", "прийшов", "прийшла", "прийшло"},
                {"Вони вже ", "пішли", "пішов", "пішла"}, {"Воно ", "заснуло", "заснула", "заснув"}, {"Вона ще не ", "сказала", "сказав", "сказало"}}) {
            final Suggester.Context c = mChecker.contextAfter(t[0]);
            for (int i = 2; i < t.length; i++) assertTrue(t[0] + t[1] + " > " + t[i], c.boost(t[1]) > c.boost(t[i]));
        }
        // the last one counts
        final Suggester.Context he = mChecker.contextAfter("Вона сказала, що він ");
        assertTrue(he.boost("прийшов") > he.boost("прийшла"));
        load("pl");
        final Suggester.Context ona = mChecker.contextAfter("Ona wczoraj ");
        assertTrue(ona.boost("przyszła") > ona.boost("przyszedł"));
    }

    /** The apostrophe is the key next to є and ї. */
    @Test
    public void ukrainianKeys() throws IOException {
        load("uk");
        assertEquals("працює", autoCorrect("Навіть українською ", "працю'"));
        assertEquals("Працює", autoCorrect("", "Працю'"));
        assertEquals("знаєш", autoCorrect("ти ", "зна'ш"));
        assertEquals("має", autoCorrect("він ", "ма'"));
        assertEquals("маємо", autoCorrect("", "ма'мо"));
        assertEquals("немає", autoCorrect("чому цього слова ", "нема'"));
        assertEquals("її", autoCorrect("я бачив ", "ї'"));
        for (String w : "м'ясо п'ять сім'я об'єкт комп'ютер п'є м'яч".split(" ")) assertEquals(w, null, autoCorrect("", w));
        // the words before it decide
        assertEquals("до", autoCorrect("їду ", "жо"));
        assertEquals("до", autoCorrect("з ранку ", "жо"));
        assertEquals("що", autoCorrect("думаю, ", "жо"));
        assertEquals("що", autoCorrect("я знаю, ", "жо"));
    }

    /** Words that are mostly something else without its apostrophe. */
    @Test
    public void withoutApostrophe() throws IOException {
        load("en");
        for (String before : new String[] {"", "Yes, ", "I think ", "once more, "}) {
            assertEquals(before, "I'd", autoCorrect(before, "id"));
        }
        assertEquals("I'd", autoCorrect("", "Id"));
        assertEquals("I'll", autoCorrect("", "Ill"));
        assertEquals("we'd", autoCorrect("I think ", "wed"));
        for (String before : new String[] {"my ", "the ", "your ", "user ", "the user ", "session ", "photo ", "this ", "new ", "device "}) {
            assertEquals(before, null, autoCorrect(before, "id"));
        }
        assertEquals(null, autoCorrect("she is ", "ill"));
        assertEquals(null, autoCorrect("in the ", "shell"));
        assertEquals(null, autoCorrect("the garden ", "shed"));
        assertEquals(null, autoCorrect("", "Wed")); // could be a day
        for (String before : new String[] {"", "and ", "so ", "think ", "if "}) assertEquals("I've", autoCorrect(before, "ive"));
        assertEquals("didn't", autoCorrect("she ", "didnt"));
        mSuggester.getUserDictionary().add("id");
        assertEquals(null, autoCorrect("", "id"));
    }

    @Test
    public void polish() throws IOException {
        load("pl");
        assertEquals("ze→że", hints("Wiem, ze to prawda. "));
        assertEquals("", hints("Wiem, że to prawda. "));
        assertEquals("", hints("Wracam ze szkoły do domu. "));
        // caught as soon as the next word is there
        assertEquals("ze→że", hints("wiem, ze to "));
        assertEquals("pomoc→pomóc", hints("Czy możesz mi pomoc? "));
        assertEquals("", hints("Dziękuję za pomoc i do zobaczenia. "));
        assertEquals("", hints("Mam dla ciebie prezent, ale nie wiem, czy ci się spodoba. "));
    }

    @Test
    public void ukrainian() throws IOException {
        load("uk");
        assertEquals("пас→час", hints("Не обговорюйте роботу під пас вечері. "));
        assertEquals("", hints("Я прийшов у школу і побачив друзів. "));
        assertEquals("", hints("Він живе в Україні й працює вдома. "));
        // right next to the most common word of all
        assertEquals("яки→які", hints("Я не люблю дівчат, яки ходять на високих підборах. "));
        // equally right, it's a matter of taste
        assertEquals("", hints("Я маю навчитись ходити. Він такого же зросту. Я не знаю шо робити. "));
    }

    @Test
    public void ukrainianAutocorrect() throws IOException {
        load("uk");
        assertEquals("роботу", autoCorrect("Мені треба йти на ", "роботц"));
        assertEquals("хочу", autoCorrect("Я ", "хочц"));
        assertEquals("роботу", autoCorrect("Мені треба йти на ", "робото"));
        assertEquals("п'ятницю", autoCorrect("Ходімо в кіно у ", "пятницю"));
        assertEquals("дякую", autoCorrect("Щиро ", "дякцю"));
        assertEquals("м'ясо", autoCorrect("Я купив ", "мясо"));
        assertEquals("завтра", autoCorrect("Побачимось ", "завтоа"));
        assertNull(autoCorrect("Ну ", "шо"));
    }

    /** The thumb missed the space bar, or hit a key above it. Often there are typos, too. */
    @Test
    public void lostSpaces() throws IOException {
        load("en");
        assertEquals("of the", autoCorrect("This is one ", "ofthe"));
        assertEquals("you there", autoCorrect("See ", "younthere"));
        assertEquals("about this", autoCorrect("What do you think ", "abuotthis"));
        assertEquals("want to", autoCorrect("I ", "wantbto"));
        assertEquals("I think", autoCorrect("", "ithink"));
        assertEquals("Thanks for", autoCorrect("", "Thanksfor"));
        // "togo" is a word, but not here
        assertEquals("to go", autoCorrect("I want ", "togo"));
        assertNull(autoCorrect("He was born in ", "Togo"));
        load("pl");
        assertEquals("wczoraj byłem", autoCorrect("", "wczorajbylem"));
        assertEquals("nie wiem", autoCorrect("", "niewiem"));
        assertEquals("mam czasu", autoCorrect("nie ", "mamvczasu"));
        assertEquals("zadzwonię do", autoCorrect("", "zadzwoniedo"));
        load("uk");
        assertEquals("добрий день", autoCorrect("", "добрийдень"));
        assertEquals("дуже добре", autoCorrect("це ", "дужеидобре"));
        assertEquals("не знаю", autoCorrect("я ", "незнаю"));
    }

    /** Right words the dictionary doesn't have must not be torn apart. */
    @Test
    public void wholeWordsStayWhole() throws IOException {
        load("en");
        for (String w : new String[] {"kubernetes", "grafana", "outcompete", "nocebo"}) assertNull(w, autoCorrect("we use ", w));
        load("pl");
        for (String w : new String[] {"niedemokratyczny", "ponadgraniczne", "samookreślenia", "średnioterminowym"}) {
            assertNull(w, autoCorrect("to jest ", w));
        }
        load("uk");
        for (String w : new String[] {"понадгабаритний", "недемократичний"}) assertNull(w, autoCorrect("це ", w));
    }

    /** One missing everyday word silences the check around it: "я" once wasn't in the list. */
    @Test
    public void everydayWordsAreKnown() throws IOException {
        final String[][] words = {
            {"en", "i a the of if to in on at is it you we he she they me my your and or but not no yes ok"},
            {"pl", "ja ty on ona my wy oni i a o u w z za ze że do na po nie tak to się jest są być mi ci mu go czy ok"},
            {"uk", "я ти ви ми він вона воно вони і й та а але чи що це є був була у в з із зі за на до по не ні так ж же "
                    + "б би о від для мене мені тебе тобі його її їх їй йому нам вам шо ок прийом небудь"},
        };
        for (String[] w : words) {
            load(w[0]);
            for (String x : w[1].split(" ")) assertTrue(w[0] + ": " + x, mSuggester.isKnown(x));
        }
    }

    @Test
    public void otherLanguagesAreNotUkrainian() throws IOException {
        load("uk");
        for (String x : "что как если нужно спасибо хорошо магазине находится ребенку сейчас".split(" ")) {
            assertTrue(x, !mSuggester.isKnown(x));
        }
    }

    /** Words the strict spelling dictionary leaves out, and forms that no text has. */
    @Test
    public void ukrainianIsBig() throws IOException {
        load("uk");
        for (String x : ("доставка парковку клятву поліцейського зйомок комп'ютер прильоти шахедів ппо зсу Приватбанк "
                + "кринж відосик залогінилась чатик крупний вражаючою південно снідання блиснули похилила карбованця "
                + "програмістці сонцезахисними перечитуватимемо зовуться найзатишнішого").split(" ")) {
            assertTrue(x, mSuggester.isKnown(x));
        }
        // rare but right: nothing to fix, nothing to ask, even if a common word is one key away
        assertNull(autoCorrect("Вони ", "блиснули"));
        assertNull(autoCorrect("Вона ", "похилила"));
        assertNull(autoCorrect("Гості зайшли у ", "сіни"));
        assertNull(autoCorrect("Вона ледь ", "дише"));
        assertEquals("", hints("Вона похилила голову. Очі блиснули. "));
        // a surname hardly anybody has is one only with a capital letter
        assertTrue(mSuggester.isKnown("Лавринчуку"));
        assertTrue(!mSuggester.isKnown("лавринчуку"));
        // swear words are left alone, but never put into your mouth
        assertNull(autoCorrect("Яка ", "срака"));
        assertNotEquals("жопа", autoCorrect("Яка ", "жола"));
    }

    @Test
    public void galician() throws IOException {
        load("uk");
        for (String x : ("файна кобіта зупу шклянку гербати філіжанки ровером мешти маринарку шпацеруємо шуфляді знимки "
                + "цьоця вуйкові газда бюрко матуру трускавки пляцком моцно барзо завше ниньки йой сервус").split(" ")) {
            assertTrue(x, mSuggester.isKnown(x));
        }
        final String text = "Файна кобіта їде на ровері. Вуйко п'є гербату з філіжанки. Знимка лежить у шуфляді. "
                + "Йой, най буде. Ходімо на шпацер. Купи бульби і трускавок. Він завше ходить у кнайпу. ";
        assertEquals("", hints(text));
        assertEquals("ровер", autoCorrect("Я купив новий ", "ровнр"));
        assertEquals("файно", autoCorrect("Нам було дуже ", "фпйно"));
        // and standard Ukrainian doesn't turn into Galician by itself
        assertNull(autoCorrect("Я випив ", "чашку"));
        assertNotEquals("зупу", autoCorrect("Він лікує ", "зубв"));
    }

    @Test
    public void autocorrectUsesTheWordsBefore() throws IOException {
        load("en");
        assertEquals("the", autoCorrect("one of ", "teh"));
        assertEquals("of", autoCorrect("a cup ", "og"));
        assertEquals("to", autoCorrect("I want ", "tp"));
        // possessives aren't typos
        assertNull(autoCorrect("it is the ", "user's"));
        assertNull(mSuggester.suggest("user's", 3).autoCorrection);
        assertTrue(mSuggester.isKnown("user's"));
    }

    @Test
    public void hintsStayPolite() throws IOException {
        load("en");
        final List<ContextChecker.Hint> h = mChecker.checkAll("What the duck is this? ");
        for (ContextChecker.Hint x : h) assertTrue(!Rude.isRude(x.suggestion, "en"));
    }
}
