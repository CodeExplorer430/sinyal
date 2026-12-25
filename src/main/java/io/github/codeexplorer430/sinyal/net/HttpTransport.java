package io.github.codeexplorer430.sinyal.net;

import java.io.IOException;

/** The only place that talks HTTP. Tests inject doubles; production uses {@link JdkHttpTransport}. */
public interface HttpTransport {

    /**
     * @throws ConnectFailure when no connection was made (nothing was sent)
     * @throws IOException on anything after connecting (the request may have been processed)
     */
    HttpReply post(HttpCall call) throws IOException;

    /** The same for a request without a body. Only {@code ConnectionTest} uses it. */
    HttpReply get(HttpCall call) throws IOException;

    /** Raised when the request never left: safe to report as "unavailable", not "unknown". */
    final class ConnectFailure extends IOException {
        private static final long serialVersionUID = 1L;

        public ConnectFailure(String message) {
            super(message);
        }
    }
}
