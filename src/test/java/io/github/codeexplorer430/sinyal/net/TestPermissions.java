package io.github.codeexplorer430.sinyal.net;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

/** Owner/group/other permissions for test files. Windows has none, so there the files keep what the folder gives them. */
public final class TestPermissions {

    /** False on Windows: tests then leave out the assertions about permission bits, and only those. */
    public static final boolean POSIX = FileSystems.getDefault().supportedFileAttributeViews().contains("posix");

    private TestPermissions() {
    }

    public static void set(Path file, String permissions) throws IOException {
        if (POSIX) {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString(permissions));
        }
    }
}
