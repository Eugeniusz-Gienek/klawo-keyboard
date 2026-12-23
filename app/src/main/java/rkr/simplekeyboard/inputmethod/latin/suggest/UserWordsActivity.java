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

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import rkr.simplekeyboard.inputmethod.R;

/** Shows the personal dictionary: add words by hand, tap a word to remove it. */
public final class UserWordsActivity extends Activity {

    private final class Entry {
        final String lang;
        final String word;

        Entry(final String lang, final String word) {
            this.lang = lang;
            this.word = word;
        }

        @Override
        public String toString() {
            return word + "   ·   " + Languages.nameOf(lang);
        }
    }

    private DictionaryManager mDicts;
    private ArrayAdapter<Entry> mAdapter;
    private TextView mEmpty;
    private Spinner mLanguage;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.klawo_personal_dictionary);
        mDicts = DictionaryManager.getInstance(this);
        final int pad = (int) (16 * getResources().getDisplayMetrics().density);

        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, 0);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            // edge-to-edge on new Android: keep clear of the status bar, nav bar and keyboard
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                final android.graphics.Insets bars =
                        insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                v.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, bars.bottom);
                return WindowInsets.CONSUMED;
            });
        }

        final LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        final EditText input = new EditText(this);
        input.setHint(R.string.klawo_user_words_add_hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        addRow.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final List<String> labels = new ArrayList<>();
        final List<String> languages = mDicts.languagesInUse(); // the current one first
        if (languages.isEmpty()) languages.add("en");
        for (String lang : languages) labels.add(Languages.nameOf(lang));
        mLanguage = new Spinner(this);
        mLanguage.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        addRow.addView(mLanguage);

        final Button add = new Button(this);
        add.setText(R.string.klawo_user_words_add);
        add.setOnClickListener(v -> {
            final String word = input.getText().toString().trim();
            if (word.isEmpty()) return;
            mDicts.getUserDictionary(languages.get(mLanguage.getSelectedItemPosition())).add(word);
            input.setText("");
            reload();
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            add.performClick();
            return true;
        });
        addRow.addView(add);
        root.addView(addRow);

        mEmpty = new TextView(this);
        mEmpty.setText(R.string.klawo_user_words_empty);
        mEmpty.setPadding(0, pad, 0, pad);
        root.addView(mEmpty);

        final ListView list = new ListView(this);
        mAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<Entry>());
        list.setAdapter(mAdapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            final Entry e = mAdapter.getItem(position);
            if (e == null) return;
            new AlertDialog.Builder(this)
                    .setMessage(getString(R.string.klawo_user_words_remove, e.word))
                    .setPositiveButton(R.string.klawo_remove, (d, w) -> {
                        mDicts.getUserDictionary(e.lang).remove(e.word);
                        reload();
                    })
                    .setNegativeButton(R.string.klawo_cancel, null)
                    .show();
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        reload();
    }

    private void reload() {
        mAdapter.clear();
        for (String lang : Languages.ALL) {
            for (String w : mDicts.getUserDictionary(lang).words()) mAdapter.add(new Entry(lang, w));
        }
        mAdapter.notifyDataSetChanged();
        mEmpty.setVisibility(mAdapter.getCount() == 0 ? TextView.VISIBLE : TextView.GONE);
    }
}
