package rkr.simplekeyboard.inputmethod.latin.suggest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/** Runs the real bundled dictionaries through the engine (in CI, before every build). */
public class SuggesterTest {

    private static Suggester load(final String lang) throws IOException {
        final File f = new File("src/main/assets/dicts/" + lang + ".dict.gz");
        try (InputStream in = new GZIPInputStream(new FileInputStream(f))) {
            return new Suggester(lang, TrieDictionary.read(in), new UserDictionary(null, new Locale(lang)));
        }
    }

    @Test
    public void english() throws IOException {
        final Suggester s = load("en");
        assertEquals("the", s.suggest("teh", 3).autoCorrection);
        assertEquals("receive", s.suggest("recieve", 3).autoCorrection);
        assertEquals("don't", s.suggest("dont", 3).autoCorrection);
        assertEquals("I'm", s.suggest("im", 3).autoCorrection);
        assertEquals("The", s.suggest("Teh", 3).autoCorrection);
        assertEquals("London", s.suggest("london", 3).autoCorrection);
        // real words are left alone
        assertNull(s.suggest("ill", 3).autoCorrection);
        assertNull(s.suggest("were", 3).autoCorrection);
        assertNull(s.suggest("its", 3).autoCorrection);
        assertNull(s.suggest("thx", 3).autoCorrection);
        assertTrue(s.isKnown("colour"));
        assertTrue(s.isKnown("color"));
        assertFalse(s.isKnown("teh"));
    }

    @Test
    public void theWayPeopleTalk() throws IOException {
        final Suggester en = load("en");
        for (String w : "c'mon C'mon c’mon y'know d'you who've what've what'll g'day s'pose shoulda y'all ma'am o'clock".split(" ")) {
            assertTrue(w, en.isKnown(w));
            assertNull(w, en.suggest(w, 3).autoCorrection);
        }
        assertEquals("c'mon", en.suggest("cmon", 3).autoCorrection);
        assertEquals("P.S.", en.suggest("Ps", 3).suggestions.get(0));
        assertEquals("P.S.", en.suggest("PS", 3).suggestions.get(0));
        assertNull(en.suggest("ps", 3).autoCorrection);
        assertNull(en.suggest("PS", 3).autoCorrection);
        assertNull(en.suggest("Pss", 3).autoCorrection);
        for (String lang : new String[] {"en", "pl", "de"}) assertEquals(lang, "P.S.", load(lang).suggest("Ps", 3).autoCorrection);
    }

    @Test
    public void lonelyLetters() throws IOException {
        final Suggester uk = load("uk");
        assertEquals("я", uk.suggest("ч", 3).autoCorrection);
        assertEquals("Я", uk.suggest("Ч", 3).autoCorrection);
        assertEquals("я", uk.suggest("ч", 1).suggestions.get(0));
        for (String w : "я у з в є і б а й ж о к с м т".split(" ")) assertNull(w, uk.suggest(w, 3).autoCorrection);
        assertEquals("який", uk.suggest("чкий", 3).autoCorrection);
        assertNull(load("bg").suggest("ч", 3).autoCorrection);
    }

    @Test
    public void fullStops() throws IOException {
        final Suggester en = load("en");
        assertEquals("e.g.", en.suggest("eg", 3).autoCorrection);
        assertEquals("E.g.", en.suggest("Eg", 3).autoCorrection);
        assertEquals("i.e.", en.suggest("ie", 3).autoCorrection);
        assertEquals("e.g.", en.suggest("eg", 1).suggestions.get(0));
        assertNull(en.suggest("etc", 3).autoCorrection);
        // unless you've added it to your words
        en.getUserDictionary().add("eg");
        assertNull(en.suggest("eg", 3).autoCorrection);
        assertFalse("e.g.".equals(load("pl").suggest("eg", 3).autoCorrection));
    }

    @Test
    public void polish() throws IOException {
        final Suggester s = load("pl");
        assertEquals("żółw", s.suggest("zolw", 3).autoCorrection);
        assertEquals("się", s.suggest("sie", 3).autoCorrection);
        assertEquals("dziękuję", s.suggest("dziekuje", 3).autoCorrection);
        assertNull(s.suggest("ze", 3).autoCorrection);
        assertNull(s.suggest("jestem", 3).autoCorrection);
        assertTrue(s.isKnown("klawiatura"));
    }

    @Test
    public void ukrainian() throws IOException {
        final Suggester s = load("uk");
        assertEquals("м'ясо", s.suggest("мясо", 3).autoCorrection);
        assertEquals("добре", s.suggest("добрє", 3).autoCorrection);
        assertTrue(s.isKnown("дякую"));
        assertFalse(s.isKnown("привет"));
        assertTrue(s.suggest("привет", 3).suggestions.contains("привіт"));
    }

    @Test
    public void spellCheckAcrossLanguages() throws IOException {
        // what Android does on a Polish phone: asks in Polish first
        final java.util.List<Suggester> pl = java.util.Arrays.asList(load("pl"), load("en"), load("uk"));
        assertTrue(MultiLanguageSpellCheck.check("дякую", pl, 3).known);
        assertTrue(MultiLanguageSpellCheck.check("Привіт", pl, 3).known);
        assertTrue(MultiLanguageSpellCheck.check("keyboard", pl, 3).known);
        assertTrue(MultiLanguageSpellCheck.check("klawiatura", pl, 3).known);
        assertTrue(MultiLanguageSpellCheck.check("καλημέρα", pl, 3).known); // no Greek dictionary: never flagged
        final MultiLanguageSpellCheck.Verdict zolw = MultiLanguageSpellCheck.check("zolw", pl, 3);
        assertFalse(zolw.known);
        assertEquals("żółw", zolw.suggestions.get(0));
        final MultiLanguageSpellCheck.Verdict privet = MultiLanguageSpellCheck.check("привет", pl, 3);
        assertFalse(privet.known);
        assertTrue(privet.suggestions.contains("привіт"));
    }

    /** Each pair: typed, what it becomes. The same word twice: known, leave it alone. */
    private static void check(final String lang, final String... pairs) throws IOException {
        final Suggester s = load(lang);
        for (int i = 0; i < pairs.length; i += 2) {
            final Suggester.Result r = s.suggest(pairs[i], 3);
            final String same = pairs[i].equals(pairs[i + 1]) ? null : pairs[i + 1];
            assertEquals(lang + " " + pairs[i], same, r.autoCorrection);
            if (same == null) assertTrue(lang + " " + pairs[i], r.typedKnown);
        }
    }

    @Test
    public void withoutAccents() throws IOException {
        check("cs", "prilis", "příliš", "praci", "práci", "zitra", "zítra");
        check("es", "manana", "mañana", "telefono", "teléfono", "tambien", "también");
        check("pt", "nao", "não", "informacao", "informação", "voce", "você");
        check("ro", "multumesc", "mulțumesc", "si", "și");
        check("hr", "zasto", "zašto", "necu", "neću");
        check("da", "smorrebrod", "smørrebrød");
        check("fi", "hyvaa", "hyvää", "paivaa", "päivää");
        check("hu", "koszonom", "köszönöm");
        check("tr", "tesekkur", "teşekkür");
        check("el", "καλημερα", "καλημέρα");
        check("de", "strasse", "Straße", "schoen", "schön", "fuer", "für", "koennen", "können", "neue", "neue");
        check("sv", "foeraeldrar", "föräldrar");
        check("nb", "kjoere", "kjøre", "paa", "på");
    }

    @Test
    public void littleWordsWithApostrophes() throws IOException {
        check("fr", "cest", "c'est", "jai", "j'ai", "l'homme", "l'homme", "l'hmme", "l'homme", "d'accord", "d'accord",
                "aujourdhui", "aujourd'hui");
        check("it", "dell'acqua", "dell'acqua", "l'amcio", "l'amico", "cera", "c'era");
        check("ca", "l'home", "l'home", "dacord", "d'acord");
    }

    /** Rare ones next to common ones that look alike: changing them silently would be the worst thing to do. */
    @Test
    public void rightWordsStay() throws IOException {
        check("es", "creó", "creó", "trabajó", "trabajó", "sabés", "sabés");
        check("fr", "l'a", "l'a", "n'avais", "n'avais", "m'attendais", "m'attendais", "l'avez", "l'avez");
        check("pt", "eletrónico", "eletrónico", "sê", "sê");
        check("fi", "sää", "sää", "kuun", "kuun", "kukka", "kukka");
        check("de", "dächte", "dächte", "wär", "wär");
        check("en", "country's", "country's", "who'll", "who'll", "cant", "can't");
    }

    @Test
    public void gluedWords() throws IOException {
        check("de", "haus", "Haus", "Kindergartentasche", "Kindergartentasche", "kindergartentasche", "Kindergartentasche");
        check("nl", "keukentafelgesprek", "keukentafelgesprek");
        check("sv", "sommarstugan", "sommarstugan");
        check("fi", "kahvikuppi", "kahvikuppi");
    }

    @Test
    public void lostSpaces() throws IOException {
        check("de", "ichhabe", "ich habe", "kindergartentasche", "Kindergartentasche");
        check("es", "muchasgracias", "muchas gracias", "quetal", "que tal");
        check("cs", "dobrýden", "dobrý den");
        check("it", "grazieper", "grazie per");
        // not sure enough: offered, but not applied
        assertTrue(load("fr").suggest("cestune", 3).suggestions.contains("c'est une"));
        assertNull(load("fr").suggest("cestune", 3).autoCorrection);
        // your own words count, too
        final Suggester en = load("en");
        en.getUserDictionary().add("Zalumina");
        assertEquals("the Zalumina", en.suggest("thezalumina", 3).autoCorrection);
    }

    @Test
    public void personalWords() throws IOException {
        final File f = File.createTempFile("userwords", ".txt");
        f.deleteOnExit();
        final File dict = new File("src/main/assets/dicts/en.dict.gz");
        try (InputStream in = new GZIPInputStream(new FileInputStream(dict))) {
            final UserDictionary user = new UserDictionary(f, Locale.ENGLISH);
            user.add("Kubernetes");
            final Suggester s = new Suggester("en", TrieDictionary.read(in), user);
            assertTrue(s.isKnown("kubernetes"));
            assertEquals("Kubernetes", s.suggest("kubernetse", 3).autoCorrection);
            assertTrue(s.suggest("kuber", 3).suggestions.contains("Kubernetes"));
            // survives a reload from disk
            assertTrue(new UserDictionary(f, Locale.ENGLISH).containsLower("kubernetes"));
        }
    }

    private static boolean offers(final Suggester s, final String typed, final String word) {
        final Suggester.Result r = s.suggest(typed, 5);
        return r.suggestions.contains(word) || word.equals(r.autoCorrection);
    }

    @Test
    public void swearWordsOnlyIfYouAsk() throws IOException {
        final String[][] samples = { // language, typed, what it could be, what it isn't
                {"en", "fuckin", "fucking", "duckin"}, {"en", "bullshi", "bullshit", ""}, {"en", "motherfuck", "motherfucker", ""},
                {"pl", "kurw", "kurwa", ""}, {"pl", "spierdal", "spierdalaj", ""}, {"pl", "wkurwion", "wkurwiony", ""},
                {"uk", "курв", "курва", ""}, {"uk", "хуйн", "хуйня", ""}, {"uk", "довбой", "довбойоб", ""}};
        for (String[] x : samples) {
            final Suggester s = load(x[0]);
            assertFalse(x[2], offers(s, x[1], x[2]));
            s.setSwear(true);
            assertTrue(x[2], offers(s, x[1], x[2]));
            s.setSwear(false);
            // typing one yourself is never wrong
            assertTrue(x[2], s.isKnown(x[2]));
            assertNull(x[2], s.suggest(x[2], 3).autoCorrection);
        }
        final Suggester en = load("en");
        // meant as a swear word: anything else would be worse than the typo
        assertNull(en.suggest("bullshti", 3).autoCorrection);
        en.setSwear(true);
        assertEquals("bullshit", en.suggest("bullshti", 3).autoCorrection);
        // hate isn't swearing
        assertFalse(offers(en, "nigge", "nigger"));
    }

    @Test
    public void innocentWordsAreNotRude() {
        final String[] innocent = {
                "en arsenal niggle peacock class glasses pissarro scunthorpe swank wristwatch hello dam",
                "pl zakochuje podsłuchuj ciotka duplikat skurcz posrebrzane asfalt pedał gruchać suknia",
                "uk рахує врахуй трахея курвіметр херсон люблять команда страх онлайн жоплін педикюр сцена",
                "de spastisch schwanz mischung", "fr concert biter tapis reculer", "es disputa computa reputa cojín",
                "pt crioulo chupar escuta", "it cazzuola cazzotto fiche scopa", "nl kanker tyfus kutsen hoera",
                "cs kozy koza", "da svans", "nb soper pult", "fi naida sovituilla", "hu baszk dugni", "ro laba cioară cum",
                "hr upotrijebiti istrijebiti posramljen hljeba", "sr употребити посрамљен хлеба", "sl zasramovan zgornjebistriški",
                "bg уеб уебсайт педал мангал", "el αρχιδούκας πουτσίνι κλαν γάμος μαλακά", "tr dönme götürmek sikke"};
        for (String line : innocent) {
            final String[] words = line.split(" ");
            for (int i = 1; i < words.length; i++) {
                assertFalse(line.substring(0, 2) + ": " + words[i],
                        Rude.isRude(words[i], words[0]) || Rude.isHateful(words[i], words[0]));
            }
        }
        // both Serbian alphabets
        assertTrue(Rude.isRude("курва", "sr") && Rude.isRude("kurva", "sr"));
    }

    /** 'quoted' keeps its closing quote, and an apostrophe in the wrong place still gets fixed. */
    @Test
    public void quotesStay() throws IOException {
        final String[][] samples = { // language, typed, what it becomes
                {"en", "word'", null}, {"en", "dogs'", null}, {"en", "teh'", "the'"}, {"en", "dont'", "don't"},
                {"uk", "слово'", null}, {"uk", "привіт’", null}, {"uk", "сім'я'", null}, {"uk", "сімя'", "сім'я"},
                {"uk", "украхна'", "Україна'"}, {"uk", "п'", null}};
        for (String[] s : samples) assertEquals(s[1], s[2], load(s[0]).suggest(s[1], 3).autoCorrection);
    }

    /** The key table of each language is in its own letters. */
    @Test
    public void keysAreInTheRightAlphabet() throws IOException {
        for (String lang : Languages.ALL) {
            final Suggester s = load(lang);
            assertTrue(lang, Languages.aboveSpace(lang).length() >= 4);
            for (char c : Languages.aboveSpace(lang).toCharArray()) {
                if ("sr".equals(lang) && c < 128) continue; // its second alphabet
                assertTrue(lang + ": " + c, s.canSpell(String.valueOf(c)));
            }
        }
    }

    /** One letter of the bottom row was hit instead of the space bar, on either Ukrainian layout. */
    @Test
    public void ukrainianLostSpaces() throws IOException {
        final Suggester uk = load("uk");
        final String[] pairs = {"йогомтато", "його тато", "добрийтвечір", "добрий вечір",
                "дякуютза", "дякую за"};
        for (int i = 0; i < pairs.length; i += 2) assertEquals(pairs[i + 1], uk.suggest(pairs[i], 3).autoCorrection);
        assertEquals("зв'язок", uk.suggest("зєязок", 3).autoCorrection); // ' is next to є
    }

    /** Whose past tense it is: він зробив, вона зробила... and nouns that only look like one stay out of it. */
    @Test
    public void pastTense() throws IOException {
        final Suggester uk = load("uk");
        for (String w : "зробив пішов був сподівався прийшов".split(" ")) assertEquals(w, Suggester.HE, uk.pastOf(w));
        for (String w : "зробила пішла була сподівалася сподівалась прийшла".split(" ")) assertEquals(w, Suggester.SHE, uk.pastOf(w));
        for (String w : "зробило було заснуло".split(" ")) assertEquals(w, Suggester.IT, uk.pastOf(w));
        for (String w : "зробили пішли були сподівалися".split(" ")) assertEquals(w, Suggester.THEY, uk.pastOf(w));
        for (String w : "сила слова школа його".split(" ")) assertEquals(w, Suggester.NOBODY, uk.pastOf(w));
        final Suggester pl = load("pl");
        for (String w : "zrobił był miał chciał".split(" ")) assertEquals(w, Suggester.HE, pl.pastOf(w));
        for (String w : "zrobiła była miała".split(" ")) assertEquals(w, Suggester.SHE, pl.pastOf(w));
        for (String w : "zrobili zrobiły mieli chcieli".split(" ")) assertEquals(w, Suggester.THEY, pl.pastOf(w));
        for (String w : "szkoła ale zrobiłem".split(" ")) assertEquals(w, Suggester.NOBODY, pl.pastOf(w));
    }

    /** What you write about yourself: я зробив, я вже зробила; zrobiłem, zrobiłam. */
    @Test
    public void aboutYourself() throws IOException {
        final Suggester uk = load("uk");
        assertEquals(Suggester.HE, uk.selfOf(null, "я", "зробив"));
        assertEquals(Suggester.SHE, uk.selfOf("я", "вже", "зробила"));
        assertEquals(Suggester.HE, uk.selfOf(null, "я", "радий"));
        assertEquals(Suggester.SHE, uk.selfOf(null, "я", "сама"));
        assertEquals(Suggester.NOBODY, uk.selfOf(null, "він", "зробив")); // that's somebody else
        assertEquals(Suggester.NOBODY, uk.selfOf("ти", "вже", "зробила"));
        final Suggester pl = load("pl");
        assertEquals(Suggester.HE, pl.selfOf(null, null, "zrobiłem"));
        assertEquals(Suggester.SHE, pl.selfOf("wczoraj", "to", "zrobiłam"));
        assertEquals(Suggester.SHE, pl.selfOf(null, null, "zrobiłabym"));
        assertEquals(Suggester.NOBODY, pl.selfOf(null, "on", "zrobił"));
        // learned from a few of them, or said in the settings
        final WordCounts counts = new WordCounts(null);
        uk.setWordCounts(counts);
        assertEquals(Suggester.NOBODY, uk.you());
        for (int i = 0; i < 3; i++) counts.add(Suggester.COUNTED_SHE);
        assertEquals(Suggester.SHE, uk.you());
        counts.add(Suggester.COUNTED_HE);
        assertEquals(Suggester.SHE, uk.you());
        for (int i = 0; i < 3; i++) counts.add(Suggester.COUNTED_HE);
        assertEquals(Suggester.NOBODY, uk.you()); // not clear any more
        uk.setYou(Suggester.HE);
        assertEquals(Suggester.HE, uk.you());
        uk.setYou(Suggester.NOBODY); // they
        assertEquals(Suggester.NOBODY, uk.you());
    }
}
