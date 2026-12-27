package rkr.simplekeyboard.inputmethod.latin.suggest;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Types on a touch screen that's more or less nervous. Makes the same touches for the same seed. */
public final class NoisyScreen {
    /** What the screen reports at one moment about one finger. */
    public static final class Event {
        public final char action; // d(own), m(ove), u(p)
        public final long time;
        public final int pointer;
        public final int x;
        public final int y;

        Event(final char action, final long time, final int pointer, final double x, final double y) {
            this.action = action;
            this.time = time;
            this.pointer = pointer;
            this.x = (int) Math.round(x);
            this.y = (int) Math.round(y);
        }

        @Override
        public String toString() {
            return action + " " + time + " " + pointer + " " + x + " " + y + " 0\n";
        }
    }

    public final List<Event> events = new ArrayList<>();
    private final Random mRandom;
    private final double mDp;
    private final double mAim;
    private final double mJitter;
    private final double mSpikes;
    private final double mBreaks;
    private final double mGhosts;
    private long mTime = 1000;

    /**
     * @param dp pixels per dp
     * @param aim how far the finger misses the middle of the key, in dp
     * @param jitter how much a still finger seems to move, in dp
     * @param spikes how often a single position is far off
     * @param breaks how often a touch breaks into two
     * @param ghosts how often a very short touch comes from nowhere, per tap
     */
    public NoisyScreen(final long seed, final double dp, final double aim, final double jitter, final double spikes,
            final double breaks, final double ghosts) {
        mRandom = new Random(seed);
        mDp = dp;
        mAim = aim;
        mJitter = jitter;
        mSpikes = spikes;
        mBreaks = breaks;
        mGhosts = ghosts;
    }

    private double around(final double middle, final double dp) {
        return middle + mRandom.nextGaussian() * dp * mDp;
    }

    /** One tap at the middle of this key, on a keyboard this wide and high. Ghosts stay above their height. */
    public void tap(final double middleX, final double middleY, final int width, final int height,
            final int ghostHeight) {
        final double x = around(middleX, mAim), y = around(middleY, mAim);
        final int samples = 6 + mRandom.nextInt(6);
        final int breakAt = mRandom.nextDouble() < mBreaks ? 3 + mRandom.nextInt(samples - 4) : -1;
        final int ghostAt = mRandom.nextDouble() < mGhosts ? 1 + mRandom.nextInt(samples - 1) : -1;
        double px = x, py = y;
        for (int i = 0; i <= samples; i++) {
            // the last position is reported again when the finger is lifted
            if (i < samples) {
                final boolean spike = mRandom.nextDouble() < mSpikes;
                px = Math.max(0, Math.min(width - 1, around(x, spike ? 40 : mJitter)));
                py = Math.max(0, Math.min(height - 1, around(y, spike ? 40 : mJitter)));
            }
            events.add(new Event(i == 0 ? 'd' : i == samples ? 'u' : 'm', mTime, 0, px, py));
            if (i == ghostAt && i < samples) {
                final int gx = mRandom.nextInt(width), gy = mRandom.nextInt(ghostHeight);
                events.add(new Event('d', mTime + 1, 1, gx, gy));
                events.add(new Event('u', mTime + 7, 1, gx, gy));
            }
            if (i == breakAt) {
                events.add(new Event('u', mTime + 4, 0, px, py));
                mTime += 20;
                events.add(new Event('d', mTime, 0, px, py));
            }
            mTime += 8;
        }
        mTime += 90 + mRandom.nextInt(80);
    }

    @Override
    public String toString() {
        final StringBuilder out = new StringBuilder();
        for (Event e : events) out.append(e);
        return out.toString();
    }
}
