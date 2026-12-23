package rkr.simplekeyboard.inputmethod.latin.suggest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/** Language detection, word counts and Ukrainian IT slang, with the real dictionaries and models. */
public class LanguageAndWordsTest {

    private static ContextChecker load(final String lang) throws IOException {
        try (InputStream in = new GZIPInputStream(new FileInputStream("src/main/assets/dicts/" + lang + ".dict.gz"));
                FileChannel ch = FileChannel.open(Paths.get("src/main/assets/context/" + lang + ".ctx"))) {
            return new ContextChecker(
                    new Suggester(lang, TrieDictionary.read(in), new UserDictionary(null, new Locale(lang))),
                    new ContextModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size())));
        }
    }

    private static String fix(final ContextChecker c, final String before, final String typed) {
        return c.suggester().suggest(typed, 3, c.contextAfter(before)).autoCorrection;
    }

    @Test
    public void noticesTheOtherLanguage() throws IOException {
        final ContextChecker pl = load("pl");
        final ContextChecker en = load("en");
        assertTrue(LanguageDetector.isSure(pl, en, "hi can you "));
        assertTrue(LanguageDetector.isVerySure(pl, en, "hi can you send me the report "));
        assertTrue(LanguageDetector.isSure(en, pl, "nie wiem czy "));
        // also later in a text
        assertTrue(LanguageDetector.isSure(pl, en, "Dzięki, zaraz sprawdzę. By the way did you "));
        assertTrue(LanguageDetector.isSure(en, pl, "Ok, will do. Daj znać jak skończysz "));
        // one word is never enough
        assertFalse(LanguageDetector.isSure(pl, en, "thanks "));
        // a text in the active language, borrowed words included
        assertFalse(LanguageDetector.isSure(pl, en, "Zrobiłem deploy na server i update package "));
        assertFalse(LanguageDetector.isSure(pl, en, "Wrzuć mi link na chat bo nie mam access do repo "));
        assertFalse(LanguageDetector.isSure(pl, en, "Nasz customer success manager robi onboarding call "));
        assertFalse(LanguageDetector.isVerySure(pl, en, "Zrób code review i merge do main branch "));
        assertFalse(LanguageDetector.isSure(en, pl, "This is one of the best things we can do. "));
        assertFalse(LanguageDetector.isVerySure(pl, en, "Jak się mówi good bye "));
    }

    @Test
    public void leavesForeignWordsAlone() throws IOException {
        final ContextChecker pl = load("pl");
        final ContextChecker en = load("en");
        for (String w : "this thanks can you week".split(" ")) {
            final String fix = fix(pl, "", w);
            assertTrue(w + " → " + fix, fix == null || LanguageDetector.isForeignWord(pl, en, "", w, fix));
        }
        // looks English, but it's a Polish word without its marks
        assertEquals("coś", fix(pl, "mam dla ciebie ", "cos"));
        assertFalse(LanguageDetector.isForeignWord(pl, en, "mam dla ciebie ", "cos", "coś"));
        assertFalse(LanguageDetector.isForeignWord(pl, en, "to jest ", "dobzre", "dobrze"));
    }

    @Test
    public void favouritesComeFirst() throws IOException {
        final ContextChecker pl = load("pl");
        final WordCounts counts = new WordCounts(null);
        pl.suggester().setWordCounts(counts);
        assertFalse(pl.suggester().suggest("klaw", 2).suggestions.contains("klawiatura"));
        for (int i = 0; i < 5; i++) counts.add("klawiatura");
        assertTrue(pl.suggester().suggest("klaw", 2).suggestions.contains("klawiatura"));
        // but they never beat an obvious fix
        for (int i = 0; i < 500; i++) counts.add("kto");
        assertEquals("jest", fix(pl, "to ", "jets"));
        assertEquals(0f, counts.boost("jest", 110), 0f);
        assertTrue(counts.boost("kto", 100) <= 17f);
    }

    @Test
    public void countsAreKeptAndForgotten() throws IOException {
        final File file = File.createTempFile("counts", ".txt");
        assertTrue(file.delete());
        WordCounts c = new WordCounts(file);
        c.add("що");
        c.add("що");
        c.add("it's");
        assertFalse(file.exists()); // only written when asked to
        c.save();
        final String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        assertEquals("a word and a number per line, nothing else", 2, text.trim().split("\n").length);
        c = new WordCounts(file);
        assertEquals(2, c.count("що"));
        assertEquals(1, c.count("it's"));
        c.clear();
        assertFalse(file.exists());
        assertEquals(0, c.size());
        c.save();
        assertFalse(file.exists());
    }

    @Test
    public void oldHabitsFade() {
        final WordCounts c = new WordCounts(null);
        for (int i = 0; i < 40; i++) c.add("often");
        for (int i = 0; i < 5000; i++) c.add("once" + i);
        assertTrue(c.size() < 5000);
        assertTrue(c.count("often") >= 20);
    }

    @Test
    public void ukrainianSlang() throws IOException {
        final ContextChecker uk = load("uk");
        for (String w : ("задеплоїв задеплоїла задеплоєно запушив запушити закомітив пофіксили смерджив заапрувив "
                + "рев'ювати порефакторити таска тасці фічу баги білд деплоєм тімліда дефолтний скіпнути").split(" ")) {
            assertTrue(w, uk.suggester().isKnown(w));
        }
        assertEquals("задеплоїв", fix(uk, "Я ", "задепоїв"));
        assertEquals("задеплоїв", uk.suggester().suggest("задепоїв", 3, uk.contextAfter("Я вже ")).suggestions.get(0));
        assertEquals("пофіксили", fix(uk, "Ми ", "пофікмили"));
        // ordinary words don't turn into slang
        assertEquals("", hints(uk, "Він запустив сервер і зробив каву. Баба пішла до лісу. Під столом лежить кіт. "));
        assertNotEquals("пуш", fix(uk, "Моя ", "душ"));
        assertNull(fix(uk, "Я ", "запушив"));
    }

    private static String hints(final ContextChecker c, final String text) {
        final StringBuilder sb = new StringBuilder();
        for (ContextChecker.Hint h : c.checkAll(text)) sb.append(h.typed).append('→').append(h.suggestion).append(' ');
        return sb.toString().trim();
    }
}
