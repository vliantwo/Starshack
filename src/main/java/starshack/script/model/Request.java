package starshack.script.model;

import starshack.script.Manager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class Request {
    private static final int MAX_RESPONSE_CHARS = 5 * 1024 * 1024;
    private static final int MAX_REQUEST_BYTES = 1024 * 1024;
    private static final int MAX_HEADERS = 32;
    private static final int MAX_TIMEOUT_MS = 15000;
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
        if (this.url == null || this.url.isEmpty()) return null;
        if (this.headers == null || this.headers.size() > MAX_HEADERS
                || (this.content != null && this.content.getBytes(StandardCharsets.UTF_8).length > MAX_REQUEST_BYTES)
                || (this.userAgent != null && this.userAgent.length() > 512)) {
            throw new IllegalArgumentException("HTTP request exceeds configured limits.");
        }
        for (String[] header : this.headers) {
            if (header == null || header.length < 2 || header[0] == null || header[1] == null
                    || header[0].length() > 256 || header[1].length() > 8192
                    || header[0].indexOf('\r') >= 0 || header[0].indexOf('\n') >= 0
                    || header[1].indexOf('\r') >= 0 || header[1].indexOf('\n') >= 0) {
                throw new IllegalArgumentException("Invalid HTTP header.");
            }
        }

        HttpURLConnection con = null;
        try {
            URI current = NetworkTargetPolicy.validate(this.url, "https");
            for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
                URL target = current.toURL();
                con = (HttpURLConnection) target.openConnection();
                con.setInstanceFollowRedirects(false);
                con.setRequestMethod(this.method);
                con.setConnectTimeout(clampTimeout(this.connectionTimeout));
                con.setReadTimeout(clampTimeout(this.readTimeout));
                con.setRequestProperty("User-Agent", (this.userAgent == null || this.userAgent.isEmpty())
                        ? "StarShack-Script/1.0" : this.userAgent);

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
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                        contents = readBounded(reader);
                    }
                }
                List<String[]> responseHeaders = new ArrayList<>();
                for (Map.Entry<String, List<String>> entry : con.getHeaderFields().entrySet()) {
                    if (entry.getKey() == null || entry.getValue() == null) continue;
                    for (String value : entry.getValue()) {
                        responseHeaders.add(new String[]{entry.getKey(), value});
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

    private static String readBounded(BufferedReader reader) throws IOException {
        StringBuilder result = new StringBuilder();
        char[] buffer = new char[4096];
        int count;
        while ((count = reader.read(buffer)) != -1) {
            if (result.length() + count > MAX_RESPONSE_CHARS) {
                throw new IOException("HTTP response exceeds 5 MB.");
            }
            result.append(buffer, 0, count);
        }
        return result.toString();
    }

    @Override
    public String toString() {
        return "Request(" + this.method + "," + this.url + ")";
    }
}
