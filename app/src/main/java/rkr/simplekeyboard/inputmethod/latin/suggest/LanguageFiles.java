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
import android.content.SharedPreferences;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.latin.RichInputMethodManager;
import rkr.simplekeyboard.inputmethod.latin.Subtype;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/**
 * The {@link LanguageFile}s in the keyboard's own folder. There's nothing private in them, so they
 * are kept where they can be read before the phone is unlocked for the first time after a reboot.
 */
public final class LanguageFiles {
    private static final String TAG = "LanguageFiles";
    private static final String PREF_ON = "pref_smart_";

    private static List<LanguageFile> sList;

    private LanguageFiles() {
    }

    private static synchronized List<LanguageFile> list(final Context context) {
        if (sList == null) {
            try (InputStream in = context.getAssets().open("languages.txt")) {
                sList = LanguageFile.readList(in);
            } catch (IOException e) {
                Log.e(TAG, "No list of language files", e);
                sList = Collections.emptyList();
            }
        }
        return sList;
    }

    /** For tests: files that aren't really offered. */
    public static synchronized void setList(final List<LanguageFile> list) {
        sList = list;
    }

    private static File folder(final Context context) {
        return new File(context.createDeviceProtectedStorageContext().getFilesDir(), "languages");
    }

    /** Languages there is a file for, by name. */
    public static List<String> offered(final Context context) {
        final List<String> all = new ArrayList<>(LanguageFile.languages(list(context)));
        Collections.sort(all, (a, b) -> Languages.nameOf(a).compareTo(Languages.nameOf(b)));
        return all;
    }

    /** The newest file for this language, or null if there's none. */
    public static LanguageFile newest(final Context context, final String lang) {
        return LanguageFile.newest(list(context), lang);
    }

    /** The file you have for this language, or null. */
    public static LanguageFile installed(final Context context, final String lang) {
        LanguageFile best = null;
        for (LanguageFile f : list(context)) {
            if (f.lang.equals(lang) && (best == null || f.number > best.number)
                    && new File(folder(context), f.fileName()).length() == f.size) best = f;
        }
        return best;
    }

    /** Is there one to get, for the first time or a better one than you have? */
    public static boolean canGet(final Context context, final String lang) {
        final LanguageFile newest = newest(context, lang);
        final LanguageFile mine = installed(context, lang);
        return newest != null && (mine == null || mine.number < newest.number);
    }

    /** Is this language in Settings → Languages, turned on or off? */
    public static boolean isOnKeyboard(final String lang) {
        for (Subtype s : RichInputMethodManager.getInstance().getSubtypesWithPaused()) {
            if (lang.equals(Languages.of(s.getLocale()))) return true;
        }
        return false;
    }

    /** What can be added for this language: Portuguese (Brazil) and Portuguese (Portugal), for example. */
    public static List<String> locales(final String lang) {
        final List<String> all = new ArrayList<>();
        for (String locale : SubtypeLocaleUtils.getSupportedLocales()) {
            if (lang.equals(Languages.of(locale))) all.add(locale);
        }
        return all;
    }

    /** Is the context model for this language on this phone, in the app or as a file? */
    public static boolean hasContext(final Context context, final String lang) {
        return Languages.WITH_CONTEXT.contains(lang) || installed(context, lang) != null;
    }

    /** Languages that have their context model on this phone and may use it. */
    public static List<String> withContext(final Context context) {
        final List<String> all = new ArrayList<>();
        for (String lang : Languages.ALL) {
            if (hasContext(context, lang) && isOn(context, lang)) all.add(lang);
        }
        return all;
    }

    /** You can turn smarter suggestions off for one language and keep the file. */
    public static boolean isOn(final Context context, final String lang) {
        return isOn(PreferenceManagerCompat.getDeviceSharedPreferences(context), lang);
    }

    static boolean isOn(final SharedPreferences prefs, final String lang) {
        return prefs.getBoolean(PREF_ON + lang, true);
    }

    public static void setOn(final Context context, final String lang, final boolean on) {
        final SharedPreferences.Editor e = PreferenceManagerCompat.getDeviceSharedPreferences(context).edit();
        if (on) {
            e.remove(PREF_ON + lang);
        } else {
            e.putBoolean(PREF_ON + lang, false);
        }
        e.apply();
    }

    /**
     * Checks the file and keeps a copy next to those for other languages. Not for the main thread.
     * It isn't used before {@link #use}.
     */
    static LanguageFile check(final Context context, final InputStream in) throws IOException {
        final File folder = folder(context);
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Can't create " + folder);
        return LanguageFile.copy(list(context), in, new File(folder, "new"));
    }

    static boolean hasRoomFor(final Context context, final long size) {
        return context.createDeviceProtectedStorageContext().getFilesDir().getUsableSpace() > size + (8 << 20);
    }

    /** From now on, the file that was just checked is the one for its language. */
    static void use(final Context context, final LanguageFile file) throws IOException {
        final File folder = folder(context);
        if (!new File(folder, "new").renameTo(new File(folder, file.fileName()))) {
            throw new IOException("Can't keep " + file.fileName());
        }
        deleteAll(context, file.lang, file.number);
        setOn(context, file.lang, true);
        DictionaryManager.getInstance(context).reloadContext(file.lang);
    }

    static void forgetChecked(final Context context) {
        new File(folder(context), "new").delete();
    }

    public static void remove(final Context context, final String lang) {
        deleteAll(context, lang, -1);
        setOn(context, lang, true); // so nothing is left behind
        DictionaryManager.getInstance(context).reloadContext(lang);
    }

    private static void deleteAll(final Context context, final String lang, final int except) {
        for (LanguageFile f : list(context)) {
            if (f.lang.equals(lang) && f.number != except) new File(folder(context), f.fileName()).delete();
        }
    }

    /** The model in your file for this language, or null if you have none. */
    static ContextModel open(final Context context, final String lang) throws IOException {
        final LanguageFile f = installed(context, lang);
        if (f == null) return null;
        try (FileInputStream in = new FileInputStream(new File(folder(context), f.fileName()))) {
            return new ContextModel(in.getChannel().map(FileChannel.MapMode.READ_ONLY,
                    LanguageFile.HEADER, f.size - LanguageFile.HEADER));
        }
    }
}
