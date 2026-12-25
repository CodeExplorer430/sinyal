package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import javafx.scene.Node;

/** The deliberate act of turning live sending on for the selected profile, for this session only. */
public final class LiveGate {

    private LiveGate() {
    }

    public static boolean arm(AppContext context, Node anchor) {
        ProviderProfile profile = context.profiles().selected();
        if (profile.type().isSimulated()) {
            return false;
        }
        String refusal = context.liveMode().refusal(profile);
        if (refusal != null) {
            return refuse(context, anchor, refusal);
        }
        boolean ok = context.dialogs().confirm(anchor, "Enable live sending?",
                "Messages sent through \"" + profile.alias() + "\" are submitted to a real provider and may cost money. "
                        + "Sinyal still asks before every send and can never confirm delivery.\n\n"
                        + "Live sending turns off when you switch providers or edit the one in use, and every time Sinyal starts.",
                "Enable live sending");
        if (!ok) {
            return false;
        }
        try {
            context.liveMode().arm(profile);
        } catch (IllegalStateException e) { // something went missing while the question was open
            return refuse(context, anchor, e.getMessage());
        }
        context.toast("Live sending is on for " + profile.alias());
        return true;
    }

    private static boolean refuse(AppContext context, Node anchor, String reason) {
        context.dialogs().inform(anchor, "Live sending cannot be turned on", reason);
        return false;
    }

    public static void disarm(AppContext context) {
        context.liveMode().disarm();
        context.toast("Live sending is off");
    }
}
