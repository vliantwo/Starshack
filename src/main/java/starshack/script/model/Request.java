package starshack.script.model;

import starshack.script.Manager;
import starshack.utility.NetworkTargetPolicy;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.TimeUnit;

public class Request {
    private static final int MAX_RESPONSE_BYTES = 5 * 1024 * 1024;
    private static final int MAX_REQUEST_BYTES = 1024 * 1024;
    private static final int MAX_HEADERS = 32;
    private static final int MAX_RESPONSE_HEADERS = 64;
    private static final int MAX_TIMEOUT_MS = 10000;
    private static final int MAX_TOTAL_REQUEST_MS = 30000;
    private static final int MAX_REDIRECTS = 3;

    public String method;
    public String url;
    public List<String[]> headers;
    public String userAgent;
    public int connectionTimeout;
    public int readTimeout;
    public String content;

    public Request(String method, String URL) {
        this.headers = new ArrayList<>();
        this.content = "";
        this.method = ("POST".equals(method) || "GET".equals(method)) ? method : "GET";
        this.url = URL;
        this.userAgent = "";
        this.readTimeout = 5000;
        this.connectionTimeout = 5000;
    }

    public void addHeader(final String header, final String value) {
        if (header == null || value == null || headers.size() >= MAX_HEADERS
                || header.length() > 256 || value.length() > 8192
                || header.indexOf('\r') >= 0 || header.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Invalid or excessive HTTP header.");
        }
        this.headers.add(new String[]{header, value});
    }

    public void setUserAgent(String userAgent) {
        if (userAgent != null && userAgent.length() > 512) {
            throw new IllegalArgumentException("User-Agent is too long.");
        }
        this.userAgent = userAgent == null ? "" : userAgent;
    }

    public void setConnectTimeout(int timeout) {
        this.connectionTimeout = clampTimeout(timeout);
    }

    public void setReadTimeout(int timeout) {
        this.readTimeout = clampTimeout(timeout);
    }

    private static int clampTimeout(int timeout) {
        if (timeout <= 0) return MAX_TIMEOUT_MS;
        return Math.min(timeout, MAX_TIMEOUT_MS);
    }

    public void setContent(String content) {
        if (content != null && content.getBytes(StandardCharsets.UTF_8).length > MAX_REQUEST_BYTES) {
            throw new IllegalArgumentException("HTTP request body exceeds 1 MB.");
        }
        this.content = content == null ? "" : content;
    }

    public Response fetch() {
        if (!Manager.enableHttpRequests.isToggled()) {
            return new Response(404, "");
        }
        if (Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            throw new IllegalStateException("HTTP requests may block; call Request.fetch() inside client.async().");
        }
        if (this.url == null || this.url.isEmpty()) return null;
        if (this.headers == null || this.headers.size() > MAX_HEADERS
                || (this.content != null && this.content.getBytes(StandardCharsets.UTF_8).length > MAX_REQUEST_BYTES)
                || (this.userAgent != null && this.userAgent.length() > 512)) {
            throw new IllegalArgumentException("HTTP request exceeds configured limits.");
        }
        if (!"GET".equals(this.method) && !"POST".equals(this.method)) {
            throw new IllegalArgumentException("Only GET and POST HTTP methods are allowed.");
        }
        for (String[] header : this.headers) {
            if (header == null || header.length != 2) {
                throw new IllegalArgumentException("Invalid HTTP header.");
            }
            NetworkTargetPolicy.validateHeader(header[0], header[1], 256, 8192);
        }

        HttpURLConnection con = null;
        final long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(MAX_TOTAL_REQUEST_MS);
        try {
            URI current = NetworkTargetPolicy.validate(this.url, "https");
            for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
                if (!Manager.enableHttpRequests.isToggled()) throw new IOException("HTTP requests were disabled.");
                ensureBeforeDeadline(deadlineNanos);
                URL target = current.toURL();
                con = (HttpURLConnection) target.openConnection();
                con.setInstanceFollowRedirects(false);
                con.setRequestMethod(this.method);
                con.setConnectTimeout(clampTimeout(this.connectionTimeout));
                con.setReadTimeout(clampTimeout(this.readTimeout));
                String agent = (this.userAgent == null || this.userAgent.isEmpty())
                        ? "StarShack-Script/1.0" : this.userAgent;
                NetworkTargetPolicy.validateHeader("User-Agent", agent, 512, 512);
                con.setRequestProperty("User-Agent", agent);

                for (String[] header : this.headers) {
                    con.setRequestProperty(header[0], header[1]);
                }

                if ("POST".equals(this.method) && this.content != null && !this.content.isEmpty()) {
                    byte[] out = this.content.getBytes(StandardCharsets.UTF_8);
                    if (out.length > MAX_REQUEST_BYTES) throw new IOException("Request body too large.");
                    con.setDoOutput(true);
                    con.setFixedLengthStreamingMode(out.length);
                    if (!hasContentType()) {
                        con.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    }
                    try (OutputStream os = con.getOutputStream()) {
                        os.write(out);
                    }
                }

                int status = con.getResponseCode();
                ensureBeforeDeadline(deadlineNanos);
                if (status == HttpURLConnection.HTTP_MOVED_PERM
                        || status == HttpURLConnection.HTTP_MOVED_TEMP
                        || status == HttpURLConnection.HTTP_SEE_OTHER
                        || status == 307 || status == 308) {
                    String location = con.getHeaderField("Location");
                    con.disconnect();
                    con = null;
                    if (location == null || redirects == MAX_REDIRECTS) {
                        throw new IOException("Too many or invalid HTTPS redirects.");
                    }
                    URI redirected = current.resolve(location);
                    NetworkTargetPolicy.validate(redirected.toString(), "https");
                    if (!current.getHost().equalsIgnoreCase(redirected.getHost())
                            || effectivePort(current) != effectivePort(redirected)) {
                        throw new IOException("Cross-origin HTTPS redirects are blocked.");
                    }
                    current = redirected;
                    continue;
                }

                String contents = "";
                InputStream stream = status >= 400 ? con.getErrorStream() : con.getInputStream();
                if (stream != null) {
                    try (InputStream input = stream) {
                        contents = new String(readBounded(input, deadlineNanos), StandardCharsets.UTF_8);
                    }
                }
                List<String[]> responseHeaders = new ArrayList<>();
                for (Map.Entry<String, List<String>> entry : con.getHeaderFields().entrySet()) {
                    if (responseHeaders.size() >= MAX_RESPONSE_HEADERS) break;
                    if (entry.getKey() == null || entry.getValue() == null
                            || entry.getKey().length() > 256) continue;
                    for (String value : entry.getValue()) {
                        if (responseHeaders.size() >= MAX_RESPONSE_HEADERS) break;
                        if (value != null && value.length() <= 8192) {
                            responseHeaders.add(new String[]{entry.getKey(), value});
                        }
                    }
                }
                return new Response(status, contents, responseHeaders);
            }
        } catch (Exception ex) {
            System.err.println("[StarShack] Script HTTP request blocked or failed: " + ex.getMessage());
        } finally {
            if (con != null) con.disconnect();
        }
        return null;
    }

    private static int effectivePort(URI uri) {
        return uri.getPort() == -1 ? 443 : uri.getPort();
    }

    private boolean hasContentType() {
        for (String[] header : headers) {
            if ("Content-Type".equalsIgnoreCase(header[0])) return true;
        }
        return false;
    }

    private static byte[] readBounded(InputStream input, long deadlineNanos) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while (true) {
            ensureBeforeDeadline(deadlineNanos);
            count = input.read(buffer);
            ensureBeforeDeadline(deadlineNanos);
            if (count == -1) break;
            if (result.size() + count > MAX_RESPONSE_BYTES) {
                throw new IOException("HTTP response exceeds 5 MB.");
            }
            result.write(buffer, 0, count);
        }
        return result.toByteArray();
    }

    private static void ensureBeforeDeadline(long deadlineNanos) throws IOException {
        if (System.nanoTime() - deadlineNanos >= 0) {
            throw new IOException("HTTP request exceeded the 30 second total time limit.");
        }
    }

    @Override
    public String toString() {
        return "Request(" + this.method + "," + this.url + ")";
    }
}
