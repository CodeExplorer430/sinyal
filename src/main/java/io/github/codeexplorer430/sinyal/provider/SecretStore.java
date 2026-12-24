package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.net.EndpointPolicy;
import io.github.codeexplorer430.sinyal.net.ProcessTrust;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Session-only credentials. Nothing here is serialized, logged or shown: not in toString, not in
 * files. A field has one source: the typed value or, when the profile says so, the one environment
 * variable Sinyal derives for that profile and field, read at send time. The other is never used instead.
 * Nothing is released for a self-hosted profile until the operator has
 * trusted its current origin in this session.
 */
public final class SecretStore {

    private final Map<String, char[]> values = new HashMap<>();
    private final Function<String, String> environment;
    private final Map<String, String> trustedOrigins = new HashMap<>();
    private final ProcessTrust processTrust = new ProcessTrust();

    public SecretStore(Function<String, String> environment) {
        this.environment = environment;
    }

    public SecretStore() {
        this(System::getenv);
    }

    public synchronized void put(String profileId, String key, char[] secret) {
        clearOne(profileId, key);
        if (secret != null && secret.length > 0) {
            values.put(slot(profileId, key), secret.clone());
        }
    }

    public synchronized boolean hasStored(String profileId, String key) {
        return values.containsKey(slot(profileId, key));
    }

    /** Self-hosted profiles (those with a server address) need the current origin trusted; vendor APIs do not. */
    public synchronized boolean isOriginTrusted(ProviderProfile profile) {
        String base = profile.settings().getOrDefault("baseUrl", "");
        return base.isEmpty() || EndpointPolicy.problem(base) == null && SendSummary.origin(base).equals(trustedOrigins.get(profile.id()));
    }

    /** The operator's explicit act. Trust covers only the origin the profile has right now, and never an insecure one. */
    public synchronized void trustOrigin(ProviderProfile profile) {
        String base = profile.settings().getOrDefault("baseUrl", "");
        if (EndpointPolicy.problem(base) == null) {
            trustedOrigins.put(profile.id(), SendSummary.origin(base));
        }
    }

    /** From the source the profile chose, and only from that one. */
    public synchronized Optional<String> resolve(ProviderProfile profile, ProviderField field) {
        if (!isOriginTrusted(profile)) {
            return Optional.empty();
        }
        if ("true".equals(profile.settings().get(field.useEnvKey()))) {
            return fromEnvironment(profile, field);
        }
        return Optional.ofNullable(values.get(slot(profile.id(), field.key()))).map(String::new);
    }

    private Optional<String> fromEnvironment(ProviderProfile profile, ProviderField field) {
        String name = field.envName(profile.id());
        return Optional.ofNullable(name == null ? null : environment.apply(name)).filter(value -> !value.isEmpty());
    }

    /** Whether the variable is known to be unset. Not looked up, so false, before the server is trusted. */
    public synchronized boolean isVariableMissing(ProviderProfile profile, ProviderField field) {
        return isOriginTrusted(profile) && fromEnvironment(profile, field).isEmpty();
    }

    public synchronized boolean isPresent(ProviderProfile profile, ProviderField field) {
        return resolve(profile, field).isPresent();
    }

    /** Approved Gammu command and config, per profile, for this session. Forgotten with the secrets. */
    public ProcessTrust processTrust() {
        return processTrust;
    }

    public synchronized void clearProfile(String profileId) {
        trustedOrigins.remove(profileId);
        processTrust.revoke(profileId);
        values.entrySet().removeIf(e -> {
            boolean mine = e.getKey().startsWith(profileId + "\u0000");
            if (mine) {
                Arrays.fill(e.getValue(), '\0');
            }
            return mine;
        });
    }

    public synchronized void clearAll() {
        trustedOrigins.clear();
        processTrust.revokeAll();
        values.values().forEach(a -> Arrays.fill(a, '\0'));
        values.clear();
    }

    private void clearOne(String profileId, String key) {
        char[] old = values.remove(slot(profileId, key));
        if (old != null) {
            Arrays.fill(old, '\0');
        }
    }

    private static String slot(String profileId, String key) {
        return profileId + "\u0000" + key;
    }

    @Override
    public String toString() {
        return "SecretStore[redacted]";
    }
}
