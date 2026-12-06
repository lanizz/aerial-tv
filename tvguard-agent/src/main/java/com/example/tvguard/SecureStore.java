package com.example.tvguard;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

/** Reads/writes tvguard.* in Settings.Secure with a SharedPreferences mirror. */
public class SecureStore {
    private static final String PREFIX = "tvguard.";

    private final Context context;
    private final SharedPreferences prefs;

    public SecureStore(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences("tvguard", Context.MODE_PRIVATE);
    }

    public String get(String key, String def) {
        String secure = Settings.Secure.getString(
                context.getContentResolver(), PREFIX + key);
        if (secure != null) return secure;
        return prefs.getString(key, def);
    }

    public void put(String key, String value) {
        try {
            Settings.Secure.putString(
                    context.getContentResolver(), PREFIX + key, value);
        } catch (SecurityException ignored) {
        }
        prefs.edit().putString(key, value).apply();
    }

    public long getLong(String key, long def) {
        try {
            return Long.parseLong(get(key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public void putLong(String key, long value) {
        put(key, String.valueOf(value));
    }
}
