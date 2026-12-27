package rkr.simplekeyboard.inputmethod.latin.suggest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

/** Is the phone on its stand? The taps know. */
public class StanceTest {
    private final Random mRandom = new Random(5);
    private long mNow = 1000000;

    /** A phone on which the taps are pulled to the middle by 6% while it's on the stand. */
    private static Aim stand() {
        final Aim aim = new Aim();
        for (int i = 0; i < 300; i++) aim.learn(i % 9 / 4. - 1, (i % 9 / 4. - 1) * 0.94);
        return aim;
    }

    private double[] word(final double pulled) {
        final double[] out = new double[2 * (3 + mRandom.nextInt(5))];
        for (int i = 0; i < out.length; i += 2) {
            out[i] = mRandom.nextInt(10) / 5. - 0.9;
            out[i + 1] = out[i] * (1 - pulled) + mRandom.nextGaussian() * 0.041;
        }
        return out;
    }

    /** @return after how many words it said that, or -1 */
    private int type(final Stance stance, final Aim stand, final double pulled, final int words, final boolean until) {
        for (int i = 0; i < words; i++) {
            if (stance.isThere() == until) return i;
            mNow += 1500;
            stance.now(mNow);
            stance.typed(stand, word(pulled));
        }
        return -1;
    }

    @Test
    public void findsOutAfterAFewWords() {
        final Aim stand = stand();
        int down = 0, up = 0, wrong = 0;
        for (int i = 0; i < 200; i++) {
            final Stance stance = new Stance();
            final int put = type(stance, stand, 0.06, 60, true);
            assertTrue(put >= 0);
            down += put;
            final int picked = type(stance, stand, 0, 60, false);
            assertTrue(picked >= 0);
            up += picked;
            // in the hands it stays like that, nearly always
            for (int k = 0; k < 50; k++) {
                stance.typed(stand, word(0));
                if (stance.isThere()) wrong++;
            }
        }
        assertTrue(down / 200. + " words, back after " + up / 200., down / 200. < 10 && up / 200. < 8);
        assertTrue(wrong + " of 10000", wrong < 200);
    }

    /** Without any evidence it stays with what's normal, and a break makes it careful. */
    @Test
    public void onlyWithProof() {
        final Aim stand = stand();
        final Stance stance = new Stance();
        for (int i = 0; i < 100; i++) stance.typed(stand, new double[0]);
        assertFalse(stance.isThere());
        stance.maybe(); // it was charging a moment ago
        assertFalse(stance.isThere());
        assertTrue(type(stance, stand, 0.06, 30, true) >= 0);
        stance.now(mNow + 30000);
        assertTrue(stance.isThere());
        stance.now(mNow + 120000);
        assertFalse(stance.isThere());
        final int again = type(stance, stand, 0.06, 30, true);
        assertTrue(String.valueOf(again), again >= 0 && again < 10);
        // a wild tap doesn't prove anything
        stance.no();
        stance.typed(stand, new double[] {0.9, 0.2, -0.9, 0.3});
        assertFalse(stance.isThere());
        // and where the taps are straight on the charger, there's nothing to tell
        final Aim straight = new Aim();
        for (int i = 0; i < 300; i++) straight.learn(i % 9 / 4. - 1, i % 9 / 4. - 1);
        stance.maybe();
        assertEquals(-1, type(stance, straight, 0, 200, true));
    }
}
