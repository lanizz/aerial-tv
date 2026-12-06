package com.example.tvguard;

import android.content.Context;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.enums.ReadyState;
import org.java_websocket.handshake.ServerHandshake;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLSocket;

/** One WebSocket connection to the TVGuard control plane. */
public class WsClient extends WebSocketClient {
    public interface Listener {
        void onOpen();

        void onMessage(String text);

        void onClose();

        void onError(Exception error);
    }

    private final Context context;
    private final Listener listener;

    public WsClient(Context context, String url, String token, Listener listener) {
        super(URI.create(url), headers(token));
        this.context = context.getApplicationContext();
        this.listener = listener;
        setConnectionLostTimeout(30);
    }

    private static Map<String, String> headers(String token) {
        Map<String, String> headers = new HashMap<String, String>();
        headers.put("Authorization", "Bearer " + token);
        return headers;
    }

    public boolean connectVerified() throws Exception {
        URI uri = getURI();
        int port = uri.getPort();
        if (port <= 0) port = "wss".equals(uri.getScheme()) ? 443 : 80;
        SSLSocket socket = Tls.verifiedSocket(context, uri.getHost(), port);
        setSocket(socket);
        return connectBlocking(15, TimeUnit.SECONDS);
    }

    public void send(String text) {
        try {
            super.send(text);
        } catch (Exception e) {
            listener.onError(e);
        }
    }

    public void close() {
        try {
            super.close();
        } catch (Exception ignored) {
        }
    }

    public boolean isOpen() {
        return getReadyState() == ReadyState.OPEN;
    }

    @Override
    public void onOpen(ServerHandshake handshake) {
        listener.onOpen();
    }

    @Override
    public void onMessage(String message) {
        listener.onMessage(message);
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        listener.onClose();
    }

    @Override
    public void onError(Exception error) {
        listener.onError(error);
    }
}
