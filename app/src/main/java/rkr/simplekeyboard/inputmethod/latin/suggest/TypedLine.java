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

package rkr.simplekeyboard.inputmethod.latin.suggest;

/**
 * What you've typed on the current line of a terminal. Terminals don't tell keyboards what's on the screen, so this is
 * all there is to go by. It's gone with the next Enter, and never written down. Pure Java, unit tested.
 */
final class TypedLine {
    // sudo doesn't ask again for a while, 5 minutes unless somebody changed that
    private static final long SUDO_KNOWS_YOU = 5 * 60_000;
    private static final int MAX = 1000;

    private final StringBuilder mLine = new StringBuilder();
    // the cursor was moved: where the next letters go is unknown
    private boolean mLost;
    private boolean mMaybePassword;
    private long mLastSudo = -SUDO_KNOWS_YOU;

    void clear() {
        mLine.setLength(0);
        mLost = false;
        mMaybePassword = false;
    }

    /** @return the finished line if that was Enter and it's known what was on it, otherwise null */
    String type(final int codePoint, final long now) {
        if (codePoint == '\n' || codePoint == '\r') {
            final String line = mLine.toString();
            final boolean known = !mLost && !mMaybePassword;
            clear();
            if (!known) return null;
            mMaybePassword = Commands.asksForPassword(line, now - mLastSudo < SUDO_KNOWS_YOU);
            if (line.contains("sudo ")) mLastSudo = now;
            return line;
        }
        if (codePoint < ' ') {
            mLost = true; // Tab: the shell goes on with the word by itself
        } else if (mLine.length() < MAX) {
            mLine.appendCodePoint(codePoint);
        } else {
            mLost = true;
        }
        return null;
    }

    void delete(final int howMany) {
        mLine.setLength(Math.max(0, mLine.length() - howMany));
    }

    void cursorMoved() {
        mLost = true;
    }

    /** The line before this one started something that may ask for a password now. */
    boolean maybePassword() {
        return mMaybePassword && !mLost;
    }

    /** What's on the line, or null if that's unknown, or nobody's business. */
    String get() {
        return mLost || mMaybePassword ? null : mLine.toString();
    }
}
