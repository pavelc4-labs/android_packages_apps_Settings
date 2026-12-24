/*
 * Copyright (C) 2026 The PixelOS Project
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

package com.android.settings.system.spoof;

import android.app.settings.SettingsEnums;
import android.content.ContentResolver;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;

@SearchIndexable
public class GamePropsSettings extends DashboardFragment {
    private static final String TAG = "GamePropsSettings";
    private static final String KEY_GAMES = "gp_games";
    private static final int MAX_IMPORT_BYTES = 256 * 1024;

    private final ActivityResultLauncher<String[]> mImport =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onImport);

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.SETTINGS_SYSTEM_CATEGORY;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.gameprops_settings;
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        super.onCreatePreferences(savedInstanceState, rootKey);
        SwitchPreferenceCompat enabled = findPreference("gp_enabled");
        if (enabled != null) {
            enabled.setOnPreferenceChangeListener((p, value) -> {
                try {
                    JSONObject config = readConfig();
                    config.put("enabled", Boolean.TRUE.equals(value));
                    writeConfig(config);
                    SpoofStore.stopGms(requireContext());
                } catch (JSONException e) {
                    toast(getString(R.string.gp_save_failed, e.getMessage()));
                    return false;
                }
                return true;
            });
        }
        Preference importPref = findPreference("gp_import");
        if (importPref != null) {
            importPref.setOnPreferenceClickListener(p -> {
                mImport.launch(new String[] {"application/*", "text/*"});
                return true;
            });
        }
        Preference delete = findPreference("gp_delete");
        if (delete != null) {
            delete.setOnPreferenceClickListener(p -> {
                SpoofStore.putString(requireContext().getContentResolver(),
                        Settings.Secure.SPOOF_GAMEPROPS_CONFIG, "");
                SpoofStore.stopGms(requireContext());
                refresh();
                return true;
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private JSONObject readConfig() {
        String raw = SpoofStore.getString(requireContext().getContentResolver(),
                Settings.Secure.SPOOF_GAMEPROPS_CONFIG);
        if (raw == null || raw.trim().isEmpty()) return new JSONObject();
        try {
            return new JSONObject(raw);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private void writeConfig(JSONObject config) throws JSONException {
        SpoofStore.putString(requireContext().getContentResolver(),
                Settings.Secure.SPOOF_GAMEPROPS_CONFIG, config.toString());
    }

    private void refresh() {
        if (!isAdded()) return;
        JSONObject config = readConfig();
        SwitchPreferenceCompat enabled = findPreference("gp_enabled");
        if (enabled != null) {
            enabled.setChecked(config.optBoolean("enabled", false));
        }
        Preference delete = findPreference("gp_delete");
        if (delete != null) {
            delete.setEnabled(config.length() > 0);
        }
        PreferenceCategory games = findPreference(KEY_GAMES);
        if (games == null) return;
        games.removeAll();
        JSONObject entries = config.optJSONObject("games");
        if (entries == null || entries.length() == 0) {
            Preference empty = new Preference(requireContext());
            empty.setTitle(R.string.gp_no_games);
            empty.setSelectable(false);
            empty.setPersistent(false);
            games.addPreference(empty);
            return;
        }
        for (java.util.Iterator<String> it = entries.keys(); it.hasNext(); ) {
            String pkg = it.next();
            JSONObject props = entries.optJSONObject(pkg);
            Preference pref = new Preference(requireContext());
            pref.setKey("gp_pkg:" + pkg);
            pref.setTitle(pkg);
            pref.setSummary(props == null ? "" : props.toString());
            pref.setSelectable(false);
            pref.setPersistent(false);
            games.addPreference(pref);
        }
    }

    private void onImport(Uri uri) {
        if (uri == null || !isAdded()) return;
        try {
            byte[] raw = SpoofStore.readUri(requireContext().getContentResolver(), uri);
            if (raw.length > MAX_IMPORT_BYTES) throw new IllegalArgumentException("file too large");
            JSONObject config = new JSONObject(new String(raw, StandardCharsets.UTF_8));
            writeConfig(config);
            SpoofStore.stopGms(requireContext());
            toast(getString(R.string.gp_imported));
            refresh();
        } catch (Exception e) {
            toast(getString(R.string.gp_save_failed, e.getMessage()));
        }
    }

    private void toast(String message) {
        if (!isAdded()) return;
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.gameprops_settings);
}
