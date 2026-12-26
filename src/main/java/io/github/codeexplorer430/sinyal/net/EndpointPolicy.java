package io.github.codeexplorer430.sinyal.net;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Pattern;

/**
 * Lexical checks on a user-entered provider address. No DNS lookups happen here.
 * https is always fine; plain http only for loopback, because every provider call carries
 * credentials (ADR 0013). User info, query strings, fragments and link-local addresses are refused, and with those the
 * usual metadata address 169.254.169.254. Other metadata addresses, private ranges and names that lead there pass over
 * https: enough on a desktop, not on a server that takes addresses from others (risk notes, REQ-10).
 */
public final class EndpointPolicy {

    private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");

    private EndpointPolicy() {
    }

    /** Returns a normalized base URI (no trailing slash) or throws with a user-facing reason. */
    public static URI parse(String raw) {
        String text = raw == null ? "" : raw.strip();
        if (text.isEmpty() || text.chars().anyMatch(c -> Character.isISOControl(c) || Character.isWhitespace(c))) {
            throw new IllegalArgumentException("Enter a server address without spaces.");
        }
        URI uri;
        try {
            uri = new URI(text);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("The server address is not a valid URL.");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(java.util.Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IllegalArgumentException("The address must start with http:// or https://.");
        }
        if (uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException("Do not put a username or password in the address.");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Remove the ? query or # fragment from the address.");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("The address needs a host name or IP.");
        }
        int port = uri.getPort();
        if (port != -1 && (port < 1 || port > 65535)) {
            throw new IllegalArgumentException("The port must be between 1 and 65535.");
        }
        if (isLinkLocal(host)) {
            throw new IllegalArgumentException("Link-local and metadata addresses are not allowed.");
        }
        if (scheme.equals("http") && !isLoopback(host)) {
            throw new IllegalArgumentException("Plain http would show your password to the network, so it is only "
                    + "allowed for this computer (localhost). Use https, or a tunnel to localhost.");
        }
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if (path.contains("..") || path.contains("//")) {
            throw new IllegalArgumentException("The address path is not valid.");
        }
        return URI.create(scheme + "://" + uri.getRawAuthority() + path);
    }

    /** Null when {@link #parse} accepts the address, otherwise the reason to show. */
    public static String problem(String raw) {
        try {
            parse(raw);
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    /** This computer only: localhost, 127.0.0.0/8 or ::1. */
    public static boolean isLoopback(String host) {
        return host.equalsIgnoreCase("localhost") || host.equals("::1") || host.equals("[::1]")
                || host.startsWith("127.") && IPV4.matcher(host).matches();
    }

    private static boolean isLinkLocal(String host) {
        if (IPV4.matcher(host).matches()) {
            return host.startsWith("169.254.");
        }
        String h = host.startsWith("[") ? host.substring(1, host.length() - 1) : host;
        if (h.contains(":")) {
            try {
                InetAddress address = InetAddress.getByName(h); // IP literal: no DNS lookup
                return address.isLinkLocalAddress();
            } catch (java.net.UnknownHostException e) {
                return true;
            }
        }
        return false;
    }
}
