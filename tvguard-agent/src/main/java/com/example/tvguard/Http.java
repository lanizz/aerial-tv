package com.example.tvguard;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;

import javax.net.ssl.HttpsURLConnection;

/** HTTPS client that trusts system CAs plus the bundled ISRG Root YR anchor. */
public class Http {
    private final Context context;

    public Http(Context context) {
        this.context = context.getApplicationContext();
    }

    public String post(String url, String body, String token) throws Exception {
        return request("POST", url, body, token);
    }

    public String get(String url, String token) throws Exception {
        return request("GET", url, null, token);
    }

    private String request(String method, String url, String body, String token)
            throws Exception {
        HttpsURLConnection conn = (HttpsURLConnection) new URL(url).openConnection();
        conn.setSSLSocketFactory(Tls.sslContext(context).getSocketFactory());
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("Content-Type", "application/json");
        if (token != null && !token.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + token);
        }
        if (body != null) {
            conn.setDoOutput(true);
            OutputStream out = conn.getOutputStream();
            out.write(body.getBytes("UTF-8"));
            out.close();
        }
        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        String text = read(in);
        conn.disconnect();
        if (code >= 400) {
            throw new RuntimeException("HTTP " + code + ": " + text);
        }
        return text;
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        in.close();
        return out.toString("UTF-8");
    }
}
