package rkr.simplekeyboard.inputmethod.latin.suggest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Paths;

/** The endings models in the app: what they see of a word, and that they know which endings go together. */
public class GrammarModelTest {
    private static GrammarModel load(final String lang) throws IOException {
        try (FileChannel ch = FileChannel.open(Paths.get("src/main/assets/context/" + lang + ".gram"))) {
            return new GrammarModel(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size()), lang);
        }
    }

    @Test
    public void whatItSees() throws IOException {
        final GrammarModel uk = load("uk");
        // the most common words stay as they are
        assertEquals(ContextModel.hash("вона"), uk.token("вона"));
        assertEquals(ContextModel.hash("я"), uk.token("я"));
        // the others become their ending
        assertEquals(ContextModel.hash("~ила"), uk.token("зробила"));
        assertEquals(ContextModel.hash("~ила"), uk.token("купила"));
        assertEquals(ContextModel.hash("~ва"), uk.token("нова"));
        assertEquals(ContextModel.hash("~лася"), uk.token("сподівалася"));
        // words in other letters stay what they are
        assertEquals(ContextModel.hash("deploy"), uk.token("deploy"));
        final GrammarModel pl = load("pl");
        assertEquals(ContextModel.hash("~łam"), pl.token("zrobiłam"));
        assertEquals(ContextModel.hash("nie"), pl.token("nie"));
        assertNotEquals(pl.token("zrobiłam"), pl.token("zrobiłem"));
    }

    @Test
    public void endingsThatGoTogether() throws IOException {
        final GrammarModel uk = load("uk");
        final long[] she = {ContextModel.hash("<s>"), uk.token("вона")};
        final long[] he = {ContextModel.hash("<s>"), uk.token("він")};
        // вона купила, він купив: also for verbs these two never met in any text
        assertTrue(uk.probability(she, 0, 2, uk.token("вигадала")) > uk.probability(she, 0, 2, uk.token("вигадав")));
        assertTrue(uk.probability(he, 0, 2, uk.token("вигадав")) > uk.probability(he, 0, 2, uk.token("вигадала")));
        final long[] newCar = {uk.token("моя"), uk.token("нова")};
        assertTrue(uk.probability(newCar, 0, 2, uk.token("автівка")) > uk.probability(newCar, 0, 2, uk.token("автівку")));
    }
}
