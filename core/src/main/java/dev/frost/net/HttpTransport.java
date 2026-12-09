package dev.frost.net;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/** All network access goes through this, so tests can use a fake and nothing else touches the internet. */
public interface HttpTransport {
    record Response(int status, byte[] bytes, Map<String, String> headers) {
        public String body() { return bytes == null ? "" : new String(bytes, StandardCharsets.UTF_8); }
        public String header(String name) {
            if (headers == null) return null;
            for (Map.Entry<String, String> e : headers.entrySet()) if (e.getKey() != null && e.getKey().equalsIgnoreCase(name)) return e.getValue();
            return null;
        }
    }

    /** @param body request body or null; @throws java.io.IOException on connection problems (never on HTTP error codes) */
    Response request(String method, String url, Map<String, String> headers, byte[] body) throws java.io.IOException;
}
