package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.net.EndpointPolicy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** What keeps a profile from sending, as far as it shows without a connection. "Check settings" and the live switch both ask here. */
public final class ProfileCheck {

    private ProfileCheck() {
    }

    /** A saved profile: its settings, its credentials, and the approvals of this session. */
    public static List<String> problems(ProviderProfile saved, SecretStore store) {
        return FieldProblem.texts(fieldProblems(saved, store));
    }

    /** The same, with the field each one belongs to. */
    public static List<FieldProblem> fieldProblems(ProviderProfile saved, SecretStore store) {
        List<FieldProblem> problems = incomplete(saved, saved.settings(), store, key -> false);
        if (!store.isOriginTrusted(saved) && EndpointPolicy.problem(saved.settings().get("baseUrl")) == null) {
            problems.add(new FieldProblem("", "This server is not trusted for this session. Press \"Trust this server\" in the provider form."));
        }
        if (saved.type() == ProviderType.GAMMU && !store.processTrust().isApproved(saved.id(),
                saved.settings().getOrDefault("executable", ""), saved.settings().getOrDefault("config", ""))) {
            problems.add(new FieldProblem("", "The command is not approved for this session. Press \"Approve this command…\" in the provider form."));
        }
        return problems;
    }

    /**
     * Settings and credentials only: trust and approval come after Save.
     *
     * @param settings the values to look at, which may be edits of {@code saved}
     * @param typed whether a credential was typed for a field but not saved yet
     */
    public static List<FieldProblem> incomplete(ProviderProfile saved, Map<String, String> settings, SecretStore store,
                                                Predicate<String> typed) {
        List<FieldProblem> problems = new ArrayList<>(ProviderSchema.problems(saved.type(), settings));
        for (ProviderField field : ProviderSchema.fields(saved.type())) {
            if (field.secret() && "true".equals(settings.get(field.useEnvKey()))) {
                if (store.isVariableMissing(saved, field)) {
                    problems.add(new FieldProblem(field.key(), field.label() + ": the environment variable " + field.envName(saved.id())
                            + " is not set. Set it and restart Sinyal, or type a value instead."));
                }
            } else if (field.secret() && !typed.test(field.key()) && !store.hasStored(saved.id(), field.key())) {
                problems.add(new FieldProblem(field.key(), field.label() + " is not set. Enter it, or choose the environment variable option."));
            }
        }
        return problems;
    }
}
