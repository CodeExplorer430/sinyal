package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.config.BuildInfo;
import io.github.codeexplorer430.sinyal.config.Preferences;
import io.github.codeexplorer430.sinyal.config.ProfileBook;
import io.github.codeexplorer430.sinyal.config.SettingsRepository;
import io.github.codeexplorer430.sinyal.data.HistoryBook;
import io.github.codeexplorer430.sinyal.data.Template;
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
import java.util.Optional;
import java.util.Timer;
import java.util.TimerTask;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.Node;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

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
    private final ThemeManager theme = new ThemeManager(prefs);
    private final Dialogs dialogs;
    private final Path dataDir;
    private final OrderedWriter writer;
    private final Timer expiry = new Timer("sinyal-expiry", true);
    private final Notices notices = new Notices();
    private final StringProperty recipient = new SimpleStringProperty("");
    private final StringProperty body = new SimpleStringProperty("");
    private final ObjectProperty<Destination> destination = new SimpleObjectProperty<>(Destination.COMPOSE);
    private Runnable allowListOpener = () -> { };
    private Supplier<String> settingsHelp = () -> "";
    private final ReadOnlyStringWrapper helpTopic = new ReadOnlyStringWrapper();
    private Runnable typedCredentialsForgetter = () -> { };
    private final UnresolvedSends unresolvedSends = new UnresolvedSends();
    private final CurrentSend currentSend;
    private final Closing closing;
    private final StringProperty settingsTab = new SimpleStringProperty("");
    private final ReadOnlyIntegerWrapper clockTicks = new ReadOnlyIntegerWrapper();
    private boolean loading = true;
    private Toasts.Toaster toaster = (tone, message, actionLabel, action) -> { };

    /**
     * @param dataDir folder for settings, templates and history; null keeps everything in memory only
     */
    public AppContext(Path dataDir, Clock clock, ProviderRegistry registry, SecretStore secrets, Dialogs dialogs) {
        this(dataDir, clock, registry, secrets, dialogs, new UnexpectedErrors());
    }

    /** @param errors gets its log as long as this window holds the data folder */
    AppContext(Path dataDir, Clock clock, ProviderRegistry registry, SecretStore secrets, Dialogs dialogs, UnexpectedErrors errors) {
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
                    errors.openLog(dataDir);
                    NioFileOps ops = new NioFileOps();
                    writer = new OrderedWriter(AppContext::onFxThread, () -> {
                        errors.closeLog();
                        lock.release();
                    });
                    settingsFile = new JsonFileStore(dataDir.resolve("settings.json"), ops, clock, SCHEMA, writer);
                    templatesFile = new JsonFileStore(dataDir.resolve("templates.json"), ops, clock, SCHEMA, writer);
                    historyFile = new JsonFileStore(dataDir.resolve("history.json"), ops, clock, SCHEMA, writer);
                } else {
                    notices.set("Data folder", "Another Sinyal window is using it, so this window keeps its settings, "
                            + "templates and history in memory only.");
                }
            } catch (IOException e) {
                notices.set("Data folder", "It could not be used, so settings, templates and history are kept in "
                        + "memory only for this session.");
            }
        }
        this.writer = writer;
        this.dataDir = writer == null ? null : dataDir;
        this.templates = new TemplateBook(templatesFile);
        this.history = new HistoryBook(historyFile, clock);
        this.currentSend = new CurrentSend(sendService, history, unresolvedSends, clock);
        this.closing = new Closing(dialogs, notices, currentSend, history::isSaving, writer,
                () -> destination.set(Destination.COMPOSE));
        this.settingsRepo = settingsFile == null ? null : new SettingsRepository(settingsFile);
        loadAll();
        profiles.lockSelectedWhile(sendingProperty()::get);
        wirePersistence();
        tickEvery(Duration.ofMinutes(1));
    }

    /** Production wiring, limited to what this build may do. Live capable builds still start disarmed. */
    public static AppContext createDefault(UnexpectedErrors errors) {
        BuildInfo build = BuildInfo.load();
        return create(build, AppDataDir.defaultDir(build.live()), System::getenv, new FxDialogs(), errors);
    }

    /** ADR 0014: without the live capability no transport is created and the environment is never read for secrets. */
    static AppContext create(BuildInfo build, Path dataDir, UnaryOperator<String> environment, Dialogs dialogs, UnexpectedErrors errors) {
        if (build.live()) {
            SecretStore secrets = new SecretStore(environment);
            return new AppContext(dataDir, Clock.systemDefaultZone(), ProviderRegistry.withAllProviders(
                    new JdkHttpTransport(), new SystemProcessRunner(), secrets), secrets, dialogs, errors);
        }
        AppContext context = new AppContext(dataDir, Clock.systemDefaultZone(), ProviderRegistry.withSimulatorOnly(),
                new SecretStore(name -> null), dialogs, errors);
        context.notices.set("Simulation-only build", "Made with " + build.lane() + " dependencies. It cannot send real messages, and it "
                + "keeps its own data folder.");
        return context;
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
     * Asks before a live send is left behind, and before anything that is not saved is lost.
     *
     * @return true when the window may close; false also while one of these questions is still on screen
     */
    public boolean readyToClose(Node anchor) {
        return closing.ready(anchor, () -> {
            Window window = anchor.getScene().getWindow();
            window.fireEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST)); // as if the user had closed it
        });
    }

    /**
     * A page with an editor registers here, so that closing can ask about it.
     *
     * @param what names the edits that were not saved, or says "" when there are none
     */
    public void setUnsavedEdits(String page, Supplier<String> what) {
        closing.setUnsavedEdits(page, what);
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
            notices.follow("Settings", settingsRepo.noticeProperty(), settingsRepo::dismissNotice);
        }
        history.start(prefs.persistHistoryProperty().get(), prefs.retentionDaysProperty().get());
        templates.load();
        notices.follow("Templates", templates.noticeProperty(), templates::dismissNotice);
        notices.follow("History", history.noticeProperty(), history::dismissNotice);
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
        profiles.lastUsedProperty().addListener((o, a, b) -> save.run());
        if (writer == null) {
            templates.items().addListener((javafx.collections.ListChangeListener<Template>) c -> closing.changedInMemory("templates"));
        }
        // Any change of the selected profile (switching or editing it) takes live mode off.
        profiles.selectedProperty().addListener((o, a, b) -> liveMode.disarm());
    }

    /** Saves the settings and shows this message once that worked. If it fails, the notice says so instead. */
    public void toastWhenSettingsSaved(String message) {
        if (settingsRepo == null) {
            toastSaved(message);
        } else {
            settingsRepo.saveLater(prefs, profiles, () -> toastSaved(message));
        }
    }

    /** For a change that was written, or that this window can only keep in memory. */
    void toastSaved(String message) {
        toast(sessionNote(message));
    }

    /** The same with a button, see {@link #toast(String, String, Runnable)}. */
    void toastSaved(String message, String actionLabel, Runnable action) {
        toast(sessionNote(message), actionLabel, action);
    }

    private String sessionNote(String message) {
        return writer == null ? message + " for this session only" : message;
    }

    private void persistSettings() {
        if (loading) {
            return;
        }
        if (settingsRepo == null) {
            closing.changedInMemory("settings");
        } else {
            settingsRepo.saveLater(prefs, profiles);
        }
    }

    /**
     * Writes where the window was, when Sinyal ends. Not in a window that saves nothing, and not while the settings have a notice:
     * nobody asked for this write, and it could remove from the file what the notice is about.
     */
    public void saveWindow() {
        if (settingsRepo != null && settingsRepo.notice().isEmpty()) {
            settingsRepo.saveLater(prefs, profiles);
        }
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
    public void toast(Banner.Tone tone, String message) {
        toaster.show(tone, message, null, null);
    }

    /**
     * A confirmation with one button, such as "Undo". It stays for at least ten seconds, and as long as the button has the focus.
     * Pressing the button takes the message away and runs the action; the next message with a button replaces this one.
     */
    public void toast(String text, String actionLabel, Runnable action) {
        toast(Banner.Tone.OK, text, actionLabel, action);
    }

    void toast(Banner.Tone tone, String text, String actionLabel, Runnable action) {
        toaster.show(tone, text, actionLabel, action);
    }

    void setToaster(Toasts.Toaster toaster) {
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

    /** Startup and storage notes, shown above every page (recovered files, shared data folder, save failures). */
    Closing closing() {
        return closing;
    }

    Notices notices() {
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

    /** The part of the help that was asked for, by title; null if none was. */
    ReadOnlyStringProperty helpTopicProperty() {
        return helpTopic.getReadOnlyProperty();
    }

    /** @param title of a part, such as the name of a provider type; anything else opens the first part */
    public void openHelp(String title) {
        helpTopic.set(null); // so that the same part opens again
        helpTopic.set(title);
        destination.set(Destination.HELP);
    }

    /** F1: the part about what is on screen. */
    void openHelpHere() {
        openHelp(destination.get() == Destination.SETTINGS ? settingsHelp.get() : "");
    }

    /** Settings registers here: it knows whether a provider's form is open, and which. */
    void setSettingsHelp(Supplier<String> title) {
        settingsHelp = title;
    }

    void openAllowedDestinations() {
        openProviderSettings();
        allowListOpener.run(); // set by the provider tab, which the line above has loaded
    }

    public void setAllowListOpener(Runnable opener) {
        allowListOpener = opener;
    }

    /** The folder in use; empty when this window keeps everything in memory. */
    public Optional<Path> dataFolder() {
        return Optional.ofNullable(dataDir);
    }

    /** What a notice says about a file that is gone is out of date. */
    public void forgetNoticesAbout(String fileName) {
        notices.dismissNaming(fileName);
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
