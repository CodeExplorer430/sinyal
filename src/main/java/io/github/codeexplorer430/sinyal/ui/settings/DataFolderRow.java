package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.storage.LeftoverFiles;
import io.github.codeexplorer430.sinyal.ui.AppContext;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.Copying;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import javafx.scene.control.Button;
import javafx.scene.layout.FlowPane;

/** What can be done with the data folder: open it, copy its path, and delete what Sinyal left there. */
final class DataFolderRow extends FlowPane {

    /** More names than this would not fit a small screen. */
    private static final int NAMES = 12;

    private final AppContext context;
    private final Path folder;
    private final Button delete = button("deleteLeftoversButton", "Delete leftover files…");

    DataFolderRow(AppContext context, Path folder) {
        super(10, 8);
        this.context = context;
        this.folder = folder.toAbsolutePath();
        Button open = button("openFolderButton", "Open data folder");
        open.setOnAction(e -> context.dialogs().openFolder(this.folder,
                () -> context.toast(Banner.Tone.WARN, "The folder could not be opened. Copy its path and open it yourself.")));
        Button copy = button("copyPathButton", "Copy path");
        copy.setOnAction(e -> {
            Copying.text(this.folder.toString());
            context.toast("Path copied");
        });
        delete.setOnAction(e -> deleteLeftovers());
        getChildren().addAll(open, copy, delete);
    }

    private static Button button(String id, String text) {
        Button button = new Button(text);
        button.setId(id);
        button.setMinWidth(USE_PREF_SIZE);
        return button;
    }

    private void deleteLeftovers() {
        List<Path> found;
        try {
            found = LeftoverFiles.find(folder, context.history().hasLeftoverFile());
        } catch (IOException e) {
            context.toast(Banner.Tone.WARN, "The data folder could not be read.");
            return;
        }
        if (found.isEmpty()) {
            context.toast("There are no leftover files");
            return;
        }
        if (!context.dialogs().confirm(delete, "Delete " + count(found.size()) + "?", names(found)
                + (context.history().hasLeftoverFile() ? "\n\nhistory.json holds the history from when saving was on." : "")
                + "\n\nA copy may be the only place where a template, a provider or a history entry still is that Sinyal could not read. "
                + "This cannot be undone.", "Delete files")) {
            return;
        }
        List<Path> left = LeftoverFiles.delete(found);
        found.stream().filter(f -> !left.contains(f)).forEach(f -> context.forgetNoticesAbout(f.getFileName().toString()));
        if (left.isEmpty()) {
            context.toast(count(found.size()) + " deleted");
        } else {
            context.dialogs().inform(delete, count(left.size()) + " could not be deleted", names(left)
                    + "\n\nAnother program may be using " + (left.size() == 1 ? "it" : "them") + ". \"Open data folder\" shows where to look.");
        }
    }

    private static String count(int files) {
        return files + (files == 1 ? " leftover file" : " leftover files");
    }

    private static String names(List<Path> files) {
        return files.stream().limit(NAMES).map(f -> f.getFileName().toString()).collect(Collectors.joining("\n"))
                + (files.size() > NAMES ? "\nand " + (files.size() - NAMES) + " more" : "");
    }
}
