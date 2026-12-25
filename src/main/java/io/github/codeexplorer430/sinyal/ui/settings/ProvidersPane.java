package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.ui.AppContext;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.Scrolling;
import java.util.Arrays;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * SMS providers: named profiles on the left, the selected profile's form on the right. The summary on top
 * stays put and the two sides scroll on their own, so it is always clear which profile is being edited. Only where
 * the window is too low for that does the whole tab scroll.
 */
public final class ProvidersPane extends ScrollPane {

    private final AppContext context;
    private final ListView<ProviderProfile> list = new ListView<>();
    private final ProfileForm form;
    private final AllowListPanel allowed;
    private final Button duplicate = new Button("Duplicate");
    private final Button remove = new Button("Remove");
    private boolean switching;

    public ProvidersPane(AppContext context) {
        this.context = context;
        list.setItems(context.profiles().profiles());
        form = new ProfileForm(context, list::refresh);
        allowed = new AllowListPanel(context);
        build();
    }

    private void build() {
        list.setId("profileList");
        list.setAccessibleText("Provider profiles");
        list.setPrefSize(236, 300);
        VBox.setVgrow(list, Priority.ALWAYS);
        list.setCellFactory(v -> new ListCell<>() {
            { // as wide as the list, so a long name wraps and its LIVE or "in use" mark stays readable
                setPrefWidth(0);
                setWrapText(true);
            }

            @Override
            protected void updateItem(ProviderProfile p, boolean empty) {
                super.updateItem(p, empty);
                boolean selected = p != null && p.equals(context.profiles().selected());
                boolean armed = p != null && context.liveMode().isArmedFor(p);
                setText(empty || p == null ? null : p.alias() + (armed ? "  • LIVE" : selected ? "  • in use" : ""));
            }
        });
        MenuButton add = new MenuButton("Add provider");
        add.setId("addProfileButton");
        add.getStyleClass().add("button");
        Arrays.stream(ProviderType.values()).filter(t -> !t.isSimulated()).forEach(type -> {
            MenuItem item = new MenuItem(type.displayName());
            item.setOnAction(e -> addProfile(type));
            add.getItems().add(item);
        });
        duplicate.setMinWidth(Region.USE_PREF_SIZE);
        remove.setMinWidth(Region.USE_PREF_SIZE);
        duplicate.setId("duplicateProfileButton");
        remove.setId("removeProfileButton");
        remove.getStyleClass().add("danger");
        duplicate.setOnAction(e -> duplicateSelected());
        remove.setOnAction(e -> removeSelected());
        VBox left = new VBox(8, new HBox(8, add), list, new HBox(8, duplicate, remove));
        left.getStyleClass().add("panel");
        left.setMinWidth(Region.USE_PREF_SIZE); // as wide as its buttons need
        VBox right = new VBox(10, new Banner(Banner.Tone.INFO, "Saving does not turn live sending on",
                "Switching providers, editing the one in use or removing any turns live sending off. Secrets stay in memory for this session."),
                form, allowed);
        ScrollPane scroll = new ScrollPane(right);
        scroll.setId("providerFormScroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("page-scroll");
        HBox.setHgrow(scroll, Priority.ALWAYS);
        HBox columns = new HBox(16, left, scroll);
        VBox.setVgrow(columns, Priority.ALWAYS);
        VBox whole = new VBox(12, form.summary(), columns);
        whole.setStyle("-fx-padding: 16 0 0 0;");
        setContent(whole);
        setId("providersScroll");
        setFitToWidth(true);
        setFitToHeight(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        getStyleClass().add("page-scroll");
        context.setAllowListOpener(() -> {
            list.getSelectionModel().select(context.profiles().selected()); // the list belongs to the provider in use
            Platform.runLater(() -> { // a page that was never open is on screen only after this
                Scrolling.toTop(scroll, allowed.field());
                Scrolling.toTop(this, allowed.field());
                allowed.field().requestFocus();
            });
        });
        list.getSelectionModel().selectedItemProperty().addListener((o, old, now) -> {
            if (now != null && !switching && !now.id().equals(form.profileId())) {
                boolean stillThere = context.profiles().find(form.profileId()).isPresent();
                if (stillThere && !discardEdits()) {
                    reselectCurrent();
                    return;
                }
                form.load(now);
            }
            updateButtons();
        });
        context.profiles().profiles().addListener((javafx.collections.ListChangeListener<ProviderProfile>) c -> {
            list.refresh();
            if (context.profiles().find(form.profileId()).isEmpty()) { // removed or reset: its unsaved edits go with it
                list.getSelectionModel().select(0);
                form.load(context.profiles().profiles().get(0));
            }
        });
        context.setTypedCredentialsForgetter(form::forgetTyped);
        context.setUnsavedEdits("providers", () -> form.isDirty() ? "the provider \"" + oldAlias() + "\"" : "");
        context.sendingProperty().addListener((o, a, b) -> updateButtons());
        context.profiles().selectedProperty().addListener((o, a, b) -> {
            list.refresh();
            updateButtons();
        });
        context.liveMode().armedProfileIdProperty().addListener((o, a, b) -> list.refresh());
        list.getSelectionModel().select(context.profiles().selected());
        form.load(context.profiles().selected());
        updateButtons();
    }

    /** The part of the help about the provider in the form. */
    public String helpTitle() {
        return form.helpTitle();
    }

    private String oldAlias() {
        return context.profiles().find(form.profileId()).map(ProviderProfile::alias).orElse("this profile");
    }

    private void reselectCurrent() {
        switching = true;
        context.profiles().find(form.profileId()).ifPresent(p -> list.getSelectionModel().select(p));
        switching = false;
    }

    private void updateButtons() {
        ProviderProfile p = list.getSelectionModel().getSelectedItem();
        boolean sim = p == null || p.type().isSimulated();
        duplicate.setDisable(sim);
        remove.setDisable(sim || context.sendingProperty().get() && p.id().equals(context.profiles().selected().id()));
    }

    /** Asks before unsaved edits are lost, once and before anything changes. @return false if the user keeps them */
    private boolean discardEdits() {
        if (form.isDirty()) {
            if (!context.dialogs().confirm(list, "Discard your changes?",
                    "You have unsaved edits to \"" + oldAlias() + "\".", "Discard changes")) {
                return false;
            }
            context.profiles().find(form.profileId()).ifPresent(form::load);
        }
        return true;
    }

    private void addProfile(ProviderType type) {
        if (!discardEdits()) {
            return;
        }
        String alias = type.displayName();
        int n = 2;
        while (context.profiles().checkAlias(alias, null) != null && n < 100) {
            alias = type.displayName() + " " + n++;
        }
        var result = context.profiles().add(type, alias);
        if (result.isValid()) {
            list.getSelectionModel().select(result.value());
            form.load(result.value());
            context.toastWhenSettingsSaved("Added " + result.value().alias());
        } else {
            context.dialogs().inform(list, "Could not add provider", result.error());
        }
    }

    private void duplicateSelected() {
        ProviderProfile p = list.getSelectionModel().getSelectedItem();
        if (!discardEdits()) {
            return;
        }
        var result = p == null ? null : context.profiles().duplicate(p.id());
        if (result != null && result.isValid()) {
            list.getSelectionModel().select(result.value());
            context.toastWhenSettingsSaved("Duplicated without credentials");
        } else if (result != null) {
            context.dialogs().inform(list, "Could not duplicate", result.error());
        }
    }

    private void removeSelected() {
        ProviderProfile p = list.getSelectionModel().getSelectedItem();
        if (p == null || !context.dialogs().confirm(remove, "Remove \"" + p.alias() + "\"?",
                "The profile and any credentials held in memory for it are removed.", "Remove profile")) {
            return;
        }
        var removed = context.profiles().remove(p.id());
        if (!removed.isValid()) {
            context.dialogs().inform(remove, "Could not remove", removed.error());
            return;
        }
        context.liveMode().disarm();
        context.secrets().clearProfile(p.id());
        list.getSelectionModel().select(context.profiles().selected());
        form.load(context.profiles().selected());
        context.toastWhenSettingsSaved("Removed " + p.alias());
    }
}
