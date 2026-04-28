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

package com.android.bluetooth.gatt;

import android.annotation.NonNull;
import android.annotation.Nullable;
import android.annotation.RequiresPermission;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.UriMatcher;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Process;
import android.text.TextUtils;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Provides read/write access to persisted GATT app choices for trusted system components.
 */
public final class AppChoicesProvider extends ContentProvider {

    public static final String AUTHORITY = "com.android.bluetooth.gatt.appchoices";
    private static final String PATH_CHOICES = "choices";
    public static final Uri CONTENT_URI =
            Uri.parse("content://" + AUTHORITY + "/" + PATH_CHOICES);

    public static final String COLUMN_ID = "_id";
    public static final String COLUMN_DEVICE_ADDRESS = "device_address";
    public static final String COLUMN_SERVICE_UUID = "service_uuid";
    public static final String COLUMN_PACKAGE_NAME = "package_name";
    public static final String COLUMN_SIGNATURE_HASH = "signature_hash";

    private static final String PREF_NAME = "gatt_service_map";
    private static final char KEY_SEPARATOR = '#';
    private static final char VALUE_SEPARATOR = '|';

    private static final int MATCH_CHOICES = 1;
    private static final int MATCH_CHOICE = 2;

    private static final String[] QUERY_COLUMNS = {
        COLUMN_ID,
        COLUMN_DEVICE_ADDRESS,
        COLUMN_SERVICE_UUID,
        COLUMN_PACKAGE_NAME,
        COLUMN_SIGNATURE_HASH
    };

    private final UriMatcher mUriMatcher = new UriMatcher(UriMatcher.NO_MATCH);
    private SharedPreferences mPrefs;

    public AppChoicesProvider() {
        mUriMatcher.addURI(AUTHORITY, PATH_CHOICES, MATCH_CHOICES);
        mUriMatcher.addURI(AUTHORITY, PATH_CHOICES + "/*/*", MATCH_CHOICE);
    }

    @Override
    public boolean onCreate() {
        Context context = getContext();
        if (context == null) {
            return false;
        }
        Context dpsContext = context.createDeviceProtectedStorageContext();
        mPrefs = dpsContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return true;
    }

    @RequiresPermission(android.Manifest.permission.BLUETOOTH_PRIVILEGED)
    @Override
    public Cursor query(
            @NonNull Uri uri,
            @Nullable String[] projection,
            @Nullable String selection,
            @Nullable String[] selectionArgs,
            @Nullable String sortOrder) {
        enforceAccess("query");
        if (mPrefs == null) {
            return null;
        }
        int match = mUriMatcher.match(uri);
        if (match != MATCH_CHOICES && match != MATCH_CHOICE) {
            throw new IllegalArgumentException("Unknown URI " + uri);
        }
        MatrixCursor cursor = new MatrixCursor(QUERY_COLUMNS);
        if (match == MATCH_CHOICES) {
            populateAllChoices(cursor);
        } else {
            appendChoiceForUri(cursor, uri);
        }
        return cursor;
    }

    @RequiresPermission(android.Manifest.permission.BLUETOOTH_PRIVILEGED)
    @Override
    public int delete(
            @NonNull Uri uri, @Nullable String selection, @Nullable String[] selectionArgs) {
        enforceAccess("delete");
        if (mPrefs == null) {
            return 0;
        }
        if (mUriMatcher.match(uri) != MATCH_CHOICE) {
            throw new IllegalArgumentException("Unsupported delete URI: " + uri);
        }
        ChoiceKey key = getChoiceKeyFromUri(uri);
        if (key == null) {
            return 0;
        }
        String prefKey = makePrefKey(key.deviceAddress, key.serviceUuid);
        if (!mPrefs.contains(prefKey)) {
            return 0;
        }
        mPrefs.edit().remove(prefKey).apply();
        return 1;
    }

    @Override
    public String getType(@NonNull Uri uri) {
        int match = mUriMatcher.match(uri);
        if (match == MATCH_CHOICES) {
            return "vnd.android.cursor.dir/vnd.com.android.bluetooth.gatt.app_choice";
        } else if (match == MATCH_CHOICE) {
            return "vnd.android.cursor.item/vnd.com.android.bluetooth.gatt.app_choice";
        }
        return null;
    }

    @Override
    public Uri insert(@NonNull Uri uri, @Nullable ContentValues values) {
        throw new UnsupportedOperationException("Insert not supported");
    }

    @Override
    public int update(
            @NonNull Uri uri,
            @Nullable ContentValues values,
            @Nullable String selection,
            @Nullable String[] selectionArgs) {
        throw new UnsupportedOperationException("Update not supported");
    }

    private void populateAllChoices(MatrixCursor cursor) {
        Map<String, ?> entries = mPrefs.getAll();
        if (entries == null || entries.isEmpty()) {
            return;
        }
        int rowId = 0;
        for (Map.Entry<String, ?> entry : entries.entrySet()) {
            if (!(entry.getValue() instanceof String)) {
                continue;
            }
            ChoiceKey key = parsePrefKey(entry.getKey());
            StoredSelection selection = parseStoredSelection((String) entry.getValue());
            if (key == null || selection == null) {
                continue;
            }
            appendRow(cursor, rowId++, key, selection);
        }
    }

    private void appendChoiceForUri(MatrixCursor cursor, Uri uri) {
        ChoiceKey key = getChoiceKeyFromUri(uri);
        if (key == null) {
            return;
        }
        String prefKey = makePrefKey(key.deviceAddress, key.serviceUuid);
        String storedValue = mPrefs.getString(prefKey, null);
        StoredSelection selection = parseStoredSelection(storedValue);
        if (selection == null) {
            return;
        }
        appendRow(cursor, 0, key, selection);
    }

    private static void appendRow(
            MatrixCursor cursor, int rowId, ChoiceKey key, StoredSelection selection) {
        cursor.addRow(
                new Object[] {
                    rowId,
                    key.deviceAddress,
                    key.serviceUuid.toString(),
                    selection.packageName,
                    selection.signatureHash
                });
    }

    private static ChoiceKey parsePrefKey(String prefKey) {
        if (prefKey == null) {
            return null;
        }
        int idx = prefKey.indexOf(KEY_SEPARATOR);
        if (idx <= 0 || idx >= prefKey.length() - 1) {
            return null;
        }
        String address = prefKey.substring(0, idx);
        String uuidString = prefKey.substring(idx + 1);
        try {
            UUID uuid = UUID.fromString(uuidString);
            return new ChoiceKey(address, uuid);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static StoredSelection parseStoredSelection(String storedValue) {
        if (TextUtils.isEmpty(storedValue)) {
            return null;
        }
        int idx = storedValue.indexOf(VALUE_SEPARATOR);
        if (idx <= 0 || idx >= storedValue.length() - 1) {
            return null;
        }
        String packageName = storedValue.substring(0, idx);
        String signature = storedValue.substring(idx + 1);
        if (TextUtils.isEmpty(packageName) || TextUtils.isEmpty(signature)) {
            return null;
        }
        return new StoredSelection(packageName, signature);
    }

    private static ChoiceKey getChoiceKeyFromUri(Uri uri) {
        if (uri.getPathSegments().size() < 3) {
            return null;
        }
        String encodedAddress = uri.getPathSegments().get(1);
        String uuidString = uri.getPathSegments().get(2);
        String address = Uri.decode(encodedAddress);
        try {
            UUID uuid = UUID.fromString(uuidString);
            return new ChoiceKey(address, uuid);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String makePrefKey(String address, UUID uuid) {
        return address.toUpperCase(Locale.US) + KEY_SEPARATOR + uuid.toString().toLowerCase(Locale.ROOT);
    }

    @RequiresPermission(android.Manifest.permission.BLUETOOTH_PRIVILEGED)
    private void enforceAccess(String operation) {
        Context context = getContext();
        if (context == null) {
            throw new IllegalStateException("No context for AppChoicesProvider");
        }
        context.enforceCallingOrSelfPermission(
                android.Manifest.permission.BLUETOOTH_PRIVILEGED,
                "Requires BLUETOOTH_PRIVILEGED to " + operation + " app choices");
        int uid = Binder.getCallingUid();
        if (uid != Process.SYSTEM_UID && uid != Process.BLUETOOTH_UID) {
            throw new SecurityException("Uid " + uid + " cannot " + operation + " app choices");
        }
    }

    private static final class ChoiceKey {
        final String deviceAddress;
        final UUID serviceUuid;

        ChoiceKey(String deviceAddress, UUID serviceUuid) {
            this.deviceAddress = deviceAddress;
            this.serviceUuid = serviceUuid;
        }
    }

    private static final class StoredSelection {
        final String packageName;
        final String signatureHash;

        StoredSelection(String packageName, String signatureHash) {
            this.packageName = packageName;
            this.signatureHash = signatureHash;
        }
    }
}
