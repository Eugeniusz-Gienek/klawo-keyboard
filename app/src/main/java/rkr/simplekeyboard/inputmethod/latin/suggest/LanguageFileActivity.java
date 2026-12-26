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

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.text.format.Formatter;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.RichInputMethodManager;

/**
 * Smarter suggestions for one language: the browser downloads the {@link LanguageFile}, you choose
 * it, the keyboard checks it and keeps a copy. No internet access needed here.
 */
public final class LanguageFileActivity extends FileActivity {
    private static final String LANG = "lang";
    private static final int CHOOSE = 1;

    private String mLang;

    public static Intent intentFor(final Context context, final String lang) {
        return new Intent(context, LanguageFileActivity.class).putExtra(LANG, lang);
    }

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        RichInputMethodManager.init(this);
        mLang = getIntent().getStringExtra(LANG);
        if (mLang == null || LanguageFiles.newest(this, mLang) == null) {
            finish();
            return;
        }
        setTitle(nameOf(mLang));
        build();
    }

    /** The language in the language of the app, as in "French". */
    private String nameOf(final String lang) {
        final Locale mine = getResources().getConfiguration().getLocales().get(0);
        final String name = new Locale(lang).getDisplayLanguage(mine);
        return name.substring(0, 1).toUpperCase(mine) + name.substring(1);
    }

    private String sizeOf(final LanguageFile file) {
        return Formatter.formatShortFileSize(this, file.size);
    }

    private void build() {
        clear();
        addText(getText(R.string.klawo_smart_about));
        final boolean mine = LanguageFiles.installed(this, mLang) != null;
        final boolean more = LanguageFiles.canGet(this, mLang);
        final boolean on = LanguageFiles.isOn(this, mLang);
        if (mine) {
            addText(getText(!on ? R.string.klawo_smart_off
                    : more ? R.string.klawo_smart_better : R.string.klawo_smart_on));
        }
        if (more) {
            addText(getText(R.string.klawo_smart_no_internet));
            addButton("1. " + getString(R.string.klawo_smart_download, sizeOf(LanguageFiles.newest(this, mLang))),
                    this::download);
            addButton("2. " + getString(R.string.klawo_smart_choose), this::choose);
        }
        if (mine) {
            addButton(getText(on ? R.string.klawo_turn_off : R.string.klawo_turn_on), () -> {
                LanguageFiles.setOn(this, mLang, !on);
                build();
            });
            addButton(getText(R.string.klawo_smart_remove), this::askRemove);
        }
        addProgress();
    }

    // ------------------------------------------------------------------ step 1: the browser

    private void download() {
        final Uri page = Uri.parse(getString(R.string.klawo_languages_url) + "#get=" + mLang
                + "&number=" + LanguageFiles.newest(this, mLang).number
                + "&ui=" + getResources().getConfiguration().getLocales().get(0).toLanguageTag());
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, page));
        } catch (ActivityNotFoundException e) {
            say(getString(R.string.klawo_smart_no_browser, getString(R.string.klawo_languages_url)),
                    R.string.klawo_smart_copy_address, () -> {
                        final ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Klawo Keyboard", page.toString()));
                    });
        }
    }

    // ------------------------------------------------------------------ step 2: the file

    private void choose() {
        final Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            picker.putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents", "primary:Download"));
        }
        startActivityForResult(picker, CHOOSE);
    }

    @Override
    protected void onActivityResult(final int request, final int result, final Intent data) {
        super.onActivityResult(request, result, data);
        final Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (request != CHOOSE || uri == null) return;
        final long size = LanguageFiles.newest(this, mLang).size;
        if (!LanguageFiles.hasRoomFor(this, size)) {
            say(getString(R.string.klawo_smart_no_room, Formatter.formatShortFileSize(this, size)),
                    R.string.klawo_smart_free_space, this::freeSpace);
            return;
        }
        inBackground(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException();
                return LanguageFiles.check(this, in);
            }
        }, file -> {
            if (file.lang.equals(mLang)) {
                use(file, uri);
            } else {
                askOther(file, uri);
            }
        }, this::explain);
    }

    private void explain(final Exception e) {
        if (!(e instanceof LanguageFile.ProblemException)) {
            say(R.string.klawo_backup_cant_open, R.string.klawo_choose_file, this::choose);
            return;
        }
        switch (((LanguageFile.ProblemException) e).problem) {
            case NOT_ONE:
                say(R.string.klawo_smart_not_one, R.string.klawo_choose_file, this::choose);
                break;
            case NEWER:
                say(R.string.klawo_smart_newer, R.string.klawo_smart_download_again, this::download);
                break;
            default:
                say(R.string.klawo_smart_damaged, R.string.klawo_smart_download_again, this::download);
                break;
        }
    }

    /** A fine file, but for another language than the one this screen is about. */
    private void askOther(final LanguageFile file, final Uri uri) {
        final AlertDialog.Builder question = new AlertDialog.Builder(this)
                .setMessage(getString(R.string.klawo_smart_other, nameOf(file.lang)))
                .setPositiveButton(R.string.klawo_choose_file, (d, w) -> {
                    LanguageFiles.forgetChecked(this);
                    choose();
                })
                .setNegativeButton(R.string.klawo_cancel, (d, w) -> LanguageFiles.forgetChecked(this));
        // no files for languages you don't have: you'd never see them again
        if (LanguageFiles.isOnKeyboard(file.lang)) {
            question.setNeutralButton(R.string.klawo_smart_add_anyway, (d, w) -> use(file, uri));
        }
        show(question);
    }

    private void use(final LanguageFile file, final Uri uri) {
        try {
            LanguageFiles.use(this, file);
        } catch (IOException e) {
            say(R.string.klawo_backup_failed, R.string.klawo_try_again, this::choose);
            return;
        }
        build();
        show(new AlertDialog.Builder(this)
                .setTitle(getString(R.string.klawo_smart_ready, nameOf(file.lang)))
                .setMessage(getString(R.string.klawo_smart_not_needed, sizeOf(file)))
                .setPositiveButton(R.string.klawo_smart_delete_download, (d, w) -> inBackground(() -> delete(uri), gone -> {
                    if (gone) {
                        Toast.makeText(this, R.string.klawo_smart_deleted, Toast.LENGTH_SHORT).show();
                    } else {
                        say(R.string.klawo_smart_cant_delete, R.string.klawo_smart_open_downloads, this::openDownloads);
                    }
                }, e -> say(R.string.klawo_smart_cant_delete, R.string.klawo_smart_open_downloads, this::openDownloads)))
                .setNegativeButton(R.string.klawo_smart_keep_download, null));
    }

    private void openDownloads() {
        open(new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS));
    }

    private void freeSpace() {
        open(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
    }

    private void open(final Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    // ------------------------------------------------------------------ removing it

    private void askRemove() {
        show(new AlertDialog.Builder(this)
                .setMessage(R.string.klawo_smart_remove_question)
                .setPositiveButton(R.string.klawo_remove, (d, w) -> {
                    LanguageFiles.remove(this, mLang);
                    build();
                })
                .setNegativeButton(R.string.klawo_cancel, null));
    }
}
