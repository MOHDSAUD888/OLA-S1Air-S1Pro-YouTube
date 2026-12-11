package dev.olatool;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

import dev.olatool.core.Live;
import dev.olatool.core.VehicleInfo;

/**
 * Home dashboard — the scooter at a glance, modelled on the S1Mods landing: a
 * live vehicle-stats card, quick Lock / Unlock / Locate actions, and a one-tap
 * jump to the mod installer. It reuses the shared data {@link Bus} for stats and
 * the Ola cloud for lock/unlock, so it adds a face, not a new backend.
 */
public final class HomeTab implements Tab {

    private final MainActivity activity;
    private final Conn conn;
    private final Bus bus;
    private final ScrollView page;

    private final ProgressBar socBar;
    private final TextView socPct;
    private final Ui.Stat speedStat;
    private final Ui.Stat rangeStat;
    private final Ui.Stat odoStat;
    private final TextView scooterBadge;
    private final SkeuomorphicToggle alertsToggle;
    private boolean infoLoading;
    private dev.olatool.core.Addr.Target infoForTarget;

    private final android.os.Handler handler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 3000);
        }
    };

    public HomeTab(MainActivity activity, Conn conn, Bus bus) {
        this.activity = activity;
        this.conn = conn;
        this.bus = bus;
        this.page = Ui.page(activity);
        LinearLayout body = Ui.body(page);

        body.addView(Ui.pageTitle(activity, "Home", "Your scooter at a glance."));

        // --- Vehicle stats --------------------------------------------------
        Ui.Section veh = Ui.section(activity, "Vehicle", null);
        scooterBadge = Ui.pill(activity, "", Ui.ACCENT);
        scooterBadge.setVisibility(View.GONE);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.bottomMargin = Ui.dp(activity, 8);
        veh.body.addView(scooterBadge, sbLp);
        TextView chargeKey = Ui.text(activity, "STATE OF CHARGE", 10, Ui.DIM);
        chargeKey.setLetterSpacing(0.06f);
        veh.body.addView(chargeKey);

        LinearLayout socRow = Ui.row(activity);
        socRow.setGravity(Gravity.CENTER_VERTICAL);
        socRow.setPadding(0, Ui.dp(activity, 6), 0, Ui.dp(activity, 2));
        socPct = Ui.number(Ui.text(activity, "—", 30, Ui.TEXT));
        socRow.addView(socPct);
        veh.body.addView(socRow);

        socBar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        socBar.setMax(100);
        socBar.setProgress(0);
        socBar.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        socBar.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.LINE));
        veh.body.addView(socBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 10)));

        LinearLayout tiles = Ui.row(activity);
        tiles.setPadding(0, Ui.dp(activity, 12), 0, 0);
        speedStat = new Ui.Stat(activity, "Speed");
        rangeStat = new Ui.Stat(activity, "Range");
        odoStat = new Ui.Stat(activity, "Odometer");
        tiles.addView(speedStat, weight());
        tiles.addView(Ui.space(activity, 0), fixed(8));
        tiles.addView(rangeStat, weight());
        tiles.addView(Ui.space(activity, 0), fixed(8));
        tiles.addView(odoStat, weight());
        veh.body.addView(tiles);
        body.addView(veh.card);
        body.addView(Ui.space(activity, 10));

        // --- Quick actions --------------------------------------------------
        Ui.Section act = Ui.section(activity, "Quick actions", null, Ui.INFO);
        act.body.addView(Ui.note(activity,
                "Lock / Unlock go over the Ola cloud (set the token in the Cloud tab)."));
        LinearLayout actRow = Ui.row(activity);
        actRow.setPadding(0, Ui.dp(activity, 10), 0, 0);
        actRow.addView(compact(tint("🔒 Lock", Ui.WARN, v -> cloudCmd("Lock", "LOCK_COMMAND"))), weight());
        actRow.addView(Ui.space(activity, 0), fixed(8));
        actRow.addView(compact(tint("🔓 Unlock", Ui.ACCENT, v -> cloudCmd("Unlock", "UNLOCK_COMMAND"))), weight());
        actRow.addView(Ui.space(activity, 0), fixed(8));
        actRow.addView(compact(Ui.button(activity, "📍 Locate", v -> activity.openTrack())), weight());
        act.body.addView(actRow);
        alertsToggle = new SkeuomorphicToggle(activity).labels("Alerts On", "Alerts Off");
        alertsToggle.setChecked(Notify.enabled(activity), false);
        alertsToggle.setOnCheckedChangeListener((t, on) -> {
            Notify.setEnabled(activity, on);
            Toast.makeText(activity,
                    on ? "Battery & charge alerts enabled" : "Alerts muted",
                    Toast.LENGTH_SHORT).show();
        });
        act.body.addView(Ui.toggleRow(activity, "Charge alerts",
                "Low battery (≤15%) & full-charge alerts", alertsToggle), topMargin(10));
        body.addView(act.card);
        body.addView(Ui.space(activity, 10));

        // --- More mods ------------------------------------------------------
        Ui.Section mods = Ui.section(activity, "More mods", null, Ui.LILAC);
        mods.body.addView(Ui.note(activity,
                "Install the dash mods — Android Auto, CarPlay, YouTube and S1 Nav — "
                        + "in one place."));
        mods.body.addView(Ui.accent(activity, "⬇  Open mod installer", v -> activity.openInstaller()),
                topMargin(10));
        body.addView(mods.card);

        refresh();
    }

    private Button tint(String label, int color, View.OnClickListener l) {
        return Ui.tintedButton(activity, label, color, l);
    }

    private Button compact(Button b) {
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setPadding(Ui.dp(activity, 8), b.getPaddingTop(),
                Ui.dp(activity, 8), b.getPaddingBottom());
        return b;
    }

    private void cloudCmd(String name, String type) {
        if (!Access.require(activity, Access.ADMIN)) {
            return;
        }
        if (!OlaCloud.hasToken(activity)) {
            Toast.makeText(activity, "Set the Ola cloud token first (Cloud tab).",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(activity, name + "…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            OlaCloud.CommandResult r = OlaCloud.issueCommand(activity, type);
            activity.runOnUiThread(() -> Toast.makeText(activity,
                    name + ": " + (r.ok ? "sent ✓" : r.message), Toast.LENGTH_LONG).show());
        }, "home-cmd").start();
    }

    private void refresh() {
        refreshScooterBadge();
        Live.Snapshot s = bus != null ? bus.snapshot() : null;
        if (s == null) {
            return;
        }
        if (!Double.isNaN(s.soc)) {
            int pct = (int) Math.round(s.soc);
            socPct.setText(pct + "%");
            socBar.setProgress(Math.max(0, Math.min(100, pct)));
        }
        speedStat.value.setText(fmt(s.speedKph, 0));
        rangeStat.value.setText(fmt(s.rangeKm, 0));
        odoStat.value.setText(fmt(s.odoKm, 0));
    }

    private void refreshScooterBadge() {
        if (conn == null || !conn.ready()) {
            infoForTarget = null;
            scooterBadge.setVisibility(View.GONE);
            return;
        }
        dev.olatool.core.Addr.Target target = conn.target();
        if (infoLoading || (infoForTarget != null && infoForTarget.equals(target))) {
            return;
        }
        infoLoading = true;
        infoForTarget = target;
        conn.run(VehicleInfo::load, (info, err) -> {
            infoLoading = false;
            if (err != null || info == null || !conn.ready()) {
                return;
            }
            String model = info.model.isEmpty() ? "Ola S1" : info.model;
            String gen = info.generation.isEmpty() ? "" : " " + info.generation;
            String os = info.moveOs.isEmpty() ? "" : " · " + info.moveOs;
            Boolean supported = info.isMoveOsSupported();
            int color = Boolean.FALSE.equals(supported) ? Ui.WARN : Ui.ACCENT;
            scooterBadge.setVisibility(View.VISIBLE);
            Ui.pill(scooterBadge, model + gen + os, color);
        });
    }

    private static String fmt(double v, int decimals) {
        if (Double.isNaN(v)) {
            return "—";
        }
        return decimals <= 0
                ? String.valueOf(Math.round(v))
                : String.format(Locale.US, "%." + decimals + "f", v);
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    }

    private LinearLayout.LayoutParams fixed(int dp) {
        return new LinearLayout.LayoutParams(Ui.dp(activity, dp),
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams topMargin(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(activity, dp);
        return lp;
    }

    @Override
    public View view() {
        return page;
    }

    @Override
    public void onShow() {
        alertsToggle.setChecked(Notify.enabled(activity), false);
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    public void onHide() {
        handler.removeCallbacks(tick);
    }
}
