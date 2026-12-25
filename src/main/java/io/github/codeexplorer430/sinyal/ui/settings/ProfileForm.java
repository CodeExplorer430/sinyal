package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.config.ProfileDraft;
import io.github.codeexplorer430.sinyal.config.StaleDraftException;
import io.github.codeexplorer430.sinyal.net.EndpointPolicy;
import io.github.codeexplorer430.sinyal.provider.ConnectionTest;
import io.github.codeexplorer430.sinyal.provider.FieldProblem;
import io.github.codeexplorer430.sinyal.provider.ProviderField;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderSchema;
import io.github.codeexplorer430.sinyal.provider.SendSummary;
import io.github.codeexplorer430.sinyal.provider.SimulatorScenario;
import io.github.codeexplorer430.sinyal.ui.AppContext;
import io.github.codeexplorer430.sinyal.ui.LabelConverter;
import io.github.codeexplorer430.sinyal.ui.LiveGate;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;

/**
 * The form for one profile, built from {@link ProviderSchema}. Edits live in a {@link ProfileDraft}
 * until Save; Discard reloads the saved values. Validate runs local checks only; {@link ConnectionTestRow} alone can contact a provider.
 */
final class ProfileForm extends VBox {

    private static final String PROBLEMS_ID = "formProblems";

    private final AppContext context;
    private final Runnable onSaved;
    private final ProfileSummary summary;
    private ProfileDraft draft;
    private final VBox fields = new VBox(8);
    private VBox container = fields;
    private final VBox feedback = new VBox(8);
    private final VBox checks = new VBox(4);
    private final Map<String, TextInputControl> inputs = new HashMap<>();
    private final FormErrors errors;
    private final Button save = new Button("Save changes");
    private final Button discard = new Button("Discard changes");
    private final Button validate = new Button("Check settings");
    private final Button use = new Button("Use this provider");
    private final Button live = new Button("Enable live sending…");
    private final List<SecretRow> secretRows = new ArrayList<>();
    private GammuApprovalRow approvalRow;
    private ConnectionTestRow testRow;
    private boolean building;

    ProfileForm(AppContext context, Runnable onSaved) {
        super(10);
        this.context = context;
        this.onSaved = onSaved;
        this.summary = new ProfileSummary(context);
        this.errors = new FormErrors(context.motion());
        getStyleClass().add("panel");
        save.getStyleClass().add("primary");
        save.setId("saveProfileButton");
        discard.setId("discardProfileButton");
        validate.setId("validateProfileButton");
        use.setId("useProfileButton");
        live.setId("liveProfileButton");
        save.setOnAction(e -> save());
        discard.setOnAction(e -> discard());
        validate.setOnAction(e -> validate());
        use.setOnAction(e -> use());
        live.setOnAction(e -> toggleLive());
        // Wrapping rows: three long labels do not fit one line beside the profile list, and a clipped button is a defect.
        javafx.scene.layout.FlowPane primary = new javafx.scene.layout.FlowPane(10, 8, validate, discard, save);
        javafx.scene.layout.FlowPane secondary = new javafx.scene.layout.FlowPane(10, 8, use, live);
        for (Button b : new Button[] {validate, discard, save, use, live}) {
            b.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        }
        getChildren().addAll(fields, feedback, primary, new javafx.scene.layout.Region() {{
            getStyleClass().add("divider");
        }}, secondary, checks);
        context.liveMode().armedProfileIdProperty().addListener((o, a, b) -> lookAgain());
        context.sendingProperty().addListener((o, a, sending) -> {
            if (sending) {
                refreshButtons(); // the send reads the same files now
            } else {
                lookAgain();
            }
        });
        context.profiles().selectedProperty().addListener((o, a, b) -> lookAgain());
    }

    ProfileSummary summary() {
        return summary;
    }

    boolean isDirty() {
        return draft != null && draft.isDirty();
    }

    String profileId() {
        return draft == null ? null : draft.base().id();
    }

    String helpTitle() {
        return draft.base().type().displayName();
    }

    void load(ProviderProfile profile) {
        if (draft != null) {
            draft.discard();
        }
        draft = new ProfileDraft(profile, context.profiles().revision());
        building = true;
        fields.getChildren().clear();
        feedback.getChildren().clear();
        inputs.clear();
        errors.clear();
        secretRows.clear();
        Label title = new Label(profile.type().displayName());
        title.getStyleClass().add("section-title");
        fields.getChildren().add(title);
        if (profile.type().isSimulated()) {
            buildSimulator(profile);
        } else {
            Label evidence = new Label("Tested by the author with local fixtures only, never with a real account, server or phone.");
            evidence.setId("evidenceLabel");
            evidence.getStyleClass().add("hint");
            evidence.setWrapText(true);
            Hyperlink help = new Hyperlink("How to set this up (F1)");
            help.setId("setupHelpLink");
            help.setOnAction(e -> context.openHelp(helpTitle()));
            fields.getChildren().addAll(evidence, help);
            addField(FieldProblem.NAME, "Profile name", "Shown in Compose and History. 1-40 characters.", "", false, draft.alias());
            VBox advancedBox = new VBox(8);
            boolean advancedSet = false;
            for (ProviderField f : ProviderSchema.fields(profile.type())) {
                container = f.advanced() ? advancedBox : fields;
                advancedSet |= f.advanced() && !draft.get(f.key()).isBlank();
                if (f.secret()) {
                    SecretRow row = new SecretRow(context, draft, f, this::edited);
                    errors.put(f.key(), row::error);
                    secretRows.add(row);
                    fields.getChildren().add(row);
                } else {
                    addField(f.key(), f.label(), f.hint(), f.example(), f.required(), draft.get(f.key()));
                }
            }
            container = fields;
            if (!advancedBox.getChildren().isEmpty()) {
                TitledPane advanced = new TitledPane("Advanced options", advancedBox);
                advanced.setId("advancedPane");
                advanced.setExpanded(advancedSet);
                advanced.setAnimated(!context.motion().isReduced()); // reduced motion: open at once
                fields.getChildren().add(advanced);
            }
        }
        approvalRow = null;
        if (testRow != null) {
            testRow.forget(); // an answer still on its way has no place any more
        }
        testRow = null;
        if (!profile.type().isSimulated()) {
            addTrustNotices(profile);
        }
        if (profile.type() == io.github.codeexplorer430.sinyal.provider.ProviderType.GAMMU) {
            approvalRow = new GammuApprovalRow(context, profile, this::refreshButtons);
            fields.getChildren().add(approvalRow);
        }
        if (!profile.type().isSimulated()) {
            testRow = new ConnectionTestRow(context, profile, this::refreshButtons);
            fields.getChildren().add(testRow);
        }
        building = false;
        refreshButtons();
    }

    private void addTrustNotices(ProviderProfile profile) {
        if (context.profiles().needsReconfiguration(profile.id())) {
            feedback.getChildren().add(new Banner(Banner.Tone.WARN, "Set up the credentials again",
                    "An older version saved a custom environment variable name for this provider. Sinyal dropped it "
                            + "and never read it. Enter the credentials, or choose the environment option, then save."));
        }
        String address = profile.settings().getOrDefault("baseUrl", "");
        String problem = address.isEmpty() ? null : EndpointPolicy.problem(address);
        if (problem != null) {
            feedback.getChildren().add(new Banner(Banner.Tone.DANGER, "This server address cannot be used",
                    problem + " Change it below and save. Help (F1) shows how."));
        } else if (!context.secrets().isOriginTrusted(profile)) {
            VBox notice = new VBox(8);
            Button trust = new Button("Trust this server");
            trust.setId("trustOriginButton");
            trust.setOnAction(e -> {
                if (context.dialogs().confirm(trust, "Send credentials to this server?",
                        "Sinyal will send this provider's credentials to "
                                + SendSummary.origin(profile.settings().get("baseUrl"))
                                + ". Only trust a server you control. Trust lasts until Sinyal closes.", "Trust server")) {
                    context.secrets().trustOrigin(profile);
                    feedback.getChildren().remove(notice); // not a reload: that would drop unsaved edits
                    refreshButtons();
                }
            });
            notice.getChildren().addAll(new Banner(Banner.Tone.WARN, "Server not trusted yet",
                    "This address came from your saved settings. No credential is used with it until you trust it "
                            + "for this session."), trust);
            feedback.getChildren().add(notice);
        }
    }

    private void buildSimulator(ProviderProfile profile) {
        Label hint = new Label("The simulator never opens a connection. Pick an outcome to see how Sinyal reports it.");
        hint.setWrapText(true);
        hint.getStyleClass().add("hint");
        Label label = new Label("Simulated outcome");
        label.getStyleClass().add("field-label");
        ComboBox<SimulatorScenario> scenario = new ComboBox<>();
        scenario.setId("scenarioCombo");
        scenario.getItems().setAll(SimulatorScenario.values());
        scenario.setConverter(new LabelConverter<>(SimulatorScenario::label));
        scenario.setValue(profile.scenario());
        scenario.setOnAction(e -> {
            context.profiles().setSimulatorScenario(scenario.getValue());
            context.toast("Simulated outcome: " + scenario.getValue().label());
        });
        scenario.disableProperty().bind(context.sendingProperty());
        scenario.setAccessibleText("Simulated outcome");
        label.setLabelFor(scenario);
        fields.getChildren().addAll(hint, label, scenario);
    }

    private void addField(String key, String label, String hint, String example, boolean required, String value) {
        Label name = new Label(label + (required ? " *" : ""));
        name.getStyleClass().add("field-label");
        name.setWrapText(true);
        TextField input = new TextField();
        input.setId("field-" + key);
        input.setText(value);
        if (!example.isEmpty()) {
            input.setPromptText(example);
        }
        input.setAccessibleText(label);
        input.setAccessibleHelp(hint);
        name.setLabelFor(input);
        Label help = new Label(hint);
        help.getStyleClass().add("hint");
        help.setWrapText(true);
        inputs.put(key, input);
        FieldError error = new FieldError(input);
        errors.put(key, () -> error);
        input.textProperty().addListener((o, a, b) -> {
            if (building) {
                return;
            }
            if (FieldProblem.NAME.equals(key)) {
                draft.setAlias(b);
            } else {
                draft.set(key, b);
            }
            error.clear();
            edited();
        });
        container.getChildren().addAll(name, input, error, help);
    }

    /** The list of problems may name what was just put right. What is still wrong stays marked. */
    private void edited() {
        feedback.getChildren().removeIf(n -> PROBLEMS_ID.equals(n.getId()));
        refreshButtons();
    }

    /** Lists the problems and goes to the first field that has one. */
    private void showProblems(String title, List<FieldProblem> problems) {
        Banner banner = new Banner(Banner.Tone.DANGER, title, String.join("\n", problems.stream().map(FieldProblem::text).toList()));
        banner.setId(PROBLEMS_ID);
        feedback.getChildren().add(banner);
        errors.mark(problems).ifPresent(errors::goTo);
    }

    /** Drops typed credentials that were not saved. Other unsaved edits stay. */
    void forgetTyped() {
        secretRows.forEach(SecretRow::forgetTyped);
        if (draft != null && !draft.base().type().isSimulated()) {
            feedback.getChildren().clear();
            addTrustNotices(draft.base()); // trust was forgotten too
            testRow.forget();
        }
        lookAgain();
    }

    /** Everything a key press may ask, plus the files of a Gammu command. */
    private void lookAgain() {
        if (approvalRow != null) {
            approvalRow.lookAgain();
        }
        refreshButtons();
    }

    private void refreshButtons() {
        ProviderProfile base = draft == null ? null : draft.base();
        boolean sim = base != null && base.type().isSimulated();
        boolean dirty = isDirty();
        if (approvalRow != null) {
            approvalRow.refresh(dirty);
        }
        if (testRow != null) {
            testRow.refresh(dirty);
        }
        if (base != null) {
            summary.show(base, dirty, approvalRow != null && approvalRow.isApproved());
        }
        secretRows.forEach(SecretRow::refresh);
        refreshChecks();
        boolean inUse = base != null && base.id().equals(context.profiles().selected().id());
        boolean sending = context.sendingProperty().get();
        save.setDisable(sim || !dirty || inUse && sending);
        discard.setDisable(sim || !dirty);
        validate.setDisable(sim);
        save.setVisible(!sim);
        discard.setVisible(!sim);
        validate.setVisible(!sim);
        use.setDisable(base == null || inUse || sending || dirty);
        use.setText(inUse ? "In use" : "Use this provider");
        live.setVisible(base != null && !sim);
        live.setManaged(live.isVisible());
        boolean armed = base != null && context.liveMode().isArmedFor(base);
        live.setText(armed ? "Turn live sending off" : "Enable live sending…");
        live.setDisable(!armed && (!inUse || dirty)); // turning it off always works
        live.getStyleClass().remove("live");
        if (!armed && base != null && !sim) {
            live.getStyleClass().add("live");
        }
        if (dirty) {
            use.setAccessibleHelp("Save or discard your changes first.");
        }
    }

    private void validate() {
        lookAgain();
        List<FieldProblem> problems = draft.validate(context.profiles(), context.secrets());
        feedback.getChildren().clear();
        addTrustNotices(draft.base()); // the list may ask for the button in there
        if (problems.isEmpty()) {
            errors.mark(problems);
            feedback.getChildren().add(new Banner(Banner.Tone.OK, "Settings look complete",
                    "These are local checks only. They contact nobody, so they do not prove that the address, credentials and "
                            + "account work."));
        } else {
            showProblems("Fix these first", problems);
        }
    }

    private void refreshChecks() {
        checks.getChildren().clear();
        if (draft == null || draft.base().type().isSimulated()) {
            return;
        }
        List<String> shape = ProviderSchema.validate(draft.base().type(), asSettings());
        boolean creds = ProviderSchema.fields(draft.base().type()).stream().filter(ProviderField::secret).allMatch(f ->
                draft.usesEnvironment(f) ? !context.secrets().isVariableMissing(draft.base(), f)
                        : draft.hasTypedSecret(f.key()) || context.secrets().hasStored(draft.base().id(), f.key()));
        ConnectionTest.Answer answer = testRow == null || isDirty() ? null : testRow.answer();
        checks.getChildren().addAll(
                line("Settings format", shape.isEmpty() ? "Valid" : shape.size() + " to fix"),
                line("Credentials", !creds ? "Missing" : answer == null ? "Provided (not tested)"
                        : answer.accepted() ? "Provided, accepted in the connection test" : "Provided, not proven to work"),
                line("Connection", answer == null ? "Not tested. Sinyal contacts a provider only when you send or test the connection"
                        : answer.title() + " (connection test)"),
                line("Submission", "Nothing submitted from this form"),
                line("Delivery", "Sinyal cannot confirm delivery"));
    }

    private Map<String, String> asSettings() {
        Map<String, String> map = new HashMap<>();
        inputs.forEach((k, v) -> {
            if (!FieldProblem.NAME.equals(k) && !v.getText().isBlank()) {
                map.put(k, v.getText().strip());
            }
        });
        return map;
    }

    private static Label line(String name, String value) {
        Label l = new Label(name + ": " + value);
        l.getStyleClass().add("hint");
        l.setWrapText(true);
        return l;
    }

    private void save() {
        List<FieldProblem> refusals = draft.refusals(context.profiles());
        if (!refusals.isEmpty()) {
            feedback.getChildren().clear();
            addTrustNotices(draft.base());
            showProblems("Could not save", refusals);
            return;
        }
        String url = draft.get("baseUrl").strip();
        if (!url.isEmpty() && EndpointPolicy.problem(url) == null && !context.secrets().isOriginTrusted(
                new ProviderProfile(draft.base().id(), "origin", draft.base().type(), Map.of("baseUrl", url)))
                && !context.dialogs().confirm(save, "Send credentials to this server?",
                        "Sinyal will send this provider's username and password to " + SendSummary.origin(url)
                                + ". Only trust a server you control. Trust lasts until Sinyal closes.",
                        "Trust and save")) {
            return;
        }
        try {
            ProviderProfile saved = draft.save(context.profiles(), context.secrets());
            context.secrets().trustOrigin(saved);
            context.toastWhenSettingsSaved("Saved " + saved.alias());
            onSaved.run();
            load(saved);
        } catch (StaleDraftException | IllegalArgumentException | IllegalStateException e) {
            feedback.getChildren().setAll(new Banner(Banner.Tone.DANGER, "Could not save", e.getMessage()));
        }
    }

    void discard() {
        if (draft == null) {
            return;
        }
        if (draft.isDirty() && !context.dialogs().confirm(discard, "Discard your changes?",
                "Your edits to this profile are lost.", "Discard changes")) {
            return;
        }
        context.profiles().find(draft.base().id()).ifPresent(this::load);
    }

    private void use() {
        try {
            context.selectProfile(draft.base().id());
            context.toast("Using " + draft.base().alias() + (draft.base().type().isSimulated() ? "" : " (live sending is off)"));
        } catch (IllegalStateException e) {
            feedback.getChildren().setAll(new Banner(Banner.Tone.WARN, "Not now", e.getMessage()));
        }
        refreshButtons();
    }

    private void toggleLive() {
        ProviderProfile base = draft.base();
        if (context.liveMode().isArmedFor(base)) {
            LiveGate.disarm(context);
        } else {
            LiveGate.arm(context, live);
        }
        lookAgain();
    }
}
