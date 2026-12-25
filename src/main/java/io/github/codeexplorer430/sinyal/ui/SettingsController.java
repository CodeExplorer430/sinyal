package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.ui.settings.AboutPane;
import io.github.codeexplorer430.sinyal.ui.settings.AdvancedPane;
import io.github.codeexplorer430.sinyal.ui.settings.AppearancePane;
import io.github.codeexplorer430.sinyal.ui.settings.GeneralPane;
import io.github.codeexplorer430.sinyal.ui.settings.MessagingPane;
import io.github.codeexplorer430.sinyal.ui.settings.PrivacyPane;
import io.github.codeexplorer430.sinyal.ui.settings.ProvidersPane;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;

/** Settings: seven tabs, each its own small class. All of them scroll as one page except the provider editor. */
public final class SettingsController {

    static final String PROVIDERS = "SMS providers";

    private final AppContext context;

    @FXML private TabPane tabs;

    public SettingsController(AppContext context) {
        this.context = context;
    }

    @FXML
    private void initialize() {
        add("General", new GeneralPane(context));
        ProvidersPane providers = new ProvidersPane(context);
        addFixed(PROVIDERS, providers);
        context.setSettingsHelp(() -> PROVIDERS.equals(tabs.getSelectionModel().getSelectedItem().getText()) ? providers.helpTitle() : "");
        add("Messaging", new MessagingPane());
        add("Appearance", new AppearancePane(context));
        add("Privacy", new PrivacyPane(context));
        add("Advanced", new AdvancedPane(context));
        add("About", new AboutPane());
        tabs.getTabs().forEach(t -> t.setId("tab-" + t.getText().toLowerCase(java.util.Locale.ROOT).replace(' ', '-')));
        context.settingsTabProperty().addListener((o, a, title) -> select(title));
        select(context.settingsTabProperty().get());
    }

    private void select(String title) {
        tabs.getTabs().stream().filter(t -> t.getText().equals(title)).findFirst()
                .ifPresent(tabs.getSelectionModel()::select);
    }

    private void add(String title, Node content) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("page-scroll");
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        content.getStyleClass().add("settings-section");
        content.setStyle("-fx-padding: 16 0 16 0;");
        tabs.getTabs().add(new Tab(title, scroll));
    }

    /** For a page that scrolls its own parts. */
    private void addFixed(String title, Node content) {
        content.setStyle("-fx-padding: 16 0 0 0;");
        tabs.getTabs().add(new Tab(title, content));
    }
}
