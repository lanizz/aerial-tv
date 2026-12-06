package com.example.tvguard;

import android.content.Context;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/** TLS trust for system CAs and an optional deployment CA bundle. */
public final class Tls {
    private Tls() {
    }

    public static SSLContext sslContext(Context context) throws Exception {
        TrustManagerFactory systemFactory = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm());
        systemFactory.init((KeyStore) null);
        X509TrustManager systemManager =
                (X509TrustManager) systemFactory.getTrustManagers()[0];

        X509TrustManager trust = systemManager;
        try (InputStream in = context.getAssets().open("tvguard/isrg_root_yr.pem")) {
            KeyStore anchored = KeyStore.getInstance(KeyStore.getDefaultType());
            anchored.load(null, null);
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            int index = 0;
            for (java.security.cert.Certificate cert : factory.generateCertificates(in)) {
                anchored.setCertificateEntry("tvguard-" + index++, cert);
            }
            TrustManagerFactory anchoredFactory = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm());
            anchoredFactory.init(anchored);
            trust = new CombinedTrustManager(systemManager,
                    (X509TrustManager) anchoredFactory.getTrustManagers()[0]);
        } catch (FileNotFoundException ignored) {
            // A default build trusts the platform's CA store.
        }

        SSLContext ssl = SSLContext.getInstance("TLS");
        ssl.init(null, new TrustManager[]{trust}, null);
        return ssl;
    }

    /**
     * Connects a TLS socket with SNI and verifies the certificate hostname.
     * The returned socket has no read timeout; the WebSocket owns it after this.
     */
    public static SSLSocket verifiedSocket(Context context, String host, int port)
            throws Exception {
        Socket plain = new Socket();
        try {
            plain.connect(new InetSocketAddress(host, port), 15000);
            SSLSocket ssl = (SSLSocket) sslContext(context).getSocketFactory()
                    .createSocket(plain, host, port, true);
            ssl.setSoTimeout(15000);
            ssl.startHandshake();
            if (!HttpsURLConnection.getDefaultHostnameVerifier()
                    .verify(host, ssl.getSession())) {
                ssl.close();
                throw new SSLPeerUnverifiedException("hostname mismatch: " + host);
            }
            ssl.setSoTimeout(0);
            return ssl;
        } catch (Exception e) {
            plain.close();
            throw e;
        }
    }

    private static final class CombinedTrustManager implements X509TrustManager {
        private final X509TrustManager first;
        private final X509TrustManager second;

        CombinedTrustManager(X509TrustManager first, X509TrustManager second) {
            this.first = first;
            this.second = second;
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType)
                throws java.security.cert.CertificateException {
            first.checkClientTrusted(chain, authType);
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType)
                throws java.security.cert.CertificateException {
            try {
                first.checkServerTrusted(chain, authType);
            } catch (java.security.cert.CertificateException e) {
                second.checkServerTrusted(chain, authType);
            }
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            X509Certificate[] a = first.getAcceptedIssuers();
            X509Certificate[] b = second.getAcceptedIssuers();
            X509Certificate[] all = new X509Certificate[a.length + b.length];
            System.arraycopy(a, 0, all, 0, a.length);
            System.arraycopy(b, 0, all, a.length, b.length);
            return all;
        }
    }
}
