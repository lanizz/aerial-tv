package com.example.tvguard;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

public class ApiClient {
    private final Http http;
    private final SecureStore store;

    public ApiClient(Context context) {
        this.http = new Http(context);
        this.store = new SecureStore(context);
    }

    private String base() {
        return store.get("server_url", "https://tvguard.example.com/tvguard");
    }

    private String token() {
        return store.get("device_token", "");
    }

    private String url(String path) {
        return base() + path;
    }

    public String report(String body) throws Exception {
        return http.post(url("/api/device/report"), body, token());
    }

    public String policy() throws Exception {
        return http.get(url("/api/device/policy"), token());
    }

    public String commands(int wait) throws Exception {
        return http.get(url("/api/device/commands?wait=" + wait), token());
    }

    public String ack(long[] ids) throws Exception {
        JSONArray array = new JSONArray();
        for (long id : ids) array.put(id);
        JSONObject body = new JSONObject();
        body.put("ids", array);
        return http.post(url("/api/device/ack"), body.toString(), token());
    }
}
