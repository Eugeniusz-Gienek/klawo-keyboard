package rkr.simplekeyboard.inputmethod.latin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.AlertDialog;
import android.app.Application;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.BatteryManager;
import android.provider.Settings.Secure;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.MotionEvent.PointerCoords;
import android.view.MotionEvent.PointerProperties;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.keyboard.Key;
import rkr.simplekeyboard.inputmethod.keyboard.Keyboard;
import rkr.simplekeyboard.inputmethod.keyboard.MainKeyboardView;
import rkr.simplekeyboard.inputmethod.keyboard.PointerTracker;
import rkr.simplekeyboard.inputmethod.keyboard.internal.TouchLog;
import rkr.simplekeyboard.inputmethod.latin.common.Constants;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsActivity;
import rkr.simplekeyboard.inputmethod.latin.suggest.Aim;
import rkr.simplekeyboard.inputmethod.latin.suggest.DictionaryManager;
import rkr.simplekeyboard.inputmethod.latin.suggest.NoisyScreen;
import rkr.simplekeyboard.inputmethod.latin.suggest.TouchTest;
import rkr.simplekeyboard.inputmethod.latin.suggest.TouchTestActivity;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

/** Real touches on the real keyboard, on good screens and on nervous ones. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "en-rUS")
public class SteadyTypingTest {
    private static final String[] SENTENCES = {"the weather is nice today", "please send me the file later",
        "i will be home around seven", "what do you think about this", "we can meet near the station",
        "my phone is charging right now"};

    private final Application mApp = RuntimeEnvironment.getApplication();
    private final TouchLog mLog = new TouchLog();
    private TypingTest.ConnectedIme mIme;
    private BaseInputConnection mText;
    private MainKeyboardView mView;
    private float mDp;
    private long mNow = 100000;
    private double mPulled;

    @Before
    public void start() {
        power(0);
        // a normal phone, where every finger counts by itself
        final ShadowPackageManager phone = Shadow.extract(mApp.getPackageManager());
        phone.setSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH_DISTINCT, true);
        mIme = Robolectric.buildService(TypingTest.ConnectedIme.class).create().get();
        mText = new BaseInputConnection(new View(mIme), true);
        mIme.mConnection = mText;
        final RichInputMethodManager imm = RichInputMethodManager.getInstance();
        imm.addSubtype(SubtypeLocaleUtils.getSubtypes("en_US", mIme.getResources()).get(0));
        imm.setCurrentSubtype(SubtypeLocaleUtils.getSubtypes("en_US", mIme.getResources()).get(0));
        final View view = mIme.onCreateInputView();
        mIme.setInputView(view);
        mView = view.findViewById(R.id.keyboard_view);
        final EditorInfo ei = new EditorInfo();
        ei.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        mIme.mField = ei;
        mIme.onStartInput(ei, false);
        mIme.onStartInputView(ei, false);
        ShadowLooper.idleMainLooper();
        mDp = ReflectionHelpers.getStaticField(PointerTracker.class, "DENSITY");
    }

    @After
    public void stop() {
        TouchLog.use(null);
        PointerTracker.setSteady(false, null);
        new File(mApp.getNoBackupFilesDir(), "touch-test.txt").delete();
    }

    private NoisyScreen screen(final String sentence, final long seed, final double jitter, final double spikes,
            final double breaks, final double ghosts) {
        final Keyboard k = mView.getKeyboard();
        final double keyDp = k.getKey('g').getWidth() / 40.; // so that all of it fits these keys
        final NoisyScreen screen = new NoisyScreen(seed, keyDp, 4, jitter, spikes, breaks, ghosts);
        for (char c : sentence.toCharArray()) {
            final Key key = k.getKey(c);
            screen.tap(key.getX() + key.getWidth() / 2., key.getY() + key.getHeight() / 2.,
                    k.mOccupiedWidth, k.mOccupiedHeight - 1, k.getKey('z').getY()); // not on Shift
        }
        return screen;
    }

    /** Touches the view the way Android does. */
    private void touch(final NoisyScreen screen) {
        final TreeMap<Integer, PointerCoords> down = new TreeMap<>();
        long downTime = 0;
        for (NoisyScreen.Event e : screen.events) {
            final PointerCoords c = new PointerCoords();
            final double middle = mView.getKeyboard().mOccupiedWidth / 2.;
            c.x = Math.round(middle + (e.x - middle) * (1 - mPulled));
            c.y = e.y;
            if (e.action == 'd' && down.isEmpty()) downTime = mNow + e.time;
            down.put(e.pointer, c);
            final int n = down.size(), index = down.headMap(e.pointer).size();
            final int action = e.action == 'm' ? MotionEvent.ACTION_MOVE
                    : n == 1 ? e.action == 'd' ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP
                    : (e.action == 'd' ? MotionEvent.ACTION_POINTER_DOWN : MotionEvent.ACTION_POINTER_UP)
                            | index << MotionEvent.ACTION_POINTER_INDEX_SHIFT;
            final PointerProperties[] ids = new PointerProperties[n];
            int i = 0;
            for (int id : down.keySet()) {
                ids[i] = new PointerProperties();
                ids[i++].id = id;
            }
            final MotionEvent event = MotionEvent.obtain(downTime, mNow + e.time, action, n, ids,
                    down.values().toArray(new PointerCoords[0]), 0, 0, 1f, 1f, 0, 0, 0, 0);
            mView.onTouchEvent(event);
            event.recycle();
            if (e.action == 'u') down.remove(e.pointer);
            ShadowLooper.idleMainLooper();
        }
        mNow += 100000;
    }

    private String type(final NoisyScreen screen) {
        mText.getEditable().clear();
        touch(screen);
        return mText.getEditable().toString();
    }

    private void power(final int plugged) {
        mApp.sendStickyBroadcast(new Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_PLUGGED, plugged));
        mApp.sendBroadcast(new Intent(plugged == 0 ? Intent.ACTION_POWER_DISCONNECTED : Intent.ACTION_POWER_CONNECTED));
        ShadowLooper.idleMainLooper();
    }

    private static boolean isSteady() {
        return ReflectionHelpers.getStaticField(PointerTracker.class, "sSteady");
    }

    /** On a good screen nothing changes, with or without the steadier rules. */
    @Test
    public void goodScreen() {
        for (boolean steady : new boolean[] {false, true}) {
            PointerTracker.setSteady(steady, null);
            for (int i = 0; i < SENTENCES.length; i++) {
                assertEquals(SENTENCES[i], type(screen(SENTENCES[i], i, 0.3, 0, 0, 0)));
            }
        }
    }

    /** The touch test types like the keyboard does, letter by letter. That's what its results are worth. */
    @Test
    public void theTouchTestIsRight() {
        TouchLog.use(mLog);
        int wrong = 0, wrongSteady = 0;
        final StringBuilder different = new StringBuilder();
        for (boolean steady : new boolean[] {false, true}) {
            final Aim aim = steady ? new Aim() : null;
            for (int i = 0; steady && i < 200; i++) aim.learn(i % 9 / 4. - 1, (i % 9 / 4. - 1) * 0.96 + 0.02);
            PointerTracker.setSteady(steady, aim);
            for (int i = 0; i < 60; i++) {
                final String sentence = SENTENCES[i % SENTENCES.length];
                mLog.take();
                final String typed = type(screen(sentence, i, 4, 0.05, 0.05, 0.05));
                final String log = "run 4 en " + mDp + " -1\nsay " + sentence + "\n" + mLog.take();
                final String test = TouchTest.typed(log, steady, aim);
                // a jump over Shift can make a capital, the test leaves that out
                if (!test.equals(typed.toLowerCase(Locale.ROOT))) {
                    different.append(steady ? "steady " : "").append(i).append(": keyboard \"").append(typed)
                            .append("\", test \"").append(test).append("\"\n");
                }
                if (sentence.equals(typed)) continue;
                if (steady) wrongSteady++; else wrong++;
            }
        }
        assertEquals("", different.toString());
        assertTrue(wrong + " → " + wrongSteady, wrong > 40 && wrongSteady < wrong / 2);
    }

    /** Typing on a charger pulls the taps to the middle. After a few sentences they are back on their keys. */
    @Test
    public void learnsWhereTheTapsLand() {
        DictionaryManager.getInstance(mApp).loadBlocking("en");
        power(BatteryManager.BATTERY_PLUGGED_WIRELESS);
        mIme.mField.inputType = InputType.TYPE_CLASS_TEXT;
        mIme.onStartInput(mIme.mField, false);
        mIme.onStartInputView(mIme.mField, false);
        mPulled = 0.07;
        for (int i = 0; i < 12; i++) touch(screen(SENTENCES[i % SENTENCES.length] + " ", i, 0.3, 0, 0, 0));
        mIme.onFinishInputView(true);
        mIme.onFinishInput();
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mApp);
        final Aim aim = Aim.read(prefs.getString("pref_aim_wireless", null));
        assertEquals(prefs.getAll().toString(), 0.9, aim.correct(0.9 * 0.93), 0.03);
        assertEquals(-0.9, aim.correct(-0.9 * 0.93), 0.03);
        assertFalse(prefs.contains("pref_aim_cable")); // that's another way to hold the phone

        // it's there the next time, and only on this charger
        mIme.onStartInput(mIme.mField, false);
        mIme.onStartInputView(mIme.mField, false);
        assertEquals(aim.write(), ReflectionHelpers.<Aim>getStaticField(PointerTracker.class, "sAim").write());
        power(BatteryManager.BATTERY_PLUGGED_AC);
        assertTrue(ReflectionHelpers.<Aim>getStaticField(PointerTracker.class, "sAim").isEmpty());
        power(0);
        assertNull(ReflectionHelpers.getStaticField(PointerTracker.class, "sAim"));
    }

    /** The charger stops, but the phone stays on it. A few words later the keyboard knows, and also when it's picked up. */
    @Test
    public void noticesWhenTheChargerStopped() throws InterruptedException {
        DictionaryManager.getInstance(mApp).loadBlocking("en");
        power(BatteryManager.BATTERY_PLUGGED_WIRELESS);
        open(InputType.TYPE_CLASS_TEXT);
        mPulled = 0.07;
        for (int i = 0; i < 12; i++) touch(screen(SENTENCES[i % SENTENCES.length] + " ", i, 0.3, 0, 0, 0));
        mIme.onFinishInputView(true);
        mIme.onFinishInput();

        power(0);
        open(InputType.TYPE_CLASS_TEXT);
        assertFalse(isSteady()); // it could be in your hands now
        for (int i = 0; i < 2; i++) touch(screen(SENTENCES[i] + " ", i, 0.3, 0, 0, 0));
        assertTrue(isSteady());
        final Aim aim = ReflectionHelpers.getStaticField(PointerTracker.class, "sAim");
        assertEquals(0.9, aim.correct(0.9 * 0.93), 0.03);
        final String learned = aim.write();

        // picked up
        mPulled = 0;
        for (int i = 0; i < 3; i++) touch(screen(SENTENCES[i] + " ", i, 0.3, 0, 0, 0));
        assertFalse(isSteady());
        assertNull(ReflectionHelpers.getStaticField(PointerTracker.class, "sAim"));
        mIme.onFinishInputView(true);
        mIme.onFinishInput();
        // nothing's learned from that, the charger's taps are kept as they were
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mApp);
        assertEquals(learned, prefs.getString("pref_aim_wireless", null));

        // not if you've switched it off
        prefs.edit().putString(Settings.PREF_STEADY_TYPING, Settings.STEADY_TYPING_OFF).commit();
        open(InputType.TYPE_CLASS_TEXT);
        mPulled = 0.07;
        for (int i = 0; i < 4; i++) touch(screen(SENTENCES[i] + " ", i, 0.3, 0, 0, 0));
        assertFalse(isSteady());
    }

    /** Broken touches don't double letters any more, charger or not. */
    @Test
    public void nothingDoubled() {
        for (int i = 0; i < SENTENCES.length; i++) {
            assertEquals(SENTENCES[i], type(screen(SENTENCES[i], i, 0.3, 0, 0.3, 0)));
        }
    }

    /** A finger at this place, from the border to the key on the left (0) to the one on the right (1); down for so long. */
    private void tap(final char letter, final double from, final int time) {
        final Keyboard k = mView.getKeyboard();
        final Key key = k.getKey(letter);
        final float x = (float) (key.getX() + key.getWidth() / 2. + (from - 0.5) * (k.mMostCommonKeyWidth + k.mHorizontalGap));
        final float y = key.getY() + key.getHeight() / 2f;
        for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            final MotionEvent event = MotionEvent.obtain(mNow, mNow + (action == MotionEvent.ACTION_UP ? time : 0),
                    action, x, y, 0);
            mView.onTouchEvent(event);
            event.recycle();
            if (action == MotionEvent.ACTION_DOWN) ShadowLooper.idleMainLooper(time, TimeUnit.MILLISECONDS);
        }
        ShadowLooper.idleMainLooper();
        mNow += 1000;
    }

    private void open(final int inputType) throws InterruptedException {
        mText.getEditable().clear();
        mIme.mField.inputType = inputType;
        mIme.onStartInput(mIme.mField, false);
        mIme.onStartInputView(mIme.mField, false);
        // the keyboard re-reads the text in the background
        for (int i = 0; i < 100; i++) {
            ShadowLooper.idleMainLooper();
            if (i > 5 && mIme.textBeforeCursor().isEmpty()) return;
            Thread.sleep(20);
        }
        throw new AssertionError("Still there: " + mIme.textBeforeCursor());
    }

    private String text() {
        return mText.getEditable().toString();
    }

    /** Between two keys the one that makes a word wins, but you get what you touch if you insist. */
    @Test
    public void theDictionaryDecidesBetweenTwoKeys() throws InterruptedException {
        DictionaryManager.getInstance(mApp).loadBlocking("en");
        for (boolean steady : new boolean[] {false, true}) {
            open(InputType.TYPE_CLASS_TEXT);
            PointerTracker.setSteady(steady, null);
            tap('t', 0.5, 60);
            tap('h', 0.5, 60);
            tap('r', 0.04, 60);
            assertEquals("steady: " + steady, "the", text());
            // no, really an r; also when a few more letters were typed until you saw it
            tap('y', 0.5, 60);
            for (int i = 0; i < 2; i++) mIme.onCodeInput(Constants.CODE_DELETE, 0, 0, false);
            assertEquals("th", text());
            tap('r', 0.04, 60);
            assertEquals("thr", text());
            // the next word starts fresh, and what's hit properly stays
            mIme.onCodeInput(' ', 0, 0, false);
            final String before = text();
            tap('t', 0.5, 60);
            tap('h', 0.5, 60);
            tap('r', 0.04, 60);
            assertEquals(before + "the", text());
            mIme.onCodeInput(' ', 0, 0, false);
            tap('t', 0.5, 60);
            tap('h', 0.5, 60);
            tap('r', 0.4, 60);
            assertEquals(before + "the thr", text());
        }
        // not where nothing should look at what you type, and not when it's switched off
        PointerTracker.setSteady(false, null);
        for (int inputType : new int[] {InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, InputType.TYPE_CLASS_TEXT}) {
            if (inputType == InputType.TYPE_CLASS_TEXT) {
                PreferenceManagerCompat.getDeviceSharedPreferences(mApp).edit()
                        .putBoolean(Settings.PREF_SMART_KEYS, false).commit();
            }
            open(inputType);
            tap('t', 0.5, 60);
            tap('h', 0.5, 60);
            tap('r', 0.04, 60);
            assertEquals("thr", text());
        }
    }

    @Test
    public void onlyWhenYouWantIt() {
        final int cable = BatteryManager.BATTERY_PLUGGED_AC, wireless = BatteryManager.BATTERY_PLUGGED_WIRELESS;
        assertFalse(isSteady());
        power(cable);
        assertTrue(isSteady());
        power(wireless);
        assertTrue(isSteady());
        power(0);
        assertFalse(isSteady());
        for (String when : new String[] {Settings.STEADY_TYPING_WIRELESS, Settings.STEADY_TYPING_OFF}) {
            PreferenceManagerCompat.getDeviceSharedPreferences(mApp).edit()
                    .putString(Settings.PREF_STEADY_TYPING, when).commit();
            ShadowLooper.idleMainLooper();
            mIme.onStartInputView(mIme.mField, true);
            power(cable);
            assertFalse(isSteady());
            power(wireless);
            assertEquals(when.equals(Settings.STEADY_TYPING_WIRELESS), isSteady());
        }
        // Android tells what kind of charger it is a moment later
        PreferenceManagerCompat.getDeviceSharedPreferences(mApp).edit()
                .putString(Settings.PREF_STEADY_TYPING, Settings.STEADY_TYPING_WIRELESS).commit();
        power(0);
        mApp.sendBroadcast(new Intent(Intent.ACTION_POWER_CONNECTED));
        ShadowLooper.idleMainLooper();
        assertFalse(isSteady());
        mApp.sendStickyBroadcast(new Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_PLUGGED, wireless));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertTrue(isSteady());
    }

    // ------------------------------------------------------------------ the touch test screen

    /** Sentences in your language, or English ones; and a way out if your layout can't type those. */
    @Test
    public void sentencesForYourLayout() throws InterruptedException {
        Secure.putString(mApp.getContentResolver(), Secure.DEFAULT_INPUT_METHOD, mApp.getPackageName() + "/x.LatinIME");
        final String[][] layouts = {{"de", "das wetter ist"}, {"pt_BR", "hoje faz muito"}, {"cs", "dnes je venku"},
            {"it", "the weather is"}, {"el", null}, {"hi", null}, {"eo", null}};
        for (String[] l : layouts) {
            final Subtype layout = SubtypeLocaleUtils.getSubtypes(l[0], mIme.getResources()).get(0);
            RichInputMethodManager.getInstance().addSubtype(layout);
            RichInputMethodManager.getInstance().setCurrentSubtype(layout);
            ShadowAlertDialog.reset();
            final TouchTestActivity screen = Robolectric.buildActivity(TouchTestActivity.class).setup().get();
            waitFor(screen, "Start").performClick();
            ShadowLooper.idleMainLooper();
            if (l[1] != null) {
                waitFor(screen, l[1]);
                assertNull(l[0], ShadowAlertDialog.getLatestDialog());
            } else {
                final AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
                assertEquals("Languages", dialog.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                ShadowLooper.idleMainLooper();
                final Intent opened = Shadow.<ShadowApplication>extract(mApp).getNextStartedActivity();
                assertEquals(SettingsActivity.class.getName(), opened.getComponent().getClassName());
            }
            screen.finish();
        }
    }

    /** The results can be written in every language the app speaks. */
    @Test
    public void resultsInAllLanguages() {
        final Set<String> all = new HashSet<>();
        for (String lang : new String[] {"en", "cs", "de", "es", "fr", "hi", "ja", "ko", "pl", "pt-BR", "pt-PT", "uk",
            "zh-CN", "zh-TW"}) {
            final Configuration c = new Configuration(mApp.getResources().getConfiguration());
            c.setLocale(Locale.forLanguageTag(lang));
            final Resources r = mApp.createConfigurationContext(c).getResources();
            final String result = r.getString(R.string.klawo_touch_test_result, r.getString(R.string.klawo_touch_test_battery),
                    101, 102, 103, 104, 105, 106, 107, 108, 109, 110, 111, 112, 13.4f, 14.4f, 115, 116, 117);
            for (int i = 101; i <= 117; i++) {
                if (i != 113 && i != 114) assertTrue(lang + " " + i, result.contains(String.valueOf(i)));
            }
            assertTrue(lang, r.getString(R.string.klawo_touch_test_shift, 6f, -8f).contains("+6"));
            all.add(result.replaceAll("[0-9.,]", ""));
        }
        assertEquals(14, all.size());
    }

    private static View find(final View v, final String text) {
        if (v instanceof TextView && ((TextView) v).getText().toString().startsWith(text)) return v;
        if (!(v instanceof ViewGroup)) return null;
        for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            final View found = find(((ViewGroup) v).getChildAt(i), text);
            if (found != null) return found;
        }
        return null;
    }

    private static View waitFor(final TouchTestActivity screen, final String text) throws InterruptedException {
        for (int i = 0; i < 500; i++) {
            ShadowLooper.idleMainLooper();
            final View v = find(screen.getWindow().getDecorView(), text);
            if (v != null && v.isEnabled()) return v;
            Thread.sleep(20);
        }
        throw new AssertionError("Never saw " + text);
    }

    @Test
    public void touchTestScreen() throws Exception {
        final TouchTestActivity screen = Robolectric.buildActivity(TouchTestActivity.class).setup().get();
        waitFor(screen, "Right now: on battery");
        // with another keyboard it says so, and offers to switch
        Secure.putString(mApp.getContentResolver(), Secure.DEFAULT_INPUT_METHOD, "com.other/.Keyboard");
        waitFor(screen, "Start").performClick();
        ShadowLooper.idleMainLooper();
        final AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertEquals("Choose Klawo Keyboard", dialog.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
        dialog.dismiss();

        Secure.putString(mApp.getContentResolver(), Secure.DEFAULT_INPUT_METHOD, mApp.getPackageName() + "/x.LatinIME");
        power(BatteryManager.BATTERY_PLUGGED_WIRELESS);
        waitFor(screen, "Right now: on a wireless charger");
        waitFor(screen, "Start").performClick();
        for (int i = 0; i < SENTENCES.length; i++) {
            waitFor(screen, "Sentence " + (i + 1) + " of 6");
            assertTrue(find(screen.getWindow().getDecorView(), SENTENCES[i]) != null);
            touch(screen(SENTENCES[i], i, 4, 0.05, 0.05, 0.05));
            waitFor(screen, "Next").performClick();
        }
        final String result = ((TextView) waitFor(screen, "— on a wireless charger, 167 letters")).getText().toString();
        final String[] mistakes = result.split("\n")[1].replaceAll("[^0-9 ]", "").trim().split(" +");
        assertTrue(result, Integer.parseInt(mistakes[1]) < Integer.parseInt(mistakes[0]) / 3);

        assertTrue(result, result.contains("The keyboard knows that now"));
        final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(mApp);
        assertFalse(Aim.read(prefs.getString("pref_aim_wireless", null)).isEmpty());

        // nothing is written down any more
        assertNull(ReflectionHelpers.getStaticField(TouchLog.class, "sLog"));
        waitFor(screen, "Delete the results").performClick();
        waitFor(screen, "Start");
        assertNull(find(screen.getWindow().getDecorView(), "— "));
        assertFalse(prefs.contains("pref_aim_wireless"));
    }
}
