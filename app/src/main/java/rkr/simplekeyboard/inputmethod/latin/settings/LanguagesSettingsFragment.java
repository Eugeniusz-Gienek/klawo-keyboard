/*
 * Copyright (C) 2014 The Android Open Source Project
 * Copyright (C) 2021 wittmane
 * Copyright (C) 2021 Raimondas Rimkus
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

package rkr.simplekeyboard.inputmethod.latin.settings;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceGroup;
import android.text.format.Formatter;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Switch;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.MenuItemIconColorCompat;
import rkr.simplekeyboard.inputmethod.latin.Subtype;
import rkr.simplekeyboard.inputmethod.latin.RichInputMethodManager;
import rkr.simplekeyboard.inputmethod.latin.common.LocaleUtils;
import rkr.simplekeyboard.inputmethod.latin.suggest.LanguageFile;
import rkr.simplekeyboard.inputmethod.latin.suggest.LanguageFiles;
import rkr.simplekeyboard.inputmethod.latin.suggest.Languages;
import rkr.simplekeyboard.inputmethod.latin.utils.LocaleResourceUtils;
import rkr.simplekeyboard.inputmethod.latin.utils.SubtypeLocaleUtils;

import static rkr.simplekeyboard.inputmethod.latin.settings.SingleLanguageSettingsFragment.LOCALE_BUNDLE_KEY;

/**
 * "Languages" settings sub screen.
 */
public final class LanguagesSettingsFragment extends PreferenceFragment {
    private static final String TAG = LanguagesSettingsFragment.class.getSimpleName();

    private static final boolean DEBUG_SUBTYPE_ID = false;

    private RichInputMethodManager mRichImm;
    private CharSequence[] mUsedLocaleNames;
    private String[] mUsedLocaleValues;
    private CharSequence[] mUnusedLocaleNames;
    private String[] mUnusedLocaleValues;
    private AlertDialog mAlertDialog;
    private View mView;

    @Override
    public void onCreate(final Bundle icicle) {
        super.onCreate(icicle);
        RichInputMethodManager.init(getActivity());
        mRichImm = RichInputMethodManager.getInstance();

        addPreferencesFromResource(R.xml.empty_settings);

        setHasOptionsMenu(true);
    }

    @Override
    public View onCreateView(final LayoutInflater inflater, final ViewGroup container,
                             final Bundle savedInstanceState) {
        mView = super.onCreateView(inflater, container, savedInstanceState);
        return mView;
    }

    @Override
    public void onStart() {
        super.onStart();
        buildContent();
    }

    @Override
    public void onCreateOptionsMenu(final Menu menu, final MenuInflater inflater) {
        inflater.inflate(R.menu.remove_language, menu);
        inflater.inflate(R.menu.add_language, menu);

        MenuItem addLanguageMenuItem = menu.findItem(R.id.action_add_language);
        MenuItemIconColorCompat.matchMenuIconColor(mView, addLanguageMenuItem,
                getActivity().getActionBar());
        MenuItem removeLanguageMenuItem = menu.findItem(R.id.action_remove_language);
        MenuItemIconColorCompat.matchMenuIconColor(mView, removeLanguageMenuItem,
                getActivity().getActionBar());
    }

    @Override
    public boolean onOptionsItemSelected(final MenuItem item) {
        final int itemId = item.getItemId();
        if (itemId == R.id.action_add_language) {
            showAddLanguagePopup();
        } else if (itemId == R.id.action_remove_language) {
            showRemoveLanguagePopup();
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onPrepareOptionsMenu (Menu menu) {
        if (mUsedLocaleNames != null) {
            menu.findItem(R.id.action_remove_language).setVisible(mUsedLocaleNames.length > 1);
        }
    }

    /**
     * Build the preferences and them to this settings screen.
     */
    private void buildContent() {
        final Context context = getActivity();
        final PreferenceGroup group = getPreferenceScreen();
        group.removeAll();
        showLeftovers();

        final PreferenceCategory languageCategory = new PreferenceCategory(context);
        languageCategory.setTitle(R.string.select_language);
        group.addPreference(languageCategory);

        final Comparator<Locale> comparator = new LocaleUtils.LocaleComparator();
        final Set<Subtype> enabledSubtypes = mRichImm.getSubtypesWithPaused();
        final SortedSet<Locale> usedLocales = getUsedLocales(enabledSubtypes, comparator);
        final SortedSet<Locale> unusedLocales = getUnusedLocales(usedLocales, comparator);

        buildLanguagePreferences(usedLocales, group, context);
        setLocaleEntries(usedLocales, unusedLocales);
    }

    /**
     * Get all of the unique languages from the subtypes that have been enabled.
     * @param subtypes the list of subtypes for this IME that have been enabled.
     * @param comparator the comparator to sort the languages.
     * @return a set of locales for the used languages sorted using the specified comparator.
     */
    private SortedSet<Locale> getUsedLocales(final Set<Subtype> subtypes,
                                             final Comparator<Locale> comparator) {
        final SortedSet<Locale> locales = new TreeSet<>(comparator);

        for (final Subtype subtype : subtypes) {
            if (DEBUG_SUBTYPE_ID) {
                Log.d(TAG, String.format("Enabled subtype: %-6s 0x%08x %11d %s",
                        subtype.getLocale(), subtype.hashCode(), subtype.hashCode(),
                        subtype.getName()));
            }
            locales.add(subtype.getLocaleObject());
        }

        return locales;
    }

    /**
     * Get the list of languages supported by this IME that aren't included in
     * {@link #getUsedLocales}.
     * @param usedLocales the used locales.
     * @param comparator the comparator to sort the languages.
     * @return a set of locales for the unused languages sorted using the specified comparator.
     */
    private SortedSet<Locale> getUnusedLocales(final Set<Locale> usedLocales,
                                               final Comparator<Locale> comparator) {
        final SortedSet<Locale> locales = new TreeSet<>(comparator);
        for (String localeString : SubtypeLocaleUtils.getSupportedLocales()) {
            final Locale locale = LocaleUtils.constructLocaleFromString(localeString);
            if (usedLocales.contains(locale)) {
                continue;
            }
            locales.add(locale);
        }
        return locales;
    }

    /**
     * Create a language preference for each of the specified locales in the preference group. These
     * preferences will be added to the group in the order of the locales that are passed in.
     * @param locales the locales to add preferences for.
     * @param group the preference group to add preferences to.
     * @param context the context for this application.
     */
    private void buildLanguagePreferences(final SortedSet<Locale> locales,
                                          final PreferenceGroup group, final Context context) {
        for (final Locale locale : locales) {
            final String localeString = LocaleUtils.getLocaleString(locale);
            final SingleLanguagePreference pref =
                    new SingleLanguagePreference(context, localeString, mRichImm, this::showAddLanguagePopup);
            group.addPreference(pref);
        }
    }

    /**
     * Set the lists of used languages that can be removed and unused languages that can be added.
     * @param usedLocales the enabled locales for this IME.
     * @param unusedLocales the unused locales that are supported in this IME.
     */
    private void setLocaleEntries(final SortedSet<Locale> usedLocales,
                                  final SortedSet<Locale> unusedLocales) {
        mUsedLocaleNames = new CharSequence[usedLocales.size()];
        mUsedLocaleValues = new String[usedLocales.size()];
        int i = 0;
        for (Locale locale : usedLocales) {
            final String localeString = LocaleUtils.getLocaleString(locale);
            mUsedLocaleValues[i] = localeString;
            mUsedLocaleNames[i] =
                    LocaleResourceUtils.getLocaleDisplayNameInSystemLocale(localeString);
            i++;
        }

        mUnusedLocaleNames = new CharSequence[unusedLocales.size()];
        mUnusedLocaleValues = new String[unusedLocales.size()];
        i = 0;
        for (Locale locale : unusedLocales) {
            final String localeString = LocaleUtils.getLocaleString(locale);
            mUnusedLocaleValues[i] = localeString;
            mUnusedLocaleNames[i] =
                    LocaleResourceUtils.getLocaleDisplayNameInSystemLocale(localeString);
            i++;
        }
    }

    /**
     * Show the popup to add a new language.
     */
    private void showAddLanguagePopup() {
        showMultiChoiceDialog(mUnusedLocaleNames, R.string.add_language, R.string.add, true,
                new OnMultiChoiceDialogAcceptListener() {
                    @Override
                    public void onClick(boolean[] checkedItems) {
                        // enable the default layout for all of the checked languages
                        for (int i = 0; i < checkedItems.length; i++) {
                            if (!checkedItems[i]) {
                                continue;
                            }
                            final Subtype subtype = SubtypeLocaleUtils.getDefaultSubtype(
                                    mUnusedLocaleValues[i],
                                    LanguagesSettingsFragment.this.getResources());
                            mRichImm.addSubtype(subtype);
                        }

                        // refresh the list of enabled languages
                        getActivity().invalidateOptionsMenu();
                        buildContent();
                    }
                });
    }

    /**
     * Show the popup to remove an existing language.
     */
    private void showRemoveLanguagePopup() {
        showMultiChoiceDialog(mUsedLocaleNames, R.string.remove_language, R.string.remove, false,
                new OnMultiChoiceDialogAcceptListener() {
                    @Override
                    public void onClick(boolean[] checkedItems) {
                        final List<String> removed = new ArrayList<>();
                        final List<String> stay = new ArrayList<>();
                        for (int i = 0; i < checkedItems.length; i++) {
                            (checkedItems[i] ? removed : stay).add(mUsedLocaleValues[i]);
                        }
                        warnAboutFiles(removed, stay);
                    }
                });
    }

    /**
     * A removed language takes its file for smarter suggestions with it, so nothing is left behind that
     * you'd forget about. As that means another download later, you have to agree first.
     */
    private void warnAboutFiles(final List<String> removed, final List<String> stay) {
        final Context context = getActivity();
        final Set<String> needed = new HashSet<>();
        for (final String locale : stay) needed.add(Languages.of(locale));
        final Set<String> files = new HashSet<>();
        final StringBuilder names = new StringBuilder();
        long size = 0;
        for (final String locale : removed) {
            final String lang = Languages.of(locale);
            final LanguageFile file = lang == null ? null : LanguageFiles.installed(context, lang);
            // Spanish and Spanish (US) share theirs
            if (file == null || needed.contains(lang) || !files.add(lang)) continue;
            names.append(names.length() > 0 ? ", " : "")
                    .append(LocaleResourceUtils.getLocaleDisplayNameInSystemLocale(locale));
            size += file.size;
        }
        if (files.isEmpty()) {
            removeLanguages(removed, stay, files);
            return;
        }
        mAlertDialog = new AlertDialog.Builder(context)
                .setTitle(R.string.remove_language)
                .setMessage(getString(R.string.klawo_smart_goes_too, names, Formatter.formatShortFileSize(context, size)))
                .setPositiveButton(R.string.klawo_remove, (d, which) -> removeLanguages(removed, stay, files))
                .setNeutralButton(R.string.klawo_turn_off, (d, which) -> {
                    keepOneOn(stay);
                    for (final String locale : removed) mRichImm.setPaused(locale, true);
                    buildContent();
                })
                .setNegativeButton(R.string.klawo_cancel, null)
                .show();
    }

    private void removeLanguages(final List<String> removed, final List<String> stay, final Set<String> files) {
        keepOneOn(stay);
        for (final Subtype subtype : mRichImm.getSubtypesWithPaused()) {
            if (removed.contains(subtype.getLocale())) mRichImm.removeSubtype(subtype);
        }
        for (final String lang : files) LanguageFiles.remove(getActivity(), lang);

        // refresh the list of enabled languages
        getActivity().invalidateOptionsMenu();
        buildContent();
    }

    /** There has to be something to type in, so one of these comes on if all of them are off. */
    private void keepOneOn(final List<String> locales) {
        for (final String locale : locales) {
            if (!mRichImm.isPaused(locale)) return;
        }
        mRichImm.setPaused(locales.get(0), false);
    }

    /**
     * A file without its language (after importing settings, for example) would take up space without
     * anybody knowing. So its language is on the list, turned off.
     */
    private void showLeftovers() {
        for (final String lang : LanguageFiles.offered(getActivity())) {
            if (LanguageFiles.installed(getActivity(), lang) == null || LanguageFiles.isOnKeyboard(lang)) continue;
            final String locale = LanguageFiles.locales(lang).get(0);
            mRichImm.addSubtype(SubtypeLocaleUtils.getDefaultSubtype(locale, getResources()));
            mRichImm.setPaused(locale, true);
        }
    }

    /**
     * Show a multi-select popup.
     * @param names the list of the choice display names.
     * @param titleRes the title of the dialog.
     * @param positiveButtonRes the text for the positive button.
     * @param allowAllChecked whether the positive button should be enabled when all items are
     *                       checked.
     * @param listener the listener for when the user clicks the positive button.
     */
    private void showMultiChoiceDialog(final CharSequence[] names, final int titleRes,
                                       final int positiveButtonRes, final boolean allowAllChecked,
                                       final OnMultiChoiceDialogAcceptListener listener) {
        final boolean[] checkedItems = new boolean[names.length];
        mAlertDialog = new AlertDialog.Builder(getActivity())
                .setTitle(titleRes)
                .setMultiChoiceItems(names, checkedItems,
                        new DialogInterface.OnMultiChoiceClickListener() {
                            @Override
                            public void onClick(final DialogInterface dialogInterface,
                                                final int which, final boolean isChecked) {
                                // make sure the positive button is only enabled when at least one
                                // item is checked and when not all of the items are checked (unless
                                // allowAllChecked is true)
                                boolean hasCheckedItem = false;
                                boolean hasUncheckedItem = false;
                                for (final boolean itemChecked : checkedItems) {
                                    if (itemChecked) {
                                        hasCheckedItem = true;
                                        if (allowAllChecked) {
                                            break;
                                        }
                                    } else {
                                        hasUncheckedItem = true;
                                    }
                                    if (hasCheckedItem && hasUncheckedItem) {
                                        break;
                                    }
                                }
                                mAlertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(
                                        hasCheckedItem && (hasUncheckedItem || allowAllChecked));
                            }
                        })
                .setPositiveButton(positiveButtonRes, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(final DialogInterface dialog, final int which) {
                        listener.onClick(checkedItems);
                    }
                })
                .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(final DialogInterface dialog, final int which) {
                    }
                })
                .create();
        mAlertDialog.show();
        // disable the positive button since nothing is checked by default
        mAlertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
    }

    /**
     * Interface used to add some code to run when the positive button on a multi-select dialog is
     * clicked.
     */
    private interface OnMultiChoiceDialogAcceptListener {
        /**
         * Handler triggered when the positive button of the dialog is clicked.
         * @param checkedItems a list of whether each item in the dialog was checked.
         */
        void onClick(final boolean[] checkedItems);
    }

    /**
     * Preference to link to a language specific settings screen, with a switch to turn the language off
     * for a while.
     */
    private static class SingleLanguagePreference extends Preference {
        private final String mLocale;
        private final RichInputMethodManager mRichImm;
        private final Runnable mAddLanguage;
        private Bundle mExtras;

        /**
         * Create a new preference for a language.
         * @param context the context for this application.
         * @param localeString a string specification of a locale, in a format of "ll_cc_variant",
         *                     where "ll" is a language code, "cc" is a country code.
         */
        public SingleLanguagePreference(final Context context, final String localeString,
                                        final RichInputMethodManager richImm, final Runnable addLanguage) {
            super(context);
            mLocale = localeString;
            mRichImm = richImm;
            mAddLanguage = addLanguage;
            setWidgetLayoutResource(R.layout.klawo_language_switch);

            setTitle(LocaleResourceUtils.getLocaleDisplayNameInSystemLocale(localeString));
            setFragment(SingleLanguageSettingsFragment.class.getName());
            showSummary();
        }

        private void showSummary() {
            final Context context = getContext();
            final String lang = Languages.of(mLocale);
            if (mRichImm.isPaused(mLocale)) {
                setSummary(R.string.klawo_language_off);
            } else if (lang != null && LanguageFiles.hasContext(context, lang) && !LanguageFiles.isOn(context, lang)) {
                setSummary(R.string.klawo_smart_is_off);
            } else if (lang != null && LanguageFiles.canGet(context, lang)) {
                setSummary(R.string.klawo_smart_available);
            } else {
                setSummary(null);
            }
        }

        @Override
        protected void onBindView(final View view) {
            super.onBindView(view);
            final Switch onOff = view.findViewById(R.id.klawo_language_on);
            onOff.setOnCheckedChangeListener(null); // views are used again for other languages
            onOff.setChecked(!mRichImm.isPaused(mLocale));
            onOff.setContentDescription(getTitle());
            onOff.setOnCheckedChangeListener((v, on) -> {
                if (mRichImm.setPaused(mLocale, !on)) {
                    showSummary();
                    return;
                }
                notifyChanged(); // back to on
                new AlertDialog.Builder(getContext())
                        .setMessage(R.string.klawo_last_language)
                        .setPositiveButton(R.string.add_language, (d, which) -> mAddLanguage.run())
                        .setNegativeButton(R.string.klawo_cancel, null)
                        .show();
            });
        }

        @Override
        public Bundle getExtras() {
            if (mExtras == null) {
                mExtras = new Bundle();
                mExtras.putString(LOCALE_BUNDLE_KEY, mLocale);
            }
            return mExtras;
        }

        @Override
        public Bundle peekExtras() {
            return mExtras;
        }
    }
}
