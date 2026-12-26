package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.util.List;
import java.util.Map;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TitledPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** UI-15: a check or a save that fails marks every wrong field, says why beside it and focuses the first. Display lane. */
@Tag("display")
class ProviderFormErrorsTest {

    private UiFixture ui;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(null);
    }

    @AfterEach
    void close() {
        ui.close();
    }

    private void form(ProviderType type, Map<String, String> settings) throws Exception {
        ProviderProfile p = FxSupport.onFx(() -> {
            var added = ui.context.profiles().add(type, "Mine").value();
            var filled = new ProviderProfile(added.id(), added.alias(), type, settings);
            ui.context.profiles().replace(filled);
            return filled;
        });
        ui.show(800, 600);
        ui.settings("SMS providers");
        ListView<ProviderProfile> list = ui.node("profileList");
        FxSupport.runFx(() -> list.getSelectionModel().select(p));
    }

    private void type(String id, String text) throws Exception {
        TextInputControl field = ui.node(id);
        FxSupport.runFx(() -> field.setText(text));
    }

    /** The reason beside a field, or "" while it is not marked. The mark, the text and what a screen reader gets agree. */
    private String reason(String id) throws Exception {
        Node field = ui.node(id);
        Label error = ui.node("error-" + id);
        return FxSupport.onFx(() -> {
            boolean marked = field.getStyleClass().contains("invalid");
            assertEquals(marked, error.isVisible(), id);
            assertEquals(marked, error.isManaged(), id);
            String help = String.valueOf(field.getAccessibleHelp());
            assertEquals(marked, marked && help.startsWith(error.getText()), help);
            return marked ? error.getText() : "";
        });
    }

    private String focus() throws Exception {
        return FxSupport.onFx(() -> ui.scene.getFocusOwner().getId());
    }

    private void assertOnScreen(String id) throws Exception {
        ScrollPane pane = ui.node("providerFormScroll");
        Node field = ui.node(id);
        FxSupport.runFx(() -> {
            Bounds view = pane.localToScene(pane.getLayoutBounds());
            Bounds at = field.localToScene(field.getLayoutBounds());
            assertTrue(at.getMinY() >= view.getMinY() && at.getMaxY() <= view.getMaxY(), id + " at " + at + " in " + view);
        });
    }

    private String banner() throws Exception {
        return FxSupport.onFx(() -> {
            Node found = ui.scene.getRoot().lookup("#formProblems");
            return found == null ? "" : found.getAccessibleText();
        });
    }

    /** OWN-2: Jasmin has two addresses, and the reason belongs to the wrong one. */
    @Test
    void aWrongRestAddressIsMarkedAtItsOwnField() throws Exception {
        form(ProviderType.JASMIN, Map.of("baseUrl", "https://jasmin.example.test", "username", "foo", "restUrl", "http://jasmin.example.test"));
        ui.click("validateProfileButton");
        assertTrue(reason("field-restUrl").startsWith("REST API address: "), reason("field-restUrl"));
        assertEquals("", reason("field-baseUrl"));
    }

    @Test
    void aFailedCheckMarksEveryWrongFieldAndAnEditClearsIt() throws Exception {
        form(ProviderType.TWILIO, Map.of());
        String help = FxSupport.onFx(() -> ui.node0("field-accountSid").getAccessibleHelp());
        type("field-accountSid", "wrong");
        type("field-from", "12");
        assertEquals("", reason("field-accountSid"), "nobody asked yet");
        FxSupport.runFx(() -> ((ScrollPane) ui.node0("providerFormScroll")).setVvalue(1));
        ui.click("validateProfileButton");
        List<String> reasons = List.of(reason("field-accountSid"), reason("field-from"), reason("secret-authToken"));
        assertEquals("An Account SID is AC followed by 32 hex characters.", reasons.get(0));
        assertTrue(reasons.get(1).startsWith("Use a number with +"), reasons.get(1));
        assertTrue(reasons.get(2).startsWith("Auth Token is not set."), reasons.get(2));
        assertEquals("", reason("field-alias"));
        for (String reason : reasons) {
            assertTrue(banner().contains(reason), banner());
        }
        assertEquals("field-accountSid", focus());
        assertOnScreen("field-accountSid");

        type("field-accountSid", "AC" + "0".repeat(32));
        assertEquals("", reason("field-accountSid"));
        assertEquals(help, FxSupport.onFx(() -> ui.node0("field-accountSid").getAccessibleHelp()), "back to the hint");
        assertEquals("", banner(), "the list would name what is fixed");
        assertEquals(reasons.get(1), reason("field-from"), "the others stay marked");
        ui.click("validateProfileButton");
        assertEquals("field-from", focus());
        type("field-from", "Sinyal");
        type("secret-authToken", "synthetic");
        assertEquals("", reason("secret-authToken"));
        ui.click("validateProfileButton");
        assertEquals("", banner());
        assertEquals("", reason("field-from"));
    }

    @Test
    void aFailedSaveNamesAllProblemsAndSavesNothing() throws Exception {
        form(ProviderType.TWILIO, Map.of());
        type("field-alias", " ");
        type("field-accountSid", "wrong");
        ui.click("saveProfileButton");
        for (String id : List.of("field-alias", "field-accountSid", "field-from")) {
            assertFalse(reason(id).isEmpty(), id);
            assertTrue(banner().startsWith("Could not save") && banner().contains(reason(id)), banner());
        }
        assertEquals("", reason("secret-authToken"), "a credential may come later");
        assertEquals("field-alias", focus());
        assertEquals(Map.of(), FxSupport.onFx(() -> ui.context.profiles().profiles().get(1).settings()));
    }

    /** The address is wrong, so nobody is asked to trust it. An option that is folded away is shown. */
    @Test
    void aWrongAdvancedOptionIsOpenedAndTheTrustQuestionWaits() throws Exception {
        form(ProviderType.ANDROID_GATEWAY, Map.of("baseUrl", "https://10.0.0.2:8080", "username", "me"));
        type("field-simNumber", "9");
        TitledPane advanced = ui.node("advancedPane");
        FxSupport.runFx(() -> advanced.setExpanded(false));
        ui.click("saveProfileButton");
        assertEquals(List.of(), ui.dialogs.asked);
        assertTrue(FxSupport.onFx(advanced::isExpanded));
        assertEquals("field-simNumber", focus());
        assertOnScreen("field-simNumber");
    }

    @Test
    void aMissingEnvironmentVariableMarksTheChoiceThatAsksForIt() throws Exception {
        form(ProviderType.TWILIO, Map.of("accountSid", "AC" + "0".repeat(32), "from", "Sinyal", "authToken.useEnv", "true"));
        ui.click("validateProfileButton");
        assertTrue(reason("useenv-authToken").contains("is not set"), reason("useenv-authToken"));
        assertEquals("", reason("secret-authToken"));
        assertEquals("useenv-authToken", focus(), "the field itself is off");
        CheckBox env = ui.node("useenv-authToken");
        FxSupport.runFx(() -> env.setSelected(false));
        assertEquals("", reason("useenv-authToken"));
    }
}
