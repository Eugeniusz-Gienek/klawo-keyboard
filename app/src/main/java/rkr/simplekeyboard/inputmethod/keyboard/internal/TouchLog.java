/*
 * Copyright (C) 2026 Eugeniusz Gienek
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package rkr.simplekeyboard.inputmethod.keyboard.internal;

import android.view.MotionEvent;

import java.util.Locale;

import rkr.simplekeyboard.inputmethod.keyboard.Key;
import rkr.simplekeyboard.inputmethod.keyboard.KeyDetector;
import rkr.simplekeyboard.inputmethod.keyboard.Keyboard;

/**
 * Writes down what the touch screen reports, for the touch test and only while its screen is open: you
 * type given sentences there. Everywhere else there is no log and nothing is written down. The format
 * is in TouchTest.
 */
public final class TouchLog {
    private static TouchLog sLog;

    private final StringBuilder mText = new StringBuilder();
    private Keyboard mKeyboard;
    private long mStart;

    /** @param log null to stop */
    public static void use(final TouchLog log) {
        sLog = log;
    }

    public static void record(final MotionEvent event, final KeyDetector detector) {
        if (sLog != null) sLog.add(event, detector);
    }

    /** Everything since the last call. */
    public String take() {
        final String text = mText.toString();
        mText.setLength(0);
        mKeyboard = null;
        return text;
    }

    private void add(final MotionEvent e, final KeyDetector detector) {
        final Keyboard keyboard = detector.getKeyboard();
        if (keyboard == null || !keyboard.mId.isAlphabetKeyboard()) return;
        if (mText.length() == 0) mStart = e.getEventTime();
        if (keyboard != mKeyboard) {
            // Shift is another keyboard with the same keys in the same places
            if (mKeyboard == null) addKeys(keyboard);
            mKeyboard = keyboard;
        }
        final int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < e.getPointerCount(); i++) {
                for (int h = 0; h < e.getHistorySize(); h++) {
                    add(e.getHistoricalEventTime(h), e.getPointerId(i), 'm', detector, e.getHistoricalX(i, h),
                            e.getHistoricalY(i, h), e.getHistoricalSize(i, h));
                }
                add(e.getEventTime(), e.getPointerId(i), 'm', detector, e.getX(i), e.getY(i), e.getSize(i));
            }
            return;
        }
        final int i = e.getActionIndex();
        final boolean down = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN;
        final boolean up = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP;
        add(e.getEventTime(), e.getPointerId(i), down ? 'd' : up ? 'u' : 'c', detector, e.getX(i), e.getY(i), e.getSize(i));
    }

    private void add(final long time, final int id, final char action, final KeyDetector detector, final float x,
            final float y, final float size) {
        mText.append(action).append(' ').append(time - mStart).append(' ').append(id).append(' ')
                .append(detector.getTouchX((int) x)).append(' ').append(detector.getTouchY((int) y)).append(' ')
                .append(Math.round(size * 1000)).append('\n');
    }

    private void addKeys(final Keyboard keyboard) {
        mText.append("keys");
        for (Key key : keyboard.getSortedKeys()) {
            final int code = key.getCode();
            mText.append(' ').append(code > 32 ? String.valueOf((char) code).toLowerCase(Locale.ROOT).codePointAt(0) : code)
                    .append(',').append(key.getX() - key.getLeftPadding()).append(',').append(key.getY() - key.getTopPadding())
                    .append(',').append(key.getX() + key.getWidth() + key.getRightPadding())
                    .append(',').append(key.getY() + key.getHeight() + key.getBottomPadding());
        }
        mText.append('\n');
    }
}
