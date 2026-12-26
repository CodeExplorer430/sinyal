package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.data.HistoryEntry;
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
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.Icons;
import io.github.codeexplorer430.sinyal.ui.components.SegmentRuler;
import io.github.codeexplorer430.sinyal.ui.components.StatusLadder;
import io.github.codeexplorer430.sinyal.ui.components.TemplatePicker;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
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
    /** A result arrived while another page was open. */
    private boolean unseen;
    /** The draft as it was sent or simulated, while that is running or worked. Closing asks about any other text. */
    private String handedOver = "";
    /** Why nothing can be sent right now; empty when Send may be pressed. */
    private final StringProperty blocked = new SimpleStringProperty("");
    private final Label factProvider = new Label();
    private final Label factMode = new Label();
    private final Label factTo = new Label();
    private final Label factEncoding = new Label();
    private final Label factParts = new Label();

    @FXML private ScrollPane page;
    @FXML private HBox modeBand;
    @FXML private Label modeText;
    @FXML private Hyperlink modeLink;
    @FXML private VBox errorBox;
    @FXML private Label recipientLabel;
    @FXML private TextField recipientField;
    @FXML private Label recipientError;
    @FXML private Button templateButton;
    @FXML private Button exampleButton;
    @FXML private Label bodyLabel;
    @FXML private TextArea bodyArea;
    @FXML private Label counterLabel;
    @FXML private Label bodyError;
    @FXML private VBox rulerHost;
    @FXML private Label multipartNote;
    @FXML private Label linkNote;
    @FXML private ProgressBar progress;
    @FXML private Label recallNote;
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
        recipientLabel.setLabelFor(recipientField);
        bodyLabel.setLabelFor(bodyArea);
        TabKey.leaves(bodyArea);
        rulerHost.getChildren().add(ruler);
        ladderHost.getChildren().add(ladder);
        var parts = ((VBox) modeBand.getParent()).getChildren();
        parts.add(parts.indexOf(modeBand) + 1, new LastUsedOffer(context));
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
        for (StringProperty edited : List.of(context.recipientProperty(), context.bodyProperty())) {
            edited.addListener((o, a, b) -> {
                refreshDraft();
                if (recipientError.isVisible() || bodyError.isVisible()) {
                    check(recipientError.isVisible(), bodyError.isVisible());
                }
            });
        }
        context.destinationProperty().addListener((o, a, now) -> {
            if (now == Destination.COMPOSE && unseen) {
                unseen = false;
                scrollToOutcome(); // only now: a page that is not shown forgets where it was scrolled to
            }
        });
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
        context.setUnsavedEdits("compose", () -> bodyArea.getText().isBlank() || bodyArea.getText().equals(EXAMPLE)
                || draft().equals(handedOver) ? "" : "a message that was not sent");
        refreshMode();
        refreshDraft();
    }

    private String draft() {
        return recipientField.getText() + "\n" + bodyArea.getText();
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
        boolean link = number.isValid() && number.value().e164().startsWith("+63") && MessageBody.hasLink(text);
        linkNote.setVisible(link);
        linkNote.setManaged(link);
        factTo.setText(number.isValid() ? number.value().masked() : "—");
        if (!context.sendingProperty().get()) { // until then the ladder belongs to the message on its way
            ladder.showReady(number.isValid() && MessageBody.validate(text).isValid());
        }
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
        if (!check(true, true)) {
            (recipientError.isVisible() ? recipientField : bodyArea).requestFocus();
            return;
        }
        ValidationResult<PhoneNumber> number = PhoneNumber.parse(recipientField.getText());
        ValidationResult<String> text = MessageBody.validate(bodyArea.getText());
        ProviderProfile profile = context.profiles().selected();
        boolean live = !profile.type().isSimulated();
        SegmentEstimate estimate = SegmentEstimator.estimate(text.value());
        SendRequest request = new SendRequest(number.value(), text.value(), estimate, profile, context.clock().instant());
        if (live) {
            if (!context.liveMode().allowedDestinations(profile).contains(number.value().e164())) {
                refused(request, "That number is not on your allowed destinations list. Nothing was sent.");
                return;
            }
            if (!confirmLive(profile, number.value(), estimate, text.value())) {
                return;
            }
            try {
                request = request.withAuthorization(context.liveMode().authorize(request));
            } catch (IllegalStateException e) {
                refused(request, e.getMessage());
                return;
            }
        }
        startSend(request);
    }

    /** Marks the fields it is asked about, clears the ones that are right, and lists what is left. */
    private boolean check(boolean recipient, boolean body) {
        List<String> problems = new ArrayList<>();
        if (recipient) {
            ValidationResult<PhoneNumber> number = PhoneNumber.parse(recipientField.getText());
            fieldError(recipientField, recipientError, number.error());
            if (!number.isValid()) {
                problems.add("Recipient: " + number.error());
            }
        }
        if (body) {
            ValidationResult<String> text = MessageBody.validate(bodyArea.getText());
            fieldError(bodyArea, bodyError, text.error());
            if (!text.isValid()) {
                problems.add("Message: " + text.error());
            }
        }
        showProblems(problems);
        return problems.isEmpty();
    }

    private boolean confirmLive(ProviderProfile profile, PhoneNumber to, SegmentEstimate estimate, String text) {
        var unresolved = context.unresolvedSends();
        String repeat = !unresolved.mayRepeat(to.e164(), text) ? ""
                : (unresolved.isFull() ? "\n\nToo many sends were never confirmed for Sinyal to remember each one. If this is one of them, sending "
                        + "again " : "\n\nYou already tried to send this text to this number, and Sinyal could not confirm the result. Sending again ")
                + "may deliver the message twice.";
        String details = String.join("\n", io.github.codeexplorer430.sinyal.provider.SendSummary.lines(profile));
        String twin = context.liveMode().allowedDestinations(profile).stream()
                .anyMatch(n -> !n.equals(to.e164()) && PhoneNumber.mask(n).equals(to.masked()))
                ? "\nAnother allowed number looks the same when masked. Show the full number to be sure." : "";
        return context.dialogs().confirmMasked(sendButton, "Send a real SMS?",
                "Provider: " + profile.alias() + (details.isEmpty() ? "" : "\n" + details) + "\nTo: " + to.masked() + twin
                        + "\nParts: " + estimate.segments() + " (" + estimate.encoding().label() + ")\n\n"
                        + "This submits the message to a real provider and may cost money. Once submitted it cannot be recalled, "
                        + "and Sinyal cannot confirm delivery."
                        + repeat, "Send for real", to.masked(), to.e164());
    }

    private void startSend(SendRequest request) {
        boolean sendHadFocus = focusOwner() == sendButton;
        try {
            context.currentSend().start(request, this::finish);
        } catch (IllegalStateException e) {
            refused(request, e.getMessage());
            return;
        }
        handedOver = draft();
        context.profiles().markUsed(request.profile().id());
        boolean live = context.currentSend().isLive();
        progress.setProgress(javafx.scene.control.ProgressIndicator.INDETERMINATE_PROGRESS);
        progress.setAccessibleText(live ? recallNote.getText() : "Simulating the send.");
        showWhileSending(true, live);
        if (sendHadFocus) {
            progress.requestFocus(); // Send is disabled now, and JavaFX would move on to a button of the menu
        }
        ladder.showSubmitting();
    }

    private void showWhileSending(boolean sending, boolean live) {
        progress.setVisible(sending);
        progress.setManaged(sending);
        recallNote.setVisible(live);
        recallNote.setManaged(live);
    }

    private Node focusOwner() {
        return page.getScene() == null ? null : page.getScene().getFocusOwner();
    }

    private void finish(HistoryEntry entry, SendOutcome outcome) {
        boolean nobodyTookTheFocus = focusOwner() == progress;
        showWhileSending(false, false);
        if (!outcome.isTaken()) {
            handedOver = "";
        }
        showOutcome(outcome, entry.providerType(), entry.maskedRecipient(), entry.at());
        if (nobodyTookTheFocus) {
            sendButton.requestFocus();
        }
        if (context.destinationProperty().get() != Destination.COMPOSE) {
            unseen = true;
            OutcomeText text = OutcomeText.of(outcome, entry.providerType());
            context.toast(text.tone(), text.title() + ": " + entry.maskedRecipient() + ". Open Compose for details.");
        }
    }

    /** Nothing was started, so there is no history entry either. */
    private void refused(SendRequest request, String reason) {
        showOutcome(SendOutcome.refused(reason), request.profile().type(),
                request.recipient().masked(), context.clock().instant());
    }

    private void showOutcome(SendOutcome outcome, ProviderType provider, String masked, Instant at) {
        ladder.showOutcome(outcome.status(), provider.isSimulated());
        OutcomeText text = OutcomeText.of(outcome, provider);
        // Number and time: the result stays while the next message is typed.
        Banner banner = new Banner(text.tone(), text.title(),
                "To " + masked + ", " + HistoryController.when(at, context.clock()) + ". " + text.body()).copyable();
        banner.setId("outcomeBanner");
        outcomeHost.getChildren().setAll(banner);
        scrollToOutcome();
    }

    /** The result is the last thing on the page, below the fold in a small window. */
    private void scrollToOutcome() {
        page.applyCss();
        page.layout();
        page.setVvalue(page.getVmax());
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
