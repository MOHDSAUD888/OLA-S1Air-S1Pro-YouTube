package dev.olatool;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** First-launch and Help-button connection guide dialog. */
final class OnboardingDialog {

    private static final String PREFS = "ola";
    private static final String KEY_SEEN = "has_seen_onboarding";

    private OnboardingDialog() {
    }

    static boolean hasSeen(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SEEN, false);
    }

    static void show(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        LinearLayout body = Ui.column(activity);
        int pad = Ui.dp(activity, 18);
        body.setPadding(pad, Ui.dp(activity, 12), pad, Ui.dp(activity, 4));
        String[] steps = {
                "Turn on Personal Hotspot on your phone.",
                "On the scooter, open Settings \u2192 Wi-Fi and join that hotspot.",
                "Come back here and open BT \u2192 Scan (or paste the scooter's IPv4 / MAC above).",
                "Keep the side stand UP and scooter screen awake, then tap Connect."
        };
        for (int i = 0; i < steps.length; i++) {
            LinearLayout row = Ui.row(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView num = Ui.text(activity, String.valueOf(i + 1), 12, Ui.ACCENT);
            num.setGravity(Gravity.CENTER);
            num.setTypeface(null, android.graphics.Typeface.BOLD);
            num.setBackground(Ui.round(activity, Ui.alpha(Ui.ACCENT, 0x1A), 14,
                    Ui.alpha(Ui.ACCENT, 0x55)));
            int sz = Ui.dp(activity, 26);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(sz, sz);
            np.rightMargin = Ui.dp(activity, 12);
            row.addView(num, np);

            TextView txt = Ui.text(activity, steps[i], 13, Ui.TEXT);
            row.addView(txt, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                rp.topMargin = Ui.dp(activity, 10);
            }
            body.addView(row, rp);
        }
        Runnable markSeen = () -> activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_SEEN, true).apply();
        new AlertDialog.Builder(activity)
                .setTitle("How to connect")
                .setView(body)
                .setPositiveButton("Got it", (d, w) -> markSeen.run())
                .setOnCancelListener(d -> markSeen.run())
                .show();
    }
}
