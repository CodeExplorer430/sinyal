package io.github.codeexplorer430.sinyal.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Files that Sinyal leaves in its data folder and never touches again by itself. Only these, and never through a link. */
public final class LeftoverFiles {

    /** The names that {@link JsonFileStore} gives to its copies of Sinyal's three files. */
    private static final Pattern COPY = Pattern.compile("(settings|templates|history)\\.json\\.corrupt-\\d+(-\\d+)?");

    private LeftoverFiles() {
    }

    /** @param history whether history.json is one too: a file from before, while saving is off */
    public static List<Path> find(Path folder, boolean history) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(f -> COPY.matcher(name(f)).matches() || history && name(f).equals("history.json"))
                    .filter(f -> Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS)).sorted().toList();
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    /** @return those that are still there */
    public static List<Path> delete(List<Path> leftovers) {
        return leftovers.stream().filter(f -> {
            try {
                Files.deleteIfExists(f); // a link that took its place in the meantime goes itself, not what it leads to
                return false;
            } catch (IOException e) {
                return true;
            }
        }).toList();
    }

    private static String name(Path file) {
        return file.getFileName().toString();
    }
}
