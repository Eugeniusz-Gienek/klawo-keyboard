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
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import rkr.simplekeyboard.inputmethod.R;

/** A plain screen with a few buttons that do something with files, in the background. */
abstract class FileActivity extends Activity {
    private final List<Button> mButtons = new ArrayList<>();
    private LinearLayout mRoot;
    private ProgressBar mBusy;
    private AlertDialog mDialog;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final int pad = dp(16);
        mRoot = new LinearLayout(this);
        mRoot.setOrientation(LinearLayout.VERTICAL);
        mRoot.setPadding(pad, pad, pad, pad);
        final ScrollView scroll = new ScrollView(this);
        scroll.addView(mRoot);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // edge-to-edge on new Android: keep clear of the status bar and nav bar
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                final android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        mBusy = new ProgressBar(this);
        mBusy.setVisibility(ProgressBar.GONE);
        setContentView(scroll);
    }

    @Override
    protected void onDestroy() {
        if (mDialog != null) mDialog.dismiss();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ what's on it

    void clear() {
        mRoot.removeAllViews();
        mButtons.clear();
    }

    TextView addText(final CharSequence text) {
        final TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(16);
        v.setPadding(0, 0, 0, dp(16));
        mRoot.addView(v);
        return v;
    }

    void addView(final View view) {
        mRoot.addView(view);
    }

    void addButton(final CharSequence text, final Runnable action) {
        final Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        mButtons.add(b);
        mRoot.addView(b);
    }

    /** Below everything else; call it last. */
    void addProgress() {
        mRoot.addView(mBusy);
    }

    // ------------------------------------------------------------------ work

    interface Then<T> {
        void run(T result);
    }

    <T> void inBackground(final Callable<T> work, final Then<T> then, final Then<Exception> otherwise) {
        setBusy(true);
        new Thread(() -> {
            T result = null;
            Exception failed = null;
            try {
                result = work.call();
            } catch (Exception e) {
                failed = e;
            }
            final T r = result;
            final Exception f = failed;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                setBusy(false);
                if (f == null) {
                    then.run(r);
                } else {
                    otherwise.run(f);
                }
            });
        }).start();
    }

    private void setBusy(final boolean busy) {
        for (Button b : mButtons) b.setEnabled(!busy);
        mBusy.setVisibility(busy ? ProgressBar.VISIBLE : ProgressBar.GONE);
    }

    boolean delete(final Uri uri) {
        try {
            return DocumentsContract.deleteDocument(getContentResolver(), uri);
        } catch (Exception e) {
            Log.w("FileActivity", "Can't delete the file", e);
            return false;
        }
    }

    // ------------------------------------------------------------------ dialogs

    void say(final int message) {
        say(getText(message));
    }

    void say(final CharSequence message) {
        show(new AlertDialog.Builder(this).setMessage(message).setPositiveButton(android.R.string.ok, null));
    }

    /** Something went wrong: says what helps, with a button that does it. */
    void say(final CharSequence message, final int button, final Runnable whatHelps) {
        show(new AlertDialog.Builder(this).setMessage(message)
                .setPositiveButton(button, (d, w) -> whatHelps.run())
                .setNegativeButton(R.string.klawo_cancel, null));
    }

    void say(final int message, final int button, final Runnable whatHelps) {
        say(getText(message), button, whatHelps);
    }

    AlertDialog show(final AlertDialog.Builder builder) {
        mDialog = builder.show();
        return mDialog;
    }

    int dp(final int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }
}
