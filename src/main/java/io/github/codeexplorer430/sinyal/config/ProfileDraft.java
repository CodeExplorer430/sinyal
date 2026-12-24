package io.github.codeexplorer430.sinyal.config;

import io.github.codeexplorer430.sinyal.provider.ProviderField;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderSchema;
import io.github.codeexplorer430.sinyal.provider.SecretStore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * An editable copy of one profile. Nothing reaches the {@link ProfileBook} or the {@link SecretStore}
 * until {@link #save}; {@link #discard} forgets everything. Typed secrets are held as char[] and
 * are wiped on save and discard.
 */
public final class ProfileDraft {

    private final ProviderProfile base;
    private final int baseRevision;
    private String alias;
    private final Map<String, String> settings;
    private final Map<String, char[]> secrets = new HashMap<>();

    public ProfileDraft(ProviderProfile base, int baseRevision) {
        this.base = base;
        this.baseRevision = baseRevision;
        this.alias = base.alias();
        this.settings = new HashMap<>(base.settings());
    }

    public ProviderProfile base() {
        return base;
    }

    public String alias() {
        return alias;
    }

    public void setAlias(String alias) {
        this.alias = alias == null ? "" : alias;
    }

    public String get(String key) {
        return settings.getOrDefault(key, "");
    }

    public void set(String key, String value) {
        if (value == null || value.isBlank()) {
            settings.remove(key);
        } else {
            settings.put(key, value);
        }
    }

    /** A typed secret; wipes any previous one for the same key. */
    public void setSecret(String key, char[] value) {
        char[] old = value == null || value.length == 0 ? secrets.remove(key) : secrets.put(key, value.clone());
        if (old != null) {
            java.util.Arrays.fill(old, '\0');
        }
    }

    public boolean hasTypedSecret(String key) {
        return secrets.containsKey(key);
    }

    public boolean usesEnvironment(ProviderField field) {
        return "true".equals(get(field.useEnvKey()));
    }

    public boolean isDirty() {
        return !alias.strip().equals(base.alias()) || !normalized().equals(base.settings()) || !secrets.isEmpty();
    }

    /** Local checks only: shapes and required fields. No network, no credential test. */
    public List<String> validate(ProfileBook book, SecretStore store) {
        List<String> problems = new ArrayList<>();
        String aliasProblem = book.checkAlias(alias, base.id());
        if (aliasProblem != null) {
            problems.add(aliasProblem);
        }
        problems.addAll(ProviderSchema.validate(base.type(), normalized()));
        for (ProviderField field : ProviderSchema.fields(base.type())) {
            if (field.secret() && usesEnvironment(field)) {
                if (store.isVariableMissing(base, field)) {
                    problems.add(field.label() + ": the environment variable " + field.envName(base.id())
                            + " is not set. Set it and restart Sinyal, or type a value instead.");
                }
            } else if (field.secret() && !secrets.containsKey(field.key()) && !store.hasStored(base.id(), field.key())) {
                problems.add(field.label() + " is not set. Enter it, or choose the environment variable option.");
            }
        }
        return problems;
    }

    /** Applies the draft. Alias and shape problems or a stale base throw; credentials may still be missing. */
    public ProviderProfile save(ProfileBook book, SecretStore store) {
        if (book.revision() != baseRevision && !book.find(base.id()).map(p -> p.equals(base)).orElse(false)) {
            throw new StaleDraftException();
        }
        String aliasProblem = book.checkAlias(alias, base.id());
        if (aliasProblem != null) {
            throw new IllegalArgumentException(aliasProblem);
        }
        List<String> shape = ProviderSchema.validate(base.type(), normalized());
        if (!shape.isEmpty()) {
            throw new IllegalArgumentException(shape.get(0));
        }
        ProviderProfile updated = new ProviderProfile(base.id(), alias.strip(), base.type(), normalized());
        book.replace(updated);
        for (ProviderField field : ProviderSchema.fields(base.type())) {
            if (field.secret() && usesEnvironment(field)) {
                store.put(base.id(), field.key(), null); // one source at a time: the typed value is wiped, not kept in reserve
            } else if (secrets.containsKey(field.key())) {
                store.put(base.id(), field.key(), secrets.get(field.key()));
            }
        }
        discard();
        return updated;
    }

    public void discard() {
        secrets.values().forEach(a -> java.util.Arrays.fill(a, '\0'));
        secrets.clear();
    }

    private Map<String, String> normalized() {
        Map<String, String> out = new HashMap<>();
        settings.forEach((k, v) -> {
            if (!Objects.requireNonNull(v).isBlank()) {
                out.put(k, v.strip());
            }
        });
        return out;
    }
}
