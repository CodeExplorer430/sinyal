package io.github.codeexplorer430.sinyal.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;

/** Temp file + fsync + atomic move; owner-only permissions where the OS supports them. */
public final class NioFileOps implements FileOps {

    static final String FILE = "rw-------";

    public NioFileOps() {
        // stateless
    }

    @Override
    public byte[] read(Path file, int maxBytes) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            byte[] data = in.readNBytes(maxBytes + 1);
            if (data.length > maxBytes) {
                throw new TooLargeException(maxBytes);
            }
            return data;
        }
    }

    @Override
    public void writeAtomically(Path target, byte[] data) throws IOException {
        Path dir = target.toAbsolutePath().getParent();
        createDirectory(dir);
        Path temp = dir.resolve(target.getFileName() + ".tmp-" + System.nanoTime());
        try {
            try (FileChannel channel = FileChannel.open(temp, Set.of(StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE),
                    ownerOnly(temp, FILE))) {
                ByteBuffer buffer = ByteBuffer.wrap(data);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(temp);
            throw e;
        }
    }

    @Override
    public void moveAside(Path file, Path destination) throws IOException {
        Files.move(file, destination);
    }

    @Override
    public void deleteIfExists(Path file) throws IOException {
        Files.deleteIfExists(file);
    }

    /** Makes the folder for its owner only. One that exists keeps its rights: the user may share it. */
    static void createDirectory(Path dir) throws IOException {
        if (Files.isDirectory(dir)) {
            return;
        }
        Path parent = dir.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try {
            Files.createDirectory(dir, ownerOnly(dir, "rwx------"));
        } catch (FileAlreadyExistsException e) {
            if (!Files.isDirectory(dir)) { // otherwise another Sinyal was faster
                throw e;
            }
        }
    }

    /** Rights that a new file or folder has from the start. */
    static FileAttribute<?>[] ownerOnly(Path path, String rights) {
        // shortcut: non-POSIX file systems (Windows) rely on the per-user profile folder ACL
        return path.getFileSystem().supportedFileAttributeViews().contains("posix")
                ? new FileAttribute<?>[] {PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(rights))}
                : new FileAttribute<?>[0];
    }

    /** For a file that may be from before; a new one is made with {@link #ownerOnly}. */
    static void restrictFile(Path file) {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString(FILE));
        } catch (UnsupportedOperationException | IOException e) {
            // shortcut: see ownerOnly
        }
    }
}
