package com.ryn.keyflaw.plugins.newton;

import android.content.Context;
import android.content.Intent;

/** Opens Newton from the editor's actual Plugins tool-strip callback. */
public final class NewtonPanelLauncher {
    private NewtonPanelLauncher() {}

    public static void open() {
        try {
            Context context = (Context) Class.forName("com.ryn.keyflaw.firebase.UserScreenHelper")
                    .getMethod("getContext").invoke(null);
            if (context == null) return;
            Intent intent = new Intent(context, NewtonPanelActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable error) {
            System.err.println("Newton panel launch failed: " + error.getClass().getSimpleName());
        }
    }
}
