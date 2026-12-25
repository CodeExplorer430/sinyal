package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.Icons;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.Map;
import javafx.animation.PauseTransition;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/** The window frame: collapsible rail, mode indicator, page host and toast layer. */
public final class ShellController {

    private static final double COMPACT_WIDTH = 900;
    private static final double WIDE = 216;
    private static final double WIDE_LARGE_TEXT = 262; // "Collapse menu" must stay whole at 19 px
    private static final double NARROW = 68;
    private static final PseudoClass NARROW_MENU = PseudoClass.getPseudoClass("narrow");

    private final AppContext context;
    private final Map<Destination, Node> views = new EnumMap<>(Destination.class);
    private final Map<Destination, ToggleButton> buttons = new EnumMap<>(Destination.class);
    private final ToggleGroup group = new ToggleGroup();
    private final DoubleProperty railWidth = new SimpleDoubleProperty(WIDE);
    private boolean manualCollapse;
    private boolean narrowWindow;
    private Label brandName;
    private StackPane modeBox;
    private Label modeLabel;
    private Button themeButton;
    private Button collapseButton;

    @FXML private BorderPane frame;
    @FXML private VBox rail;
    @FXML private VBox main;
    @FXML private StackPane content;
    @FXML private VBox toastLayer;

    public ShellController(AppContext context) {
        this.context = context;
    }

    @FXML
    private void initialize() {
        buildRail();
        main.getChildren().add(0, new NoticeArea(context.notices(), () -> content.getChildren().get(0).requestFocus()));
        railWidth.addListener((o, a, w) -> {
            rail.setPrefWidth(w.doubleValue());
            rail.setMinWidth(w.doubleValue());
            rail.setMaxWidth(w.doubleValue());
        });
        railWidth.set(WIDE);
        group.selectedToggleProperty().addListener((obs, old, now) -> {
            if (now == null && old != null) {
                old.setSelected(true); // a destination always stays selected
            }
        });
        context.destinationProperty().addListener((obs, old, now) -> {
            show(now);
            if (now == Destination.COMPOSE) {
                toastLayer.getChildren().clear(); // a message about a result must not cover the result itself
            }
        });
        show(context.destinationProperty().get());
        context.prefs().themeProperty().addListener((o, a, t) -> updateRail(false)); // Settings can change it too
        context.prefs().largeTextProperty().addListener((o, a, t) -> updateRail(false));
        context.profiles().selectedProperty().addListener((o, a, p) -> updateMode(p));
        context.liveMode().armedProfileIdProperty().addListener((o, a, b) -> updateMode(context.profiles().selected()));
        updateMode(context.profiles().selected());
        context.setToaster(this::toast);
        rail.sceneProperty().addListener((obs, old, scene) -> {
            if (scene != null) {
                scene.widthProperty().addListener((o, w, width) -> narrow(width.doubleValue() < COMPACT_WIDTH, true));
                narrow(scene.getWidth() < COMPACT_WIDTH, false);
                installShortcuts(scene);
            }
        });
    }

    private void buildRail() {
        brandName = new Label("Sinyal");
        brandName.getStyleClass().add("brand-name");
        HBox brand = new HBox(10, Brand.logo(36), brandName);
        brand.setAlignment(Pos.CENTER_LEFT);
        brand.setStyle("-fx-padding: 0 4 20 4;");
        rail.getChildren().add(brand);
        for (Destination d : Destination.values()) {
            ToggleButton button = new ToggleButton(d.title());
            button.setId("nav-" + d.name().toLowerCase(java.util.Locale.ROOT));
            button.getStyleClass().add("nav-button");
            button.setMaxWidth(Double.MAX_VALUE);
            button.setToggleGroup(group);
            button.setGraphic(d.icon().node(20));
            button.setGraphicTextGap(12);
            button.setTooltip(new Tooltip(d.title() + "  (Ctrl+" + (d.ordinal() + 1) + ")"));
            button.setAccessibleHelp("Opens " + d.title());
            button.setOnAction(e -> context.destinationProperty().set(d));
            buttons.put(d, button);
            rail.getChildren().add(button);
        }
        Region grow = new Region();
        VBox.setVgrow(grow, Priority.ALWAYS);
        modeLabel = new Label();
        modeBox = new StackPane(modeLabel);
        modeBox.setId("modeBox");
        modeBox.getStyleClass().add("rail-mode");
        modeBox.setAlignment(Pos.CENTER_LEFT);
        themeButton = railAction("themeButton", "Theme", Icons.SUN, this::cycleTheme);
        collapseButton = railAction("collapseButton", "Collapse menu", Icons.CHEVRON_LEFT, this::toggleCollapse);
        rail.getChildren().addAll(grow, modeBox, themeButton, collapseButton);
    }

    private Button railAction(String id, String text, Icons icon, Runnable action) {
        Button b = new Button(text);
        b.setId(id);
        b.getStyleClass().add("rail-action");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setGraphic(icon.node(20));
        b.setGraphicTextGap(12);
        b.setOnAction(e -> action.run());
        return b;
    }

    private void installShortcuts(javafx.scene.Scene scene) {
        for (Destination d : Destination.values()) {
            scene.getAccelerators().put(new KeyCodeCombination(KeyCode.getKeyCode(String.valueOf(d.ordinal() + 1)),
                    KeyCombination.SHORTCUT_DOWN), () -> context.destinationProperty().set(d));
        }
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.F1), context::openHelpHere);
    }

    private void cycleTheme() {
        Theme[] all = Theme.values();
        Theme next = all[(context.prefs().themeProperty().get().ordinal() + 1) % all.length];
        context.prefs().themeProperty().set(next);
        context.toast("Theme: " + next.label());
        updateRail();
    }

    private void toggleCollapse() {
        manualCollapse = !manualCollapse;
        updateRail();
    }

    private void narrow(boolean narrow, boolean animate) {
        narrowWindow = narrow;
        updateRail(animate);
    }

    private void updateRail() {
        updateRail(true);
    }

    private void updateRail(boolean animate) {
        boolean collapsed = manualCollapse || narrowWindow;
        double target = collapsed ? NARROW : context.prefs().largeTextProperty().get() ? WIDE_LARGE_TEXT : WIDE;
        if (animate) {
            context.motion().animate(railWidth, target, 180);
        } else {
            railWidth.set(target);
        }
        ContentDisplay display = collapsed ? ContentDisplay.GRAPHIC_ONLY : ContentDisplay.LEFT;
        buttons.values().forEach(b -> b.setContentDisplay(display));
        for (Button b : new Button[] {themeButton, collapseButton}) {
            b.setContentDisplay(display);
        }
        themeButton.setText("Theme: " + context.prefs().themeProperty().get().label());
        themeButton.setTooltip(new Tooltip(themeButton.getText()));
        themeButton.setAccessibleText(themeButton.getText() + ". Activate to switch theme.");
        collapseButton.setText(manualCollapse ? "Expand menu" : "Collapse menu");
        collapseButton.setGraphic((manualCollapse ? Icons.CHEVRON_RIGHT : Icons.CHEVRON_LEFT).node(20));
        collapseButton.setTooltip(new Tooltip(collapseButton.getText()));
        collapseButton.setDisable(narrowWindow);
        brandName.setVisible(!collapsed);
        brandName.setManaged(!collapsed);
        modeLabel.setContentDisplay(collapsed ? ContentDisplay.TOP : ContentDisplay.LEFT);
        modeLabel.setGraphicTextGap(collapsed ? 2 : 8);
        modeBox.setAlignment(collapsed ? Pos.CENTER : Pos.CENTER_LEFT);
        modeBox.pseudoClassStateChanged(NARROW_MENU, collapsed);
        ProviderProfile profile = context.profiles().selected();
        boolean armed = context.liveMode().isArmedFor(profile);
        modeLabel.setText(armed ? "LIVE" : profile.type().isSimulated() ? collapsed ? "SIM" : "Simulation" : collapsed ? "OFF" : "Not armed");
    }

    private void updateMode(ProviderProfile profile) {
        boolean live = !profile.type().isSimulated();
        boolean armed = context.liveMode().isArmedFor(profile);
        modeBox.getStyleClass().remove("live");
        if (armed) {
            modeBox.getStyleClass().add("live");
        }
        String text = !live ? "Simulation • nothing sent" : armed ? "LIVE • " + profile.alias() : "Not armed • " + profile.alias();
        modeLabel.setGraphic((armed ? Icons.BOLT : Icons.SHIELD).node(18, armed ? "warn" : "muted"));
        modeBox.setAccessibleText(text);
        Tooltip.install(modeBox, new Tooltip(text));
        updateRail(false);
    }

    private void show(Destination destination) {
        buttons.get(destination).setSelected(true);
        Node view = views.computeIfAbsent(destination, this::load);
        context.tick();
        content.getChildren().setAll(view);
        context.motion().enter(view);
        view.requestFocus();
    }

    private Node load(Destination destination) {
        FXMLLoader loader = new FXMLLoader(Resources.url("fxml/" + destination.fxml() + ".fxml"));
        loader.setControllerFactory(type -> {
            if (type == OverviewController.class) {
                return new OverviewController(context);
            }
            if (type == ComposeController.class) {
                return new ComposeController(context);
            }
            if (type == TemplatesController.class) {
                return new TemplatesController(context);
            }
            if (type == HistoryController.class) {
                return new HistoryController(context);
            }
            if (type == SettingsController.class) {
                return new SettingsController(context);
            }
            if (type == HelpController.class) {
                return new HelpController(context);
            }
            throw new IllegalStateException("Unknown controller " + type.getName());
        });
        try {
            return loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load " + destination.title(), e);
        }
    }

    private void toast(Banner.Tone tone, String message) {
        Label text = new Label(message);
        text.setWrapText(true);
        text.setMinHeight(Region.USE_PREF_SIZE);
        HBox toast = new HBox(10, tone.icon(), text);
        toast.getStyleClass().add("toast");
        toast.setMaxWidth(420);
        toast.setAccessibleText(message);
        toastLayer.getChildren().add(toast);
        context.motion().enter(toast);
        PauseTransition life = new PauseTransition(Duration.seconds(tone == Banner.Tone.OK ? 3 : 8)); // bad news stays longer
        life.setOnFinished(e -> toastLayer.getChildren().remove(toast));
        life.play();
    }
}
