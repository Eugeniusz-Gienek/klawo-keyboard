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
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import rkr.simplekeyboard.inputmethod.latin.utils.ApplicationUtils;

/**
 * Keeps the last crash's stack trace on the phone (never sent anywhere), so it can be shown
 * and copied the next time the app icon is tapped. Stored in device-protected storage so it
 * also works for crashes before the phone is unlocked.
 */
public final class CrashLog {
    private static final String FILE = "last_crash.txt";

    private CrashLog() {
    }

    private static File file(final Context context) {
        return new File(context.createDeviceProtectedStorageContext().getFilesDir(), FILE);
    }

    public static void install(final Context context) {
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                final StringWriter sw = new StringWriter();
                final PrintWriter pw = new PrintWriter(sw);
                pw.println(new Date() + "  version " + ApplicationUtils.getVersionName(app)
                        + "  Android " + Build.VERSION.RELEASE + "  " + Build.MODEL);
                pw.println("thread: " + thread.getName());
                error.printStackTrace(pw);
                pw.flush();
                try (FileOutputStream out = new FileOutputStream(file(app))) {
                    out.write(sw.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
                // never make a crash worse
            }
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }

    /** The saved crash report, or null. */
    public static String read(final Context context) {
        final File f = file(context);
        if (!f.exists()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            final byte[] data = new byte[(int) Math.min(f.length(), 64 * 1024)];
            int n = 0;
            while (n < data.length) {
                final int r = in.read(data, n, data.length - n);
                if (r < 0) break;
                n += r;
            }
            return new String(data, 0, n, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    public static void clear(final Context context) {
        //noinspection ResultOfMethodCallIgnored
        file(context).delete();
    }
}
