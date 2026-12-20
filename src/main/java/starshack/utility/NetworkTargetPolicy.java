package starshack.utility;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Restricts script-originated network connections to public Internet endpoints.
 * This is a best-effort DNS check; Java's URL/WebSocket clients resolve again
 * when connecting, so it is not a complete defence against DNS rebinding.
 */
public final class NetworkTargetPolicy {
    private static final AtomicInteger DNS_THREAD_NUMBER = new AtomicInteger();
    private static final ThreadPoolExecutor DNS_EXECUTOR = new ThreadPoolExecutor(
            2, 2, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<Runnable>(2),
            new ThreadFactory() {
                @Override
                public Thread newThread(Runnable runnable) {
                    Thread thread = new Thread(runnable, "StarShack-NetworkDNS-" + DNS_THREAD_NUMBER.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                }
            }, new ThreadPoolExecutor.AbortPolicy());

    private NetworkTargetPolicy() {
    }

    public static URI validate(String value, String requiredScheme) {
        URI uri = validateSyntax(value, requiredScheme);
        try {
            validatePublicAddresses(uri);
            return uri;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid or unresolvable network URL.", ex);
        }
    }

    public static URI validateSyntax(String value, String requiredScheme) {
        try {
            if (value == null || value.length() > 2048) {
                throw new IllegalArgumentException("Network URL is missing or too long.");
            }
            URI uri = new URI(value);
            if (!requiredScheme.equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || uri.getHost().isEmpty()
                    || uri.getUserInfo() != null
                    || uri.getFragment() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)) {
                throw new IllegalArgumentException("Only public " + requiredScheme.toUpperCase()
                        + " endpoints on port 443 are allowed.");
            }
            return uri;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid network URL.", ex);
        }
    }

    public static URI validateHttpTarget(String value) {
        try {
            if (value == null || value.length() > 2048) {
                throw new IllegalArgumentException("Network URL is missing or too long.");
            }
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            int defaultPort;
            if ("https".equalsIgnoreCase(scheme)) {
                defaultPort = 443;
            } else if ("http".equalsIgnoreCase(scheme)) {
                defaultPort = 80;
            } else {
                throw new IllegalArgumentException("Only HTTP and HTTPS image URLs are allowed.");
            }
            if (uri.getHost() == null || uri.getHost().isEmpty()
                    || uri.getUserInfo() != null || uri.getFragment() != null
                    || (uri.getPort() != -1 && uri.getPort() != defaultPort)) {
                throw new IllegalArgumentException("Only public HTTP/HTTPS endpoints on their standard ports are allowed.");
            }
            validatePublicAddresses(uri);
            return uri;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid or unresolvable network URL.", ex);
        }
    }

    private static void validatePublicAddresses(final URI uri) throws Exception {
        Future<InetAddress[]> lookup = DNS_EXECUTOR.submit(new java.util.concurrent.Callable<InetAddress[]>() {
            @Override
            public InetAddress[] call() throws Exception {
                return InetAddress.getAllByName(uri.getHost());
            }
        });
        final InetAddress[] addresses;
        try {
            addresses = lookup.get(3, TimeUnit.SECONDS);
        } catch (TimeoutException ex) {
            lookup.cancel(true);
            throw new IllegalArgumentException("DNS lookup timed out.", ex);
        } catch (ExecutionException ex) {
            throw new IllegalArgumentException("Host could not be resolved.", ex.getCause());
        } catch (InterruptedException ex) {
            lookup.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("DNS lookup interrupted.", ex);
        }
        if (addresses.length == 0) throw new IllegalArgumentException("Host did not resolve.");
        for (InetAddress address : addresses) {
            if (!isPublicAddress(address)) {
                throw new IllegalArgumentException("Local, private, or reserved network targets are blocked.");
            }
        }
    }

    public static void validateHeader(String name, String value, int maxNameLength, int maxValueLength) {
        if (name == null || value == null || name.isEmpty() || name.length() > maxNameLength || value.length() > maxValueLength) {
            throw new IllegalArgumentException("Invalid or excessive network header.");
        }
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            boolean token = (ch >= '0' && ch <= '9') || (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z') || "!#$%&'*+-.^_`|~".indexOf(ch) >= 0;
            if (!token) throw new IllegalArgumentException("Invalid network header name.");
        }
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if ((ch < 32 && ch != '\t') || ch == 127) throw new IllegalArgumentException("Invalid network header value.");
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if ("host".equals(lower) || "content-length".equals(lower) || "transfer-encoding".equals(lower) || "connection".equals(lower) || "proxy-authorization".equals(lower) || "proxy-connection".equals(lower) || "upgrade".equals(lower) || "sec-websocket-key".equals(lower) || "sec-websocket-version".equals(lower) || "sec-websocket-extensions".equals(lower) || "sec-websocket-protocol".equals(lower)) {
            throw new IllegalArgumentException("The " + name + " header is controlled by the network client.");
        }
    }

    private static boolean isPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress()
                || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }

        byte[] b = address.getAddress();
        if (address instanceof Inet4Address) {
            int a = b[0] & 255, c = b[1] & 255, d = b[2] & 255;
            if (a == 0 || a == 10 || a == 127 || a >= 224) return false;
            if (a == 100 && c >= 64 && c <= 127) return false;
            if (a == 169 && c == 254) return false;
            if (a == 172 && c >= 16 && c <= 31) return false;
            if (a == 192 && (c == 0 || c == 168)) return false;
            if (a == 192 && c == 88 && d == 99) return false;
            if (a == 192 && c == 0 && d == 2) return false;
            if (a == 198 && (c == 18 || c == 19 || c == 51)) return false;
            if (a == 203 && c == 0 && d == 113) return false;
            if (a == 240) return false;
            return true;
        }

        if (address instanceof Inet6Address) {
            // Permit only global-unicast 2000::/3. Exclude documentation and
            // transition/special-purpose ranges from this broad allocation.
            int first = b[0] & 255;
            if ((first & 0xE0) != 0x20) return false;
            if (first == 0x20 && (b[1] & 255) == 0x01) {
                int second = b[2] & 255;
                if (second <= 0x01 || second == 0x0D) return false;
            }
            if (first == 0x20 && (b[1] & 255) == 0x02) return false; // 6to4
            if (first == 0x3F && (b[1] & 255) == 0xFF) return false; // documentation
            return true;
        }
        return false;
    }
}
