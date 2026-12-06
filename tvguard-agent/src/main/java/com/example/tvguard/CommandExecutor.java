package com.example.tvguard;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import org.json.JSONObject;

/** Applies one server command to local runtime state. */
public final class CommandExecutor {
    private CommandExecutor() {
    }

    /** Returns true when the command needs the agent to request a fresh policy. */
    public static boolean apply(Context context, GuardRuntime runtime,
                                String cmd, JSONObject payload) {
        long minutes = payload.optLong("minutes", 0);
        long until = System.currentTimeMillis() + minutes * 60000L;
        boolean needsPolicy = false;

        if ("set_policy".equals(cmd)) {
            needsPolicy = true;
        } else if ("add_minutes".equals(cmd)) {
            runtime.ledger().addBonus(minutes * 60000L);
        } else if ("unlock_entertainment".equals(cmd)) {
            runtime.store().putLong("unlock_entertainment_until", until);
        } else if ("unlock_settings".equals(cmd)) {
            runtime.store().putLong("unlock_settings_until", until);
        } else if ("lock_now".equals(cmd)) {
            runtime.store().putLong("locked_until", until);
        } else if ("clear_lock".equals(cmd)) {
            runtime.store().putLong("locked_until", 0);
        } else if ("self_uninstall".equals(cmd)) {
            runtime.store().putLong(
                    "unlock_settings_until", System.currentTimeMillis() + 600000L);
            Intent intent = new Intent(Intent.ACTION_DELETE,
                    Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        }
        runtime.persist();
        return needsPolicy;
    }
}
