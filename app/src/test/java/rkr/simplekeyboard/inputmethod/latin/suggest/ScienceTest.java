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
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/** Words from chemistry, physics and so on, with the real lists. */
public class ScienceTest {
    private static TrieDictionary read(final String name) throws IOException {
        try (InputStream in = new GZIPInputStream(new FileInputStream(new File("src/main/assets/" + name + ".dict.gz")))) {
            return TrieDictionary.read(in);
        }
    }

    private static Suggester load(final String lang, final boolean science) throws IOException {
        final Suggester s = new Suggester(lang, read("dicts/" + lang), new UserDictionary(null, new Locale(lang)));
        if (science) s.setScience(read("science/" + lang));
        return s;
    }

    private static final String EN = "enthalpy stoichiometry electronegativity nucleophile polymerization phonon eigenvalue "
            + "scintillator dosimetry brachytherapy voxel transcriptome trinitrotoluene dichloromethane dibromobenzene "
            + "dimethylamine methylcyclohexane chloronitrobenzene nanoparticles biocompatible exoplanet";
    private static final String PL = "entalpia stechiometria elektroujemność nukleofilem polimeryzacji fononów scyntylatora "
            + "dozymetrii brachyterapia wokseli trinitrotoluenu dichlorometanem dibromobenzen dimetyloamina metylocykloheksanu "
            + "nanocząstek grafenu egzoplanety";
    private static final String UK = "ентальпія стехіометрії електронегативність нуклеофіл полімеризації фононів сцинтилятор дозиметрії "
            + "брахітерапія вокселі тринітротолуолу дихлорметан дибромбензол диметиламін наночастинок графену екзопланети";

    @Test
    public void knownAndLeftAlone() throws IOException {
        for (String[] l : new String[][] {{"en", EN}, {"pl", PL}, {"uk", UK}}) {
            final Suggester s = load(l[0], true);
            for (String w : l[1].split(" ")) {
                assertTrue(w, s.isKnown(w));
                assertNull(w, s.suggest(w, 3).autoCorrection);
            }
        }
    }

    /** Nobody has to know these words who didn't ask for them. */
    @Test
    public void offAsBefore() throws IOException {
        final Suggester s = load("en", false);
        assertFalse(s.isKnown("dichloromethane"));
        assertFalse(s.isKnown("eigenvalue"));
        assertFalse(s.isScience("enthalpy"));
        assertEquals(0f, s.scienceIn(Arrays.asList("enthalpy", "entropy")), 0f);
        assertTrue(s.suggest("enthal", 3).science.isEmpty());
    }

    @Test
    public void slips() throws IOException {
        final Suggester en = load("en", true), pl = load("pl", true), uk = load("uk", true);
        assertEquals("polymerization", en.suggest("polymerizaton", 3).autoCorrection);
        assertEquals("enthalpy", en.suggest("enthaply", 3).autoCorrection);
        assertEquals("stoichiometry", en.suggest("stochiometry", 3).autoCorrection);
        assertEquals("chromatografia", pl.suggest("chromatogradia", 3).autoCorrection);
        assertEquals("entalpia", pl.suggest("entalpja", 3).autoCorrection); // and not entalpią
        assertEquals("хроматографія", uk.suggest("хроматогравія", 3).autoCorrection);
        // ordinary ones are still corrected to ordinary ones
        for (Suggester s : new Suggester[] {load("en", false), en}) {
            assertEquals("the", s.suggest("teh", 3).autoCorrection);
            assertEquals("receive", s.suggest("recieve", 3).autoCorrection);
            assertEquals("government", s.suggest("goverment", 3).autoCorrection);
        }
    }

    @Test
    public void compounds() throws IOException {
        final Suggester en = load("en", true);
        assertEquals("dichloromethane", en.suggest("dichlorome", 3).suggestions.get(0));
        assertTrue(en.suggest("trinitrotol", 3).suggestions.contains("trinitrotoluene"));
        assertTrue(load("pl", true).suggest("dichlorometa", 3).suggestions.contains("dichlorometan"));
        // not everything that begins like one is one
        for (String w : "dichloroteh methylhouse trinitrofoo nanoteh".split(" ")) assertFalse(w, en.isKnown(w));
        assertTrue(en.isLocant("2,4,6"));
        assertTrue(en.isLocant("N,N"));
        assertTrue(en.isLocant("cis"));
        assertTrue(en.isLocant("1-chloro-2"));
        assertTrue(en.isLocant("α"));
        assertFalse(en.isLocant("well"));
        assertFalse(en.isLocant("t-shirt"));
        assertFalse(load("en", false).isLocant("2,4,6"));
    }

    /** One science word makes the next one likelier, two even more. */
    @Test
    public void mood() throws IOException {
        final Suggester en = load("en", true);
        final float none = en.scienceIn(Arrays.asList("i", "went", "to", "the", "shop"));
        final float one = en.scienceIn(Arrays.asList("the", "enthalpy", "of"));
        final float two = en.scienceIn(Arrays.asList("the", "enthalpy", "of", "polymerization", "is"));
        assertEquals(0f, none, 0f);
        assertTrue(one > none && two > one);
        assertEquals(0f, en.scienceIn(Collections.<String>emptyList()), 0f);
        // after "poly" people mean other things; in a text about chemistry they don't
        assertEquals("polymer", en.suggest("poly", 3, null, null, two).suggestions.get(0));
        final Suggester.Result r = en.suggest("chro", 3, null, null, two);
        assertTrue(r.suggestions + "", r.science.contains(r.suggestions.get(0)) || r.science.contains(r.suggestions.get(1)));
        // three letters say too little
        assertTrue(en.suggest("wat", 3, null, null, two).science.isEmpty());
    }
}
