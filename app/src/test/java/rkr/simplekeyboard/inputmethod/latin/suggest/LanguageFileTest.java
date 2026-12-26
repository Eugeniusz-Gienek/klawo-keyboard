package rkr.simplekeyboard.inputmethod.latin.suggest;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;

/** Only the files on the keyboard's list get in, byte for byte. */
public class LanguageFileTest {

    static byte[] file(final String lang, final int number, final int length) {
        final ByteBuffer b = ByteBuffer.allocate(32 + length);
        b.put("KLAWOLNG".getBytes(StandardCharsets.US_ASCII)).put((byte) 1);
        b.put(Arrays.copyOf(lang.getBytes(StandardCharsets.US_ASCII), 3)).putInt(number).putInt(length);
        for (int i = 32; i < b.capacity(); i++) b.put(i, (byte) (i * 7 + number));
        return b.array();
    }

    static String line(final String lang, final int number, final byte[] file) throws Exception {
        final StringBuilder hex = new StringBuilder();
        for (byte x : MessageDigest.getInstance("SHA-256").digest(file)) hex.append(String.format("%02x", x));
        return lang + " " + number + " " + file.length + " " + hex + " klawo-" + lang + "-" + number + ".lang\n";
    }

    private static List<LanguageFile> list(final String text) throws IOException {
        return LanguageFile.readList(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static LanguageFile.Problem problem(final List<LanguageFile> list, final byte[] file) throws IOException {
        final File to = File.createTempFile("language", null);
        try {
            LanguageFile.copy(list, new ByteArrayInputStream(file), to);
        } catch (LanguageFile.ProblemException e) {
            assertTrue("nothing may be left of it", !to.exists() || to.length() == 0);
            return e.problem;
        } finally {
            to.delete();
        }
        return null;
    }

    @Test
    public void onlyThoseOnTheList() throws Exception {
        final byte[] fr = file("fr", 2, 200000), old = file("fr", 1, 1000), es = file("es", 1, 70000);
        final List<LanguageFile> list = list("# comment\n" + line("fr", 1, old) + line("fr", 2, fr) + line("es", 1, es));
        assertEquals(2, LanguageFile.newest(list, "fr").number);
        assertNull(LanguageFile.newest(list, "de"));
        assertEquals("[fr, es]", LanguageFile.languages(list).toString());

        final File to = File.createTempFile("language", null);
        assertEquals("fr", LanguageFile.copy(list, new ByteArrayInputStream(fr), to).lang);
        assertArrayEquals(fr, Files.readAllBytes(to.toPath()));
        assertEquals("es", LanguageFile.copy(list, new ByteArrayInputStream(es), to).lang);
        assertEquals(1, LanguageFile.copy(list, new ByteArrayInputStream(old), to).number); // older, but fine
        assertTrue(to.delete());

        assertEquals(LanguageFile.Problem.NOT_ONE, problem(list, new byte[0]));
        assertEquals(LanguageFile.Problem.NOT_ONE, problem(list, "PK\3\4 some other download, longer than a header".getBytes(StandardCharsets.UTF_8)));
        assertEquals(LanguageFile.Problem.DAMAGED, problem(list, Arrays.copyOf(fr, 20)));
        assertEquals(LanguageFile.Problem.DAMAGED, problem(list, Arrays.copyOf(fr, fr.length - 1)));
        assertEquals(LanguageFile.Problem.DAMAGED, problem(list, Arrays.copyOf(fr, fr.length + 1)));
        final byte[] changed = fr.clone();
        changed[150000] ^= 1;
        assertEquals(LanguageFile.Problem.DAMAGED, problem(list, changed));
        assertEquals(LanguageFile.Problem.NEWER, problem(list, file("fr", 3, 1000)));
        assertEquals(LanguageFile.Problem.NEWER, problem(list, file("sv", 1, 1000)));
    }

    /** Choosing a film by mistake must not fill up the phone. */
    @Test
    public void looksBeforeItCopies() throws Exception {
        final List<LanguageFile> list = list(line("fr", 1, file("fr", 1, 1000)));
        final int[] read = {0};
        final InputStream film = new InputStream() {
            @Override
            public int read() {
                read[0]++;
                return 'x';
            }
        };
        final File to = File.createTempFile("language", null);
        try {
            LanguageFile.copy(list, film, to);
            fail();
        } catch (LanguageFile.ProblemException e) {
            assertEquals(LanguageFile.Problem.NOT_ONE, e.problem);
        }
        assertTrue("read " + read[0], read[0] <= 32);
        to.delete();
    }

    /** The real list: languages the keyboard has words for, and doesn't have a model for yet. */
    @Test
    public void theRealList() throws IOException {
        final List<LanguageFile> list;
        try (InputStream in = new FileInputStream("src/main/assets/languages.txt")) {
            list = LanguageFile.readList(in);
        }
        for (LanguageFile f : list) {
            assertTrue(f.lang, Languages.ALL.contains(f.lang));
            assertFalse(f.lang, Languages.WITH_CONTEXT.contains(f.lang));
            assertTrue(f.lang, f.size > 1 << 20 && f.size < 64 << 20);
        }
    }
}
