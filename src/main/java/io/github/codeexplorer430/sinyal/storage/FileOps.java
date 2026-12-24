package io.github.codeexplorer430.sinyal.storage;

import java.io.IOException;
import java.nio.file.Path;

/** File access seam so tests can inject interrupted writes. */
public interface FileOps {

    byte[] read(Path file, int maxBytes) throws IOException;

    /** Writes the whole file or leaves the old one untouched. */
    void writeAtomically(Path target, byte[] data) throws IOException;

    void moveAside(Path file, Path destination) throws IOException;

    void deleteIfExists(Path file) throws IOException;
}
