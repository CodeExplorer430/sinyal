/** Sinyal — a JavaFX SMS client with an offline simulator. */
module sinyal {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.net.http;
    requires com.google.gson;
    requires org.slf4j;
    requires ch.qos.logback.classic;
    requires ch.qos.logback.core;

    exports io.github.codeexplorer430.sinyal.app to javafx.graphics;

    // FXML reflection needs the controllers and custom components; nothing else is opened.
    opens io.github.codeexplorer430.sinyal.ui to javafx.fxml;
}
