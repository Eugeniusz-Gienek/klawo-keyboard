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

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.utils.ResourceUtils;

/**
 * The bar above the keys: [private mode] [typed word] [best suggestion] [second suggestion].
 * The middle one is bold when pressing space would apply it (autocorrect). A coloured
 * "if → of" is a hint: a real word that doesn't fit the sentence, one tap to change it.
 */
public final class SuggestionStripView extends LinearLayout {

    public interface Listener {
        /** A suggestion (or, with {@code isTypedWord}, the word exactly as typed) was tapped. */
        void onSuggestionPicked(String word, boolean isTypedWord);

        void onAddWordRequested(String word);

        /** The button for private mode was tapped. */
        void onPrivateToggled();

        /** The button for commands was tapped. */
        void onCommandsToggled();

        void onCommandPicked(String command);
    }

    /** Something the keyboard offers to do, in colour: [✓ if] [if → of], [✓ Polski] [→ English]. */
    public static final class Offer {
        final String text;
        final String shortText;
        final String keepText;
        final Runnable onAccept;
        final Runnable onKeep;

        /**
         * @param shortText for a third of the bar, while you're typing
         * @param keepText  "no, thanks", or null if there's nothing to refuse
         */
        Offer(final String text, final String shortText, final Runnable onAccept, final String keepText,
                final Runnable onKeep) {
            this.text = text;
            this.shortText = shortText;
            this.keepText = keepText;
            this.onAccept = onAccept;
            this.onKeep = onKeep;
        }
    }

    private static final int SLOTS = 3;
    // in pixels, a tablet has bigger ones: klawo_dimens.xml
    private final float mTextSize;
    private final float mMinTextSize;
    private final ImageView mPrivate;
    private boolean mPrivateOn;
    private final ImageView mCommands;
    private boolean mCommandsOn;
    private final TextView[] mSlots = new TextView[SLOTS];
    private final View[] mDividers = new View[SLOTS - 1];
    private Listener mListener;
    private int mTextColor = Color.WHITE;
    private int mHintColor = Color.WHITE;

    public SuggestionStripView(final Context context, final AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        final Resources res = getResources();
        mTextSize = res.getDimension(R.dimen.klawo_strip_text);
        mMinTextSize = res.getDimension(R.dimen.klawo_strip_min_text);
        mPrivate = button(R.drawable.ic_klawo_private, R.string.klawo_private_mode, v -> {
            if (mListener != null) mListener.onPrivateToggled();
        });
        mCommands = button(R.drawable.ic_klawo_terminal, R.string.klawo_commands, v -> {
            if (mListener != null) mListener.onCommandsToggled();
        });
        mCommands.setVisibility(GONE);
        for (int i = 0; i < SLOTS; i++) {
            final TextView tv = new TextView(context);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, mTextSize);
            final int pad = res.getDimensionPixelSize(R.dimen.klawo_strip_padding);
            tv.setPadding(pad, 0, pad, 0);
            final TypedValue bg = new TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, bg, true)
                    && bg.resourceId != 0) {
                tv.setBackgroundResource(bg.resourceId);
            }
            mSlots[i] = tv;
            addView(tv, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
            if (i < SLOTS - 1) {
                final View divider = new View(context);
                mDividers[i] = divider;
                final LayoutParams lp = new LayoutParams((int) Math.max(1, res.getDisplayMetrics().density),
                        res.getDimensionPixelSize(R.dimen.klawo_strip_divider));
                addView(divider, lp);
            }
        }
        clear();
    }

    private ImageView button(final int picture, final int description, final OnClickListener onClick) {
        final Resources res = getResources();
        final int height = res.getDimensionPixelSize(R.dimen.klawo_strip_height);
        final int width = res.getDimensionPixelSize(R.dimen.klawo_strip_button);
        final int icon = res.getDimensionPixelSize(R.dimen.klawo_strip_icon);
        final ImageView b = new ImageView(getContext());
        b.setImageResource(picture);
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setContentDescription(getContext().getString(description));
        b.setOnClickListener(onClick);
        final TypedValue round = new TypedValue();
        if (getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, round, true)
                && round.resourceId != 0) {
            b.setBackgroundResource(round.resourceId);
        }
        // after the background, which may bring its own
        b.setPadding((width - icon) / 2, (height - icon) / 2, (width - icon) / 2, (height - icon) / 2);
        addView(b, new LayoutParams(width, LayoutParams.MATCH_PARENT));
        return b;
    }

    public void setListener(final Listener listener) {
        mListener = listener;
    }

    public void setColors(final int background, final int text) {
        setBackgroundColor(background);
        mTextColor = text;
        // amber, dark enough or light enough to read on this background
        mHintColor = ResourceUtils.isBrightColor(background) ? 0xFF9A4B00 : 0xFFFFB74D;
        for (TextView tv : mSlots) tv.setTextColor(text);
        setPrivate(mPrivateOn);
        setCommands(mCommandsOn);
        final int dividerColor = Color.argb(60, Color.red(text), Color.green(text), Color.blue(text));
        for (View d : mDividers) d.setBackgroundColor(dividerColor);
    }

    /** On: in colour, so you can see that nothing is learned now. Off: faint, out of the way. */
    public void setPrivate(final boolean on) {
        mPrivateOn = on;
        light(mPrivate, on);
    }

    /** On: the bar suggests commands, and everything else about words is off. */
    public void setCommands(final boolean on) {
        mCommandsOn = on;
        light(mCommands, on);
    }

    private void light(final ImageView button, final boolean on) {
        button.setColorFilter(on ? mHintColor
                : Color.argb(120, Color.red(mTextColor), Color.green(mTextColor), Color.blue(mTextColor)),
                PorterDuff.Mode.SRC_IN); // the default one lets the white of the picture through
        button.setSelected(on);
    }

    /** Only the buttons that do something here. */
    public void showButtons(final boolean isPrivate, final boolean commands) {
        mPrivate.setVisibility(isPrivate ? VISIBLE : GONE);
        mCommands.setVisibility(commands ? VISIBLE : GONE);
    }

    private void setSlot(final int i, final String text, final boolean bold, final View.OnClickListener click) {
        final TextView tv = mSlots[i];
        tv.setText(text == null ? "" : text);
        tv.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, mTextSize);
        tv.setTextColor(mTextColor);
        tv.setOnClickListener(click);
        tv.setClickable(click != null);
    }

    /** Two words, and what they were typed as, are often too long for a third of the bar. */
    private void shrinkToFit(final TextView tv) {
        shrinkToFit(tv, SLOTS);
    }

    private void shrinkToFit(final TextView tv, final int slots) {
        final float buttons = (mPrivate.getVisibility() == VISIBLE ? mPrivate.getWidth() : 0)
                + (mCommands.getVisibility() == VISIBLE ? mPrivate.getWidth() : 0);
        final float room = (getWidth() - buttons) / slots - tv.getPaddingLeft() - tv.getPaddingRight() - 2;
        final float width = tv.getPaint().measureText(tv.getText().toString());
        if (room > 0 && width > room) {
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(mMinTextSize, mTextSize * room / width));
        }
    }

    private void setDividersVisible(final boolean visible) {
        for (View d : mDividers) d.setVisibility(visible ? VISIBLE : INVISIBLE);
    }

    /** Wide mode: only the middle slot, spanning the whole bar. */
    private void setWide(final boolean wide) {
        mSlots[0].setVisibility(wide ? GONE : VISIBLE);
        mSlots[2].setVisibility(wide ? GONE : VISIBLE);
        for (View d : mDividers) d.setVisibility(wide ? GONE : INVISIBLE);
    }

    public void clear() {
        setWide(false);
        for (int i = 0; i < SLOTS; i++) setSlot(i, null, false, null);
        setDividersVisible(false);
    }

    /**
     * @param typed       the word as typed (left)
     * @param suggestions alternatives, best first (middle, right)
     * @param autoCorrect the word space would turn {@code typed} into, or null
     * @param offer       takes the place of the second suggestion, or null
     */
    public void showSuggestions(final String typed, final List<String> suggestions, final String autoCorrect,
            final Offer offer) {
        setWide(false);
        setSlot(0, typed, false, v -> pick(typed, true));
        String middle = autoCorrect;
        String right = null;
        for (String s : suggestions) {
            if (s.equals(typed) || s.equals(middle)) continue;
            if (middle == null) {
                middle = s;
            } else if (right == null) {
                right = s;
            }
        }
        final String m = middle;
        final String r = right;
        setSlot(1, m, autoCorrect != null, m == null ? null : v -> pick(m, false));
        if (offer != null) {
            setOffer(2, offer.shortText, offer);
        } else {
            setSlot(2, r, false, r == null ? null : v -> pick(r, false));
        }
        for (TextView tv : mSlots) shrinkToFit(tv);
        setDividersVisible(true);
    }

    /** Commands, the best one in the middle like everywhere. What's typed isn't shown: it could be a password. */
    public void showCommands(final List<String> commands) {
        setWide(false);
        for (int i = 0; i < SLOTS; i++) {
            final int slot = i == 0 ? 1 : i == 1 ? 0 : 2;
            final String c = i < commands.size() ? commands.get(i) : null;
            setSlot(slot, c, false, c == null ? null : v -> {
                if (mListener != null) mListener.onCommandPicked(c);
            });
            shrinkToFit(mSlots[slot]);
        }
        setDividersVisible(!commands.isEmpty());
    }

    /** Between words: [✓ keep it] [if → of]. */
    public void showOffer(final Offer offer) {
        setWide(false);
        if (offer.keepText == null) {
            setWide(true);
            setOffer(1, offer.text, offer);
            return;
        }
        setSlot(0, offer.keepText, false, v -> offer.onKeep.run());
        setOffer(1, offer.text, offer);
        setSlot(2, null, false, null);
        // the third slot is empty, so let long words use its room
        mSlots[2].setVisibility(GONE);
        mDividers[0].setVisibility(VISIBLE);
    }

    private void setOffer(final int slot, final String text, final Offer offer) {
        setSlot(slot, text, true, v -> offer.onAccept.run());
        mSlots[slot].setTextColor(mHintColor);
    }

    /** One wide button: "+ Add “word”". */
    public void showAddPrompt(final String word) {
        setWide(true);
        setSlot(1, getContext().getString(R.string.klawo_add_word, word), false, v -> {
            if (mListener != null) mListener.onAddWordRequested(word);
        });
    }

    public void showMessage(final String message) {
        setWide(true);
        setSlot(1, message, false, null);
        shrinkToFit(mSlots[1], 1);
    }

    private void pick(final String word, final boolean isTypedWord) {
        if (mListener != null) mListener.onSuggestionPicked(word, isTypedWord);
    }
}
