package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.data.Template;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.MessageBody;
import io.github.codeexplorer430.sinyal.domain.PhoneNumber;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimate;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimator;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.domain.ValidationResult;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.Icons;
import io.github.codeexplorer430.sinyal.ui.components.SegmentRuler;
import io.github.codeexplorer430.sinyal.ui.components.StatusLadder;
import io.github.codeexplorer430.sinyal.ui.components.TemplatePicker;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Compose: recipient, message, live part counter, explicit send/simulate, typed outcome. */
public final class ComposeController {

    static final String EXAMPLE = "Kumusta! Tapos na ang first Java lab ko.";

    private final AppContext context;
    private final SegmentRuler ruler = new SegmentRuler();
    private final StatusLadder ladder = new StatusLadder();
    private TemplatePicker picker;
    /** Why nothing can be sent right now; empty when Send may be pressed. */
    private final StringProperty blocked = new SimpleStringProperty("");
    private final Label factProvider = new Label();
    private final Label factMode = new Label();
    private final Label factTo = new Label();
    private final Label factEncoding = new Label();
    private final Label factParts = new Label();

    @FXML private HBox modeBand;
    @FXML private Label modeText;
    @FXML private Hyperlink modeLink;
    @FXML private VBox errorBox;
    @FXML private TextField recipientField;
    @FXML private Label recipientError;
    @FXML private Button templateButton;
    @FXML private Button exampleButton;
    @FXML private TextArea bodyArea;
    @FXML private Label counterLabel;
    @FXML private Label bodyError;
    @FXML private VBox rulerHost;
    @FXML private Label multipartNote;
    @FXML private ProgressBar progress;
    @FXML private Button clearButton;
    @FXML private Button sendButton;
    @FXML private HBox blockedRow;
    @FXML private Label blockedReason;
    @FXML private Hyperlink allowLink;
    @FXML private GridPane facts;
    @FXML private VBox ladderHost;
    @FXML private VBox outcomeHost;

    public ComposeController(AppContext context) {
        this.context = context;
    }

    @FXML
    private void initialize() {
        recipientField.textProperty().bindBidirectional(context.recipientProperty());
        bodyArea.textProperty().bindBidirectional(context.bodyProperty());
        // Tab must move focus, not insert a tab character.
        bodyArea.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.TAB && !e.isControlDown()) {
                (e.isShiftDown() ? exampleButton : clearButton).requestFocus();
                e.consume();
            }
        });
        rulerHost.getChildren().add(ruler);
        ladderHost.getChildren().add(ladder);
        buildFacts();
        picker = new TemplatePicker(context.templates());
        picker.onChoose(this::insertTemplate);
        var selected = context.profiles().selectedProperty();
        selected.addListener((o, a, b) -> {
            outcomeHost.getChildren().clear(); // an outcome belongs to the provider that produced it
            refreshMode();
            refreshDraft();
        });
        context.liveMode().armedProfileIdProperty().addListener((o, a, b) -> refreshMode());
        context.liveMode().allowListVersionProperty().addListener((o, a, b) -> refreshMode());
        context.recipientProperty().addListener((o, a, b) -> refreshDraft());
        context.bodyProperty().addListener((o, a, b) -> refreshDraft());
        sendButton.disableProperty().bind(context.sendingProperty().or(blocked.isNotEmpty()));
        sendButton.accessibleHelpProperty().bind(blocked);
        blockedReason.textProperty().bind(blocked);
        blockedRow.visibleProperty().bind(blocked.isNotEmpty());
        blockedRow.managedProperty().bind(blocked.isNotEmpty());
        allowLink.visibleProperty().bind(context.liveMode().armedProfileIdProperty().isNotEmpty()); // before that, the band has the next step
        allowLink.managedProperty().bind(allowLink.visibleProperty());
        allowLink.accessibleTextProperty().bind(blocked.concat(" Open allowed destinations."));
        clearButton.disableProperty().bind(context.sendingProperty());
        templateButton.disableProperty().bind(Bindings.isEmpty(context.templates().items()));
        recipientField.setAccessibleHelp("One phone number, for example 09171234567 or +639171234567.");
        bodyArea.setAccessibleHelp("Up to 160 characters. Press Tab to leave the field.");
        refreshMode();
        refreshDraft();
    }

    /** The service checks the same things again; this only keeps the button honest. */
    private String blockedReason() {
        ProviderProfile p = context.profiles().selected();
        if (p.type().isSimulated()) {
            return "";
        }
        if (!context.liveMode().isArmedFor(p)) {
            return "Live sending is off. Enable it above first.";
        }
        ValidationResult<PhoneNumber> number = PhoneNumber.parse(context.recipientProperty().get());
        if (!number.isValid()) {
            return "Enter a valid number from your allowed destinations.";
        }
        return context.liveMode().allowedDestinations(p).contains(number.value().e164()) ? ""
                : "This number is not on your allowed destinations list.";
    }

    @FXML
    private void openAllowList() {
        context.openAllowedDestinations();
    }

    private void buildFacts() {
        String[] names = {"Provider", "Mode", "To", "Encoding", "Parts"};
        Label[] values = {factProvider, factMode, factTo, factEncoding, factParts};
        for (int i = 0; i < names.length; i++) {
            Label name = new Label(names[i]);
            name.getStyleClass().add("muted");
            values[i].setWrapText(true);
            values[i].getStyleClass().add("numeric");
            facts.add(name, 0, i);
            facts.add(values[i], 1, i);
        }
        javafx.scene.layout.ColumnConstraints keys = new javafx.scene.layout.ColumnConstraints();
        keys.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE); // large text widens the key column instead of clipping it
        facts.getColumnConstraints().add(keys);
    }

    private void refreshMode() {
        ProviderProfile p = context.profiles().selected();
        boolean simulated = p.type().isSimulated();
        boolean armed = context.liveMode().isArmedFor(p);
        modeBand.getStyleClass().remove("live");
        modeBand.getChildren().removeIf(n -> n.getStyleClass().contains("icon") || n instanceof javafx.scene.layout.StackPane);
        modeBand.getChildren().add(0, (armed ? Icons.BOLT : simulated ? Icons.SHIELD : Icons.LOCK).node(20, armed ? "warn" : "muted"));
        if (armed) {
            modeBand.getStyleClass().add("live");
            boolean none = context.liveMode().allowedDestinations(p).isEmpty();
            modeText.setText(none
                    ? "LIVE is on for \"" + p.alias() + "\", but no destination is allowed yet, so nothing can be sent. "
                            + "Add the number in Settings, SMS providers, Allowed destinations."
                    : "LIVE: messages go to a real provider through \"" + p.alias() + "\", only to your allowed destinations. "
                            + "Each send asks you first.");
            modeLink.setText("Turn live sending off");
        } else if (simulated) {
            modeText.setText("Simulation only. No SMS leaves this device.");
            modeLink.setText("Change provider");
        } else {
            modeText.setText("\"" + p.alias() + "\" is selected but live sending is off. Nothing can be sent.");
            modeLink.setText("Enable live sending…");
        }
        sendButton.setText(simulated ? "Simulate SMS" : "Send SMS");
        sendButton.setGraphic((simulated ? Icons.COMPOSE : Icons.SEND).node(18, "on-accent"));
        sendButton.getStyleClass().remove("live");
        if (!simulated) {
            sendButton.getStyleClass().remove("primary");
            sendButton.getStyleClass().add("live");
        } else if (!sendButton.getStyleClass().contains("primary")) {
            sendButton.getStyleClass().add("primary");
        }
        modeBand.setAccessibleText(modeText.getText());
        factProvider.setText(p.alias());
        factMode.setText(armed ? "Live (armed)" : simulated ? "Simulation" : "Live (off)");
        blocked.set(blockedReason());
    }

    private void refreshDraft() {
        String text = context.bodyProperty().get();
        SegmentEstimate estimate = SegmentEstimator.estimate(text);
        ruler.show(estimate);
        int count = estimate.codePoints();
        counterLabel.setText(count + " / " + MessageBody.MAX_CODE_POINTS + " characters • " + estimate.encoding().label());
        boolean over = count > MessageBody.MAX_CODE_POINTS;
        bodyArea.getStyleClass().remove("invalid");
        if (over) {
            bodyArea.getStyleClass().add("invalid");
        }
        multipartNote.setVisible(estimate.isMultipart());
        multipartNote.setManaged(estimate.isMultipart());
        multipartNote.setText("This will be split into " + estimate.segments() + " parts and may be billed as "
                + estimate.segments() + " messages. Providers count parts differently.");
        factEncoding.setText(text.isEmpty() ? "—" : estimate.encoding().label());
        factParts.setText(text.isEmpty() ? "—" : String.valueOf(estimate.segments()));
        ValidationResult<PhoneNumber> number = PhoneNumber.parse(context.recipientProperty().get());
        factTo.setText(number.isValid() ? number.value().masked() : "—");
        ladder.showReady(number.isValid() && MessageBody.validate(text).isValid());
        blocked.set(blockedReason());
    }

    @FXML
    private void modeAction() {
        ProviderProfile p = context.profiles().selected();
        if (context.liveMode().isArmedFor(p)) {
            LiveGate.disarm(context);
        } else if (p.type().isSimulated()) {
            context.openProviderSettings();
        } else {
            LiveGate.arm(context, modeLink);
        }
    }

    @FXML
    private void send() {
        outcomeHost.getChildren().clear();
        List<String> problems = new ArrayList<>();
        ValidationResult<PhoneNumber> number = PhoneNumber.parse(recipientField.getText());
        ValidationResult<String> text = MessageBody.validate(bodyArea.getText());
        fieldError(recipientField, recipientError, number.isValid() ? null : number.error());
        fieldError(bodyArea, bodyError, text.isValid() ? null : text.error());
        if (!number.isValid()) {
            problems.add("Recipient: " + number.error());
        }
        if (!text.isValid()) {
            problems.add("Message: " + text.error());
        }
        showProblems(problems);
        if (!problems.isEmpty()) {
            (number.isValid() ? bodyArea : recipientField).requestFocus();
            return;
        }
        ProviderProfile profile = context.profiles().selected();
        boolean live = !profile.type().isSimulated();
        SegmentEstimate estimate = SegmentEstimator.estimate(text.value());
        SendRequest request = new SendRequest(number.value(), text.value(), estimate, profile, context.clock().instant());
        if (live) {
            if (!context.liveMode().allowedDestinations(profile).contains(number.value().e164())) {
                showOutcome(new SendOutcome(DeliveryStatus.UNAVAILABLE,
                        "That number is not on your allowed destinations list. Nothing was sent."));
                return;
            }
            if (!confirmLive(profile, number.value(), estimate, text.value())) {
                return;
            }
            try {
                request = request.withAuthorization(context.liveMode().authorize(request));
            } catch (IllegalStateException e) {
                showOutcome(new SendOutcome(DeliveryStatus.UNAVAILABLE, e.getMessage()));
                return;
            }
        }
        startSend(request);
    }

    private boolean confirmLive(ProviderProfile profile, PhoneNumber to, SegmentEstimate estimate, String text) {
        var unresolved = context.unresolvedSends();
        String repeat = !unresolved.mayRepeat(to.e164(), text) ? ""
                : (unresolved.isFull() ? "\n\nToo many sends ended UNKNOWN for Sinyal to remember each one. If this is one of them, sending "
                        + "again " : "\n\nThis text was already sent to this number and the outcome is UNKNOWN. Sending again ")
                + "may deliver the message twice.";
        String details = String.join("\n", io.github.codeexplorer430.sinyal.provider.SendSummary.lines(profile));
        String twin = context.liveMode().allowedDestinations(profile).stream()
                .anyMatch(n -> !n.equals(to.e164()) && PhoneNumber.mask(n).equals(to.masked()))
                ? "\nAnother allowed number looks the same when masked. Show the full number to be sure." : "";
        return context.dialogs().confirmMasked(sendButton, "Send a real SMS?",
                "Provider: " + profile.alias() + (details.isEmpty() ? "" : "\n" + details) + "\nTo: " + to.masked() + twin
                        + "\nParts: " + estimate.segments() + " (" + estimate.encoding().label() + ")\n\n"
                        + "This submits the message to a real provider and may cost money. Sinyal cannot confirm delivery."
                        + repeat, "Send for real", to.masked(), to.e164());
    }

    private void startSend(SendRequest request) {
        Task<SendOutcome> task;
        try {
            task = context.sendService().submit(request);
        } catch (IllegalStateException e) {
            showOutcome(new SendOutcome(DeliveryStatus.UNAVAILABLE, e.getMessage()));
            return;
        }
        context.sendingProperty().set(true);
        progress.setProgress(javafx.scene.control.ProgressIndicator.INDETERMINATE_PROGRESS);
        progress.setVisible(true);
        progress.setManaged(true);
        ladder.showSubmitting();
        task.setOnSucceeded(e -> finish(request, task.getValue()));
        task.setOnFailed(e -> finish(request, new SendOutcome(DeliveryStatus.UNKNOWN,
                "The send failed unexpectedly. The request may or may not have been sent.")));
        task.setOnCancelled(e -> finish(request, new SendOutcome(DeliveryStatus.UNKNOWN,
                "The send was cancelled. A request already transmitted cannot be recalled.")));
    }

    private void finish(SendRequest request, SendOutcome outcome) {
        context.sendingProperty().set(false);
        progress.setVisible(false);
        progress.setManaged(false);
        if (outcome.status() == DeliveryStatus.UNKNOWN && !request.profile().type().isSimulated()) {
            context.unresolvedSends().add(request.recipient().e164(), request.body());
        }
        context.recordSend(request, outcome);
        showOutcome(outcome);
        sendButton.requestFocus();
    }

    private void showOutcome(SendOutcome outcome) {
        ladder.showOutcome(outcome.status());
        Banner.Tone tone = switch (outcome.status()) {
            case ACCEPTED, QUEUED -> Banner.Tone.OK;
            case REJECTED -> Banner.Tone.DANGER;
            case UNAVAILABLE, UNKNOWN -> Banner.Tone.WARN;
            default -> Banner.Tone.INFO;
        };
        String next = switch (outcome.status()) {
            case UNKNOWN -> " Check your provider before sending again; Sinyal will not retry for you.";
            case UNAVAILABLE -> " Check the provider settings or connection.";
            case REJECTED -> " Check the number, the message and your provider settings.";
            default -> "";
        };
        Banner banner = new Banner(tone, outcome.status().label(), outcome.detail() + next);
        banner.setId("outcomeBanner");
        outcomeHost.getChildren().setAll(banner);
    }

    @FXML
    private void clearDraft() {
        boolean empty = recipientField.getText().isEmpty() && bodyArea.getText().isEmpty();
        if (!empty && !context.dialogs().confirm(clearButton, "Clear this draft?",
                "The recipient and message will be removed.", "Clear draft")) {
            return;
        }
        recipientField.clear();
        bodyArea.clear();
        showProblems(List.of());
        fieldError(recipientField, recipientError, null);
        fieldError(bodyArea, bodyError, null);
        outcomeHost.getChildren().clear();
        recipientField.requestFocus();
    }

    @FXML
    private void useExample() {
        String current = bodyArea.getText();
        if (!current.isEmpty() && !current.equals(EXAMPLE) && !context.dialogs().confirm(exampleButton,
                "Replace your message?", "The example text will replace what you wrote.", "Replace")) {
            return;
        }
        bodyArea.setText(EXAMPLE);
        bodyArea.requestFocus();
    }

    @FXML
    private void openTemplates() {
        if (picker.isShowing()) {
            picker.hide();
        } else {
            picker.show(templateButton);
        }
    }

    private void insertTemplate(Template template) {
        if (!bodyArea.getSelectedText().isEmpty() && !context.dialogs().confirm(templateButton, "Replace the selected text?",
                "\"" + template.name() + "\" will replace the text you selected.", "Replace")) {
            return;
        }
        bodyArea.replaceSelection(template.body());
        bodyArea.requestFocus();
        context.toast("Inserted \"" + template.name() + "\"");
    }

    private void showProblems(List<String> problems) {
        errorBox.getChildren().clear();
        errorBox.setVisible(!problems.isEmpty());
        errorBox.setManaged(!problems.isEmpty());
        if (!problems.isEmpty()) {
            Banner banner = new Banner(Banner.Tone.DANGER, "Fix this before sending", String.join("\n", problems));
            banner.setId("errorBanner");
            errorBox.getChildren().add(banner);
        }
    }

    private static void fieldError(javafx.scene.control.Control field, Label label, String error) {
        field.getStyleClass().remove("invalid");
        label.setVisible(error != null);
        label.setManaged(error != null);
        label.setText(Objects.requireNonNullElse(error, ""));
        if (error != null) {
            field.getStyleClass().add("invalid");
        }
    }
}
