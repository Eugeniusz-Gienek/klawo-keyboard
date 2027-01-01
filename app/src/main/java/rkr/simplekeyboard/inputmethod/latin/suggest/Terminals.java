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

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Apps with a terminal. Only their terminal counts, not the other fields in them. */
final class Terminals {
    private static final Set<String> APPS = new HashSet<>(Arrays.asList(
            "io.github.eugeniusz_gienek.smoothiessh",
            "com.sonelli.juicessh",
            "org.connectbot", "org.woltage.irssiconnectbot", "com.pslib.connectbot",
            "com.termux", "com.termux.nix",
            "com.server.auditor.ssh.client", // Termius
            "jackpal.androidterm",
            "tech.ula", // UserLAnd
            "com.android.virtualization.terminal"));

    private Terminals() {
    }

    static boolean isOne(final String app) {
        // .debug: a test version of it
        return APPS.contains(app.endsWith(".debug") ? app.substring(0, app.length() - 6) : app);
    }
}
