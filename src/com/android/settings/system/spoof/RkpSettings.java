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

import android.app.ActivityManager;
import android.app.settings.SettingsEnums;
import android.os.Bundle;
import android.os.RemoteException;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.preference.Preference;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;

@SearchIndexable
public class RkpSettings extends DashboardFragment {
    private static final String TAG = "RkpSettings";

    private static final String KEY_STATUS = "rkp_status";
    private static final String KEY_ENABLED = "rkp_enabled";
    private static final String KEY_PROVISION = "rkp_provision";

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
        return R.xml.rkp_settings;
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        super.onCreatePreferences(savedInstanceState, rootKey);
        SwitchPreferenceCompat enabled = findPreference(KEY_ENABLED);
        if (enabled != null) {
            enabled.setOnPreferenceChangeListener((p, value) -> {
                boolean on = Boolean.TRUE.equals(value);
                try {
                    ActivityManager.getService().setDuckRkpEnabled(on);
                    refresh();
                    return true;
                } catch (RemoteException | RuntimeException e) {
                    toast(e.getMessage());
                    return false;
                }
            });
        }
        Preference provision = findPreference(KEY_PROVISION);
        if (provision != null) {
            provision.setOnPreferenceClickListener(p -> {
                try {
                    ActivityManager.getService().provisionDuckRkp();
                    refresh();
                } catch (RemoteException | RuntimeException e) {
                    toast(e.getMessage());
                }
                return true;
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        if (!isAdded()) return;
        Bundle state = null;
        try {
            state = ActivityManager.getService().getDuckRkpState();
        } catch (RemoteException | RuntimeException e) {
            toast(e.getMessage());
        }
        boolean available = state != null && state.getBoolean("available", false);
        boolean enabled = available && state.getBoolean("enabled", false);
        boolean imported = available && state.getBoolean("imported", false);
        boolean busy = available && state.getBoolean("busy", false);
        boolean active = available && state.getBoolean("active", false);
        String error = state != null ? state.getString("error", "") : "";
        long retryAfter = state != null ? state.getLong("retry_after_ms", 0L) : 0L;
        String stage = state != null ? state.getString("stage", "") : "";

        Preference status = findPreference(KEY_STATUS);
        if (status != null) {
            status.setSummary(buildStatus(available, enabled, imported, busy, active,
                    error, retryAfter, stage));
        }
        SwitchPreferenceCompat toggle = findPreference(KEY_ENABLED);
        if (toggle != null) {
            toggle.setChecked(enabled);
            toggle.setEnabled(available && !imported);
        }
        Preference provision = findPreference(KEY_PROVISION);
        if (provision != null) {
            provision.setEnabled(available && enabled && !imported && !busy && retryAfter == 0L);
        }
    }

    private String buildStatus(boolean available, boolean enabled, boolean imported,
            boolean busy, boolean active, String error, long retryAfter, String stage) {
        if (!available) {
            return getString(R.string.rkp_unavailable);
        }
        if (imported) {
            return getString(R.string.rkp_imported);
        }
        if (busy) {
            return getString(R.string.rkp_busy);
        }
        if (!TextUtils.isEmpty(error)) {
            return getString(R.string.rkp_error, error);
        }
        if (!enabled) {
            return getString(R.string.rkp_disabled);
        }
        if (retryAfter > 0) {
            return getString(R.string.rkp_retry_in, (retryAfter + 999) / 1000);
        }
        if (active) {
            return getString(R.string.rkp_active);
        }
        if (!TextUtils.isEmpty(stage) && !"idle".equals(stage)) {
            return getString(R.string.rkp_stage, stage);
        }
        return getString(R.string.rkp_idle);
    }

    private void toast(String message) {
        if (!isAdded() || TextUtils.isEmpty(message)) return;
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
    }

    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.rkp_settings);
}
