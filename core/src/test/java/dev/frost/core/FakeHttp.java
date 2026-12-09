package dev.frost.core;

import dev.frost.net.HttpTransport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Scripted HTTP for tests: records every request and answers through a handler. Nothing touches the network. */
final class FakeHttp implements HttpTransport {
    interface Handler { Response handle(String method, String url, Map<String, String> headers, String body) throws IOException; }
    final List<String> log = new ArrayList<>();
    final List<String> bodies = new ArrayList<>();
    Handler handler = (m, u, h, b) -> new Response(404, new byte[0], Map.of());

    static Response json(int status, String body) { return new Response(status, body.getBytes(StandardCharsets.UTF_8), Map.of()); }

    @Override public synchronized Response request(String method, String url, Map<String, String> headers, byte[] body) throws IOException {
        String b = body == null ? "" : new String(body, StandardCharsets.UTF_8);
        log.add(method + " " + url); bodies.add(b);
        return handler.handle(method, url, headers == null ? Map.of() : headers, b);
    }
}
