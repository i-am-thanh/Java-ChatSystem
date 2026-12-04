package vn.chat.common.net;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.net.Socket;

/** Framing có giới hạn: không dùng readLine() không giới hạn trên đầu vào mạng. */
public final class JsonLineChannel {
    public static final int MAX_LINE_CHARS = 8192;
    private final Reader reader;
    private final Writer writer;
    private final Gson gson = new GsonBuilder().serializeNulls().create();

    public JsonLineChannel(Socket socket) throws IOException {
        reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
    }

    public String read() throws IOException {
        StringBuilder line = new StringBuilder();
        for (int ch; (ch = reader.read()) != -1;) {
            if (ch == '\n') return line.toString();
            if (line.length() >= MAX_LINE_CHARS) throw new IOException("Protocol frame too large");
            line.append((char) ch);
        }
        if (!line.isEmpty()) throw new EOFException("Incomplete protocol frame");
        return null;
    }

    public synchronized void write(Object value) throws IOException {
        String line = gson.toJson(value);
        if (line.length() > MAX_LINE_CHARS) throw new IOException("Protocol frame too large");
        writer.write(line);
        writer.write('\n');
        writer.flush();
    }
}
