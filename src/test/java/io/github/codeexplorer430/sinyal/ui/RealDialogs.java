package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import javafx.application.Platform;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.DialogPane;
import javafx.stage.Window;

/** Answers the production dialogs. The action that opens one waits for it, so it runs in a turn of its own. */
final class RealDialogs {

    private final UiFixture ui;

    RealDialogs(UiFixture ui) {
        this.ui = ui;
    }

    /** Presses a button that asks, and answers. @return title and text of the question */
    String click(String id, boolean yes) throws Exception {
        ui.node(id);
        return to(() -> ((ButtonBase) ui.node0(id)).fire(), yes);
    }

    String to(Runnable asks, boolean yes) throws Exception {
        Platform.runLater(asks);
        assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() != null), "no question was asked");
        String text = FxSupport.onFx(() -> {
            DialogPane pane = InteractionFlowTest.showingDialog();
            String shown = pane.getHeaderText() + " | " + pane.getContentText();
            InteractionFlowTest.button(pane, yes ? ButtonData.OK_DONE : ButtonData.CANCEL_CLOSE).fire();
            return shown;
        });
        assertTrue(FxSupport.waitFor(() -> InteractionFlowTest.showingDialog() == null), "the dialog did not close");
        FxSupport.runFx(() -> { }); // what follows the answer has run
        return text;
    }

    void closeAll() throws Exception {
        FxSupport.runFx(() -> List.copyOf(Window.getWindows()).forEach(Window::hide));
    }
}
