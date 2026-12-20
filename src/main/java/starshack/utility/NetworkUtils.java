package starshack.utility;

import starshack.script.model.NetworkTargetPolicy;
import net.minecraft.client.renderer.texture.TextureUtil;
import org.apache.commons.io.IOUtils;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URI;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NetworkUtils {
    public static String API_KEY = "";

    /** 文本响应最大字符数，防止超大响应耗尽内存 */
    private static final int MAX_TEXT_CHARS = 5 * 1024 * 1024;
    private static final int MAX_SCRIPT_DOWNLOAD_BYTES = 5 * 1024 * 1024;
    /** 重定向 / 图片 URL 跳转的最大次数，防止循环跳转卡死调用方 */
    private static final int MAX_REDIRECTS = 10;

    private static final Pattern OGP_IMAGE_REGEX = Pattern.compile("<meta property=\"(?:og:image|twitter:image)\" content=\"(?<url>.+?)\".*?/?>");
    private static final Pattern IMG_TAG_REGEX = Pattern.compile("<img.*?src=\"(?<url>.+?)\".*?>");

    public static final String CHROME_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    public static boolean isHypixelKeyValid(String ak) {
        String contents = getTextFromURL("https://api.hypixel.net/key?key=" + ak, false, false);
        return !contents.isEmpty() && !contents.contains("Invalid");
    }

    /**
     * @param sendHardwareId 已停用：StarShack 不再随请求附带任何设备标识，
     *                       调用方请一律传 false。该参数保留仅为兼容既有签名。
     */
    public static String getTextFromURL(String _url, boolean appendNewline, boolean sendHardwareId) {
        String contents = "";
        HttpURLConnection con = null;

        try {
            URL url = new URL(_url);
            con = (HttpURLConnection) url.openConnection();
            con.setConnectTimeout(5000);
            con.setReadTimeout(10000);
            // sendHardwareId is retained for source compatibility only; no device
            // identifier is transmitted by this method.
            contents = getTextFromConnection(con, appendNewline);
        } catch (IOException ignored) {
        } finally {
            if (con != null) {
                con.disconnect();
            }

        }
        return contents;
    }

    /**
     * Downloads script text over HTTPS only. Redirects are followed manually so a
     * remote server cannot downgrade the script request to plain HTTP.
     */
    public static String getTextFromHTTPSURL(String rawUrl, boolean appendNewline) {
        HttpURLConnection connection = null;
        try {
            URI current = NetworkTargetPolicy.validate(rawUrl, "https");
            final long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            for (int redirects = 0; redirects <= 5; redirects++) {
                ensureBeforeDeadline(deadlineNanos);
                URL url = current.toURL();
                connection = (HttpURLConnection) url.openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(10000);
                int status = connection.getResponseCode();
                if (status >= 300 && status < 400) {
                    String location = connection.getHeaderField("Location");
                    connection.disconnect();
                    connection = null;
                    if (location == null || location.isEmpty() || redirects == 5) {
                        return "";
                    }
                    URI redirected = current.resolve(location);
                    URI validated = NetworkTargetPolicy.validate(redirected.toString(), "https");
                    if (!current.getHost().equalsIgnoreCase(validated.getHost())) {
                        return "";
                    }
                    current = validated;
                    continue;
                }
                if (status < 200 || status >= 300) {
                    return "";
                }
                byte[] responseBytes;
                try (InputStream input = connection.getInputStream()) {
                    responseBytes = readBoundedBytes(input, deadlineNanos);
                }
                try (BufferedReader reader = new BufferedReader(
                        new StringReader(new String(responseBytes, StandardCharsets.UTF_8)))) {
                    StringBuilder body = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        body.append(line);
                        if (appendNewline) body.append('\n');
                    }
                    return body.toString();
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
        return "";
    }
    private static byte[] readBoundedBytes(InputStream input, long deadlineNanos) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while (true) {
            ensureBeforeDeadline(deadlineNanos);
            count = input.read(buffer);
            ensureBeforeDeadline(deadlineNanos);
            if (count == -1) break;
            if (output.size() + count > MAX_SCRIPT_DOWNLOAD_BYTES) {
                throw new IOException("Remote script exceeds the 5 MB download limit.");
            }
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private static void ensureBeforeDeadline(long deadlineNanos) throws IOException {
        if (System.nanoTime() - deadlineNanos >= 0) {
            throw new IOException("Remote script download exceeded the 30 second time limit.");
        }
    }

    public static String getTextFromConnection(HttpURLConnection connection, boolean appendIndent) {
        if (connection != null) {
            try {
                connection.setReadTimeout(10000);
                final long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
                byte[] responseBytes;
                try (InputStream input = connection.getInputStream()) {
                    responseBytes = readBoundedBytes(input, deadlineNanos);
                }
                BufferedReader bufferedReader = new BufferedReader(
                        new StringReader(new String(responseBytes, StandardCharsets.UTF_8)));
                StringBuilder stringBuilder = new StringBuilder();
                String input;
                while ((input = bufferedReader.readLine()) != null) {
                    if (stringBuilder.length() + input.length() > MAX_TEXT_CHARS) return "";
                    stringBuilder.append(input);
                    if (appendIndent) stringBuilder.append('\n');
                }
                return stringBuilder.toString();
            } catch (Exception ignored) {
            } finally {
                connection.disconnect();
            }
        }
        return "";
    }

    public static BufferedImage getImageFromURL(String urlString) {
        try {
            URL url = new URL(urlString);
            HttpURLConnection connection;

            int redirects = 0;
            while (redirects < MAX_REDIRECTS) {
                redirects++;
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setUseCaches(true);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("User-Agent", CHROME_USER_AGENT);
                connection.setRequestProperty("Accept", "text/html, image/*");

                if (url.getHost().contains("imgur")) {
                    connection.setRequestProperty("Referer", "https://imgur.com/");
                }

                int responseCode = connection.getResponseCode();

                if (responseCode >= 300 && responseCode < 400) {
                    String newLocation = connection.getHeaderField("Location");
                    if (newLocation == null || newLocation.isEmpty()) {
                        return null;
                    }
                    url = new URL(url, newLocation);
                    connection.disconnect();
                    continue;
                }

                String contentType = connection.getContentType();
                if (contentType != null && contentType.startsWith("image")) {
                    try (InputStream inputStream = connection.getInputStream()) {
                        BufferedImage image = TextureUtil.readBufferedImage(inputStream);
                        connection.disconnect();
                        return image;
                    }
                }

                try (InputStream inputStream = connection.getInputStream()) {
                    String body = IOUtils.toString(inputStream, StandardCharsets.UTF_8);
                    if (body.length() > MAX_TEXT_CHARS) {
                        connection.disconnect();
                        return null;
                    }
                    String imageURL = "";

                    Matcher matcher = OGP_IMAGE_REGEX.matcher(body);
                    if (matcher.find()) {
                        imageURL = matcher.group("url");
                    } else {
                        matcher = IMG_TAG_REGEX.matcher(body);
                        if (matcher.find()) {
                            imageURL = matcher.group("url");
                        }
                    }

                    if (imageURL.isEmpty()) {
                        return null;
                    }

                    url = new URL(url, imageURL);
                    connection.disconnect();
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }
}