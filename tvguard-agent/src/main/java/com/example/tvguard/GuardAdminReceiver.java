package com.example.tvguard;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

public class GuardAdminReceiver extends DeviceAdminReceiver {
    @Override
    public void onEnabled(Context context, Intent intent) {
        DevicePolicyManager manager = (DevicePolicyManager) context.getSystemService(
                Context.DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(context, GuardAdminReceiver.class);
        try {
            manager.setUninstallBlocked(admin, context.getPackageName(), true);
        } catch (Exception ignored) {
        }
    }
}
