package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.provider.ProviderField;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderSchema;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** R2: one credential source at a time, chosen on Save, and Forget really forgets. Synthetic values only. Display lane. */
@Tag("display")
class CredentialSourceFlowTest {

    private static final String TYPED = "synthetic-typed-A";
    private static final String FROM_ENV = "synthetic-env-B";
    private static final ProviderField TOKEN = ProviderSchema.fields(ProviderType.TWILIO).stream()
            .filter(ProviderField::secret).findFirst().orElseThrow();
    @TempDir Path data;
    private UiFixture ui;
    private String id;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        id = FxSupport.onFx(() -> {
            var p = ui.context.profiles().add(ProviderType.TWILIO, "Twilio test").value();
            ui.context.profiles().replace(new ProviderProfile(p.id(), p.alias(), p.type(),
                    Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006")));
            ui.context.selectProfile(p.id());
            return p.id();
        });
        ui.environment.put(TOKEN.envName(id), FROM_ENV);
        ui.show(1040, 720);
        ui.settings("SMS providers");
    }

    @AfterEach
    void close() {
        if (ui != null) {
            ui.close();
        }
    }

    private void type(String node, String text) throws Exception {
        TextField field = ui.node(node);
        FxSupport.runFx(() -> field.setText(text));
    }

    private void environmentOption(boolean on) throws Exception {
        CheckBox box = ui.node("useenv-authToken");
        FxSupport.runFx(() -> box.setSelected(on));
    }

    /** What a send would use right now. */
    private Optional<String> inUse() throws Exception {
        return FxSupport.onFx(() -> ui.secrets.resolve(ui.context.profiles().find(id).orElseThrow(), TOKEN));
    }

    private String status() throws Exception {
        Label label = ui.node("source-authToken");
        return FxSupport.onFx(label::getText);
    }

    @Test
    void forgettingAlsoDropsATypedValueThatWasNotSavedYet() throws Exception {
        type("secret-authToken", TYPED);
        type("field-from", "+15005550009");
        ui.settings("Privacy");
        ui.click("forgetButton");
        ui.settings("SMS providers");
        PasswordField token = ui.node("secret-authToken");
        assertEquals("", FxSupport.onFx(token::getText), "the field is empty");
        FxSupport.runFx(token::undo);
        assertEquals("", FxSupport.onFx(token::getText), "and undo does not bring it back");
        assertEquals("+15005550009", FxSupport.onFx(() -> ((TextField) ui.node0("field-from")).getText()), "ordinary edits stay");
        ui.click("saveProfileButton");
        assertFalse(ui.secrets.hasStored(id, "authToken"), "saving something else does not bring the value back");
        assertEquals(Optional.empty(), inUse());
    }

    @Test
    void forgettingDisarmsAndLeavesTheEnvironmentToTheSystem() throws Exception {
        environmentOption(true);
        ui.click("saveProfileButton");
        FxSupport.runFx(() -> ui.context.liveMode().arm(ui.context.profiles().selected()));
        ui.settings("Privacy");
        ui.click("forgetButton");
        assertEquals("", FxSupport.onFx(() -> ui.context.liveMode().armedProfileIdProperty().get()));
        assertEquals(Optional.of(FROM_ENV), inUse(), "Sinyal cannot and does not remove a system variable");
    }

    @Test
    void choosingTheEnvironmentOnSaveStopsUseOfTheTypedValue() throws Exception {
        type("secret-authToken", TYPED);
        ui.click("saveProfileButton");
        assertEquals(Optional.of(TYPED), inUse());

        environmentOption(true);
        assertEquals(Optional.of(TYPED), inUse(), "nothing changes before Save");
        ui.click("discardProfileButton");
        assertEquals(Optional.of(TYPED), inUse(), "Discard keeps the old choice");
        assertFalse(FxSupport.onFx(() -> ((CheckBox) ui.node0("useenv-authToken")).isSelected()));

        environmentOption(true);
        ui.click("saveProfileButton");
        assertEquals(Optional.of(FROM_ENV), inUse());
        assertFalse(ui.secrets.hasStored(id, "authToken"), "the typed value is gone, not just unused");
        ui.environment.clear();
        assertEquals(Optional.empty(), inUse(), "a missing variable never falls back to the old value");
    }

    @Test
    void goingBackToATypedValueNeedsANewOne() throws Exception {
        type("secret-authToken", TYPED);
        ui.click("saveProfileButton");
        environmentOption(true);
        ui.click("saveProfileButton");
        environmentOption(false);
        ui.click("saveProfileButton");
        assertEquals(Optional.empty(), inUse(), "the first value does not come back");
        type("secret-authToken", "synthetic-typed-C");
        ui.click("saveProfileButton");
        assertEquals(Optional.of("synthetic-typed-C"), inUse());
    }

    @Test
    void theFormNamesTheSourceInUseAndAllowsOnlyOne() throws Exception {
        assertTrue(status().contains("No credential"), status());
        type("secret-authToken", TYPED);
        ui.click("saveProfileButton");
        assertTrue(status().contains("typed this session"), status());
        environmentOption(true);
        assertTrue(FxSupport.onFx(() -> ui.node0("secret-authToken").isDisabled()), "one source at a time");
        assertTrue(status().contains("Save") && status().contains("typed"), "says that saving drops the typed value: " + status());
        ui.click("saveProfileButton");
        assertTrue(status().contains(TOKEN.envName(id)) && !status().contains("not set"), status());
        ui.environment.clear();
        environmentOption(false);
        environmentOption(true);
        assertTrue(status().contains(TOKEN.envName(id)) && status().contains("not set"), "names the missing variable: " + status());
    }

    @Test
    void noValueReachesTheScreenOrTheDisk() throws Exception {
        type("secret-authToken", TYPED);
        ui.click("saveProfileButton");
        environmentOption(true);
        ui.click("saveProfileButton");
        assertTrue(FxSupport.waitFor(() -> Files.exists(data.resolve("settings.json"))));
        FxSupport.runFx(() -> ui.scene.getRoot().lookupAll("*").stream().filter(Labeled.class::isInstance)
                .map(n -> String.valueOf(((Labeled) n).getText()))
                .forEach(text -> assertFalse(text.contains(TYPED) || text.contains(FROM_ENV), text)));
        ui.close();
        String disk = Files.readString(data.resolve("settings.json"));
        assertFalse(disk.contains(TYPED) || disk.contains(FROM_ENV));
        assertEquals(0, ui.liveCalls.get() + ui.simulatorCalls.get());
    }
}
