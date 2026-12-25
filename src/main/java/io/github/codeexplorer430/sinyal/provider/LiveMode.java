package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.net.EndpointPolicy;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleIntegerProperty;

/**
 * The live session. Starts disarmed on every launch and is never saved. It owns the armed profile,
 * the destination allow-list and the single-use authorizations that bind one confirmation to one
 * exact request. Disarming, or any change to the profile, ends all of it.
 */
public final class LiveMode {

    /** How many numbers can be allowed at a time. */
    public static final int MAX_DESTINATIONS = DestinationAllowList.MAX;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ReadOnlyStringWrapper armed = new ReadOnlyStringWrapper("");
    private final IntegerProperty allowListVersion = new SimpleIntegerProperty();
    private final ToIntFunction<String> revisions;
    private final Predicate<ProviderType> available;
    private final Function<ProviderProfile, List<String>> problems;
    private final DestinationAllowList allowList = new DestinationAllowList();
    private final Map<String, String> issued = new HashMap<>();
    private int armedRevision;
    private String session = "";

    /**
     * @param revisions current revision of a profile id; a changed revision means the profile was edited
     * @param available whether this build has a gateway for a provider type
     * @param problems what a profile still lacks, in words for the operator; empty when it is complete
     */
    public LiveMode(ToIntFunction<String> revisions, Predicate<ProviderType> available,
                    Function<ProviderProfile, List<String>> problems) {
        this.revisions = revisions;
        this.available = available;
        this.problems = problems;
    }

    public LiveMode() {
        this(id -> 0, type -> true, profile -> List.of());
    }

    public ReadOnlyStringProperty armedProfileIdProperty() {
        return armed.getReadOnlyProperty();
    }

    /** Bumped whenever the allowed destinations change, so screens can refresh. */
    public IntegerProperty allowListVersionProperty() {
        return allowListVersion;
    }

    /** Why this profile cannot be armed as it is, or null. */
    public String refusal(ProviderProfile profile) {
        if (!available.test(profile.type())) {
            return "This is a simulation-only build, so live sending cannot be turned on.";
        }
        List<String> missing = problems.apply(profile);
        if (!missing.isEmpty()) {
            return "\"" + profile.alias() + "\" is not ready yet. Fix this in Settings, SMS providers:\n" + String.join("\n", missing);
        }
        String base = profile.settings().getOrDefault("baseUrl", "");
        return base.isEmpty() ? null : EndpointPolicy.problem(base);
    }

    public synchronized void arm(ProviderProfile profile) {
        if (profile.type().isSimulated()) {
            throw new IllegalArgumentException("The simulator never needs live mode.");
        }
        String refusal = refusal(profile);
        if (refusal != null) {
            throw new IllegalStateException(refusal);
        }
        issued.clear();
        armedRevision = revisions.applyAsInt(profile.id());
        session = token();
        armed.set(profile.id());
    }

    public synchronized void disarm() {
        issued.clear();
        session = "";
        armedRevision = 0;
        allowList.clear();
        armed.set("");
        allowListVersion.set(allowListVersion.get() + 1);
    }

    public synchronized boolean isArmedFor(ProviderProfile profile) {
        return !profile.type().isSimulated() && profile.id().equals(armed.get())
                && armedRevision == revisions.applyAsInt(profile.id());
    }

    /** The simulator is always allowed; everything else needs arming for exactly this profile and revision. */
    public synchronized boolean permits(ProviderProfile profile) {
        return profile.type().isSimulated() || isArmedFor(profile);
    }

    // ---- allowed destinations (session only) -------------------------------------------------

    /** @return false for the simulator or when the list is full */
    public synchronized boolean allowDestination(ProviderProfile profile, String e164) {
        if (profile.type().isSimulated()) {
            return false;
        }
        boolean ok = allowList.add(profile.id(), revisions.applyAsInt(profile.id()), e164);
        changedList();
        return ok;
    }

    public synchronized void removeDestination(ProviderProfile profile, String e164) {
        allowList.remove(profile.id(), revisions.applyAsInt(profile.id()), e164);
        changedList();
    }

    public synchronized void clearDestinations() {
        allowList.clear();
        changedList();
    }

    public synchronized List<String> allowedDestinations(ProviderProfile profile) {
        return allowList.snapshot(profile.id(), revisions.applyAsInt(profile.id()));
    }

    private void changedList() {
        issued.clear();
        allowListVersion.set(allowListVersion.get() + 1);
    }

    // ---- one confirmation, one request ------------------------------------------------------

    /** Issues a single-use authorization for exactly this request. Call only after the operator said yes. */
    public synchronized SendAuthorization authorize(SendRequest request) {
        if (!isArmedFor(request.profile())) {
            throw new IllegalStateException("Live sending is not enabled for this provider.");
        }
        String token = token();
        issued.put(token, fingerprint(request));
        return new SendAuthorization(token);
    }

    /**
     * Decides whether a request may reach a gateway. Returns null when it may (and consumes the
     * authorization), otherwise the reason to show. Nothing has been sent in either case.
     */
    public synchronized String admit(SendRequest request) {
        ProviderProfile profile = request.profile();
        if (profile.type().isSimulated()) {
            return null;
        }
        if (!isArmedFor(profile)) {
            return "Live sending is not enabled for this provider. Nothing was sent.";
        }
        SendAuthorization authorization = request.authorization();
        String expected = authorization == null ? null : issued.remove(authorization.token());
        if (expected == null || !expected.equals(fingerprint(request))) {
            return "This send was not confirmed, or it changed after you confirmed it. Nothing was sent.";
        }
        if (!allowList.contains(profile.id(), revisions.applyAsInt(profile.id()), request.recipient().e164())) {
            return "That number is not on your allowed destinations list. Nothing was sent.";
        }
        return null;
    }

    private String fingerprint(SendRequest r) {
        ProviderProfile p = r.profile();
        StringBuilder text = new StringBuilder();
        field(text, session);
        field(text, p.id());
        field(text, String.valueOf(revisions.applyAsInt(p.id())));
        field(text, p.type().name());
        new TreeMap<>(p.settings()).forEach((k, v) -> {
            field(text, k);
            field(text, v);
        });
        field(text, r.recipient().e164());
        field(text, r.body());
        field(text, String.valueOf(r.estimate().segments()));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required.", e);
        }
    }

    private static void field(StringBuilder out, String value) {
        out.append(value.length()).append(':').append(value).append('|');
    }

    private static String token() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
