package rkr.simplekeyboard.inputmethod.latin.suggest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

/** Taps that land beside their keys, always the same way. */
public class AimTest {
    private static final int KEYS = 10;

    /** Ten keys in a row; every tap is pulled a bit to the middle, and learns from the key it hit in the end. */
    private static int[] type(final Aim aim, final double a, final double b, final int taps, final boolean learn) {
        final Random random = new Random(3);
        int before = 0, now = 0;
        for (int i = 0; i < taps; i++) {
            final int key = random.nextInt(KEYS);
            final double meant = (key + 0.5) * 2 / KEYS - 1;
            final double touched = meant + a + b * meant + random.nextGaussian() * 0.04;
            if (at(touched) != key) before++;
            final int hit = at(aim.correct(touched));
            if (hit != key) now++;
            if (learn) aim.learn((hit + 0.5) * 2 / KEYS - 1, touched);
        }
        return new int[] {before, now};
    }

    private static int at(final double x) {
        return Math.max(0, Math.min(KEYS - 1, (int) Math.floor((x + 1) / 2 * KEYS)));
    }

    /** Nobody tells it which keys were meant, and it finds out anyway. */
    @Test
    public void learnsByItself() {
        final Aim aim = new Aim();
        type(aim, -0.01, -0.075, 600, true);
        final int[] wrong = type(aim, -0.01, -0.075, 2000, false);
        assertTrue(wrong[0] + " → " + wrong[1], wrong[0] > 150 && wrong[1] < wrong[0] / 4);
        assertEquals(0.92, aim.correct(0.92 - 0.01 - 0.92 * 0.075), 0.015);
        assertEquals(0.3, aim.undo(aim.correct(0.3)), 1e-9);
    }

    /** Taps that land where they should stay there. */
    @Test
    public void leavesGoodTapsAlone() {
        final Aim aim = new Aim();
        type(aim, 0, 0, 1000, true);
        final int[] wrong = type(aim, 0, 0, 2000, false);
        assertTrue(wrong[0] + " → " + wrong[1], wrong[1] <= wrong[0] + 4);
        assertEquals(0.9, aim.correct(0.9), 0.02);
        for (int x = 0; x < 1080; x++) assertTrue(Math.abs(aim.correct(x, 1080) - x) < 10);
    }

    /** Whatever happens, it never pushes taps to another place altogether. */
    @Test
    public void neverTooMuch() {
        final Aim aim = new Aim();
        for (int i = 0; i < 1000; i++) aim.learn(i % 2 == 0 ? 0.9 : 0.5, i % 2 == 0 ? -0.9 : 0.5);
        for (double x = -1; x <= 1; x += 0.1) assertTrue(Math.abs(aim.correct(x) - x) < 0.2);
        assertEquals(0, aim.correct(0, 1080), 100);
        assertTrue(aim.correct(1079, 1080) <= 1079);
        assertEquals(-5, aim.correct(-5, 1080));
    }

    @Test
    public void staysTheSameWhenSaved() {
        final Aim aim = new Aim();
        assertTrue(aim.isEmpty());
        type(aim, 0.02, -0.05, 100, true);
        final Aim again = Aim.read(aim.write());
        for (double x = -1; x <= 1; x += 0.25) assertEquals(aim.correct(x), again.correct(x), 1e-12);
        for (String broken : new String[] {null, "", "1 2 3", "a b c d e", "NaN 0 0 0 0", "1 5 1 0 0", "-3 0 0 1 1"}) {
            assertTrue(broken, Aim.read(broken).isEmpty());
        }
    }
}
