package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What the Compose page promises while a message is written (CODE-09). Display lane. */
@Tag("display")
class ComposeFlowTest {

    @TempDir Path data;
    private UiFixture ui;
    private TextField to;
    private TextArea body;

    @BeforeEach
    void open() throws Exception {
        ui = new UiFixture(data);
        ui.show(1040, 720);
        to = ui.node("recipientField");
        body = ui.node("bodyArea");
    }

    @AfterEach
    void close() {
        if (ui != null) {
            ui.close();
        }
    }

    private void write(String recipient, String text) throws Exception {
        FxSupport.runFx(() -> {
            to.setText(recipient);
            body.setText(text);
        });
    }

    private List<String> parts() throws Exception {
        return FxSupport.onFx(() -> ruler().getChildrenUnmodifiable().stream().map(n -> ((Labeled) n).getText()).toList());
    }

    private Parent ruler() {
        return (Parent) ((Parent) ui.node0("rulerHost")).getChildrenUnmodifiable().get(0);
    }

    @Test
    void aHugeTextDrawsTenPartsAndSaysHowManyMoreThereAre() throws Exception {
        write("", "a".repeat(1530));
        assertEquals(10, parts().size());
        assertEquals("Part 10 • 153/153", parts().get(9));
        write("", "a".repeat(1531));
        assertEquals(11, parts().size());
        assertEquals("+1 more", parts().get(10));
        write("", "a".repeat(500_000));
        assertEquals(11, parts().size());
        assertEquals("+3258 more", parts().get(10));
        assertEquals("3268 parts, GSM-7", FxSupport.onFx(() -> ruler().getAccessibleText()));
        assertEquals("3268", FxSupport.onFx(() -> ((Labeled) ((Parent) ui.node0("facts")).getChildrenUnmodifiable().get(9)).getText()));
        assertEquals(500_000, FxSupport.onFx(() -> ui.context.bodyProperty().get().length()), "nothing is cut");
    }
}
