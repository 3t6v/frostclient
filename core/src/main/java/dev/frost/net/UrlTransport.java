package dev.frost.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

/** Real transport on plain HttpURLConnection (java.base only). Short timeouts, size-capped bodies. */
public final class UrlTransport implements HttpTransport {
    private static final int MAX_BYTES = 4 * 1024 * 1024;

    @Override public Response request(String method, String url, Map<String, String> headers, byte[] body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) java.net.URI.create(url).toURL().openConnection();
        try {
            c.setRequestMethod(method);
            c.setConnectTimeout(5000); c.setReadTimeout(7000);
            c.setRequestProperty("User-Agent", "FrostClient/0.4 (Minecraft client mod)");
            if (headers != null) headers.forEach(c::setRequestProperty);
            if (body != null) { c.setDoOutput(true); c.getOutputStream().write(body); }
            int status = c.getResponseCode();
            InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
            byte[] data = in == null ? new byte[0] : read(in);
            Map<String, String> h = new HashMap<>();
            c.getHeaderFields().forEach((k, v) -> { if (k != null && v != null && !v.isEmpty()) h.put(k, v.get(0)); });
            return new Response(status, data, h);
        } finally { c.disconnect(); }
    }

    private static byte[] read(InputStream in) throws IOException {
        try (in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int n, total = 0;
            while ((n = in.read(buf)) > 0) { total += n; if (total > MAX_BYTES) throw new IOException("response too large"); out.write(buf, 0, n); }
            return out.toByteArray();
        }
    }
}
