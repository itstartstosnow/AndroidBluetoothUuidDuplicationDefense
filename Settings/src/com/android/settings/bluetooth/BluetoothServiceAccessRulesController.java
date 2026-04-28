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

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelUuid;
import android.text.BidiFormatter;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.VisibleForTesting;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settingslib.core.lifecycle.LifecycleObserver;
import com.android.settingslib.core.lifecycle.events.OnStart;
import com.android.settingslib.utils.ThreadUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.List;

/** Populates the list of persisted Bluetooth service access rules. */
public class BluetoothServiceAccessRulesController extends BasePreferenceController
        implements LifecycleObserver, OnStart {

    private static final String TAG = "BtAppChoiceCtrl";
    private static final Uri APP_CHOICES_URI =
            Uri.parse("content://com.android.bluetooth.gatt.appchoices/choices");
    private static final String COLUMN_DEVICE_ADDRESS = "device_address";
    private static final String COLUMN_SERVICE_UUID = "service_uuid";
    private static final String COLUMN_PACKAGE_NAME = "package_name";
    private static final String COLUMN_SIGNATURE_HASH = "signature_hash";

    private final BluetoothAdapter mBluetoothAdapter;
    private final PackageManager mPackageManager;
    private BluetoothServiceAccessRulesFragment mHost;
    private PreferenceCategory mRulesCategory;
    private Preference mEmptyPreference;

    public BluetoothServiceAccessRulesController(Context context, String preferenceKey) {
        super(context, preferenceKey);
        mBluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        mPackageManager = context.getPackageManager();
    }

    BluetoothServiceAccessRulesController setHost(BluetoothServiceAccessRulesFragment host) {
        mHost = host;
        if (host != null) {
            host.getSettingsLifecycle().addObserver(this);
        }
        return this;
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        mRulesCategory = screen.findPreference(getPreferenceKey());
    }

    @Override
    public int getAvailabilityStatus() {
        return mBluetoothAdapter == null ? UNSUPPORTED_ON_DEVICE : AVAILABLE;
    }

    @Override
    public void onStart() {
        refreshRules();
    }

    void refreshRules() {
        if (mRulesCategory == null) {
            return;
        }
        ThreadUtils.postOnBackgroundThread(
                () -> {
                    List<RuleEntry> choices = queryChoices();
                    ThreadUtils.postOnMainThread(() -> updatePreferences(choices));
                });
    }

    boolean removeRule(RuleEntry choice) {
        if (choice == null) {
            return false;
        }
        Uri deleteUri =
                APP_CHOICES_URI
                        .buildUpon()
                        .appendPath(Uri.encode(choice.deviceAddress))
                        .appendPath(choice.serviceUuid.toString().toLowerCase(Locale.ROOT))
                        .build();
        ContentResolver resolver = mContext.getContentResolver();
        return resolver.delete(deleteUri, null, null) > 0;
    }

    private List<RuleEntry> queryChoices() {
        if (mBluetoothAdapter == null) {
            return Collections.emptyList();
        }
        ContentResolver resolver = mContext.getContentResolver();
        try (Cursor cursor = resolver.query(APP_CHOICES_URI, null, null, null, null)) {
            if (cursor == null) {
                return Collections.emptyList();
            }
            List<RuleEntry> entries = new ArrayList<>();
            int addrIdx = cursor.getColumnIndex(COLUMN_DEVICE_ADDRESS);
            int uuidIdx = cursor.getColumnIndex(COLUMN_SERVICE_UUID);
            int pkgIdx = cursor.getColumnIndex(COLUMN_PACKAGE_NAME);
            int sigIdx = cursor.getColumnIndex(COLUMN_SIGNATURE_HASH);
            if (addrIdx < 0 || uuidIdx < 0 || pkgIdx < 0 || sigIdx < 0) {
                return Collections.emptyList();
            }
            while (cursor.moveToNext()) {
                String address = cursor.getString(addrIdx);
                String uuidString = cursor.getString(uuidIdx);
                String packageName = cursor.getString(pkgIdx);
                String signature = cursor.getString(sigIdx);
                if (TextUtils.isEmpty(address)
                        || TextUtils.isEmpty(uuidString)
                        || TextUtils.isEmpty(packageName)
                        || TextUtils.isEmpty(signature)) {
                    continue;
                }
                ParcelUuid uuid;
                try {
                    uuid = ParcelUuid.fromString(uuidString);
                } catch (IllegalArgumentException e) {
                    Log.w(TAG, "Invalid service UUID " + uuidString, e);
                    continue;
                }
                entries.add(new RuleEntry(address, uuid, packageName, signature));
            }
            return entries;
        }
    }

    private void updatePreferences(List<RuleEntry> choices) {
        if (mRulesCategory == null) {
            return;
        }
        mRulesCategory.removeAll();
        if (choices == null || choices.isEmpty()) {
            ensureEmptyPreference();
            mRulesCategory.addPreference(mEmptyPreference);
            return;
        }
        for (RuleEntry choice : choices) {
            Preference pref = new Preference(mRulesCategory.getContext());
            pref.setKey(buildPreferenceKey(choice));
            pref.setTitle(buildTitle(choice));
            pref.setSummary(buildSummary(choice));
            pref.setOnPreferenceClickListener(
                    p -> {
                        if (mHost != null) {
                            mHost.showRemoveRuleDialog(choice);
                            return true;
                        }
                        return false;
                    });
            mRulesCategory.addPreference(pref);
        }
    }

    private void ensureEmptyPreference() {
        if (mEmptyPreference != null) {
            return;
        }
        mEmptyPreference = new Preference(mRulesCategory.getContext());
        mEmptyPreference.setSelectable(false);
        mEmptyPreference.setSummary(R.string.bluetooth_service_access_rules_empty);
    }

    private CharSequence buildTitle(RuleEntry choice) {
        String deviceLabel = getDeviceLabel(choice.deviceAddress);
        return BidiFormatter.getInstance()
                .unicodeWrap(deviceLabel)
                + " • "
                + choice.serviceUuid;
    }

    private CharSequence buildSummary(RuleEntry choice) {
        CharSequence appLabel = getAppLabel(choice.packageName);
        String appLine =
                mContext.getString(
                        R.string.bluetooth_service_access_rule_app_line,
                        appLabel,
                        choice.packageName);
        String signatureLine =
                mContext.getString(
                        R.string.bluetooth_service_access_rule_signature_line,
                        formatSignature(choice.signatureHash));
        return appLine + "\n" + signatureLine;
    }

    private CharSequence getAppLabel(String packageName) {
        if (TextUtils.isEmpty(packageName)) {
            return packageName;
        }
        try {
            ApplicationInfo info = mPackageManager.getApplicationInfo(packageName, 0);
            CharSequence label = mPackageManager.getApplicationLabel(info);
            if (!TextUtils.isEmpty(label)) {
                return label;
            }
        } catch (NameNotFoundException e) {
            Log.w(TAG, "Missing app label for " + packageName, e);
        }
        return packageName;
    }

    private String getDeviceLabel(String address) {
        if (TextUtils.isEmpty(address)) {
            return mContext.getString(R.string.bluetooth_unknown_name);
        }
        if (mBluetoothAdapter != null && BluetoothAdapter.checkBluetoothAddress(address)) {
            try {
                BluetoothDevice device = mBluetoothAdapter.getRemoteDevice(address);
                if (device != null) {
                    String alias = device.getAlias();
                    if (!TextUtils.isEmpty(alias)) {
                        return alias;
                    }
                }
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "Invalid Bluetooth address " + address, e);
            }
        }
        return address;
    }

    private static String buildPreferenceKey(RuleEntry choice) {
        return "bluetooth_service_app_choice_"
                + choice.deviceAddress
                + "_"
                + choice.serviceUuid;
    }

    private static String formatSignature(String signature) {
        if (TextUtils.isEmpty(signature) || signature.length() <= 16) {
            return signature;
        }
        return signature.substring(0, 16) + "\u2026";
    }

    @VisibleForTesting
    static final class RuleEntry {
        final String deviceAddress;
        final ParcelUuid serviceUuid;
        final String packageName;
        final String signatureHash;

        RuleEntry(
                String deviceAddress,
                ParcelUuid serviceUuid,
                String packageName,
                String signatureHash) {
            this.deviceAddress = deviceAddress;
            this.serviceUuid = serviceUuid;
            this.packageName = packageName;
            this.signatureHash = signatureHash;
        }
    }
}
