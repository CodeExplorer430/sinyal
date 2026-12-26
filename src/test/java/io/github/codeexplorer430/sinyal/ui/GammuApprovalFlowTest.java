package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.net.ProcessTrust;
import io.github.codeexplorer430.sinyal.net.TestPermissions;
import io.github.codeexplorer430.sinyal.provider.ProfileCheck;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** TEST-04: approving the Gammu command on screen, with a harmless temporary script that nothing ever starts. Display lane. */
@Tag("display")
class GammuApprovalFlowTest {

    @TempDir Path dir;
    private Path script;
    private UiFixture ui;
    private ProviderProfile gammu;

    @BeforeEach
    void open() throws Exception {
        TestPermissions.set(dir, "rwx------");
        script = Files.writeString(dir.resolve("inject"), "#!/bin/sh\nexit 1\n");
        TestPermissions.set(script, "rwx------");
        ui = new UiFixture(dir.resolve("data"));
        gammu = FxSupport.onFx(() -> {
            var added = ui.context.profiles().add(ProviderType.GAMMU, "My modem").value();
            var p = new ProviderProfile(added.id(), added.alias(), added.type(),
                    Map.of("executable", script.toString(), "timeoutSeconds", "5"));
            ui.context.profiles().replace(p);
            ui.context.selectProfile(p.id());
            return p;
        });
        ui.show(1040, 720);
        openForm();
    }

    @AfterEach
    void close() {
        if (ui != null) {
            ui.close();
        }
    }

    private void openForm() throws Exception {
        ui.settings("SMS providers");
        ListView<ProviderProfile> list = ui.node("profileList");
        FxSupport.runFx(() -> {
            list.getSelectionModel().select(0);
            list.getSelectionModel().select(gammu);
        });
    }

    private boolean approved() throws Exception {
        String status = FxSupport.onFx(((Label) ui.node("commandApprovalStatus"))::getText);
        boolean ok = ui.secrets.processTrust().isApproved(gammu.id(), script.toString(), "");
        assertEquals(ok, status.startsWith("Approved for this session"), "screen and rule agree: " + status);
        assertEquals(ok, FxSupport.onFx(() -> ui.node0("approveCommandButton").isDisabled()), "the button is off once approved");
        return ok;
    }

    @Test
    void theCommandIsApprovedOnlyByYesAndOnlyUntilTheFileChanges() throws Exception {
        assertFalse(approved(), "a saved setting is no permission");
        ui.dialogs.answer = false;
        ui.click("approveCommandButton");
        assertEquals(1, ui.dialogs.asked.size());
        assertTrue(ui.dialogs.asked.get(0).contains(script.toRealPath().toString()), "names the real file: " + ui.dialogs.asked);
        assertFalse(approved(), "Cancel approves nothing");

        ui.dialogs.answer = true;
        ui.click("approveCommandButton");
        assertTrue(approved());

        Files.writeString(script, "#!/bin/sh\nexit 2\n");
        openForm();
        assertFalse(approved(), "another content needs another approval");
    }

    @Test
    void aCommandThatCannotBeTrustedIsNotEvenOffered() throws Exception {
        Files.delete(script);
        ui.click("approveCommandButton");
        assertEquals(1, ui.dialogs.asked.size());
        assertTrue(ui.dialogs.asked.get(0).startsWith("INFO This command cannot be approved"), ui.dialogs.asked.toString());
        assertFalse(approved());
    }

    /** UI-12: the missing approval is one of the things that keep live sending off. The fixture has no Gammu gateway, so ask the check. */
    @Test
    void checkSettingsNamesTheMissingApproval() throws Exception {
        ui.click("validateProfileButton");
        assertTrue(banner("danger").contains("not approved"), banner("danger"));
        ui.click("approveCommandButton");
        ui.click("validateProfileButton");
        assertTrue(banner("ok").contains("Settings look complete"), banner("ok"));
    }

    /** CODE-19: typing asks no file; what decides about sending always does, and then the screen follows. */
    @Test
    void typingDoesNotReadTheProgramAgainButEveryDecisionDoes() throws Exception {
        ui.click("approveCommandButton");
        assertTrue(approved());
        String before = shown();
        Files.writeString(script, "#!/bin/sh\nexit 2\n");
        TextField config = ui.node("field-config");
        FxSupport.runFx(() -> config.setText("/etc/x"));
        FxSupport.runFx(() -> config.setText(""));
        assertEquals(before, shown(), "the remembered answer");

        ProviderProfile now = ui.context.profiles().selected();
        String refusal = FxSupport.onFx(() -> ui.context.liveMode().refusal(now) + ProfileCheck.problems(now, ui.secrets));
        assertTrue(refusal.contains("The command is not approved for this session."), refusal);
        assertThrows(ProcessTrust.Untrusted.class, () -> ui.secrets.processTrust().verify(gammu.id(), script.toString(), ""),
                "what GammuGateway asks before every send");

        ui.click("validateProfileButton");
        assertFalse(approved(), "Check settings looks again");
        assertTrue(shown().contains("not approved"), shown());

        ui.click("approveCommandButton");
        assertTrue(approved(), "approving looks again");
        Files.writeString(script, "#!/bin/sh\nexit 3\n");
        FxSupport.runFx(() -> config.setText("/etc/x"));
        ui.click("saveProfileButton");
        assertTrue(shown().contains("not approved"), "saving looks again: " + shown());
    }

    private String shown() throws Exception {
        return FxSupport.onFx(() -> ((Label) ui.node0("commandApprovalStatus")).getText() + " | " + ((Label) ui.node0("summaryFacts")).getText());
    }

    private String banner(String tone) throws Exception {
        return FxSupport.onFx(() -> {
            var found = ui.scene.getRoot().lookup(".banner." + tone);
            return found == null ? "(none)" : found.getAccessibleText();
        });
    }
}
