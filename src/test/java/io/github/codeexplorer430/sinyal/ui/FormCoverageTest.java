package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TabPane;
import javafx.scene.control.TitledPane;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Every provider's form and every Settings tab, with the longest profile name: named controls, whole labels, captures. */
@Tag("display")
class FormCoverageTest {

    private static final Path OUT = Path.of("target", "screenshots");
    private static final String LONG_NAME = "Gateway in the kitchen, old spare phone"; // 39 characters and a digit: the longest name allowed

    private final List<String> problems = new ArrayList<>();

    @Test
    void everyFormAndTabIsNamedAndWhole(@TempDir Path data) throws Exception {
        Files.createDirectories(OUT);
        try (UiFixture ui = new UiFixture(data)) {
            FxSupport.runFx(() -> {
                for (ProviderType type : ProviderType.values()) {
                    if (!type.isSimulated()) {
                        ui.context.profiles().add(type, LONG_NAME + type.ordinal());
                    }
                }
            });
            // The last profile is in use, so its long name also reaches the other pages.
            FxSupport.runFx(() -> ui.context.selectProfile(ui.context.profiles().profiles().get(5).id()));
            ui.show(1040, 720);
            for (Theme theme : Theme.values()) {
                check(ui, theme, "1040x720");
            }
            ui.show(800, 600);
            check(ui, Theme.LIGHT, "800x600");
            FxSupport.runFx(() -> ui.context.prefs().largeTextProperty().set(true));
            check(ui, Theme.LIGHT, "800x600-large");
            check(ui, Theme.CLASSIC, "800x600-large");
        }
        assertEquals(List.of(), problems);
    }

    private void check(UiFixture ui, Theme theme, String size) throws Exception {
        ui.theme(theme);
        String variant = "-" + theme.name().toLowerCase() + "-" + size;
        for (Destination d : Destination.values()) {
            ui.go(d);
            inspect(ui, "longname-" + d.name().toLowerCase() + variant);
        }
        ui.go(Destination.SETTINGS);
        TabPane tabs = ui.node("tabs");
        for (int i = 0; i < tabs.getTabs().size(); i++) {
            int tab = i;
            FxSupport.runFx(() -> tabs.getSelectionModel().select(tab));
            inspect(ui, "tab-" + i + variant);
        }
        FxSupport.runFx(() -> tabs.getSelectionModel().select(1));
        ListView<ProviderProfile> list = ui.node("profileList");
        // A cell wider than the list is cut without an ellipsis, together with its "LIVE" or "in use" mark.
        if (FxSupport.onFx(() -> list.lookupAll(".list-cell").stream().anyMatch(c -> c.getLayoutBounds().getWidth() > list.getWidth()))) {
            problems.add("profile list" + variant + ": a name is wider than the list");
        }
        for (int i = 0; i < list.getItems().size(); i++) {
            int profile = i;
            FxSupport.runFx(() -> list.getSelectionModel().select(profile));
            String name = "form-" + list.getItems().get(i).type().name().toLowerCase();
            inspect(ui, name + variant);
            if (FxSupport.onFx(() -> {
                Node button = ui.node0("removeProfileButton");
                if (size.endsWith("-large")) { // the window is too low for the list and its buttons: the tab scrolls
                    ((ScrollPane) ui.node0("providersScroll")).setVvalue(1);
                    ui.scene.getRoot().layout();
                }
                return button.localToScene(button.getBoundsInLocal()).getMaxY() > tabs.localToScene(tabs.getLayoutBounds()).getMaxY();
            })) {
                problems.add(name + variant + ": the buttons under it are cut");
            }
            FxSupport.runFx(() -> {
                if (ui.node0("advancedPane") instanceof TitledPane pane) {
                    pane.setExpanded(true);
                }
                ui.scene.getRoot().applyCss();
                ui.scene.getRoot().layout();
                ((ScrollPane) ui.node0("providerFormScroll")).setVvalue(1);
            });
            inspect(ui, name + "-end" + variant);
            FxSupport.runFx(() -> {
                ((ScrollPane) ui.node0("providerFormScroll")).setVvalue(0);
                ((ScrollPane) ui.node0("providersScroll")).setVvalue(0);
            });
        }
    }

    private void inspect(UiFixture ui, String name) throws Exception {
        ScreenshotMatrixTest.shoot(ui, OUT.resolve("state-" + name + ".png"));
        problems.addAll(KeyboardAccessTest.unnamed(ui, name));
        problems.addAll(FxSupport.onFx(() -> ScaledLayoutTest.truncatedTexts(ui.scene.getRoot(), name)));
        problems.addAll(FxSupport.onFx(() -> ScaledLayoutTest.outsidePanel(ui.scene.getRoot(), name)));
    }
}
