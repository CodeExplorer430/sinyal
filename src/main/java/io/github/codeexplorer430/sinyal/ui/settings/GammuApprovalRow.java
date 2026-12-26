package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.net.ProcessTrust;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.ui.AppContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The operator's approval of the exact program Sinyal may run for a Gammu profile. Saved settings are
 * input, not permission: nothing runs until this is approved, and any change to the files cancels it.
 */
final class GammuApprovalRow extends VBox {

    private final AppContext context;
    private final ProviderProfile profile;
    private final Runnable onChange;
    private final Label status = new Label();
    private final Button approve = new Button("Approve this command…");
    /** For display only: reading the program for every key typed is slow. What decides about sending asks {@link ProcessTrust}. */
    private boolean approved;

    GammuApprovalRow(AppContext context, ProviderProfile profile, Runnable onChange) {
        super(6);
        this.context = context;
        this.profile = profile;
        this.onChange = onChange;
        Label title = new Label("Approval to run the command");
        title.getStyleClass().add("field-label");
        status.setWrapText(true);
        status.setId("commandApprovalStatus");
        approve.setId("approveCommandButton");
        approve.setMinWidth(Region.USE_PREF_SIZE);
        approve.setOnAction(e -> approve());
        getChildren().addAll(title, status, approve);
        lookAgain();
        refresh(false);
    }

    /** Reads the files. {@link #refresh} shows the answer. */
    void lookAgain() {
        approved = context.secrets().processTrust().isApproved(profile.id(), executable(), config());
    }

    /** What the last look said. */
    boolean isApproved() {
        return approved;
    }

    void refresh(boolean dirty) {
        status.setText(approved
                ? "Approved for this session. Sinyal re-checks the files before every send."
                : dirty ? "Save your changes first, then approve the saved command."
                        : "Not approved. Sinyal will not run the command until you approve it.");
        status.getStyleClass().setAll("hint");
        approve.setDisable(dirty || approved);
    }

    private String executable() {
        return profile.settings().getOrDefault("executable", "");
    }

    private String config() {
        return profile.settings().getOrDefault("config", "");
    }

    private void approve() {
        ProcessTrust trust = context.secrets().processTrust();
        try {
            ProcessTrust.Resolved resolved = trust.preview(executable(), config());
            String text = "Sinyal will run:\n" + resolved.executable()
                    + (resolved.config() == null ? "" : "\nwith the config:\n" + resolved.config())
                    + "\n\nApprove only a program you installed yourself. Sinyal never uses a shell and passes the "
                    + "message on standard input. Approval ends when Sinyal closes or the command changes.";
            if (context.dialogs().confirm(approve, "Allow Sinyal to run this command?", text, "Approve")) {
                trust.approve(profile.id(), executable(), config());
                context.toast("Command approved for this session");
            }
        } catch (ProcessTrust.Untrusted e) {
            context.dialogs().inform(approve, "This command cannot be approved", e.getMessage());
        }
        lookAgain();
        onChange.run();
    }
}
