package vn.chat.common.net;

import javax.net.ssl.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.*;

public final class TlsContexts {
    private TlsContexts() { }

    public static SSLContext server(Path store, char[] password) throws GeneralSecurityException, IOException {
        KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(load(store, password), password);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keys.getKeyManagers(), null, null);
        return context;
    }

    public static SSLContext client(Path store, char[] password) throws GeneralSecurityException, IOException {
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(load(store, password));
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, trust.getTrustManagers(), null);
        return context;
    }

    private static KeyStore load(Path path, char[] password) throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (var in = Files.newInputStream(path)) { store.load(in, password); }
        return store;
    }

    public static char[] storePassword() {
        String value = System.getenv("CHAT_TLS_STORE_PASSWORD");
        if (value == null || value.length() < 6)
            throw new IllegalArgumentException("Set CHAT_TLS_STORE_PASSWORD (at least 6 characters)");
        return value.toCharArray();
    }
}
