package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.ui.components.Icons;

/** The six destinations in the rail, in order. Compose is the startup screen. */
public enum Destination {
    OVERVIEW("Overview", "overview", Icons.OVERVIEW),
    COMPOSE("Compose", "compose", Icons.COMPOSE),
    TEMPLATES("Templates", "templates", Icons.TEMPLATES),
    HISTORY("History", "history", Icons.HISTORY),
    SETTINGS("Settings", "settings", Icons.SETTINGS),
    HELP("Help", "help", Icons.HELP);

    private final String title;
    private final String fxml;
    private final Icons icon;

    Destination(String title, String fxml, Icons icon) {
        this.title = title;
        this.fxml = fxml;
        this.icon = icon;
    }

    public String title() {
        return title;
    }

    String fxml() {
        return fxml;
    }

    Icons icon() {
        return icon;
    }
}
