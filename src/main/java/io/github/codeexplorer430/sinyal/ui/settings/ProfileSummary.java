package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderSchema;
import io.github.codeexplorer430.sinyal.provider.SendSummary;
import io.github.codeexplorer430.sinyal.ui.AppContext;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Which profile the form below belongs to, where it sends and whether it can. Stays in place while the form scrolls. */
final class ProfileSummary extends VBox {

    private final AppContext context;
    private final Label name = new Label();
    private final Label facts = new Label();

    ProfileSummary(AppContext context) {
        super(2);
        this.context = context;
        setId("profileSummary");
        getStyleClass().add("panel");
        name.setId("summaryName");
        name.getStyleClass().add("section-title");
        name.setWrapText(true);
        name.setMinHeight(USE_PREF_SIZE);
        facts.setId("summaryFacts");
        facts.setWrapText(true);
        facts.setMinHeight(USE_PREF_SIZE);
        getChildren().addAll(name, facts);
    }

    void show(ProviderProfile profile, boolean dirty) {
        boolean selected = profile.equals(context.profiles().selected());
        name.setText(profile.alias() + (dirty ? "  • unsaved changes" : ""));
        facts.setText(profile.type().displayName() + " • " + target(profile) + " • "
                + (profile.type().isSimulated() ? "never sends"
                        : context.liveMode().isArmedFor(profile) ? "live sending is ON" : "live sending is off")
                + (selected ? " • in use" : " • not in use"));
        setAccessibleText("Selected profile: " + name.getText() + ". " + facts.getText());
    }

    private String target(ProviderProfile profile) {
        return switch (profile.type()) {
            case SIMULATOR -> "no server";
            case GAMMU -> context.secrets().processTrust().isApproved(profile.id(),
                    profile.settings().getOrDefault("executable", ""), profile.settings().getOrDefault("config", ""))
                    ? "local command, approved" : "local command, not approved";
            case TWILIO -> "https://api.twilio.com";
            case VONAGE -> "https://rest.nexmo.com";
            case ANDROID_GATEWAY, JASMIN -> {
                String base = profile.settings().getOrDefault("baseUrl", "");
                yield base.isEmpty() ? "no server address yet"
                        : SendSummary.origins(profile.settings()) + (ProviderSchema.addressProblem(profile.settings()) != null ? ", not allowed"
                                : context.secrets().isOriginTrusted(profile) ? ", trusted for this session" : ", not trusted yet");
            }
        };
    }
}
