package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.net.HttpTransport;
import io.github.codeexplorer430.sinyal.net.ProcessRunner;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/** Maps provider types to gateways. A type without a gateway is unavailable, never faked. */
public final class ProviderRegistry {

    private static final String SIMULATION_ONLY =
            "This is a simulation-only build. It cannot use a real provider. Nothing was sent.";

    private final Map<ProviderType, SmsGateway> gateways = new EnumMap<>(ProviderType.class);

    public ProviderRegistry(Map<ProviderType, SmsGateway> gateways) {
        this.gateways.putAll(gateways);
    }

    public static ProviderRegistry withSimulatorOnly() {
        return new ProviderRegistry(Map.of(ProviderType.SIMULATOR, new SimulatorGateway()));
    }

    /** All six gateways, wired to the given transports. Using it does not by itself allow live sends. */
    public static ProviderRegistry withAllProviders(HttpTransport http, ProcessRunner processes, SecretStore secrets) {
        return new ProviderRegistry(Map.of(
                ProviderType.SIMULATOR, new SimulatorGateway(),
                ProviderType.GAMMU, new GammuGateway(processes, secrets.processTrust()),
                ProviderType.ANDROID_GATEWAY, new AndroidGateway(http, secrets),
                ProviderType.JASMIN, new JasminGateway(http, secrets),
                ProviderType.TWILIO, new TwilioGateway(http, secrets),
                ProviderType.VONAGE, new VonageGateway(http, secrets)));
    }

    public Optional<SmsGateway> gateway(ProviderType type) {
        return Optional.ofNullable(gateways.get(type));
    }

    public Availability availability(ProviderType type) {
        return gateways.containsKey(type) ? Availability.yes() : Availability.no(SIMULATION_ONLY);
    }
}
