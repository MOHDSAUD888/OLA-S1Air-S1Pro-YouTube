package dev.olatool;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** Modal for managing saved scooter IP / MAC targets. */
final class SavedTargetsDialog {

    interface OnConnect {
        void connect(String address);
    }

    private SavedTargetsDialog() {
    }

    static void show(Activity activity, EditText addressField, OnConnect onConnect) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        final AlertDialog[] ref = new AlertDialog[1];
        ScrollView scroll = new ScrollView(activity);
        LinearLayout box = Ui.column(activity);
        int pad = Ui.dp(activity, 16);
        box.setPadding(pad, pad, pad, 0);
        scroll.addView(box);

        List<Targets.Target> saved = Targets.load(activity);
        if (saved.isEmpty()) {
            box.addView(Ui.note(activity,
                    "No saved targets yet. Type an address above, then Save current."));
        } else {
            for (Targets.Target t : saved) {
                LinearLayout card = Ui.card(activity);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cp.topMargin = Ui.dp(activity, 8);

                LinearLayout line = Ui.row(activity);
                LinearLayout col = Ui.column(activity);
                TextView nm = Ui.text(activity, t.name, 15, Ui.TEXT);
                nm.setTypeface(nm.getTypeface(), android.graphics.Typeface.BOLD);
                col.addView(nm);
                col.addView(Ui.note(activity, t.address));
                line.addView(col, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                Button use = Ui.accent(activity, "Connect", v -> {
                    if (ref[0] != null) {
                        ref[0].dismiss();
                    }
                    onConnect.connect(t.address);
                });
                line.addView(use);
                card.addView(line);

                Button del = Ui.danger(activity, "Delete", v -> {
                    Targets.remove(activity, t.address);
                    if (ref[0] != null) {
                        ref[0].dismiss();
                    }
                    show(activity, addressField, onConnect);
                });
                card.addView(del, cp);
                box.addView(card, cp);
            }
        }

        box.addView(Ui.space(activity, 12));
        final EditText nameField = new EditText(activity);
        nameField.setHint("Name for the current address");
        nameField.setTextColor(Ui.TEXT);
        nameField.setHintTextColor(Ui.DIM);
        nameField.setSingleLine(true);
        box.addView(nameField);

        ref[0] = new AlertDialog.Builder(activity)
                .setTitle("Saved targets")
                .setView(scroll)
                .setPositiveButton("Save current", (d, w) -> {
                    String addr = addressField.getText().toString().trim();
                    if (addr.isEmpty()) {
                        Toast.makeText(activity, "Type an address above first.",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String name = nameField.getText().toString().trim();
                    Targets.add(activity, name.isEmpty() ? addr : name, addr);
                    Toast.makeText(activity, "Saved.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Close", null)
                .create();
        ref[0].show();
    }
}
