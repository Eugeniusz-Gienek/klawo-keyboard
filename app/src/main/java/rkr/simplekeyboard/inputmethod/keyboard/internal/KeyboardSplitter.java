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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import rkr.simplekeyboard.inputmethod.keyboard.Key;
import rkr.simplekeyboard.inputmethod.latin.common.Constants;

/**
 * Cuts a keyboard in two and moves the halves to the edges, where the thumbs are. The space bar stays in one piece, from
 * one half to the other.
 */
final class KeyboardSplitter {
    // qwert|yuiop, asdfg|hjkl, zxcvb|nm, 12345|67890: where hands part, whatever else is in that row
    private static final String[] CUTS = {"ty", "tz", "gh", "bn", "56"};
    // a tap beside the keys in the middle still counts, up to this much of a key
    private static final float BESIDE = 0.4f;

    private KeyboardSplitter() {
    }

    /** @param half how wide each half may be */
    static void split(final KeyboardParams params, final int half) {
        final int width = params.mOccupiedWidth;
        final List<List<Key>> rows = rows(params);
        final int[] cuts = new int[rows.size()];
        float widest = 0f;
        for (int r = 0; r < cuts.length; r++) {
            final List<Key> row = rows.get(r);
            final int space = space(row);
            cuts[r] = space >= 0 ? space : cut(row, width);
            final int right = space >= 0 ? space + 1 : cuts[r];
            if (cuts[r] > 0) widest = Math.max(widest, right(row.get(cuts[r] - 1)));
            if (right < row.size()) widest = Math.max(widest, width - row.get(right).getX());
        }
        if (widest == 0f) return;
        // the same for all rows, so that the keys stay where they are to each other
        final float scale = Math.min(1f, half / widest);
        final List<Key> keys = new ArrayList<>();
        for (int r = 0; r < cuts.length; r++) {
            final List<Key> row = rows.get(r);
            final int space = space(row);
            for (int i = 0; i < row.size(); i++) {
                final Key key = row.get(i);
                final boolean startsLeft = i < cuts[r] || i == space, endsLeft = i < cuts[r];
                final float left = move(key.getX(), startsLeft, scale, width);
                final float right = move(right(key), endsLeft, scale, width);
                float hitLeft = move(key.getX() - key.getLeftPadding(), startsLeft, scale, width);
                float hitRight = move(right(key) + key.getRightPadding(), endsLeft, scale, width);
                if (space < 0 && i == cuts[r] - 1 && i + 1 < row.size()) hitRight = right + BESIDE * (right - left);
                if (space < 0 && i == cuts[r] && i > 0) hitLeft = left - BESIDE * (right - left);
                keys.add(new Key(key, left, right, hitLeft, hitRight));
            }
        }
        params.mHorizontalGap *= scale;
        params.replaceKeys(keys);
    }

    private static float move(final float x, final boolean isLeft, final float scale, final int width) {
        return isLeft ? x * scale : width - (width - x) * scale;
    }

    private static int right(final Key key) {
        return key.getX() + key.getWidth();
    }

    private static List<List<Key>> rows(final KeyboardParams params) {
        final List<List<Key>> rows = new ArrayList<>();
        int y = Integer.MIN_VALUE;
        for (Key key : params.mSortedKeys) { // from top left to bottom right
            if (key.isSpacer()) continue;
            if (key.getY() != y) rows.add(new ArrayList<>());
            y = key.getY();
            rows.get(rows.size() - 1).add(key);
        }
        return rows;
    }

    private static int space(final List<Key> row) {
        for (int i = 0; i < row.size(); i++) if (row.get(i).getCode() == Constants.CODE_SPACE) return i;
        return -1;
    }

    /** How many keys of this row go to the left. */
    private static int cut(final List<Key> row, final int width) {
        for (int i = 1; i < row.size(); i++) {
            final String pair = letter(row.get(i - 1)) + letter(row.get(i));
            for (String cut : CUTS) if (cut.equals(pair)) return i;
        }
        // as close to the middle as possible
        int best = right(row.get(0)) <= width / 2 ? 1 : 0;
        float closest = Float.MAX_VALUE;
        for (int i = 1; i < row.size(); i++) {
            final float off = Math.abs((right(row.get(i - 1)) + row.get(i).getX() - width) / 2f);
            if (off < closest) {
                closest = off;
                best = i;
            }
        }
        return best;
    }

    private static String letter(final Key key) {
        final int code = key.getCode();
        return code <= Constants.CODE_SPACE ? " " : new String(Character.toChars(code)).toLowerCase(Locale.ROOT);
    }
}
