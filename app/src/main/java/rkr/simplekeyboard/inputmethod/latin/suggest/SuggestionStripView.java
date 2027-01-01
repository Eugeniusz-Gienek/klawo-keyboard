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
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.utils.ResourceUtils;

/**
 * The bar above the keys: [private mode] [typed word] [best suggestion] [second suggestion], and two more on a wide
 * screen if science words are on. Those are in another colour.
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

        /** The button that splits the keyboard, or joins it again, was tapped. */
        void onSplitToggled();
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
    private static final int MORE_SLOTS = 2;
    // in pixels, a tablet has bigger ones: klawo_dimens.xml
    private final float mTextSize;
    private final float mMinTextSize;
    private final ImageView mPrivate;
    private boolean mPrivateOn;
    private final ImageView mCommands;
    private boolean mCommandsOn;
    private final ImageView mSplitButton;
    private int mSplit; // how wide each half of the keyboard is, 0 if it's in one piece
    private final View mGap; // nothing to tap between the halves
    private final TextView[] mSlots = new TextView[SLOTS + MORE_SLOTS];
    private final View[] mDividers = new View[SLOTS + MORE_SLOTS - 1];
    private Listener mListener;
    private int mTextColor = Color.WHITE;
    private int mHintColor = Color.WHITE;
    private int mScienceColor = Color.WHITE;
    private boolean mMore;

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
        mSplitButton = button(R.drawable.ic_klawo_split, R.string.klawo_split, v -> {
            if (mListener != null) mListener.onSplitToggled();
        });
        mSplitButton.setVisibility(GONE);
        mGap = new View(context);
        mGap.setVisibility(GONE);
        for (int i = 0; i < mSlots.length; i++) {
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
            if (i < mDividers.length) {
                final View divider = new View(context);
                mDividers[i] = divider;
                final LayoutParams lp = new LayoutParams((int) Math.max(1, res.getDisplayMetrics().density),
                        res.getDimensionPixelSize(R.dimen.klawo_strip_divider));
                addView(divider, lp);
            }
            if (i == 0) addView(mGap, new LayoutParams(0, 1, 1f));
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) b.setTooltipText(b.getContentDescription());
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
        mScienceColor = ResourceUtils.isBrightColor(background) ? 0xFF00695C : 0xFF80CBC4; // the same in teal
        for (TextView tv : mSlots) tv.setTextColor(text);
        setPrivate(mPrivateOn);
        setCommands(mCommandsOn);
        light(mSplitButton, mSplit > 0);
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
    public void showButtons(final boolean isPrivate, final boolean commands, final boolean split) {
        mPrivate.setVisibility(isPrivate ? VISIBLE : GONE);
        mCommands.setVisibility(commands ? VISIBLE : GONE);
        mSplitButton.setVisibility(split ? VISIBLE : GONE);
        arrange();
    }

    /** What's on the bar goes to the halves, too: nobody could reach the middle. */
    public void setSplit(final int half) {
        mSplit = half;
        light(mSplitButton, half > 0);
        arrange();
    }

    /** On a wide screen science words come on top of the others. */
    public void setRoomForMore(final boolean more) {
        if (more == mMore) return;
        mMore = more;
        clear();
    }

    private boolean showsMore() {
        return mMore && mSplit == 0;
    }

    /** How many suggestions fit next to the typed word. */
    public int room() {
        return showsMore() ? SLOTS + MORE_SLOTS - 1 : SLOTS - 1;
    }

    private int buttonsWidth() {
        int n = 0;
        for (View b : new View[] {mPrivate, mCommands, mSplitButton}) if (b.getVisibility() == VISIBLE) n++;
        return n * getResources().getDimensionPixelSize(R.dimen.klawo_strip_button);
    }

    /** In one piece: what's visible shares the bar. Split: the first slot is left, the others are right. */
    private void arrange() {
        mGap.setVisibility(mSplit > 0 ? VISIBLE : GONE);
        for (int i = SLOTS; i < mSlots.length; i++) {
            setWidth(mSlots[i], 0);
            if (showsMore()) continue;
            mSlots[i].setVisibility(GONE);
            mDividers[i - 1].setVisibility(GONE);
        }
        final boolean third = mSlots[2].getVisibility() == VISIBLE;
        setWidth(mSlots[0], Math.max(mSplit / 3, mSplit - buttonsWidth()));
        setWidth(mSlots[1], third ? mSplit / 2 : mSplit);
        setWidth(mSlots[2], mSplit / 2);
        if (mSplit > 0) mDividers[0].setVisibility(GONE);
    }

    private void setWidth(final View slot, final int width) {
        final LayoutParams lp = (LayoutParams) slot.getLayoutParams();
        final float weight = mSplit > 0 ? 0f : 1f;
        if (lp.width == (mSplit > 0 ? width : 0) && lp.weight == weight) return;
        lp.width = mSplit > 0 ? width : 0;
        lp.weight = weight;
        slot.setLayoutParams(lp);
    }

    private void showDivider(final int i, final int visibility) {
        mDividers[i].setVisibility(mSplit > 0 && i == 0 ? GONE : visibility);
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
        shrinkToFit(tv, room() + 1);
    }

    private void shrinkToFit(final TextView tv, final int slots) {
        final float all = mSplit > 0 ? tv.getLayoutParams().width : (getWidth() - buttonsWidth()) / (float) slots;
        final float room = all - tv.getPaddingLeft() - tv.getPaddingRight() - 2;
        final float width = tv.getPaint().measureText(tv.getText().toString());
        if (room > 0 && width > room) {
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(mMinTextSize, mTextSize * room / width));
        }
    }

    private void setDividersVisible(final boolean visible) {
        for (int i = 0; i < room(); i++) showDivider(i, visible ? VISIBLE : INVISIBLE);
    }

    /** Wide mode: only the middle slot, spanning the whole bar. */
    private void setWide(final boolean wide) {
        mSlots[0].setVisibility(wide ? GONE : VISIBLE);
        mSlots[2].setVisibility(wide ? GONE : VISIBLE);
        for (int i = 0; i < mDividers.length; i++) showDivider(i, wide || i >= room() ? GONE : INVISIBLE);
        for (int i = SLOTS; i < mSlots.length; i++) mSlots[i].setVisibility(wide || i > room() ? GONE : VISIBLE);
        arrange();
    }

    public void clear() {
        setWide(false);
        for (int i = 0; i < mSlots.length; i++) setSlot(i, null, false, null);
        setDividersVisible(false);
    }

    /**
     * @param typed       the word as typed (left)
     * @param suggestions alternatives, best first (middle, right, and further right if there's room)
     * @param science     those of them in another colour
     * @param autoCorrect the word space would turn {@code typed} into, or null
     * @param offer       takes the place of the second suggestion, or null
     */
    public void showSuggestions(final String typed, final List<String> suggestions, final Set<String> science,
            final String autoCorrect, final Offer offer) {
        setWide(false);
        setSlot(0, typed, false, v -> pick(typed, true));
        final List<String> words = new ArrayList<>();
        if (autoCorrect != null) words.add(autoCorrect);
        for (String s : suggestions) if (!s.equals(typed) && !words.contains(s)) words.add(s);
        if (offer != null) words.add(Math.min(1, words.size()), null);
        for (int i = 1; i <= room(); i++) {
            final String w = i <= words.size() ? words.get(i - 1) : null;
            setSlot(i, w, i == 1 && autoCorrect != null, w == null ? null : v -> pick(w, false));
            if (w != null && science.contains(w)) mSlots[i].setTextColor(mScienceColor);
        }
        if (offer != null) setOffer(2, offer.shortText, offer);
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
        for (int i = SLOTS; i <= room(); i++) setSlot(i, null, false, null);
        setDividersVisible(!commands.isEmpty());
        for (int i = SLOTS - 1; i < room(); i++) showDivider(i, INVISIBLE);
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
        for (int i = 2; i < mSlots.length; i++) mSlots[i].setVisibility(GONE);
        for (int i = 1; i < mDividers.length; i++) showDivider(i, GONE);
        showDivider(0, VISIBLE);
        arrange();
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
