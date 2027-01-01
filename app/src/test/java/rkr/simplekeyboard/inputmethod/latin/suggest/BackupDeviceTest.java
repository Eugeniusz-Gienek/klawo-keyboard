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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowBuild;

import java.util.Arrays;
import java.util.TreeSet;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class BackupDeviceTest {
    private final SharedPreferences mPrefs =
            PreferenceManagerCompat.getDeviceSharedPreferences(RuntimeEnvironment.getApplication());

    /** From one device to the next: what's about the screen, or the way you hit it, stays where it belongs. */
    @Test
    public void whatOnlyFitsOneDevice() throws Exception {
        final String aim = "80.0 1.5 30.0 2.5 0.5";
        mPrefs.edit().putString("pref_aim_wireless", aim).putFloat(Settings.PREF_KEYBOARD_HEIGHT, 1.25f)
                .putInt(Settings.PREF_BOTTOM_OFFSET_PORTRAIT, 12).putBoolean(Settings.PREF_SWEAR_WORDS, true)
                .putBoolean(Settings.PREF_SPLIT_SIDEWAYS, true).putFloat(Settings.PREF_SPLIT_WIDTH, 1.1f)
                .putBoolean(Settings.PREF_PRIVATE, true).commit();
        final BackupActivity phone = Robolectric.buildActivity(BackupActivity.class).setup().get();
        final Backup file = phone.collect();
        assertFalse(file.settings.containsKey(Settings.PREF_PRIVATE));

        // back on the same phone: everything
        mPrefs.edit().clear().commit();
        assertTrue(phone.apply(file, true, true, true).isEmpty());
        assertEquals(aim, mPrefs.getString("pref_aim_wireless", null));
        assertEquals(1.25f, mPrefs.getFloat(Settings.PREF_KEYBOARD_HEIGHT, 1f), 0f);
        assertEquals(12, mPrefs.getInt(Settings.PREF_BOTTOM_OFFSET_PORTRAIT, 0));
        assertTrue(mPrefs.getBoolean(Settings.PREF_SPLIT_SIDEWAYS, false));
        assertEquals(1.1f, mPrefs.getFloat(Settings.PREF_SPLIT_WIDTH, 1f), 0f);
        assertFalse(mPrefs.getBoolean(Settings.PREF_PRIVATE, false));
        for (String key : mPrefs.getAll().keySet()) assertFalse(key, key.startsWith("#"));

        // another phone: the size fits, the taps don't
        mPrefs.edit().clear().commit();
        ShadowBuild.setModel("another one");
        assertEquals(new TreeSet<>(Arrays.asList(R.string.klawo_import_left_out_touches)), phone.apply(file, true, true, true));
        assertFalse(mPrefs.contains("pref_aim_wireless"));
        assertEquals(1.25f, mPrefs.getFloat(Settings.PREF_KEYBOARD_HEIGHT, 1f), 0f);

        // a tablet: neither, and that's also what happens with a file from before
        RuntimeEnvironment.setQualifiers("sw800dp-w800dp-h1280dp");
        final BackupActivity tablet = Robolectric.buildActivity(BackupActivity.class).setup().get();
        for (boolean old : new boolean[] {false, true}) {
            if (old) {
                file.settings.remove(BackupActivity.DEVICE);
                file.settings.remove(BackupActivity.TABLET);
                file.settings.put(Settings.PREF_PRIVATE, true);
            }
            mPrefs.edit().clear().commit();
            assertEquals(new TreeSet<>(Arrays.asList(R.string.klawo_import_left_out_touches, R.string.prefs_keyboard_height_settings,
                    R.string.klawo_split, R.string.klawo_pref_split_width, R.string.prefs_bottom_offset_portrait_settings)), tablet.apply(file, true, true, true));
            assertFalse(mPrefs.contains("pref_aim_wireless"));
            assertFalse(mPrefs.contains(Settings.PREF_KEYBOARD_HEIGHT));
            assertFalse(mPrefs.contains(Settings.PREF_BOTTOM_OFFSET_PORTRAIT));
            assertFalse(mPrefs.contains(Settings.PREF_SPLIT_SIDEWAYS));
            assertFalse(mPrefs.contains(Settings.PREF_SPLIT_WIDTH));
            assertFalse(mPrefs.contains(Settings.PREF_PRIVATE));
            assertTrue(mPrefs.getBoolean(Settings.PREF_SWEAR_WORDS, false));
        }

        // and from one tablet to the same one, the size comes along again
        mPrefs.edit().putFloat(Settings.PREF_KEYBOARD_HEIGHT, 0.8f).commit();
        final Backup fromTablet = tablet.collect();
        mPrefs.edit().clear().commit();
        assertTrue(tablet.apply(fromTablet, true, true, true).isEmpty());
        assertEquals(0.8f, mPrefs.getFloat(Settings.PREF_KEYBOARD_HEIGHT, 1f), 0f);
    }
}
