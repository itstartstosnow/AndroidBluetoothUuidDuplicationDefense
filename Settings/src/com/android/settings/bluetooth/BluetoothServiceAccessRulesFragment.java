/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.settings.bluetooth;

import android.app.AlertDialog;
import android.app.settings.SettingsEnums;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.text.TextUtils;
import android.widget.Toast;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;

/**
 * Fragment that lists app rules stored by {@link com.android.bluetooth.gatt.GattService}.
 */
@SearchIndexable(forTarget = SearchIndexable.ALL & ~SearchIndexable.ARC)
public class BluetoothServiceAccessRulesFragment extends DashboardFragment {

    private static final String TAG = "BtServiceAccessRules";

    private BluetoothServiceAccessRulesController mController;

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.BLUETOOTH_FRAGMENT;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.bluetooth_service_access_settings;
    }

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);
        mController = use(BluetoothServiceAccessRulesController.class).setHost(this);
    }

    void showRemoveRuleDialog(BluetoothServiceAccessRulesController.RuleEntry choice) {
        Context context = getContext();
        if (choice == null || context == null) {
            return;
        }
        new AlertDialog.Builder(context)
                .setTitle(R.string.bluetooth_service_access_rules_remove_title)
                .setMessage(buildDialogMessage(choice))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(
                        android.R.string.ok,
                        (dialog, which) -> onRuleRemovalConfirmed(choice))
                .show();
    }

    void onRuleRemovalConfirmed(BluetoothServiceAccessRulesController.RuleEntry choice) {
        if (mController == null || choice == null) {
            return;
        }
        boolean removed = mController.removeRule(choice);
        Context context = getContext();
        if (context != null) {
            Toast.makeText(
                            context,
                            removed
                                    ? R.string.bluetooth_service_access_rules_removed_toast
                                    : R.string.bluetooth_service_access_rules_remove_error,
                            Toast.LENGTH_SHORT)
                    .show();
        }
        if (removed) {
            mController.refreshRules();
        }
    }

    CharSequence buildDialogMessage(BluetoothServiceAccessRulesController.RuleEntry choice) {
        Context context = getContext();
        if (context == null || choice == null) {
            return "";
        }
        String appLabel = getAppLabel(choice.packageName);
        String device = choice.deviceAddress;
        String uuid = choice.serviceUuid.toString();
        return getString(
                R.string.bluetooth_service_access_rules_remove_message, appLabel, uuid, device);
    }

    private String getAppLabel(String packageName) {
        Context context = getContext();
        if (context == null || TextUtils.isEmpty(packageName)) {
            return packageName;
        }
        PackageManager pm = context.getPackageManager();
        try {
            ApplicationInfo info = pm.getApplicationInfo(packageName, 0);
            CharSequence label = pm.getApplicationLabel(info);
            if (!TextUtils.isEmpty(label)) {
                return label.toString();
            }
        } catch (NameNotFoundException unused) {
            // ignore
        }
        return packageName;
    }

    /** For search. */
    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.bluetooth_service_access_settings);
}
