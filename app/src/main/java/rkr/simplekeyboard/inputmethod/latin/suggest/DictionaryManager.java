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
import android.content.res.AssetFileDescriptor;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;

import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.latin.RichInputMethodManager;
import rkr.simplekeyboard.inputmethod.latin.Subtype;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;

/**
 * Loads the bundled dictionaries (assets/dicts/xx.dict.gz) on demand and keeps them, together
 * with your personal words, in memory. Shared by the keyboard and the spell checker service.
 */
public final class DictionaryManager {
    private static final String TAG = "DictionaryManager";

    /** The list of counts for commands in terminals, next to those of the languages. */
    public static final String COMMANDS = "commands";

    private static DictionaryManager sInstance;

    public static synchronized DictionaryManager getInstance(final Context context) {
        if (sInstance == null) sInstance = new DictionaryManager(context.getApplicationContext());
        return sInstance;
    }

    /** The languages of your layouts, the current one first, as far as there are words for them. */
    public List<String> languagesInUse() {
        final List<String> out = new ArrayList<>();
        RichInputMethodManager.init(mContext);
        for (Subtype s : RichInputMethodManager.getInstance().getEnabledSubtypes(false)) {
            final String lang = Languages.of(s.getLocale());
            if (lang != null && !out.contains(lang)) out.add(lang);
        }
        return out;
    }

    private final Context mContext;
    private final SharedPreferences mPrefs;
    private final Handler mMain = new Handler(Looper.getMainLooper());
    private final ExecutorService mLoader = Executors.newSingleThreadExecutor();
    private final Map<String, TrieDictionary> mDictionaries = new HashMap<>();
    private final Map<String, UserDictionary> mUserDictionaries = new HashMap<>();
    private final Map<String, WordCounts> mWordCounts = new HashMap<>();
    private boolean mUseWordCounts;
    private boolean mSwear;
    private boolean mScienceOn;
    private final Map<String, TrieDictionary> mScience = new HashMap<>();
    private int mYou = -1;
    private final Map<String, Suggester> mSuggesters = new HashMap<>();
    private final Map<String, ContextModel> mContextModels = new HashMap<>();
    private final Map<String, GrammarModel> mGrammarModels = new HashMap<>();
    private final Map<Suggester, ContextChecker> mCheckers = new WeakHashMap<>();
    private final Set<String> mLoading = new HashSet<>();
    private Commands mCommands;
    private String mCommandSystem = Settings.COMMANDS_OFF;

    private DictionaryManager(final Context context) {
        mContext = context;
        mPrefs = PreferenceManagerCompat.getDeviceSharedPreferences(context);
        mScienceOn = mPrefs.getBoolean(Settings.PREF_SCIENCE, false);
    }

    private boolean isUserUnlocked() {
        final UserManager um = (UserManager) mContext.getSystemService(Context.USER_SERVICE);
        return um == null || um.isUserUnlocked();
    }

    /**
     * Your personal words for a language. Before the phone is unlocked for the first time after a
     * reboot, private storage isn't readable yet: then an empty, unsaved list is returned and the
     * real one is picked up once the phone is unlocked.
     */
    public synchronized UserDictionary getUserDictionary(final String lang) {
        UserDictionary ud = mUserDictionaries.get(lang);
        if (ud != null) return ud;
        if (!isUserUnlocked()) {
            return new UserDictionary(null, new Locale(lang));
        }
        ud = new UserDictionary(new File(mContext.getFilesDir(), "user_words_" + lang + ".txt"), new Locale(lang));
        mUserDictionaries.put(lang, ud);
        mSuggesters.remove(lang); // rebuild with the real personal words
        return ud;
    }

    /**
     * How often you use which word. Null before the phone is unlocked for the first time after a
     * reboot: the file can't be read then, and nothing is counted either.
     */
    public synchronized WordCounts getWordCounts(final String lang) {
        WordCounts c = mWordCounts.get(lang);
        if (c == null && isUserUnlocked()) {
            c = new WordCounts(new File(mContext.getNoBackupFilesDir(), "word_counts_" + lang + ".txt"));
            mWordCounts.put(lang, c);
        }
        return c;
    }

    /** Should your favourite words come first? */
    public synchronized void setUseWordCounts(final boolean use) {
        if (use == mUseWordCounts) return;
        mUseWordCounts = use;
        for (Map.Entry<String, Suggester> e : mSuggesters.entrySet()) {
            e.getValue().setWordCounts(use ? getWordCounts(e.getKey()) : null);
        }
    }

    /** May swear words be offered? */
    public synchronized void setSwear(final boolean swear) {
        if (swear == mSwear) return;
        mSwear = swear;
        for (Suggester s : mSuggesters.values()) s.setSwear(swear);
    }

    /** Chemistry, physics and so on, too? They're only in memory if you want them. */
    public synchronized void setScience(final boolean on, final Runnable onLoaded) {
        if (on == mScienceOn) return;
        mScienceOn = on;
        if (!on) {
            mScience.clear();
            for (Suggester s : mSuggesters.values()) s.setScience(null);
            return;
        }
        final List<String> loaded = new ArrayList<>(mDictionaries.keySet());
        mLoader.execute(() -> {
            for (String lang : loaded) loadScience(lang);
            if (onLoaded != null) mMain.post(onLoaded);
        });
    }

    private void loadScience(final String lang) {
        synchronized (this) {
            if (!mScienceOn || !Languages.WITH_SCIENCE.contains(lang) || mScience.containsKey(lang)) return;
        }
        try (InputStream in = openDictionary("science/" + lang)) {
            final TrieDictionary d = TrieDictionary.read(in);
            synchronized (this) {
                if (!mScienceOn) return;
                mScience.put(lang, d);
                final Suggester s = mSuggesters.get(lang);
                if (s != null) s.setScience(d);
            }
        } catch (IOException e) {
            Log.e(TAG, "Can't load the science words " + lang, e); // everything else still works
        }
    }

    /** Who you are when you write about yourself: one of Settings.YOU_*. */
    public synchronized void setYou(final String you) {
        final int who = Settings.YOU_HE.equals(you) ? Suggester.HE : Settings.YOU_SHE.equals(you) ? Suggester.SHE
                : Settings.YOU_THEY.equals(you) ? Suggester.NOBODY : -1;
        if (who == mYou) return;
        mYou = who;
        for (Suggester s : mSuggesters.values()) s.setYou(who);
    }

    public void saveWordCounts(final String lang) {
        final WordCounts c = getWordCounts(lang);
        if (c != null) mLoader.execute(c::save);
    }

    /** Everything there are counts for. */
    static List<String> counted() {
        final List<String> all = new ArrayList<>(Languages.ALL);
        all.add(COMMANDS);
        return all;
    }

    /** The commands of which system? One of Commands.LINUX..., or Settings.COMMANDS_OFF to have none in memory. */
    public synchronized void setCommands(final String system, final Runnable onLoaded) {
        if (system.equals(mCommandSystem)) return;
        mCommandSystem = system;
        mCommands = null;
        if (Settings.COMMANDS_OFF.equals(system)) return;
        mLoader.execute(() -> {
            try (InputStream in = mContext.getAssets().open("commands.txt")) {
                final Commands c = Commands.read(in, system);
                synchronized (DictionaryManager.this) {
                    if (system.equals(mCommandSystem)) mCommands = c;
                }
            } catch (IOException | IllegalArgumentException e) {
                Log.e(TAG, "Can't load the commands", e); // everything else still works
            }
            if (onLoaded != null) mMain.post(onLoaded);
        });
    }

    /** Null if they are off, or not in memory yet. */
    public synchronized Commands getCommands() {
        if (mCommands != null) mCommands.setCounts(mUseWordCounts ? getWordCounts(COMMANDS) : null);
        return mCommands;
    }

    /** How many different words were counted, in all languages. */
    public int countedWords() {
        int n = 0;
        for (String lang : counted()) {
            final WordCounts c = getWordCounts(lang);
            if (c != null) n += c.size();
        }
        return n;
    }

    public void forgetWordCounts() {
        for (String lang : counted()) {
            final WordCounts c = getWordCounts(lang);
            if (c != null) c.clear();
        }
    }

    /** The suggester if its dictionary is already in memory, else null. */
    public synchronized Suggester getIfLoaded(final String lang) {
        if (lang == null) return null;
        Suggester s = mSuggesters.get(lang);
        if (s != null && !mUserDictionaries.containsKey(lang) && isUserUnlocked()) {
            s = null; // phone got unlocked since: attach the real personal words
        }
        if (s == null) {
            final TrieDictionary d = mDictionaries.get(lang);
            if (d == null) return null;
            s = new Suggester(lang, d, getUserDictionary(lang));
            if (mUseWordCounts) s.setWordCounts(getWordCounts(lang));
            s.setSwear(mSwear);
            s.setScience(mScience.get(lang));
            s.setYou(mYou);
            mSuggesters.put(lang, s);
        }
        return s;
    }

    /** Finds real words that don't fit their neighbours; null if it's not in memory (yet), or turned off. */
    public synchronized ContextChecker getContextIfLoaded(final String lang) {
        if (lang == null || !LanguageFiles.isOn(mPrefs, lang)) return null;
        final Suggester s = getIfLoaded(lang);
        final ContextModel model = mContextModels.get(lang);
        if (s == null || model == null) return null;
        ContextChecker c = mCheckers.get(s);
        if (c == null) {
            c = new ContextChecker(s, model, mGrammarModels.get(lang));
            mCheckers.put(s, c);
        }
        return c;
    }

    /** Null if there's none in the app and you didn't add a file for it. */
    private ContextModel openContextModel(final String lang) {
        try {
            return Languages.WITH_CONTEXT.contains(lang) ? openAsset(lang) : LanguageFiles.open(mContext, lang);
        } catch (IOException e) {
            Log.e(TAG, "Can't load context model " + lang, e); // everything else still works
            return null;
        }
    }

    /** You added or removed the file for this language: don't wait for a restart. */
    void reloadContext(final String lang) {
        mLoader.execute(() -> {
            final ContextModel m = openContextModel(lang);
            synchronized (DictionaryManager.this) {
                if (m == null) {
                    mContextModels.remove(lang);
                } else {
                    mContextModels.put(lang, m);
                }
                mCheckers.clear();
            }
        });
    }

    private ContextModel openAsset(final String lang) throws IOException {
        return new ContextModel(mapAsset("context/" + lang + ".ctx"));
    }

    /** Which endings go together, for the languages that have so many of them; null for the others. */
    private GrammarModel openGrammarModel(final String lang) {
        if (!Languages.WITH_GRAMMAR.contains(lang)) return null;
        try {
            return new GrammarModel(mapAsset("context/" + lang + ".gram"), lang);
        } catch (IOException e) {
            Log.e(TAG, "Can't load grammar model " + lang, e); // the word model still works
            return null;
        }
    }

    /** The models are stored uncompressed in the APK, so they can be used right from there. */
    private ByteBuffer mapAsset(final String name) throws IOException {
        try (AssetFileDescriptor fd = mContext.getAssets().openFd(name);
                FileInputStream in = new FileInputStream(fd.getFileDescriptor())) {
            return in.getChannel().map(FileChannel.MapMode.READ_ONLY, fd.getStartOffset(), fd.getLength());
        } catch (IOException e) {
            // compressed after all (a different build tool?): fall back to a copy in memory
            try (InputStream in = mContext.getAssets().open(name)) {
                final ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 24);
                final byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return ByteBuffer.wrap(out.toByteArray());
            }
        }
    }

    /** Loads the dictionary in the background; {@code onLoaded} runs on the main thread. */
    public void load(final String lang, final Runnable onLoaded) {
        synchronized (this) {
            if (mDictionaries.containsKey(lang)) {
                if (onLoaded != null) mMain.post(onLoaded);
                return;
            }
            if (!mLoading.add(lang)) return;
        }
        mLoader.execute(() -> {
            loadBlocking(lang);
            synchronized (DictionaryManager.this) {
                mLoading.remove(lang);
            }
            if (onLoaded != null) mMain.post(onLoaded);
        });
    }

    /**
     * The build un-gzips "*.gz" assets when packaging (the APK zip compresses them anyway), so
     * in the app the file is "dicts/xx.dict"; the ".gz" fallback covers builds that don't.
     */
    private InputStream openDictionary(final String name) throws IOException {
        try {
            return new BufferedInputStream(mContext.getAssets().open(name + ".dict"), 1 << 16);
        } catch (IOException e) {
            return new GZIPInputStream(new BufferedInputStream(
                    mContext.getAssets().open(name + ".dict.gz"), 1 << 16));
        }
    }

    /** Loads (if needed) and returns the suggester. Don't call on the main thread. */
    public Suggester loadBlocking(final String lang) {
        synchronized (this) {
            if (mDictionaries.containsKey(lang)) return getIfLoaded(lang);
        }
        TrieDictionary d = null;
        try (InputStream in = openDictionary("dicts/" + lang)) {
            d = TrieDictionary.read(in);
        } catch (IOException e) {
            Log.e(TAG, "Can't load dictionary " + lang, e);
        }
        loadScience(lang);
        final ContextModel m = openContextModel(lang);
        final GrammarModel g = m == null ? null : openGrammarModel(lang);
        synchronized (this) {
            if (m != null && !mContextModels.containsKey(lang)) mContextModels.put(lang, m);
            if (g != null && !mGrammarModels.containsKey(lang)) mGrammarModels.put(lang, g);
            if (d != null && !mDictionaries.containsKey(lang)) mDictionaries.put(lang, d);
            return getIfLoaded(lang);
        }
    }
}
