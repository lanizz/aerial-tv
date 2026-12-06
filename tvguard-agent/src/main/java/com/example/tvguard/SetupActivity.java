package com.example.tvguard;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

public class SetupActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SecureStore store = new SecureStore(this);
        String token = store.get("device_token", "");
        String policyJson = store.get("policy_json", "");
        String version = "none";
        try {
            if (!policyJson.isEmpty()) {
                version = String.valueOf(PolicyCodec.decode(policyJson).version);
            }
        } catch (Exception ignored) {
        }
        String line = "TVGuardSetup day=" + store.get("server_day", "?")
                + " used=" + store.getLong("used_ms", 0)
                + " policy=" + version
                + " token=" + (token.isEmpty() ? "missing" : "present");
        Log.i("TVGuardSetup", line);
        GuardService.startIfEnabled(this);

        TextView view = new TextView(this);
        view.setText(line);
        view.setTextSize(20);
        setContentView(view);
    }
}
