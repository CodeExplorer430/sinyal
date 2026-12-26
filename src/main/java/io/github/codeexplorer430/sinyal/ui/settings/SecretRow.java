package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.config.ProfileDraft;
import io.github.codeexplorer430.sinyal.provider.ProviderField;
import io.github.codeexplorer430.sinyal.ui.AppContext;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;

/** One credential of a provider: typed for this session or read from its environment variable, never both. Shows which, not the value. */
final class SecretRow extends VBox {

    private final AppContext context;
    private final ProfileDraft draft;
    private final ProviderField field;
    private final PasswordField input = new PasswordField();
    private final Label source = new Label();
    private final CheckBox useEnv = new CheckBox("Read it from an environment variable instead");
    private final FieldError typedError;
    private final FieldError envError;

    SecretRow(AppContext context, ProfileDraft draft, ProviderField field, Runnable onChange) {
        super(8);
        this.context = context;
        this.draft = draft;
        this.field = field;
        Label name = new Label(field.label() + " *");
        name.getStyleClass().add("field-label");
        input.setId("secret-" + field.key());
        input.setAccessibleText(field.label());
        input.setAccessibleHelp(field.hint());
        name.setLabelFor(input);
        typedError = new FieldError(input);
        input.textProperty().addListener((o, a, b) -> {
            draft.setSecret(field.key(), b.toCharArray());
            clearErrors();
            onChange.run();
        });
        Label help = hint(field.hint() + " Never written to disk, logs or history.");
        useEnv.setId("useenv-" + field.key());
        envError = new FieldError(useEnv);
        useEnv.setWrapText(true);
        useEnv.setSelected(draft.usesEnvironment(field));
        useEnv.selectedProperty().addListener((o, was, now) -> {
            draft.set(field.useEnvKey(), now ? "true" : "");
            clearErrors();
            onChange.run();
        });
        input.disableProperty().bind(useEnv.selectedProperty());
        Label variable = hint("Variable: " + variable() + ". Sinyal fixes this name; set it before you start Sinyal.");
        source.setId("source-" + field.key());
        source.setWrapText(true);
        getChildren().addAll(name, input, typedError, help, useEnv, envError, variable, source);
        refresh();
    }

    void refresh() {
        boolean stored = context.secrets().hasStored(draft.base().id(), field.key());
        input.setPromptText(stored ? "Set for this session. Type to replace." : "Not set");
        source.setText("In use: " + inUse(stored) + change(stored));
    }

    /** Beside the way that is chosen: the field is off while the variable is used. */
    FieldError error() {
        return useEnv.isSelected() ? envError : typedError;
    }

    private void clearErrors() {
        typedError.clear();
        envError.clear();
    }

    /** Wipes what was typed and not saved. */
    void forgetTyped() {
        input.clear();
        refresh();
    }

    private String inUse(boolean stored) {
        if (!savedFromEnvironment()) {
            return stored ? "the value typed this session." : "nothing. No credential is set, so nothing can be sent.";
        }
        if (!context.secrets().isOriginTrusted(draft.base())) {
            return "the variable " + variable() + ". Sinyal does not read it before you trust the server.";
        }
        return context.secrets().isVariableMissing(draft.base(), field)
                ? "nothing. The variable " + variable() + " is not set, so nothing can be sent. Set it and restart Sinyal, "
                        + "or type a value instead."
                : "the variable " + variable() + ".";
    }

    /** What Save will do, if that differs from the source in use. */
    private String change(boolean stored) {
        boolean typed = draft.hasTypedSecret(field.key());
        if (draft.usesEnvironment(field)) {
            return savedFromEnvironment() ? ""
                    : " Save switches to the variable" + (stored || typed ? " and forgets the typed value." : ".")
                            + (context.secrets().isVariableMissing(draft.base(), field) ? " It is not set right now." : "");
        }
        if (typed) {
            return " Save switches to the value you typed.";
        }
        return savedFromEnvironment() ? " Save stops reading the variable; type a value to replace it." : "";
    }

    private boolean savedFromEnvironment() {
        return "true".equals(draft.base().settings().get(field.useEnvKey()));
    }

    private String variable() {
        return field.envName(draft.base().id());
    }

    private static Label hint(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("hint");
        label.setWrapText(true);
        return label;
    }
}
