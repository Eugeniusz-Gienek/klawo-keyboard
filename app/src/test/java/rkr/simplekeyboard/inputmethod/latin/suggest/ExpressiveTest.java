package rkr.simplekeyboard.inputmethod.latin.suggest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/** aaaah, sooooo, ахахаха: as long as you like, and nobody corrects it. */
public class ExpressiveTest {

    private static Suggester load(final String lang) throws IOException {
        try (InputStream in = new GZIPInputStream(new FileInputStream("src/main/assets/dicts/" + lang + ".dict.gz"))) {
            return new Suggester(lang, TrieDictionary.read(in), new UserDictionary(null, new Locale(lang)));
        }
    }

    private static ContextChecker checker(final Suggester s) throws IOException {
        try (FileChannel ch = FileChannel.open(Paths.get("src/main/assets/context/" + s.getLanguage() + ".ctx"))) {
            return new ContextChecker(s, new ContextModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size())));
        }
    }

    private static void stay(final String lang, final String words) throws IOException {
        final Suggester s = load(lang);
        for (String w : words.split(" ")) {
            assertNull(lang + ": " + w, s.suggest(w, 3).autoCorrection);
            assertTrue(lang + ": " + w, MultiLanguageSpellCheck.check(w, Collections.singletonList(s), 3).known);
        }
    }

    @Test
    public void stayAsTheyAre() throws IOException {
        stay("en", "Aaa Aaaah aaaaaaaah ahhhh ahaha ahahah haha hahahahaha hahhaha hehehe heheh hihi hoho loool Oo Ooo Ooooo ohhhh "
                + "uhhh ummm hmmm hmmmmmm mmmm aaargh arghhh ughhh nooo noooooo yesss yessss sooo sooooo coool cooool wooow wowww "
                + "plsss whyyy ewww brrr grrr zzzz nonono blablabla lalala muahaha bwahaha pleaseee hellooo hiii heyyy awww yaaay "
                + "meeeow goood gooood pfff www");
        stay("uk", "Аа Ааа Аааа Ааааах аах ахах Ахахах Ахахахах Ахахаха ахахаххаха ахахха хаха хахахахаха ахаха хехехе хіхі пхахаха "
                + "ахахпхах Ооо Ооооо ооох огооо Ууу ммм мммм ніііі нііі таааак тааак дааа добреее супееер блііін фууу оййй ойойой "
                + "ойойойойой гммм бррр еххх ееее нуууу лалала ляляля вааау уррраа ураааа ггг");
        stay("pl", "aaaa aah haha hahaha hahah ahahaha hehehe hihihi ooo ooooo ochhh ojjj ojojoj ojojojoj nieee nieeeee taaaak nooo "
                + "dobraaa supeeer hmmm eeee yyyy brrr łaaał jeeej jupiii fuuuj pfff blablabla lalala siemaaa kurczeee");
        stay("de", "hahaha neiiin jaaa soooo ohhh hmmm aaah boaaah");
        stay("es", "jajajaja jajaj ajajaja jejeje jijiji holaaa siiii nooo ayyy");
        stay("pt", "kkkkkkkk hahaha rsrsrs simmm nãooo oiii");
    }

    @Test
    public void laughingFaces() throws IOException {
        for (String lang : Languages.ALL) {
            final Suggester s = load(lang);
            for (String w : "xd xdd xddddd xD xDDD xDdd xDddd XD хд хдд хД ХД".split(" ")) {
                assertNull(lang + ": " + w, s.suggest(w, 3).autoCorrection);
                assertTrue(lang + ": " + w, s.isExpressive(w));
            }
        }
    }

    /** One letter too many, or the key next to it: those are still fixed. */
    @Test
    public void slipsAreNotFeelings() throws IOException {
        final Suggester en = load("en");
        assertEquals("hello", en.suggest("helllo", 3).autoCorrection);
        assertEquals("hello", en.suggest("helloo", 3).autoCorrection);
        assertEquals("street", en.suggest("streeet", 3).autoCorrection);
        assertEquals("tomorrow", en.suggest("tomorrrow", 3).autoCorrection);
        assertEquals("the", en.suggest("thhe", 3).autoCorrection);
        assertFalse(en.isExpressive("mississippi"));
        assertFalse(en.isExpressive("banana"));
        assertFalse(en.isExpressive("book"));
        final Suggester uk = load("uk");
        assertEquals("зробити", uk.suggest("зробиии", 3).autoCorrection);
        assertFalse(uk.isExpressive("птахах"));
        assertFalse(uk.isExpressive("срахах"));
        final Suggester pl = load("pl");
        assertFalse(pl.isExpressive("jaja")); // that's eggs
        assertFalse(pl.isExpressive("pojoju"));
        assertEquals("Anfang", load("de").suggest("Anfanf", 3).autoCorrection);
        assertEquals("Schifffahrt", load("de").suggest("schifffahrt", 3).autoCorrection);
        assertEquals("koskaan", load("fi").suggest("koskaaan", 3).autoCorrection);
        // and whatever blabla is, it isn't Balboa
        assertNull(en.suggest("blabla", 3).autoCorrection);
        assertNull(uk.suggest("блабла", 3).autoCorrection);
    }

    /** One tap for a longer laugh, or for the word without the stretching. */
    @Test
    public void suggestions() throws IOException {
        final Suggester uk = load("uk"), en = load("en");
        assertEquals(Arrays.asList("Ахахахах", "Ахахахахах"), uk.suggest("Ахахах", 2).suggestions);
        assertEquals(Arrays.asList("хахаха", "хахахаха"), uk.suggest("хаха", 2).suggestions);
        assertEquals("так", uk.suggest("таааак", 2).suggestions.get(0));
        assertEquals(Collections.singletonList("cool"), en.suggest("cooool", 2).suggestions);
        assertEquals("So", en.suggest("Sooooo", 2).suggestions.get(0));
        // swear words can be stretched, but they're still not offered
        assertEquals(Collections.<String>emptyList(), en.suggest("fuuuuck", 2).suggestions);
        assertNull(en.suggest("fuuuuck", 2).autoCorrection);
        // as long as a word can get
        final char[] many = new char[TrieDictionary.MAX_WORD + 5];
        for (int n = 1; n <= many.length; n++) {
            Arrays.fill(many, 'a');
            assertNull(en.suggest(new String(many, 0, n), 2).autoCorrection);
            for (int i = 0; i < n; i++) many[i] = i % 2 == 0 ? 'h' : 'a';
            for (String s : en.suggest(new String(many, 0, n), 2).suggestions) assertTrue(s, s.length() <= 14);
        }
    }

    /** Laughing says nothing about the words around it, or about the language; soooo good is so good. */
    @Test
    public void around() throws IOException {
        final Suggester en = load("en"), pl = load("pl");
        final ContextChecker c = checker(en), p = checker(pl);
        assertEquals(c.contextAfter("this is so ").boost("good"), c.contextAfter("this is soooooo ").boost("good"), 0.01f);
        assertEquals(c.contextAfter("").boost("what"), c.contextAfter("no hahahaha ").boost("what"), 0.01f);
        for (String text : new String[] {"hahaha ahahah heheheh ", "aaaaa oooooo mmmmmm ", "Hahaha! Ahahah... hmmmm "}) {
            assertEquals(text, 0, c.checkAll(text).size());
            assertFalse(text, LanguageDetector.isSure(p, c, text));
            assertFalse(text, LanguageDetector.isSure(c, p, text));
        }
        // the words in between still count
        assertTrue(LanguageDetector.isSure(p, c, "hahaha what are you doing hahaha "));
        assertEquals(1, c.checkAll("hahaha this is one if the best things ahahaha ").size());
    }

    /** Hitting the border of two keys while laughing. */
    @Test
    public void nextLetter() throws IOException {
        assertEquals('a', Expressive.next("aaa"));
        assertEquals('o', Expressive.next("oo"));
        assertEquals('х', Expressive.next("аха"));
        assertEquals('а', Expressive.next("ахах"));
        assertEquals('o', Expressive.next("sooo"));
        assertEquals('d', Expressive.next("x"));
        assertEquals('d', Expressive.next("xdd"));
        assertEquals('d', Expressive.next("xdddd"));
        assertEquals(0, Expressive.next("so"));
        assertEquals(0, Expressive.next("hell"));
        assertEquals(0, Expressive.next("tat"));
        final Suggester en = load("en");
        final List<Suggester> none = Collections.emptyList();
        // s, just beside the a
        final Touch touch = new Touch('s', new char[] {'a', 'd'}, new float[] {0.54f * 0.54f, 1.46f * 1.46f}, 0.46f * 0.46f);
        assertEquals('a', en.meant("hahah", touch, none));
        assertEquals('a', en.meant("aaaa", touch, none));
        final Touch middle = new Touch('s', new char[] {'a', 'd'}, new float[] {0.95f, 1.05f}, 0f);
        assertEquals('s', en.meant("hahah", middle, none));
    }
}
