package rkr.simplekeyboard.inputmethod.latin.suggest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * The real language files people download: do they find slips and leave good text alone, in every one
 * of the languages? They aren't in the repository; put them into /languages (from the release
 * "languages"), or these tests are skipped.
 */
public class DownloadedLanguagesTest {
    private static final File FOLDER = new File("../languages");
    private static final Map<String, ContextChecker> LOADED = new HashMap<>();

    private static List<LanguageFile> list() throws IOException {
        try (InputStream in = new FileInputStream("src/main/assets/languages.txt")) {
            return LanguageFile.readList(in);
        }
    }

    private static ContextChecker load(final String lang) throws IOException {
        if (LOADED.containsKey(lang)) return LOADED.get(lang);
        final File file;
        final long offset;
        if (Languages.WITH_CONTEXT.contains(lang)) {
            file = new File("src/main/assets/context/" + lang + ".ctx");
            offset = 0;
        } else {
            file = new File(FOLDER, LanguageFile.newest(list(), lang).name);
            offset = LanguageFile.HEADER;
        }
        assumeTrue("No " + file, file.exists());
        try (InputStream in = new GZIPInputStream(new FileInputStream("src/main/assets/dicts/" + lang + ".dict.gz"));
                FileInputStream f = new FileInputStream(file); FileChannel ch = f.getChannel()) {
            final ContextChecker c = new ContextChecker(
                    new Suggester(lang, TrieDictionary.read(in), new UserDictionary(null, new Locale(lang))),
                    new ContextModel(ch.map(FileChannel.MapMode.READ_ONLY, offset, ch.size() - offset)));
            LOADED.put(lang, c);
            return c;
        }
    }

    private static void hints(final String lang, final String text, final String expected) throws IOException {
        final StringBuilder sb = new StringBuilder();
        for (ContextChecker.Hint h : load(lang).checkAll(text)) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(h.typed).append('→').append(h.suggestion);
        }
        assertEquals(lang + ": " + text, expected, sb.toString());
    }

    private static String fix(final String lang, final String before, final String typed) throws IOException {
        final ContextChecker c = load(lang);
        return c.suggester().suggest(typed, 3, c.contextAfter(before)).autoCorrection;
    }

    /** What's attached to the release is what the keyboard accepts. */
    @Test
    public void filesAreTheOnesOnTheList() throws Exception {
        for (LanguageFile f : list()) {
            final File file = new File(FOLDER, f.name);
            assumeTrue("No " + file, file.exists());
            final File to = File.createTempFile("language", null);
            try (InputStream in = new FileInputStream(file)) {
                assertEquals(f.name, LanguageFile.copy(list(), in, to).name);
            }
            assertTrue(to.delete());
        }
    }

    @Test
    public void findsSlips() throws IOException {
        hints("de", "Wir haben und getroffen. ", "und→uns");
        hints("de", "Ihr seit zu spät. ", "seit→seid");
        hints("de", "Ich komme mir dem Auto. ", "mir→mit");
        hints("fr", "Ces la vie. ", "Ces→C'est");
        hints("fr", "Il est a la maison. ", "a→à");
        hints("fr", "Ou est la gare? ", "Ou→Où");
        hints("fr", "Je ne sais pas se que tu veux. ", "se→ce");
        hints("fi", "Minä alen kotona. ", "alen→olen");
        hints("es", "El perro esta en la casa. ", "esta→está");
        hints("es", "Quiero in al cine contigo. ", "in→ir");
        hints("pt", "Ele e muito bom. ", "e→é");
        hints("pt", "Vou falar som ele. ", "som→com");
    }

    @Test
    public void leavesGoodTextAlone() throws IOException {
        hints("de", "Ich fahre morgen nach Berlin und treffe meine Schwester. ", "");
        hints("de", "Kannst du mir bitte helfen, den Tisch zu tragen? ", "");
        hints("fr", "C'est une bonne idée, mais je n'ai pas le temps. ", "");
        hints("fr", "Merci pour ton aide, à demain. ", "");
        hints("fi", "Minä olen mennyt kauppaan. ", "");
        hints("fi", "Mitä sinä teet täällä? ", "");
        hints("es", "Tengo que hacer una llamada a mi hermano. ", "");
        hints("pt", "Vou à praia amanhã. ", "");
        hints("pt", "Tenho que ir para casa agora. ", "");
    }

    @Test
    public void autocorrectUsesTheWordsBefore() throws IOException {
        for (String[] w : new String[][] {
                {"de", "Wir sehen uns ", "morgem", "morgen"}, {"de", "Guten ", "Morgem", "Morgen"},
                {"de", "Ich habe ", "dasauto", "das Auto"}, {"fr", "Je vais ", "mangrr", "manger"},
                {"fr", "Je ne ", "sauspas", "sais pas"}, {"fi", "Hyvää ", "houmenta", "huomenta"},
                {"fi", "Nähdään ", "huomrnna", "huomenna"}, {"es", "Nos vemos ", "mañama", "mañana"},
                {"es", "No ", "losé", "lo sé"}, {"pt", "Muito ", "obrigadp", "obrigado"}, {"pt", "Eu ", "naosei", "não sei"}}) {
            assertEquals(Arrays.toString(w), w[3], fix(w[0], w[1], w[2]));
        }
    }

    @Test
    public void rightWordsStay() throws IOException {
        for (String[] w : new String[][] {
                {"es", "Él lo ", "creó"}, {"es", "Vos ", "sabés"}, {"es", "Él ", "trabajó"}, {"es", "Hola ", "Mary"},
                {"fr", "Il ", "l'a"}, {"fr", "Je ", "n'avais"}, {"fr", "Vous ", "l'avez"}, {"fr", "Elle ", "l'aime"},
                {"pt", "Dispositivo ", "eletrónico"}, {"de", "Ich ", "dächte"}, {"de", "Das ", "wär"},
                {"fi", "Hyvä ", "sää"}, {"fi", "Tämä ", "kukka"}, {"fi", "Tämän ", "kuun"}}) {
            assertNull(Arrays.toString(w), fix(w[0], w[1], w[2]));
        }
    }

    private static String found(final String active, final String text, final String... others) throws IOException {
        final List<ContextChecker> list = new ArrayList<>();
        for (String o : others) list.add(load(o));
        final ContextChecker c = LanguageDetector.find(load(active), list, text, false);
        return c == null ? null : c.suggester().getLanguage();
    }

    /** With all of them on at once. */
    @Test
    public void spanishIsNotPortuguese() throws IOException {
        final String[] others = {"en", "de", "fr", "fi", "es", "pt"};
        assertEquals("es", found("pl", "¿dónde está la estación de tren? ", others));
        assertEquals("pt", found("pl", "onde fica a estação de trem? ", others));
        assertEquals("fr", found("pl", "je ne sais pas ", others));
        assertEquals("de", found("pl", "ich weiß es nicht ", others));
        assertEquals("fi", found("pl", "en tiedä vielä ", others));
        assertEquals("en", found("pl", "i don't know yet ", others));
        assertNull(found("pl", "nie wiem jeszcze ", others));
        assertEquals("pt", found("es", "não sei o que você quer ", "pt"));
        assertEquals("es", found("pt", "no sé lo que quieres ", "es"));
        assertNull(found("es", "no sé lo que quieres ", "pt"));
        assertNull(found("pt", "não sei o que você quer ", "es"));
    }
}
