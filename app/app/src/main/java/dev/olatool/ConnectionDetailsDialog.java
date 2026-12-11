package dev.olatool;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.LinearLayout;

import dev.olatool.core.VehicleInfo;

/** Modal showing the active scooter link details with Reconnect and Disconnect actions. */
final class ConnectionDetailsDialog {

    private ConnectionDetailsDialog() {
    }

    static void show(Activity activity, Conn conn, String connModeLabel, String typedAddress,
            Runnable onReconnect, Runnable onDisconnect) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        LinearLayout box = Ui.column(activity);
        int pad = Ui.dp(activity, 18);
        box.setPadding(pad, Ui.dp(activity, 10), pad, Ui.dp(activity, 4));

        boolean live = conn != null && conn.ready();
        String typed = typedAddress == null ? "" : typedAddress.trim();

        Ui.Kv statusKv = new Ui.Kv(activity, "Status");
        Ui.set(statusKv.value, live
                ? (conn.ipv6() ? "Connected (IPv6)" : "Connected (IPv4)")
                : "Not connected");
        statusKv.value.setTextColor(live ? (conn.ipv6() ? Ui.ACCENT : Ui.WARN) : Ui.DIM);
        box.addView(statusKv);

        Ui.Kv targetKv = new Ui.Kv(activity, "Target");
        Ui.set(targetKv.value, live && conn.target() != null
                ? conn.target().toString() : (typed.isEmpty() ? Ui.DASH : typed));
        box.addView(targetKv);

        Ui.Kv modeKv = new Ui.Kv(activity, "Mode");
        Ui.set(modeKv.value, connModeLabel);
        box.addView(modeKv);

        Ui.Kv safeKv = new Ui.Kv(activity, "Customer mode");
        Ui.set(safeKv.value, !live ? Ui.DASH
                : (conn.ipv6() ? "Safe (IPv6 stays open)" : "Drops on Customer mode (IPv4)"));
        box.addView(safeKv);

        Ui.Kv noteKv = new Ui.Kv(activity, "Path");
        Ui.set(noteKv.value, live && !conn.note().isEmpty() ? conn.note() : Ui.DASH);
        box.addView(noteKv);

        final Ui.Kv scooterKv = new Ui.Kv(activity, "Scooter");
        Ui.set(scooterKv.value, live ? "Reading…" : Ui.DASH);
        box.addView(scooterKv);

        AlertDialog.Builder b = new AlertDialog.Builder(activity)
                .setTitle("Connection details")
                .setView(box)
                .setPositiveButton("Reconnect", (d, w) -> onReconnect.run())
                .setNegativeButton("Close", null);
        if (live) {
            b.setNeutralButton("Disconnect", (d, w) -> onDisconnect.run());
        }
        b.show();

        if (live) {
            conn.run(VehicleInfo::load, (info, err) -> {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                if (err != null || info == null) {
                    Ui.set(scooterKv.value, "Unavailable");
                    return;
                }
                String model = info.model.isEmpty() ? "Ola S1" : info.model;
                String os = info.moveOs.isEmpty() ? "" : " · " + info.moveOs;
                Ui.set(scooterKv.value, model + os);
            });
        }
    }
}
