package com.android.bluetooth.gatt;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.android.bluetooth.R;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ServiceCollisionChooserActivity extends Activity {

    public static final String EXTRA_ACTION = "service_collision_action";
    public static final String EXTRA_APPS   = "service_collision_apps";
    public static final String EXTRA_UUID   = "service_collision_uuid";
    static final String TAG = "ServiceCollisionChooserActivity"; 

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);

        // prevent UI hijacking
        getWindow().setHideOverlayWindows(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);

        // 1) pase intent
        String action            = getIntent().getStringExtra(EXTRA_ACTION);
        ArrayList<String> pkgs   = getIntent().getStringArrayListExtra(EXTRA_APPS);
        String uuidString        = getIntent().getStringExtra(EXTRA_UUID);
        if (action == null || pkgs == null || pkgs.isEmpty()) { finish(); return; }

        // 2) collect app info
        PackageManager pm = getPackageManager();
        List<AppItem> items = new ArrayList<>();
        for (String packageName : pkgs) {
            AppItem item = buildAppItem(pm, packageName);
            if (item != null) {
                items.add(item);
            }
        }
        if (items.isEmpty()) { finish(); return; }

        // 3) define Adapter show more info
        ArrayAdapter<AppItem> adapter = new ArrayAdapter<AppItem>(this, 0, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                ViewHolder holder;
                if (convertView == null) {
                    LinearLayout row = new LinearLayout(ServiceCollisionChooserActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    int paddingV = toPixels(12);
                    int paddingH = toPixels(16);
                    row.setPadding(paddingH, paddingV, paddingH, paddingV);
                    row.setGravity(Gravity.CENTER_VERTICAL);

                    ImageView iconView = new ImageView(ServiceCollisionChooserActivity.this);
                    LinearLayout.LayoutParams iconParams =
                            new LinearLayout.LayoutParams(toPixels(40), toPixels(40));
                    iconParams.gravity = Gravity.CENTER_VERTICAL;
                    iconView.setLayoutParams(iconParams);

                    LinearLayout textContainer = new LinearLayout(ServiceCollisionChooserActivity.this);
                    textContainer.setOrientation(LinearLayout.VERTICAL);
                    LinearLayout.LayoutParams textParams =
                            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    textParams.setMarginStart(toPixels(16));
                    textContainer.setLayoutParams(textParams);

                    TextView titleView = new TextView(ServiceCollisionChooserActivity.this);
                    titleView.setTextAppearance(ServiceCollisionChooserActivity.this,
                            android.R.style.TextAppearance_DeviceDefault_Medium);
                    titleView.setEllipsize(null);
                    titleView.setMaxLines(Integer.MAX_VALUE);

                    TextView packageView = new TextView(ServiceCollisionChooserActivity.this);
                    packageView.setTextAppearance(ServiceCollisionChooserActivity.this,
                            android.R.style.TextAppearance_DeviceDefault_Small);
                    packageView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                    packageView.setEllipsize(null);
                    packageView.setMaxLines(1);

                    TextView toggleDetailsView = new TextView(ServiceCollisionChooserActivity.this);
                    toggleDetailsView.setTextAppearance(ServiceCollisionChooserActivity.this,
                            android.R.style.TextAppearance_DeviceDefault_Small);
                    toggleDetailsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                    toggleDetailsView.setEllipsize(null);
                    toggleDetailsView.setMaxLines(1);

                    LinearLayout detailContainer = new LinearLayout(ServiceCollisionChooserActivity.this);
                    detailContainer.setOrientation(LinearLayout.VERTICAL);

                    TextView detailView = new TextView(ServiceCollisionChooserActivity.this);
                    detailView.setTextAppearance(ServiceCollisionChooserActivity.this,
                            android.R.style.TextAppearance_DeviceDefault_Small);
                    detailView.setEllipsize(null);
                    detailView.setMaxLines(Integer.MAX_VALUE);

                    detailContainer.addView(detailView);

                    textContainer.addView(titleView);
                    textContainer.addView(packageView);
                    textContainer.addView(toggleDetailsView);
                    textContainer.addView(detailContainer);

                    row.addView(iconView);
                    row.addView(textContainer);

                    holder = new ViewHolder(iconView, titleView, packageView, toggleDetailsView,
                            detailContainer, detailView);
                    row.setTag(holder);
                    convertView = row;
                } else {
                    holder = (ViewHolder) convertView.getTag();
                }

                AppItem item = getItem(position);
                if (item != null) {
                    holder.icon.setImageDrawable(item.icon);
                    holder.icon.setContentDescription(item.label);
                    holder.title.setText(item.label);
                    holder.packageName.setText(item.pkg);
                    holder.detail.setText(item.detailLine);

                    final boolean hasDetails = !TextUtils.isEmpty(item.detailLine);
                    holder.toggleDetails.setVisibility(hasDetails ? View.VISIBLE : View.GONE);
                    holder.detailContainer.setVisibility(
                            hasDetails && item.expanded ? View.VISIBLE : View.GONE);
                    holder.toggleDetails.setText(item.expanded
                            ? getString(R.string.service_collision_hide_details)
                            : getString(R.string.service_collision_show_details));
                    holder.toggleDetails.setOnClickListener(v -> {
                        boolean show = holder.detailContainer.getVisibility() != View.VISIBLE;
                        holder.detailContainer.setVisibility(show ? View.VISIBLE : View.GONE);
                        item.expanded = show;
                        holder.toggleDetails.setText(show
                                ? getString(R.string.service_collision_hide_details)
                                : getString(R.string.service_collision_show_details));
                    });
                } else {
                    holder.toggleDetails.setOnClickListener(null);
                }
                return convertView;
            }
        };

        // 4) “Remember” 
        CheckBox cb = new CheckBox(this);
        cb.setText("Remember my choice");

        // 5) AlertDialog
        String formattedUuid = formatUuidForTitle(uuidString);
        View customTitle = createDialogTitleView(formattedUuid);
        AlertDialog dlg = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setCustomTitle(customTitle)
                .setAdapter(adapter, (d, w) -> {
                    sendResult(action, items.get(w).pkg, cb.isChecked());
                    finish();
                })
                .setNegativeButton(R.string.service_collision_reject_button, (d, w) -> {
                    sendResult(action, null, false);
                    finish();
                })
                .setView(cb)
                .setCancelable(false)
                .create();

        dlg.show();
        dlg.getListView().setFilterTouchesWhenObscured(true);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        final int f = ev.getFlags();
        final boolean obscured =
            (f & MotionEvent.FLAG_WINDOW_IS_OBSCURED) != 0
            || (f & MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED) != 0;

        if (obscured) {
            // discard this touch event
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    private void sendResult(String action, String pkg, boolean remember) {
        if (pkg != null) {
            Intent out = new Intent(action)
                .setPackage(getPackageName())   // explicit intent must be used here for it to be received.
                .putExtra("package", pkg)
                .putExtra("remember", remember)
                .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY | Intent.FLAG_RECEIVER_FOREGROUND);;
            Log.i(TAG, "sendResult: Action = " + action + ", package = " + pkg + "remember = " + remember); 
            sendBroadcast(out);
        } else {
            Log.i(TAG, "sendResult: no activity chosen"); 
        }
    }

    private View createDialogTitleView(String formattedUuid) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int paddingHorizontal = toPixels(24);
        int paddingTop = toPixels(20);
        int paddingBottom = toPixels(12);
        container.setPadding(paddingHorizontal, paddingTop, paddingHorizontal, paddingBottom);
        container.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);

        TextView titleView = new TextView(this);
        titleView.setTextAppearance(this, android.R.style.TextAppearance_DeviceDefault_Large);
        titleView.setText(R.string.service_collision_dialog_title_main);
        titleView.setLineSpacing(0f, 1.05f);
        titleView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);

        TextView subtitleView = new TextView(this);
        subtitleView.setTextAppearance(this, android.R.style.TextAppearance_DeviceDefault_Small);
        subtitleView.setText(getString(R.string.service_collision_dialog_subtitle, formattedUuid));
        subtitleView.setPadding(0, toPixels(6), 0, 0);
        subtitleView.setEllipsize(null);
        subtitleView.setMaxLines(Integer.MAX_VALUE);
        subtitleView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);

        container.addView(titleView);
        container.addView(subtitleView);
        return container;
    }

    private AppItem buildAppItem(PackageManager pm, String packageName) {
        try {
            PackageInfo packageInfo =
                    pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES);
            ApplicationInfo appInfo = packageInfo.applicationInfo;
            if (appInfo == null) {
                appInfo = pm.getApplicationInfo(packageName, 0);
            }

            CharSequence labelSeq = pm.getApplicationLabel(appInfo);
            Drawable icon = pm.getApplicationIcon(appInfo);

            String installSource = getInstallSourceLabel(pm, packageName, appInfo);
            String timestampLine = buildTimestampLine(packageInfo);

            String detailLine = joinNonEmpty("\n", timestampLine, installSource);
            if (TextUtils.isEmpty(detailLine)) {
                detailLine = installSource;
            }

            return new AppItem(
                    packageName,
                    labelSeq != null ? labelSeq.toString() : packageName,
                    icon,
                    detailLine);
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "Package not found: " + packageName, e);
        }
        return null;
    }

    private static final class ViewHolder {
        final ImageView icon;
        final TextView title;
        final TextView packageName;
        final TextView toggleDetails;
        final ViewGroup detailContainer;
        final TextView detail;

        ViewHolder(ImageView icon, TextView title, TextView packageName, TextView toggleDetails,
                ViewGroup detailContainer, TextView detail) {
            this.icon = icon;
            this.title = title;
            this.packageName = packageName;
            this.toggleDetails = toggleDetails;
            this.detailContainer = detailContainer;
            this.detail = detail;
        }
    }

    private String getInstallSourceLabel(PackageManager pm, String packageName, ApplicationInfo appInfo) {
        if (appInfo != null && ((appInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                || (appInfo.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0)) {
            return getString(R.string.service_collision_install_source_system);
        }

        String installer = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                InstallSourceInfo info = pm.getInstallSourceInfo(packageName);
                if (info != null) {
                    installer = info.getInstallingPackageName();
                    if (TextUtils.isEmpty(installer)) {
                        installer = info.getInitiatingPackageName();
                    }
                }
            } catch (PackageManager.NameNotFoundException | SecurityException e) {
                Log.w(TAG, "Unable to get install source info for " + packageName, e);
            }
        }
        if (installer == null) {
            try {
                installer = pm.getInstallerPackageName(packageName);
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "getInstallerPackageName failed for " + packageName, e);
            }
        }

        if ("com.android.vending".equals(installer) || "com.google.android.gms".equals(installer)) {
            return getString(R.string.service_collision_install_source_play);
        }
        return getString(R.string.service_collision_install_source_sideloaded);
    }

    private String buildTimestampLine(PackageInfo packageInfo) {
        if (packageInfo == null) {
            return null;
        }
        long lastUpdate = packageInfo.lastUpdateTime;
        long firstInstall = packageInfo.firstInstallTime;
        long target = lastUpdate > 0 ? lastUpdate : firstInstall;
        if (target <= 0) {
            return getString(R.string.service_collision_time_unknown);
        }

        DateTimeFormatter formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(Locale.getDefault())
                .withZone(ZoneId.systemDefault());
        String formatted = formatter.format(Instant.ofEpochMilli(target));
        if (lastUpdate > 0 && lastUpdate != firstInstall) {
            return getString(R.string.service_collision_last_updated, formatted);
        }
        return getString(R.string.service_collision_installed_on, formatted);
    }

    private String formatUuidForTitle(String uuidString) {
        if (TextUtils.isEmpty(uuidString)) {
            return getString(R.string.service_collision_unknown_uuid);
        }
        String lower = uuidString.toLowerCase(Locale.US);
        final String baseSuffix = "-0000-1000-8000-00805f9b34fb";
        if (lower.length() == 36 && lower.endsWith(baseSuffix)) {
            String shortUuid = uuidString.substring(4, 8).toUpperCase(Locale.US);
            return "0x" + shortUuid;
        }
        return uuidString;
    }

    private int toPixels(int dp) {
        return Math.round(
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics()));
    }

    private String joinNonEmpty(String separator, String... values) {
        if (values == null || values.length == 0) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (String value : values) {
            if (TextUtils.isEmpty(value)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(separator);
            }
            sb.append(value);
        }
        return sb.toString();
    }

    /** struct */
    private static final class AppItem {
        final String pkg;
        final String label;
        final Drawable icon;
        final String detailLine;
        boolean expanded;

        AppItem(String p, String l, Drawable i, String detail) {
            pkg = p;
            label = l;
            icon = i;
            detailLine = detail;
        }

        @Override
        public String toString() {
            return label;
        } // adapter fallback
    }
}
