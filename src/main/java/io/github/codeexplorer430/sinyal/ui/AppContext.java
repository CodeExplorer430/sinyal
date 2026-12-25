package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.config.BuildInfo;
import io.github.codeexplorer430.sinyal.config.Preferences;
import io.github.codeexplorer430.sinyal.config.ProfileBook;
import io.github.codeexplorer430.sinyal.config.SettingsRepository;
import io.github.codeexplorer430.sinyal.data.HistoryBook;
import io.github.codeexplorer430.sinyal.data.TemplateBook;
import io.github.codeexplorer430.sinyal.net.JdkHttpTransport;
import io.github.codeexplorer430.sinyal.net.SystemProcessRunner;
import io.github.codeexplorer430.sinyal.provider.LiveMode;
import io.github.codeexplorer430.sinyal.provider.ProfileCheck;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderRegistry;
import io.github.codeexplorer430.sinyal.provider.SecretStore;
import io.github.codeexplorer430.sinyal.provider.SendService;
import io.github.codeexplorer430.sinyal.provider.UnresolvedSends;
import io.github.codeexplorer430.sinyal.storage.AppDataDir;
import io.github.codeexplorer430.sinyal.storage.DataDirLock;
import io.github.codeexplorer430.sinyal.storage.JsonFileStore;
import io.github.codeexplorer430.sinyal.storage.NioFileOps;
import io.github.codeexplorer430.sinyal.storage.OrderedWriter;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.Motion;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Timer;
import java.util.TimerTask;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;

/** Everything the screens share. Built once per window; closed when the app stops. */
public final class AppContext implements AutoCloseable {

    private static final int SCHEMA = 1;

    private final Clock clock;
    private final Preferences prefs = new Preferences();
    private final ProfileBook profiles = new ProfileBook();
    private final SecretStore secrets;
    private final ProviderRegistry registry;
    private final LiveMode liveMode;
    private final SendService sendService;
    private final TemplateBook templates;
    private final HistoryBook history;
    private final SettingsRepository settingsRepo;
    private final Motion motion = new Motion(prefs);
    private final ThemeManager theme = new ThemeManager(prefs, motion);
    private final Dialogs dialogs;
    private final Path dataDir;
    private final OrderedWriter writer;
    private final Timer expiry = new Timer("sinyal-expiry", true);
    private final ObservableList<String> notices = FXCollections.observableArrayList();
    private final StringProperty recipient = new SimpleStringProperty("");
    private final StringProperty body = new SimpleStringProperty("");
    private final ObjectProperty<Destination> destination = new SimpleObjectProperty<>(Destination.COMPOSE);
    private Runnable allowListOpener = () -> { };
    private Runnable typedCredentialsForgetter = () -> { };
    private final UnresolvedSends unresolvedSends = new UnresolvedSends();
    private final CurrentSend currentSend;
    private boolean askingToClose;
    private final StringProperty settingsTab = new SimpleStringProperty("");
    private final ReadOnlyIntegerWrapper clockTicks = new ReadOnlyIntegerWrapper();
    private boolean loading = true;
    private BiConsumer<Banner.Tone, String> toaster = (tone, message) -> { };

    /**
     * @param dataDir folder for settings, templates and history; null keeps everything in memory only
     */
    public AppContext(Path dataDir, Clock clock, ProviderRegistry registry, SecretStore secrets, Dialogs dialogs) {
        this.clock = clock;
        this.registry = registry;
        this.secrets = secrets;
        this.dialogs = dialogs;
        this.liveMode = new LiveMode(profiles::revisionOf, type -> registry.availability(type).available(),
                profile -> ProfileCheck.problems(profile, secrets));
        this.sendService = new SendService(registry, liveMode);
        OrderedWriter writer = null;
        JsonFileStore settingsFile = null;
        JsonFileStore templatesFile = null;
        JsonFileStore historyFile = null;
        if (dataDir != null) {
            try {
                Optional<DataDirLock> maybe = DataDirLock.tryAcquire(dataDir);
                if (maybe.isPresent()) {
                    DataDirLock lock = maybe.get();
                    NioFileOps ops = new NioFileOps();
                    writer = new OrderedWriter(AppContext::onFxThread, () -> release(lock));
                    settingsFile = new JsonFileStore(dataDir.resolve("settings.json"), ops, clock, SCHEMA, writer);
                    templatesFile = new JsonFileStore(dataDir.resolve("templates.json"), ops, clock, SCHEMA, writer);
                    historyFile = new JsonFileStore(dataDir.resolve("history.json"), ops, clock, SCHEMA, writer);
                } else {
                    notices.add("Another Sinyal window is using the data folder, so this window keeps its settings, "
                            + "templates and history in memory only.");
                }
            } catch (IOException e) {
                notices.add("The data folder could not be used, so settings, templates and history are kept in "
                        + "memory only for this session.");
            }
        }
        this.writer = writer;
        this.dataDir = writer == null ? null : dataDir;
        this.templates = new TemplateBook(templatesFile);
        this.history = new HistoryBook(historyFile, clock);
        this.currentSend = new CurrentSend(sendService, history, unresolvedSends, clock);
        this.settingsRepo = settingsFile == null ? null : new SettingsRepository(settingsFile);
        loadAll();
        profiles.lockSelectedWhile(sendingProperty()::get);
        wirePersistence();
        tickEvery(Duration.ofMinutes(1));
    }

    /** Production wiring, limited to what this build may do. Live capable builds still start disarmed. */
    public static AppContext createDefault() {
        BuildInfo build = BuildInfo.load();
        return create(build, AppDataDir.defaultDir(build.live()), System::getenv, new FxDialogs());
    }

    /** ADR 0014: without the live capability no transport is created and the environment is never read for secrets. */
    static AppContext create(BuildInfo build, Path dataDir, UnaryOperator<String> environment, Dialogs dialogs) {
        if (build.live()) {
            SecretStore secrets = new SecretStore(environment);
            return new AppContext(dataDir, Clock.systemDefaultZone(), ProviderRegistry.withAllProviders(
                    new JdkHttpTransport(), new SystemProcessRunner(), secrets), secrets, dialogs);
        }
        AppContext context = new AppContext(dataDir, Clock.systemDefaultZone(), ProviderRegistry.withSimulatorOnly(),
                new SecretStore(name -> null), dialogs);
        context.notices.add("Simulation-only build (" + build.lane() + " dependencies). It cannot send real messages, and it "
                + "keeps its own data folder.");
        return context;
    }

    private static void release(DataDirLock lock) {
        try {
            lock.close();
        } catch (IOException e) {
            // the OS drops the lock when the process ends
        }
    }

    /** Age limits and dates also move while Sinyal stays open. A Timer, not a Timeline: that would keep the renderer awake. */
    void tickEvery(Duration period) {
        expiry.schedule(new TimerTask() {
            @Override
            public void run() {
                onFxThread(AppContext.this::tick);
            }
        }, period.toMillis(), period.toMillis());
    }

    /** Drops what is too old now and lets pages that depend on the time look again. */
    void tick() {
        history.expire();
        clockTicks.set(clockTicks.get() + 1);
    }

    /** Changes about once a minute and whenever a page is opened. */
    ReadOnlyIntegerProperty clockTicksProperty() {
        return clockTicks.getReadOnlyProperty();
    }

    /**
     * Asks before a live send is left behind, and before anything that could not be saved is lost.
     *
     * @return true when the window may close; false also while one of these questions is still on screen
     */
    public boolean readyToClose(Node anchor) {
        if (askingToClose) {
            return false;
        }
        askingToClose = true;
        try {
            return mayLeaveSend(anchor) && mayLoseChanges(anchor);
        } finally {
            askingToClose = false;
        }
    }

    /** The send goes on behind the question; when it ends there, its result counts. */
    private boolean mayLeaveSend(Node anchor) {
        return !currentSend.isLive() || dialogs.confirm(anchor, "A message is being sent",
                "It may already be on its way and cannot be recalled. If you quit now, Sinyal does not wait for the result. "
                        + (history.isSaving() ? "History tries to keep it as \"Unknown outcome\"."
                                : "History is not saved right now, so after a restart Sinyal may know nothing about this send.")
                        + " Check your provider before you send it again. Cancel keeps Sinyal open.", "Quit anyway");
    }

    /** Gives waiting writes two seconds; failed ones get another try. */
    private boolean mayLoseChanges(Node anchor) {
        List<String> unsaved = writer == null ? List.of() : writer.unsaved(Duration.ofSeconds(2));
        return unsaved.isEmpty() || dialogs.confirm(anchor, "Your latest changes are not saved",
                "Sinyal could not write " + String.join(", ", unsaved) + " to the data folder. If you quit now, the "
                        + "latest change to it is lost and the version saved before stays as it was. Cancel keeps Sinyal open.",
                "Quit without saving");
    }

    /** Failure callbacks from the writer thread land on the FX thread, where the notices live. */
    private static void onFxThread(Runnable action) {
        try {
            javafx.application.Platform.runLater(action);
        } catch (IllegalStateException e) {
            // toolkit already stopped: nobody is left to tell
        }
    }

    private void loadAll() {
        if (settingsRepo != null) {
            settingsRepo.load(prefs, profiles);
            if (!settingsRepo.notice().isEmpty()) {
                notices.add(settingsRepo.notice());
            }
        }
        history.start(prefs.persistHistoryProperty().get(), prefs.retentionDaysProperty().get());
        templates.load();
        for (var notice : List.of(templates.noticeProperty().get(), history.noticeProperty().get())) {
            if (!notice.isEmpty()) {
                notices.add(notice);
            }
        }
        loading = false;
    }

    private void wirePersistence() {
        Runnable save = this::persistSettings;
        prefs.themeProperty().addListener((o, a, b) -> save.run());
        prefs.motionProperty().addListener((o, a, b) -> save.run());
        prefs.largeTextProperty().addListener((o, a, b) -> save.run());
        prefs.persistHistoryProperty().addListener((o, a, b) -> {
            history.configure(b, prefs.retentionDaysProperty().get());
            save.run();
        });
        prefs.retentionDaysProperty().addListener((o, a, b) -> {
            history.configure(prefs.persistHistoryProperty().get(), b.intValue());
            save.run();
        });
        profiles.profiles().addListener((javafx.collections.ListChangeListener<ProviderProfile>) c -> {
            // Saving only a new credential leaves an equal profile, which selectedProperty does not report.
            if (!liveMode.armedProfileIdProperty().get().isEmpty() && !liveMode.isArmedFor(profiles.selected())) {
                liveMode.disarm();
            }
            save.run();
        });
        // Any change of the selected profile (switching or editing it) takes live mode off.
        profiles.selectedProperty().addListener((o, a, b) -> liveMode.disarm());
    }

    public void persistSettings() {
        if (loading || settingsRepo == null) {
            return;
        }
        settingsRepo.saveLater(prefs, profiles, e -> {
            String note = settingsRepo.protection().isEmpty()
                    ? "Settings could not be saved to disk. They will apply for this session only." : settingsRepo.protection();
            if (notices.stream().noneMatch(n -> n.startsWith(note))) { // the one from the start may say more
                notices.add(note);
            }
        });
    }

    /** Switches provider. Refused while a send is running; always disarms live mode. */
    public void selectProfile(String id) {
        profiles.select(id);
        liveMode.disarm();
    }

    /** Stored credentials, trust, approvals, and values typed in the provider form but not saved. Also turns live sending off. */
    public void forgetCredentials() {
        liveMode.disarm();
        secrets.clearAll();
        typedCredentialsForgetter.run();
    }

    /** The provider form registers here: only it knows about values that were typed and not saved. */
    public void setTypedCredentialsForgetter(Runnable forgetter) {
        typedCredentialsForgetter = forgetter;
    }

    /** Short confirmation shown bottom-right and announced to assistive technology. */
    public void toast(String message) {
        toast(Banner.Tone.OK, message);
    }

    /** The same for news that is not a success. */
    void toast(Banner.Tone tone, String message) {
        toaster.accept(tone, message);
    }

    void setToaster(BiConsumer<Banner.Tone, String> toaster) {
        this.toaster = toaster;
    }

    public Clock clock() {
        return clock;
    }

    public Preferences prefs() {
        return prefs;
    }

    public ProfileBook profiles() {
        return profiles;
    }

    public SecretStore secrets() {
        return secrets;
    }

    public LiveMode liveMode() {
        return liveMode;
    }

    public ProviderRegistry registry() {
        return registry;
    }

    public SendService sendService() {
        return sendService;
    }

    public UnresolvedSends unresolvedSends() {
        return unresolvedSends;
    }

    public TemplateBook templates() {
        return templates;
    }

    public HistoryBook history() {
        return history;
    }

    public Motion motion() {
        return motion;
    }

    public ThemeManager theme() {
        return theme;
    }

    public Dialogs dialogs() {
        return dialogs;
    }

    /** Startup and storage notes the Overview shows (recovered files, shared data folder, save failures). */
    public ObservableList<String> notices() {
        return notices;
    }

    public StringProperty recipientProperty() {
        return recipient;
    }

    public StringProperty bodyProperty() {
        return body;
    }

    /** True while a send is in progress; provider changes are blocked meanwhile. */
    public ReadOnlyBooleanProperty sendingProperty() {
        return currentSend.runningProperty();
    }

    CurrentSend currentSend() {
        return currentSend;
    }

    public ObjectProperty<Destination> destinationProperty() {
        return destination;
    }

    /** The Settings tab to show, by title. */
    StringProperty settingsTabProperty() {
        return settingsTab;
    }

    /** Opens Settings on the provider tab, where providers, trust and allowed destinations live. */
    void openProviderSettings() {
        settingsTab.set("");
        settingsTab.set(SettingsController.PROVIDERS);
        destination.set(Destination.SETTINGS);
    }

    void openAllowedDestinations() {
        openProviderSettings();
        allowListOpener.run(); // set by the provider tab, which the line above has loaded
    }

    public void setAllowListOpener(Runnable opener) {
        allowListOpener = opener;
    }

    /** Where files are kept, or a plain statement that they are not. */
    public String dataLocation() {
        return dataDir == null ? "none (memory only for this session)" : dataDir.toAbsolutePath().toString();
    }

    @Override
    public void close() {
        expiry.cancel();
        liveMode.disarm();
        sendService.close();
        currentSend.leave(); // before the writer stops
        if (writer != null) {
            writer.close(); // writes what is still queued, then its thread releases the folder
        }
        secrets.clearAll();
    }
}
