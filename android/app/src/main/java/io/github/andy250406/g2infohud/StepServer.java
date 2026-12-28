package io.github.andy250406.g2infohud;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.function.Supplier;

final class StepServer extends Thread implements AutoCloseable {
    private final byte[] authorization;
    private final Supplier<String> snapshot;
    private final Runnable onBindError;
    private ServerSocket listener;
    private boolean closed;

    StepServer(String code, Supplier<String> snapshot, Runnable onBindError) {
        super("hud-loopback");
        this.authorization = ("Bearer " + code).getBytes(StandardCharsets.US_ASCII);
        this.snapshot = snapshot;
        this.onBindError = onBindError;
    }

    @Override public void run() {
        try (ServerSocket local = new ServerSocket()) {
            synchronized (this) {
                if (closed) return;
                listener = local;
                local.setReuseAddress(true);
                local.bind(new InetSocketAddress("127.0.0.1", 8765));
            }
            while (!local.isClosed()) {
                Socket client = local.accept();
                serve(client);
            }
        } catch (IOException error) {
            synchronized (this) {
                if (!closed) onBindError.run();
            }
        }
    }

    private void serve(Socket client) {
        try (client) {
            client.setSoTimeout(1000);
            BufferedInputStream input = new BufferedInputStream(client.getInputStream());
            String[] request = readLine(input).split(" ");
            if (request.length != 3 || !"/steps".equals(request[1])) {
                respond(client, "404 Not Found", "");
                return;
            }
            String auth = "";
            for (int index = 0; index < 48; index++) {
                String header = readLine(input);
                if (header.isEmpty()) {
                    switch (request[0]) {
                        case "OPTIONS" -> respond(client, "204 No Content", "");
                        case "GET" -> {
                            if (MessageDigest.isEqual(authorization, auth.getBytes(StandardCharsets.US_ASCII))) {
                                respond(client, "200 OK", snapshot.get());
                            } else {
                                respond(client, "401 Unauthorized", "");
                            }
                        }
                        default -> respond(client, "405 Method Not Allowed", "");
                    }
                    return;
                }
                int separator = header.indexOf(':');
                if (separator > 0 && "authorization".equals(header.substring(0, separator).toLowerCase(Locale.ROOT))) {
                    auth = header.substring(separator + 1).trim();
                }
            }
        } catch (IOException ignored) {
            // Aborted requests do not stop the data source.
        }
    }

    private static String readLine(BufferedInputStream input) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        while (line.size() < 4096) {
            int value = input.read();
            if (value < 0) throw new IOException("Incomplete HTTP request");
            if (value == '\n') return new String(line.toByteArray(), StandardCharsets.US_ASCII).trim();
            line.write(value);
        }
        throw new IOException("HTTP line is too long");
    }

    private static void respond(Socket client, String status, String body) throws IOException {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        String headers = "HTTP/1.1 " + status + "\r\n"
                + "Content-Type: application/json\r\n"
                + "Access-Control-Allow-Origin: *\r\n"
                + "Access-Control-Allow-Headers: Authorization\r\n"
                + "Access-Control-Allow-Methods: GET, OPTIONS\r\n"
                + "Access-Control-Allow-Private-Network: true\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n"
                + "Content-Length: " + payload.length + "\r\n\r\n";
        client.getOutputStream().write(headers.getBytes(StandardCharsets.US_ASCII));
        client.getOutputStream().write(payload);
    }

    @Override public synchronized void close() {
        closed = true;
        if (listener != null) {
            try {
                listener.close();
            } catch (IOException ignored) {
                // Closing the service invalidates the listener reference.
            }
        }
    }
}
