package io.github.codeexplorer430.sinyal.config;

import io.github.codeexplorer430.sinyal.domain.ValidationResult;
import io.github.codeexplorer430.sinyal.provider.ProviderField;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderSchema;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.provider.SimulatorScenario;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * Named, non-secret provider profiles plus the one currently selected. The simulator profile always
 * exists, always comes first and cannot be removed. Every launch selects it.
 */
public final class ProfileBook {

    public static final int MAX_PROFILES = 20;
    private static final String BUSY = "A send is in progress. Wait for it to finish before changing the provider in use.";

    private final ObservableList<ProviderProfile> profiles = FXCollections.observableArrayList();
    private final ReadOnlyObjectWrapper<ProviderProfile> selected = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyStringWrapper lastUsed = new ReadOnlyStringWrapper("");
    private final Supplier<String> ids;
    private final Map<String, Integer> revisions = new HashMap<>();
    private final java.util.Set<String> needsSetup = new java.util.HashSet<>();
    private int revision;
    private BooleanSupplier sending = () -> false;

    public ProfileBook() {
        this(() -> "p-" + UUID.randomUUID().toString().substring(0, 8));
    }

    public ProfileBook(Supplier<String> ids) {
        this.ids = ids;
        reset();
    }

    /** While {@code sending} is true, the profile in use stays as it is: no switch, edit, removal or reset. */
    public void lockSelectedWhile(BooleanSupplier sending) {
        this.sending = sending;
    }

    private void requireNoSend() {
        if (sending.getAsBoolean()) {
            throw new IllegalStateException(BUSY);
        }
    }

    public ObservableList<ProviderProfile> profiles() {
        return profiles;
    }

    public ReadOnlyObjectProperty<ProviderProfile> selectedProperty() {
        return selected.getReadOnlyProperty();
    }

    public ProviderProfile selected() {
        return selected.get();
    }

    /** Id of the provider profile a send was last started with, or empty. A suggestion after the next start, never a selection. */
    public ReadOnlyStringProperty lastUsedProperty() {
        return lastUsed.getReadOnlyProperty();
    }

    /** Ignores the simulator and ids that are not in the book. */
    public void markUsed(String id) {
        find(id).filter(p -> !p.type().isSimulated()).ifPresent(p -> lastUsed.set(id));
    }

    public int revision() {
        return revision;
    }

    /** How many times this profile was added, edited or restored; in memory only. A change invalidates live approvals. */
    public int revisionOf(String id) {
        return revisions.getOrDefault(id, 0);
    }

    private void touch(String id) {
        revisions.merge(id, 1, Integer::sum);
    }

    /** Profiles loaded with a credential reference from an older version. They must be set up again. */
    public boolean needsReconfiguration(String id) {
        return needsSetup.contains(id);
    }

    public Optional<ProviderProfile> find(String id) {
        return profiles.stream().filter(p -> p.id().equals(id)).findFirst();
    }

    /** Back to just the simulator, selected. */
    public void reset() {
        requireNoSend();
        ProviderProfile simulator = ProviderProfile.simulator(SimulatorScenario.SUCCESS);
        profiles.setAll(simulator);
        needsSetup.clear();
        lastUsed.set("");
        selected.set(simulator);
        revisions.replaceAll((id, n) -> n + 1);
        revision++;
    }

    public void select(String id) {
        requireNoSend();
        selected.set(find(id).orElseThrow(() -> new IllegalArgumentException("Unknown profile.")));
    }

    public ValidationResult<ProviderProfile> add(ProviderType type, String alias) {
        if (type.isSimulated()) {
            return ValidationResult.fail("The local simulator already exists.");
        }
        if (profiles.size() >= MAX_PROFILES) {
            return ValidationResult.fail("You can keep up to " + MAX_PROFILES + " profiles.");
        }
        String problem = checkAlias(alias, null);
        if (problem != null) {
            return ValidationResult.fail(problem);
        }
        ProviderProfile profile = new ProviderProfile(ids.get(), alias.strip(), type, defaults(type));
        profiles.add(profile);
        touch(profile.id());
        revision++;
        return ValidationResult.ok(profile);
    }

    /** Copies non-secret settings only: no stored secrets and no environment references. */
    public ValidationResult<ProviderProfile> duplicate(String id) {
        ProviderProfile source = find(id).orElse(null);
        if (source == null || source.type().isSimulated()) {
            return ValidationResult.fail("Only provider profiles can be duplicated.");
        }
        String alias = uniqueAlias(source.alias() + " copy");
        ValidationResult<ProviderProfile> added = add(source.type(), alias);
        if (!added.isValid()) {
            return added;
        }
        Map<String, String> copy = new LinkedHashMap<>(source.settings());
        copy.keySet().removeIf(k -> ProviderField.isLegacyReference(k) || k.endsWith(".useEnv"));
        ProviderProfile fresh = new ProviderProfile(added.value().id(), alias, source.type(), copy);
        replace(fresh);
        return ValidationResult.ok(fresh);
    }

    public ValidationResult<ProviderProfile> remove(String id) {
        ProviderProfile target = find(id).orElse(null);
        if (target == null || target.type().isSimulated()) {
            return ValidationResult.fail("The local simulator cannot be removed.");
        }
        if (selected.get().id().equals(id) && sending.getAsBoolean()) {
            return ValidationResult.fail(BUSY);
        }
        if (lastUsed.get().equals(id)) {
            lastUsed.set("");
        }
        profiles.remove(target);
        touch(id);
        if (selected.get().id().equals(id)) {
            selected.set(profiles.get(0));
        }
        revision++;
        return ValidationResult.ok(target);
    }

    /** Replaces a profile by id (rename and settings edits). Keeps the selection pointing at the new value. */
    public void replace(ProviderProfile updated) {
        int index = indexOf(updated.id());
        if (selected.get().id().equals(updated.id())) {
            requireNoSend();
        }
        needsSetup.remove(updated.id());
        touch(updated.id()); // before the list changes: listeners compare revisions
        profiles.set(index, updated);
        if (selected.get().id().equals(updated.id())) {
            selected.set(updated);
        }
        revision++;
    }

    public String checkAlias(String alias, String ownId) {
        String text = alias == null ? "" : alias.strip();
        if (text.isEmpty() || text.length() > 40 || text.chars().anyMatch(Character::isISOControl)) {
            return "Give the profile a name of 1-40 characters.";
        }
        for (ProviderProfile p : profiles) {
            if (!p.id().equals(ownId) && p.alias().toLowerCase(Locale.ROOT).equals(text.toLowerCase(Locale.ROOT))) {
                return "A profile named \"" + text + "\" already exists.";
            }
        }
        return null;
    }

    /** Load path: keeps only schema fields, never secrets. Skips anything invalid or duplicate. */
    public boolean restore(String id, String alias, ProviderType type, Map<String, String> settings) {
        if (type.isSimulated() || id == null || !ProviderProfile.SAFE_ID.matcher(id).matches() || find(id).isPresent() || profiles.size() >= MAX_PROFILES
                || checkAlias(alias, null) != null) {
            return false;
        }
        Map<String, String> clean = new HashMap<>();
        for (ProviderField field : ProviderSchema.fields(type)) {
            String key = field.secret() ? field.useEnvKey() : field.key();
            String value = settings.get(key);
            if (field.secret() && !"true".equals(value)) {
                continue;
            }
            if (value != null && value.length() <= 300 && value.chars().noneMatch(Character::isISOControl)) {
                clean.put(key, value.strip());
            }
        }
        profiles.add(new ProviderProfile(id, alias.strip(), type, clean));
        if (settings.keySet().stream().anyMatch(ProviderField::isLegacyReference)) {
            needsSetup.add(id); // the old free-text variable name is dropped and never looked up
        }
        touch(id);
        revision++;
        return true;
    }

    public void setSimulatorScenario(SimulatorScenario scenario) {
        replace(ProviderProfile.simulator(scenario));
    }

    private String uniqueAlias(String base) {
        String candidate = base.length() > 40 ? base.substring(0, 40) : base;
        int n = 2;
        while (checkAlias(candidate, null) != null) {
            String suffix = " " + n++;
            candidate = (base.length() + suffix.length() > 40 ? base.substring(0, 40 - suffix.length()) : base) + suffix;
        }
        return candidate;
    }

    private int indexOf(String id) {
        for (int i = 0; i < profiles.size(); i++) {
            if (profiles.get(i).id().equals(id)) {
                return i;
            }
        }
        throw new IllegalArgumentException("Unknown profile.");
    }

    private static Map<String, String> defaults(ProviderType type) {
        Map<String, String> map = new HashMap<>();
        for (ProviderField field : ProviderSchema.fields(type)) {
            if (!field.secret() && field.required() && !field.example().isEmpty()
                    && (field.key().equals("executable") || field.key().equals("timeoutSeconds"))) {
                map.put(field.key(), field.example());
            }
        }
        return map;
    }
}
