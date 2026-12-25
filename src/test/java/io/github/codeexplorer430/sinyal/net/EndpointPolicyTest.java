package io.github.codeexplorer430.sinyal.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EndpointPolicyTest {

    @ParameterizedTest
    @ValueSource(strings = {"http://127.0.0.1:1401", "http://localhost:8080", "http://[::1]:8080",
            "https://192.168.1.20:8443", "https://10.0.0.5", "https://api.sms-gate.app/3rdparty/v1", "https://example.com"})
    void accepts(String url) {
        EndpointPolicy.parse(url);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "ftp://host", "file:///etc/passwd", "http://example.com", "http://8.8.8.8",
            "http://user:pw@127.0.0.1", "http://127.0.0.1?token=1", "http://127.0.0.1#x", "http://169.254.169.254",
            "https://169.254.169.254/latest", "https://[fe80::1]", "http://127.0.0.1:0", "http://127.0.0.1:70000",
            "http://127.0.0.1/a/../b", "http://127.0.0.1//x", "http://", "not a url", "http://172.32.0.1",
            "http://192.168.1.20:8080", "http://10.0.0.5", "http://172.16.0.1:80", "http://127.0.0.1.example.com",
            "http://127.999.0.1", "http://localhost.example.com", "http://phone.local:8080", "http://[fd00::1]:8080"})
    void rejects(String url) {
        assertThrows(IllegalArgumentException.class, () -> EndpointPolicy.parse(url));
    }

    @Test
    void normalizesTrailingSlashes() {
        assertEquals("http://127.0.0.1:8080/api", EndpointPolicy.parse("http://127.0.0.1:8080/api/").toString());
    }
}
