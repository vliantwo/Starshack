package starshack.script.model;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;

/**
 * Restricts script-originated network connections to public Internet endpoints.
 * This is a best-effort DNS check; Java's URL/WebSocket clients resolve again
 * when connecting, so it is not a complete defence against DNS rebinding.
 */
final class NetworkTargetPolicy {
    private NetworkTargetPolicy() {
    }

    static URI validate(String value, String requiredScheme) {
        try {
            if (value == null || value.length() > 2048) throw new IllegalArgumentException("Network URL is missing or too long.");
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

            InetAddress[] addresses = InetAddress.getAllByName(uri.getHost());
            if (addresses.length == 0) {
                throw new IllegalArgumentException("Host did not resolve.");
            }
            for (InetAddress address : addresses) {
                if (!isPublicAddress(address)) {
                    throw new IllegalArgumentException("Local, private, or reserved network targets are blocked.");
                }
            }
            return uri;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid or unresolvable network URL.", ex);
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
                if (second == 0x00 || second == 0x02 || second == 0x0D) return false;
            }
            if (first == 0x20 && (b[1] & 255) == 0x02) return false; // 6to4
            if (first == 0x3F && (b[1] & 255) == 0xFF) return false; // documentation
            return true;
        }
        return false;
    }
}
