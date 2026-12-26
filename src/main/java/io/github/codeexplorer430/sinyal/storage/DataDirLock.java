package io.github.codeexplorer430.sinyal.storage;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.Set;

/** Single-writer protection: one running Sinyal per data folder. The OS drops the lock if we crash. */
public final class DataDirLock implements AutoCloseable {

    private final FileChannel channel;
    private final FileLock lock;

    private DataDirLock(FileChannel channel, FileLock lock) {
        this.channel = channel;
        this.lock = lock;
    }

    /** Empty when another process (or this JVM) already holds the folder. */
    public static Optional<DataDirLock> tryAcquire(Path dir) throws IOException {
        NioFileOps.createDirectory(dir);
        Path file = dir.resolve("sinyal.lock");
        FileChannel channel = FileChannel.open(file, Set.of(StandardOpenOption.CREATE, StandardOpenOption.WRITE),
                NioFileOps.ownerOnly(file, NioFileOps.FILE));
        try {
            FileLock lock = channel.tryLock();
            if (lock == null) {
                channel.close();
                return Optional.empty();
            }
            return Optional.of(new DataDirLock(channel, lock));
        } catch (OverlappingFileLockException e) {
            channel.close();
            return Optional.empty();
        }
    }

    @Override
    public void close() throws IOException {
        lock.release();
        channel.close();
    }

    /** For the end of the program: if it fails, the system drops the lock with the process. */
    public void release() {
        try {
            close();
        } catch (IOException e) {
            // see above
        }
    }
}
