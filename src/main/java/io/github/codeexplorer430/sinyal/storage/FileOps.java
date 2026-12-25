package io.github.codeexplorer430.sinyal.storage;

import java.io.IOException;
import java.nio.file.Path;

/** File access seam so tests can inject interrupted writes. */
public interface FileOps {

    /** The file can be read but is larger than any file Sinyal writes. */
    final class TooLargeException extends IOException {
        private static final long serialVersionUID = 1L;

        TooLargeException(int maxBytes) {
            super("File is larger than " + maxBytes + " bytes");
        }
    }

    /** @throws TooLargeException when there is more than {@code maxBytes} */
    byte[] read(Path file, int maxBytes) throws IOException;

    /** Writes the whole file or leaves the old one untouched. */
    void writeAtomically(Path target, byte[] data) throws IOException;

    /** Never replaces an existing file. */
    void moveAside(Path file, Path destination) throws IOException;

    void deleteIfExists(Path file) throws IOException;
}
