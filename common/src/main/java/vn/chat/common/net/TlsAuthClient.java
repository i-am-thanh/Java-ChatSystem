package vn.chat.common.net;

import com.google.gson.Gson;
import vn.chat.common.protocol.AuthRequest;
import vn.chat.common.protocol.AuthResponse;
import javax.net.ssl.*;
import java.io.*;
import java.net.InetSocketAddress;

/** Có thể tái sử dụng cho UserApp/AdminApp khi nhóm nối GUI với server. */
public final class TlsAuthClient implements AutoCloseable {
    private final SSLSocket socket;
    private final JsonLineChannel channel;
    private final Gson gson = new Gson();

    public TlsAuthClient(SSLContext context, String host, int port) throws IOException {
        socket = (SSLSocket) context.getSocketFactory().createSocket();
        try {
            socket.setEnabledProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
            SSLParameters parameters = socket.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(parameters);
            socket.connect(new InetSocketAddress(host, port), 5_000);
            socket.setSoTimeout(10_000);
            socket.startHandshake();
            channel = new JsonLineChannel(socket);
        } catch (IOException | RuntimeException e) {
            try { socket.close(); } catch (IOException suppressed) { e.addSuppressed(suppressed); }
            throw e;
        }
    }

    public synchronized AuthResponse send(AuthRequest request) throws IOException {
        channel.write(request);
        String response = channel.read();
        if (response == null) throw new EOFException("Server closed connection");
        try {
            AuthResponse value = gson.fromJson(response, AuthResponse.class);
            if (value == null || value.code() == null) throw new IOException("Invalid server response");
            return value;
        } catch (com.google.gson.JsonParseException e) { throw new IOException("Invalid server response", e); }
    }

    public String tlsProtocol() { return socket.getSession().getProtocol(); }
    @Override public void close() throws IOException { socket.close(); }
}
