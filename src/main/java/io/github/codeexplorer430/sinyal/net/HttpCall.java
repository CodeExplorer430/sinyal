package io.github.codeexplorer430.sinyal.net;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;

/** One outgoing request; a GET has no content type and no body. Credentials travel in headers or the body, never in the URI. */
public record HttpCall(URI uri, String contentType, byte[] body, String authorization, Duration timeout) {

    public static final int MAX_RESPONSE_BYTES = 64 * 1024;

    public static String basic(String user, String secret) {
        return "Basic " + Base64.getEncoder().encodeToString((user + ":" + secret).getBytes(StandardCharsets.UTF_8));
    }

    /** application/x-www-form-urlencoded body. */
    public static byte[] form(Map<String, String> fields) {
        StringJoiner joiner = new StringJoiner("&");
        new LinkedHashMap<>(fields).forEach((k, v) -> joiner.add(
                java.net.URLEncoder.encode(k, StandardCharsets.UTF_8) + "="
                        + java.net.URLEncoder.encode(v, StandardCharsets.UTF_8)));
        return joiner.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public String toString() {
        return "HttpCall[" + uri.getScheme() + "://" + uri.getAuthority() + " redacted]";
    }
}
