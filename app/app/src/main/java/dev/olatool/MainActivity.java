package dev.olatool;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

import dev.olatool.core.Addr;

/**
 * The shell: an address field, a Connect button, and the tabs.
 *
 * <p>Everything the user types is an IPv4 address. {@link Net} turns that into
 * an IPv6 connection, which is the only link that survives a switch to customer
 * mode. That discovery is deliberately unchanged.
 */
public final class MainActivity extends Activity {

    private static final int REQ_LOCATION = 41;
    private static final int REQ_PICK_APK = 73;
    private static final String PREFS = "ola";
    private static final String KEY_ADDRESS = "address";
    private static final String KEY_MODE = "conn_mode";
    private static final String KEY_AUTOCONNECT = "autoconnect";
    private static final String KEY_UPDATE_SKIP = "update_skip_marker";
    private static final String KEY_SEEN_ONBOARDING = "has_seen_onboarding";
    private static final String MODE_AUTO = "auto";
    private static final String MODE_DIRECT = "direct";
    // Top-level groups. Each hosts several related screens behind a segmented
    // control (see GroupTab), so the main bar is short instead of listing all
    // sixteen screens at once.
    private static final String[] TAB_NAMES = {
            "Home", "BMS", "Vehicle", "Diagnostics", "Cloud", "Bluetooth", "Tools", "Settings"
    };
    // Bottom-nav icon (emoji) + short label per main tab, same order as TAB_NAMES.
    private static final String[] TAB_ICONS = {
            "🏠", "🔋", "🛵", "🩺", "☁", "📶", "🛠", "⚙"
    };
    private static final String[] TAB_SHORT = {
            "Home", "BMS", "Vehicle", "Diag", "Cloud", "BT", "Tools", "Settings"
    };

    private final Conn conn = new Conn();
    private final Tab[] tabs = new Tab[TAB_NAMES.length];
    private final LinearLayout[] navItems = new LinearLayout[TAB_NAMES.length];
    private final TextView[] navIcons = new TextView[TAB_NAMES.length];
    private final TextView[] navLabels = new TextView[TAB_NAMES.length];
    private BtTab btTab;

    private Bus bus;
    private EditText address;
    private Button connectButton;
    private Button disconnectButton;
    private TextView status;
    private FrameLayout content;
    private boolean autoConnect;
    private Button autoChip;
    private final android.os.Handler autoHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable autoPoll = this::autoTick;
    private FrameLayout host;
    private View lockOverlay;
    private HorizontalScrollView barScroll;
    private int current = -1;
    private String pendingAddress;
    private String pendingUpdateMarker;
    private boolean pendingOnboarding;
    private String connMode = MODE_AUTO;
    private Button modeAuto;
    private Button modeDirect;
    private TextView connPill;
    private LinearLayout connPanel;
    private boolean panelOpen = true;
    private String connLabel = "Not connected";
    private int connColor = Ui.DIM;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        bus = new Bus(this, conn);
        bus.attach(this::feedWidgets);

        btTab = new BtTab(this);

        // Build the child screens once, then group related ones under one bar
        // entry each. Screens themselves are unchanged.
        tabs[0] = new HomeTab(this, conn, bus);
        tabs[1] = new GroupTab(this,
                new String[]{"Dashboard", "Cells", "Control", "Alerts"},
                new Tab[]{new BmsDashboardTab(this, conn, bus),
                        new BmsCellsTab(this, bus),
                        new BmsControlTab(this, conn, bus),
                        new FaultsTab(this, conn, bus)});
        tabs[2] = new GroupTab(this,
                new String[]{"Vehicle", "Battery", "Signals"},
                new Tab[]{new VehicleTab(this, conn, bus),
                        new BatteryTab(this, conn, bus),
                        new SignalsTab(this, conn, bus)});
        tabs[3] = new GroupTab(this,
                new String[]{"Diagnostics", "Faults", "Log"},
                new Tab[]{new DiagnosticsTab(this, conn, bus),
                        new FaultsTab(this, conn, bus),
                        new LogTab(this, conn, bus)});
        tabs[4] = new GroupTab(this,
                new String[]{"Cloud", "Fleet", "Track"},
                new Tab[]{new CloudTab(this, conn),
                        new FleetTab(this, conn),
                        new TrackTab(this, conn)});
        tabs[5] = new GroupTab(this,
                new String[]{"Bluetooth", "Scan"},
                new Tab[]{btTab, new ScanTab(this)});
        tabs[6] = new GroupTab(this,
                new String[]{"ADB", "Dev", "TechPack", "Mode", "Passcode", "Unlock", "Mirror", "Project", "Apps", "Update"},
                new Tab[]{new AdbTab(this, conn),
                        new DevTab(this, conn, bus),
                        new TechPackTab(this, conn),
                        new ModeTab(this, conn),
                        new PasscodeTab(this, conn),
                        new UnlockTab(this, conn),
                        new MirrorTab(this, conn),
                        new ProjectionTab(this, conn),
                        new AppsTab(this, conn),
                        new UpdateTab(this)});
        tabs[7] = new SettingsTab(this, conn);

        host = new FrameLayout(this);
        host.addView(buildRoot(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(host);
        // Open straight onto the network scan, which runs itself on show, so the
        // first thing after launch is the list of devices and which one to join.
        ((GroupTab) tabs[5]).startAt(1);   // tabs[5] = Bluetooth group; sub 1 = Scan
        selectTab(0);                      // land on the Home dashboard

        if (Lock.anySet(this)) {
            Lock.lockNow();
            showLock();
        }

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String saved = prefs.getString(KEY_ADDRESS, "");
        if (!saved.isEmpty()) {
            address.setText(saved);
        }
        applyMode(prefs.getString(KEY_MODE, MODE_AUTO), false);

        autoConnect = prefs.getBoolean(KEY_AUTOCONNECT, false);
        styleAutoChip();
        scheduleAuto();
        if (!saved.isEmpty() && !autoConnect) {
            trySavedConnectOnLaunch(saved);
        }
        if (!prefs.getBoolean(KEY_SEEN_ONBOARDING, false)) {
            if (Lock.anySet(this) && Lock.isLocked()) {
                pendingOnboarding = true;
            } else {
                showOnboardingDialog();
            }
        }
        checkUpdateOnStartup();
    }

    /** Toggle the "connect by itself when the scooter is reachable" feature. */
    private void toggleAutoConnect() {
        autoConnect = !autoConnect;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean(KEY_AUTOCONNECT, autoConnect).apply();
        styleAutoChip();
        scheduleAuto();
        if (autoConnect) {
            setStatus("Auto-connect on — I'll connect when the scooter comes online.", Ui.DIM);
        }
    }

    private void styleAutoChip() {
        if (autoChip != null) {
            styleModeChip(autoChip, autoConnect);
        }
    }

    private void scheduleAuto() {
        autoHandler.removeCallbacks(autoPoll);
        if (autoConnect) {
            autoHandler.postDelayed(autoPoll, 1500);
        }
    }

    /** One silent probe on cold start for the last saved scooter address. */
    private void trySavedConnectOnLaunch(String saved) {
        Thread t = new Thread(() -> {
            if (!conn.ready() && canReachTarget(getApplicationContext(), saved, 1200)) {
                runOnUiThread(() -> {
                    if (!conn.ready() && connectButton != null && connectButton.isEnabled()
                            && !isFinishing() && !isDestroyed()) {
                        onConnectClicked();
                    }
                });
            }
        }, "startup-connect-probe");
        t.setDaemon(true);
        t.start();
    }

    /** Every few seconds while enabled: if the scooter's daemon answers and we
     *  are not connected, connect. The reachability probe keeps offline polls
     *  silent (no failed-connect flashes) until the scooter is actually up. */
    private void autoTick() {
        if (autoConnect && !conn.ready() && connectButton != null && connectButton.isEnabled()) {
            final String addr = address.getText().toString().trim();
            if (!addr.isEmpty()) {
                new Thread(() -> {
                    if (canReachTarget(getApplicationContext(), addr, 1500)) {
                        runOnUiThread(() -> {
                            if (autoConnect && !conn.ready() && connectButton.isEnabled()) {
                                onConnectClicked();
                            }
                        });
                    }
                }, "auto-probe").start();
            }
        }
        if (autoConnect) {
            autoHandler.postDelayed(autoPoll, 6000);
        }
    }

    private static boolean canReachTarget(android.content.Context ctx, String typed, int ms) {
        if (typed == null || typed.trim().isEmpty()) {
            return false;
        }
        String s = typed.trim();
        if (Addr.isIpv4(s)) {
            return reachable(s, 50005, ms);
        }
        if (Addr.isMac(s)) {
            for (String ifName : Net.wifiInterfaceNames(ctx)) {
                String ll = Addr.scopedLinkLocal(s, ifName);
                if (ll != null && reachable(ll, 50005, ms)) {
                    return true;
                }
            }
            return false;
        }
        if (s.contains(":")) {
            try {
                Addr.Target t = Addr.parse(s, 50005);
                return reachable(t.host, t.port, ms);
            } catch (IllegalArgumentException ignored) {
                return false;
            }
        }
        return false;
    }

    private static boolean reachable(String ip, int port, int ms) {
        try (java.net.Socket s = new java.net.Socket()) {
            s.connect(new java.net.InetSocketAddress(ip, port), ms);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private long widgetsFedAt;

    /** Saves the live reading for the home-screen widgets, at most every 30 s. */
    private void feedWidgets(dev.olatool.core.Live.Snapshot s) {
        long now = System.currentTimeMillis();
        if (now - widgetsFedAt >= 30_000 && WidgetData.update(this, s)) {
            widgetsFedAt = now;
            WidgetBase.refreshAll(this);
        }
    }

    @Override
    protected void onDestroy() {
        if (bus != null) {
            bus.stop();
        }
        conn.close();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Lock.anySet(this) && Lock.isLocked()) {
            showLock();
        }
        // Keep the shared cloud snapshot warm whenever a token is set, so data
        // tabs can fill empty fields even while the scooter is asleep.
        CloudState.get(this).start();
        scheduleAuto();
    }

    @Override
    protected void onStop() {
        super.onStop();
        autoHandler.removeCallbacks(autoPoll);
        CloudState.get(this).stop();
        // Leaving for the home screen is when the widgets get looked at, so
        // hand them the newest reading and the current fleet size now.
        WidgetData.update(this, bus.snapshot());
        WidgetData.syncFleetCount(this, Fleet.load(this).size());
        WidgetBase.refreshAll(this);
        // Re-lock when the app leaves the foreground, so the gate is needed again.
        if (Lock.anySet(this)) {
            Lock.lockNow();
        }
    }

    /**
     * Shows the full-screen unlock gate over everything until every configured
     * factor is cleared. When both are set the order is pattern first, PIN
     * second; the app is only marked unlocked once the last factor passes.
     */
    private void showLock() {
        if (lockOverlay != null) {
            return;
        }
        java.util.ArrayDeque<String> steps = new java.util.ArrayDeque<>();
        if (Pattern.isSet(this)) {
            steps.add("pattern");
        }
        if (Lock.isSet(this)) {
            steps.add("pin");
        }
        if (steps.isEmpty()) {
            Lock.unlock();
            return;
        }
        showStep(steps);
    }

    /** Mounts the gate for the step at the head of {@code steps}. */
    private void showStep(java.util.ArrayDeque<String> steps) {
        String step = steps.peekFirst();
        boolean twoFactor = Pattern.isSet(this) && Lock.isSet(this);
        View gate = "pattern".equals(step)
                ? patternGate(twoFactor, () -> advance(steps))
                : pinGate(twoFactor, () -> advance(steps));
        setOverlay(gate);
    }

    /**
     * Clears the current step and either moves to the next or unlocks. The
     * view swap is posted so it runs after the touch that triggered it has
     * finished dispatching — detaching a view mid-dispatch is unsafe.
     */
    private void advance(java.util.ArrayDeque<String> steps) {
        steps.pollFirst();
        if (steps.isEmpty()) {
            Lock.unlock();
            host.post(this::clearOverlay);
        } else {
            host.post(() -> showStep(steps));   // setOverlay swaps the view in place
        }
    }

    private void setOverlay(View gate) {
        if (lockOverlay != null) {
            host.removeView(lockOverlay);
        }
        lockOverlay = gate;
        host.addView(gate, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void clearOverlay() {
        if (lockOverlay != null) {
            host.removeView(lockOverlay);
            lockOverlay = null;
        }
        if (pendingOnboarding) {
            pendingOnboarding = false;
            showOnboardingDialog();
        }
        showPendingUpdateDialog();
    }

    private View pinGate(boolean twoFactor, Runnable onPass) {
        final PinView[] ref = new PinView[1];
        PinView pin = new PinView(this, "Enter PIN",
                twoFactor ? "Step 2 of 2 — enter your PIN" : "Unlock to continue",
                Lock.length(this), entered -> {
                    if (Lock.verify(this, entered)) {
                        onPass.run();
                    } else {
                        ref[0].fail("Wrong PIN, try again");
                    }
                });
        ref[0] = pin;
        return pin;
    }

    private View patternGate(boolean twoFactor, Runnable onPass) {
        LinearLayout col = Ui.column(this);
        col.setBackgroundColor(Ui.BG);
        col.setClickable(true);
        col.setFocusable(true);
        col.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(this, 24);
        col.setPadding(pad, Ui.dp(this, 64), pad, pad);

        TextView title = Ui.text(this, "Draw pattern", 20, Ui.TEXT);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setGravity(android.view.Gravity.CENTER);
        col.addView(title);

        final TextView sub = Ui.text(this,
                twoFactor ? "Step 1 of 2 — draw your unlock pattern" : "Draw your unlock pattern",
                13, Ui.DIM);
        sub.setGravity(android.view.Gravity.CENTER);
        sub.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 24));
        col.addView(sub);

        final PatternView[] ref = new PatternView[1];
        PatternView pad2 = new PatternView(this, nodes -> {
            if (Pattern.verify(this, nodes)) {
                onPass.run();
            } else {
                sub.setText("Wrong pattern, try again");
                sub.setTextColor(Ui.BAD);
                ref[0].failAndClear();
            }
        });
        ref[0] = pad2;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        int gpad = Ui.dp(this, 12);
        lp.setMargins(gpad, gpad, gpad, Ui.dp(this, 48));
        col.addView(pad2, lp);
        return col;
    }

    // ---------------------------------------------------------------- layout

    private View buildRoot() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout header = Ui.column(this);
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 4));

        // App bar: the name, and a pill that both shows the link state and
        // opens the connection panel. The panel folds away once connected, so
        // the screens get the room instead of the address field.
        LinearLayout appBar = Ui.row(this);
        TextView title = Ui.text(this, "Pegasus", 22, Ui.TEXT);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        appBar.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView helpPill = Ui.pill(this, "?", Ui.DIM);
        helpPill.setTextSize(12);
        helpPill.setGravity(android.view.Gravity.CENTER);
        helpPill.setMinHeight(Ui.dp(this, 36));
        helpPill.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        helpPill.setContentDescription("How to connect");
        helpPill.setOnClickListener(Ui.haptic(v -> showOnboardingDialog()));
        LinearLayout.LayoutParams helpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        helpLp.rightMargin = Ui.dp(this, 8);
        appBar.addView(helpPill, helpLp);
        connPill = Ui.pill(this, "", Ui.DIM);
        connPill.setTextSize(12);
        connPill.setGravity(android.view.Gravity.CENTER);
        connPill.setMinHeight(Ui.dp(this, 36));
        connPill.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        connPill.setOnClickListener(Ui.haptic(v -> setPanelOpen(!panelOpen)));
        connPill.setOnLongClickListener(v -> {
            showConnectionDetails();
            return true;
        });
        appBar.addView(connPill);
        header.addView(appBar);

        connPanel = Ui.column(this);

        LinearLayout connectRow = Ui.row(this);
        connectRow.setPadding(0, Ui.dp(this, 12), 0, 0);

        address = new EditText(this);
        address.setHint("scooter IPv4, e.g. 192.168.1.5");
        address.setTextSize(15);
        address.setTextColor(Ui.TEXT);
        address.setHintTextColor(Ui.DIM);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setSingleLine(true);
        address.setGravity(android.view.Gravity.CENTER_VERTICAL);
        address.setBackground(Ui.round(this, Ui.CARD, Ui.RADIUS_CONTROL, Ui.LINE));
        address.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        connectRow.addView(address, new LinearLayout.LayoutParams(0,
                Ui.dp(this, 48), 1f));

        connectButton = Ui.accent(this, "Connect", v -> onConnectClicked());
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 48));
        buttonParams.leftMargin = Ui.dp(this, 8);
        connectRow.addView(connectButton, buttonParams);

        // Hidden until a link is live; drops the connection but keeps the last
        // address in the field, so it stays set to the last paired scooter.
        disconnectButton = Ui.danger(this, "Disconnect", v -> onDisconnect());
        LinearLayout.LayoutParams disconnectParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 48));
        disconnectParams.leftMargin = Ui.dp(this, 8);
        disconnectButton.setVisibility(View.GONE);
        connectRow.addView(disconnectButton, disconnectParams);
        connPanel.addView(connectRow);

        HorizontalScrollView modeScroll = new HorizontalScrollView(this);
        modeScroll.setHorizontalScrollBarEnabled(false);
        modeScroll.setPadding(0, Ui.dp(this, 10), 0, 0);
        LinearLayout modeRow = Ui.row(this);
        modeAuto = modeChip("Auto", () -> applyMode(MODE_AUTO, true));
        modeDirect = modeChip("Direct IP / IPv6", () -> applyMode(MODE_DIRECT, true));
        LinearLayout.LayoutParams chipGap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipGap.rightMargin = Ui.dp(this, 8);
        modeRow.addView(modeAuto, chipGap);
        modeRow.addView(modeDirect, chipGap);
        Button savedButton = modeChip("\u2605 Saved", this::showSavedDialog);
        styleModeChip(savedButton, false);
        modeRow.addView(savedButton);
        autoChip = modeChip("\u21bb Auto-connect", this::toggleAutoConnect);
        LinearLayout.LayoutParams autoGap = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        autoGap.leftMargin = Ui.dp(this, 8);
        modeRow.addView(autoChip, autoGap);
        Button detailsChip = modeChip("\u2139 Details", this::showConnectionDetails);
        styleModeChip(detailsChip, false);
        modeRow.addView(detailsChip, autoGap);
        modeScroll.addView(modeRow);
        connPanel.addView(modeScroll);

        status = Ui.note(this, "Join the scooter's Wi-Fi, enter its address, then press Connect.");
        status.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        connPanel.addView(status);
        header.addView(connPanel);
        paintPill();

        root.addView(header);

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom navigation: icon + label per main tab, active one accented.
        View navDivider = new View(this);
        navDivider.setBackgroundColor(Ui.LINE);
        root.addView(navDivider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));

        LinearLayout nav = Ui.row(this);
        nav.setBackgroundColor(Ui.BG);
        nav.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 8));
        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int index = i;
            LinearLayout item = Ui.column(this);
            item.setGravity(android.view.Gravity.CENTER);
            item.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            TextView icon = Ui.text(this, TAB_ICONS[i], 17, Ui.DIM);
            icon.setGravity(android.view.Gravity.CENTER);
            TextView label = Ui.text(this, TAB_SHORT[i], 10, Ui.DIM);
            label.setGravity(android.view.Gravity.CENTER);
            label.setSingleLine(true);
            label.setPadding(0, Ui.dp(this, 3), 0, 0);
            item.addView(icon);
            item.addView(label);
            item.setOnClickListener(Ui.haptic(v -> selectTab(index)));
            navItems[i] = item;
            navIcons[i] = icon;
            navLabels[i] = label;
            nav.addView(item, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(nav);

        return root;
    }

    private void selectTab(int index) {
        if (index == current) {
            return;
        }
        if (current >= 0) {
            tabs[current].onHide();
        }
        current = index;
        content.removeAllViews();
        content.addView(tabs[index].view(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        for (int i = 0; i < navItems.length; i++) {
            boolean on = i == index;
            navIcons[i].setTextColor(on ? Ui.ACCENT : Ui.DIM);
            navLabels[i].setTextColor(on ? Ui.ACCENT : Ui.DIM);
            navLabels[i].setTypeface(android.graphics.Typeface.create(
                    on ? "sans-serif-medium" : "sans-serif",
                    android.graphics.Typeface.NORMAL));
            navItems[i].setBackground(on
                    ? Ui.round(this, Ui.alpha(Ui.ACCENT, 0x24), 16, 0)
                    : null);
        }
        tabs[index].onShow();
    }

    // ------------------------------------------------------------ connection

    private void onConnectClicked() {
        String typed = address.getText().toString().trim();
        if (typed.isEmpty()) {
            setStatus(MODE_DIRECT.equals(connMode)
                    ? "Type an IPv4, IPv6 or host:port first."
                    : "Type the scooter's IPv4 address first.", Ui.WARN);
            return;
        }

        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_ADDRESS, typed).apply();

        // Direct mode: connect to exactly what was typed (public IP, global IPv6,
        // or host:port) with no BSSID/ARP derivation and no location permission.
        if (MODE_DIRECT.equals(connMode)) {
            doConnectDirect(typed);
            return;
        }

        if (!Addr.isIpv4(typed) && !typed.contains(":") && !Addr.isMac(typed)) {
            setStatus("Auto mode needs the scooter's IPv4 or MAC. For a public IP, a global "
                    + "IPv6 or host:port, switch “Connect via” to Direct.", Ui.WARN);
            return;
        }

        if (!Addr.isIpv4(typed) || Addr.isMac(typed) || Net.isOwnIpv4(typed)) {
            // Direct IPv6, pasted MAC, or on-device loopback: no Wi-Fi BSSID needed.
            doConnect(typed);
            return;
        }

        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            pendingAddress = typed;
            setStatus("Asking for the location permission — it is needed to read the "
                    + "Wi-Fi BSSID and derive the scooter's IPv6 address.", Ui.DIM);
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LOCATION);
            return;
        }

        doConnect(typed);
    }

    /** Delivers the Uri chosen by {@link #pickApk}. */
    public interface ApkPicked {
        void picked(android.net.Uri uri);
    }

    private ApkPicked pendingApkPick;

    /**
     * Opens the system file picker for an APK; the chosen Uri is handed to
     * {@code cb}. One pick at a time — a new call replaces any pending one.
     */
    public void pickApk(ApkPicked cb) {
        pendingApkPick = cb;
        android.content.Intent intent =
                new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(android.content.Intent.EXTRA_MIME_TYPES, new String[]{
                "application/vnd.android.package-archive", "application/octet-stream"});
        try {
            startActivityForResult(
                    android.content.Intent.createChooser(intent, "Select an APK"), REQ_PICK_APK);
        } catch (Exception e) {
            pendingApkPick = null;
            report("No file picker available on this phone.", Ui.BAD);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_APK) {
            ApkPicked cb = pendingApkPick;
            pendingApkPick = null;
            if (cb != null && resultCode == RESULT_OK && data != null && data.getData() != null) {
                cb.picked(data.getData());
            }
            return;
        }
        if (btTab != null) {
            btTab.onActivityResult(requestCode, resultCode, data);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (btTab != null) {
            btTab.onPermissionsResult(requestCode);
        }
        if (requestCode != REQ_LOCATION) {
            return;
        }
        // Denied is not fatal: the app falls back to IPv4 and says so.
        String typed = pendingAddress;
        pendingAddress = null;
        if (typed != null) {
            doConnect(typed);
        }
    }

    private interface ResultSupplier {
        Net.Result get() throws Exception;
    }

    private void doConnect(String typed) {
        runConnect(typed, () -> Net.connect(getApplicationContext(), typed, 4000));
    }

    /** Direct mode: a longer timeout, since a remote/ISP host can be slower. */
    private void doConnectDirect(String typed) {
        runConnect(typed, () -> Net.connectDirect(typed, 8000));
    }

    private void runConnect(String typed, ResultSupplier supplier) {
        connectButton.setEnabled(false);
        setStatus("Connecting to " + typed + " ...", Ui.DIM);
        setConn("Connecting\u2026", Ui.INFO);

        new Thread(() -> {
            try {
                Net.Result result = supplier.get();
                conn.install(result.rpc, result.target, result.ipv6, result.note);
                bus.start();
                runOnUiThread(() -> {
                    connectButton.setEnabled(true);
                    connectButton.setText("Reconnect");
                    disconnectButton.setVisibility(View.VISIBLE);
                    setStatus((result.ipv6 ? "IPv6  " : "IPv4  ") + result.target
                            + "\n" + result.note, result.ipv6 ? Ui.ACCENT : Ui.WARN);
                    setConn(result.ipv6 ? "Connected \u00B7 IPv6" : "Connected \u00B7 IPv4",
                            result.ipv6 ? Ui.ACCENT : Ui.WARN);
                    setPanelOpen(false);
                    if (current >= 0) {
                        tabs[current].onHide();
                        tabs[current].onShow();
                    }
                });
            } catch (Exception e) {
                final String err = e.getMessage();
                runOnUiThread(() -> {
                    connectButton.setEnabled(true);
                    setStatus(err, Ui.BAD);
                    probeBleAfterFailure(err);
                });
            }
        }, "connect").start();
    }

    /**
     * Wi-Fi connect failed: fall back to a passive BLE scan so the user knows
     * whether the scooter is even in range. BLE can only locate it here — all
     * control stays on the Wi-Fi/gRPC link.
     */
    private void probeBleAfterFailure(String wifiError) {
        setConn("Checking BLE…", Ui.INFO);
        new BleProbe(this).start((found, rssi, reason) -> {
            if (found) {
                setConn("Scooter near · BLE", Ui.WARN);
                setStatus("Wi‑Fi link failed, but the scooter is "
                        + BleProbe.proximity(rssi) + " over BLE (" + rssi + " dBm).\n"
                        + "Wake the dash or join its Wi‑Fi / hotspot, then press Connect "
                        + "again.\nBLE can locate the scooter but cannot control it.", Ui.WARN);
            } else {
                setConn("Not connected", Ui.BAD);
                if (reason != null) {
                    setStatus((wifiError == null ? "Could not connect." : wifiError)
                            + "\nBLE check skipped: " + reason + ".", Ui.BAD);
                } else {
                    setStatus("Scooter not reachable on Wi‑Fi or BLE — it may be off, "
                            + "asleep, or out of range. Wake the dash and try again.", Ui.BAD);
                }
            }
        });
    }

    /**
     * Drops the live link on user request. Uses {@link Conn#clear()} (not
     * {@code close()}, which kills the IO thread for good) so a later Connect
     * works, and leaves the saved address untouched so the field stays on the
     * last paired scooter.
     */
    private void onDisconnect() {
        bus.stop();
        conn.clear();
        connectButton.setText("Connect");
        disconnectButton.setVisibility(View.GONE);
        setConn("Not connected", Ui.DIM);
        setStatus("Disconnected. Last address kept — press Connect to reconnect.", Ui.DIM);
        setPanelOpen(true);
        if (current >= 0) {
            tabs[current].onHide();
            tabs[current].onShow();
        }
    }

    // -------------------------------------------------------- connection mode

    private Button modeChip(String label, Runnable onClick) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        b.setMinHeight(Ui.dp(this, 36));
        b.setMinimumHeight(Ui.dp(this, 36));
        b.setStateListAnimator(null);
        Ui.wire(b, v -> onClick.run());
        return b;
    }

    private void applyMode(String mode, boolean persist) {
        connMode = MODE_DIRECT.equals(mode) ? MODE_DIRECT : MODE_AUTO;
        if (persist) {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString(KEY_MODE, connMode).apply();
        }
        boolean direct = MODE_DIRECT.equals(connMode);
        styleModeChip(modeAuto, !direct);
        styleModeChip(modeDirect, direct);
        if (address != null) {
            address.setHint(direct
                    ? "IPv4 / IPv6 / host:port (public or [fe80::1%wlan0])"
                    : "scooter IPv4 or MAC, e.g. 192.168.1.5");
        }
        if (persist) {
            setStatus(direct
                    ? "Direct mode: connects to exactly what you type — a public IP, a "
                            + "global IPv6, or host:port. No Wi-Fi derivation."
                    : "Auto mode: type the scooter's IPv4; the app derives its IPv6 over "
                            + "Wi-Fi.", Ui.DIM);
        }
    }

    private void styleModeChip(Button b, boolean selected) {
        if (b == null) {
            return;
        }
        if (selected) {
            b.setTextColor(Ui.ACCENT);
            b.setTypeface(null, android.graphics.Typeface.BOLD);
            b.setBackground(Ui.round(this, Ui.alpha(Ui.ACCENT, 0x1A), 18, Ui.alpha(Ui.ACCENT, 0x55)));
        } else {
            b.setTextColor(Ui.DIM);
            b.setTypeface(null, android.graphics.Typeface.NORMAL);
            b.setBackground(Ui.round(this, Ui.CARD, 18, Ui.LINE));
        }
    }

    // ----------------------------------------------------------- saved targets

    private void showSavedDialog() {
        final AlertDialog[] ref = new AlertDialog[1];
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = Ui.column(this);
        int pad = Ui.dp(this, 16);
        box.setPadding(pad, pad, pad, 0);
        scroll.addView(box);

        List<Targets.Target> saved = Targets.load(this);
        if (saved.isEmpty()) {
            box.addView(Ui.note(this,
                    "No saved targets yet. Type an address above, then Save current."));
        } else {
            for (Targets.Target t : saved) {
                LinearLayout card = Ui.card(this);
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cp.topMargin = Ui.dp(this, 8);

                LinearLayout line = Ui.row(this);
                LinearLayout col = Ui.column(this);
                TextView nm = Ui.text(this, t.name, 15, Ui.TEXT);
                nm.setTypeface(nm.getTypeface(), android.graphics.Typeface.BOLD);
                col.addView(nm);
                col.addView(Ui.note(this, t.address));
                line.addView(col, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                Button use = Ui.accent(this, "Connect", v -> {
                    if (ref[0] != null) {
                        ref[0].dismiss();
                    }
                    useTarget(t.address);
                });
                line.addView(use);
                card.addView(line);

                Button del = Ui.danger(this, "Delete", v -> {
                    Targets.remove(this, t.address);
                    if (ref[0] != null) {
                        ref[0].dismiss();
                    }
                    showSavedDialog();
                });
                card.addView(del, cp);
                box.addView(card, cp);
            }
        }

        box.addView(Ui.space(this, 12));
        final EditText nameField = new EditText(this);
        nameField.setHint("Name for the current address");
        nameField.setTextColor(Ui.TEXT);
        nameField.setHintTextColor(Ui.DIM);
        nameField.setSingleLine(true);
        box.addView(nameField);

        ref[0] = new AlertDialog.Builder(this)
                .setTitle("Saved targets")
                .setView(scroll)
                .setPositiveButton("Save current", (d, w) -> {
                    String addr = address.getText().toString().trim();
                    if (addr.isEmpty()) {
                        Toast.makeText(this, "Type an address above first.",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String name = nameField.getText().toString().trim();
                    Targets.add(this, name.isEmpty() ? addr : name, addr);
                    Toast.makeText(this, "Saved.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Close", null)
                .create();
        ref[0].show();
    }

    private void showConnectionDetails() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        LinearLayout box = Ui.column(this);
        int pad = Ui.dp(this, 18);
        box.setPadding(pad, Ui.dp(this, 10), pad, Ui.dp(this, 4));

        boolean live = conn.ready();
        String typed = address != null ? address.getText().toString().trim() : "";

        Ui.Kv statusKv = new Ui.Kv(this, "Status");
        Ui.set(statusKv.value, live ? (conn.ipv6() ? "Connected (IPv6)" : "Connected (IPv4)") : "Not connected");
        statusKv.value.setTextColor(live ? (conn.ipv6() ? Ui.ACCENT : Ui.WARN) : Ui.DIM);
        box.addView(statusKv);

        Ui.Kv targetKv = new Ui.Kv(this, "Target");
        Ui.set(targetKv.value, live && conn.target() != null
                ? conn.target().toString() : (typed.isEmpty() ? Ui.DASH : typed));
        box.addView(targetKv);

        Ui.Kv modeKv = new Ui.Kv(this, "Mode");
        Ui.set(modeKv.value, MODE_DIRECT.equals(connMode) ? "Direct IP / IPv6" : "Auto (BSSID/ARP/MAC)");
        box.addView(modeKv);

        Ui.Kv safeKv = new Ui.Kv(this, "Customer mode");
        Ui.set(safeKv.value, !live ? Ui.DASH
                : (conn.ipv6() ? "Safe (IPv6 stays open)" : "Drops on Customer mode (IPv4)"));
        box.addView(safeKv);

        Ui.Kv noteKv = new Ui.Kv(this, "Path");
        Ui.set(noteKv.value, live && !conn.note().isEmpty() ? conn.note() : Ui.DASH);
        box.addView(noteKv);

        final Ui.Kv scooterKv = new Ui.Kv(this, "Scooter");
        Ui.set(scooterKv.value, live ? "Reading…" : Ui.DASH);
        box.addView(scooterKv);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Connection details")
                .setView(box)
                .setPositiveButton("Reconnect", (d, w) -> onConnectClicked())
                .setNegativeButton("Close", null);
        if (live) {
            b.setNeutralButton("Disconnect", (d, w) -> onDisconnect());
        }
        b.show();

        if (live) {
            conn.run(dev.olatool.core.VehicleInfo::load, (info, err) -> {
                if (isFinishing() || isDestroyed()) {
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

    /** Fill the address, pick Auto for MAC or Direct for IP, and connect. */
    private void useTarget(String addr) {
        address.setText(addr);
        applyMode(Addr.isMac(addr) ? MODE_AUTO : MODE_DIRECT, true);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_ADDRESS, addr).apply();
        onConnectClicked();
    }

    private void setStatus(String text, int color) {
        status.setText(text);
        status.setTextColor(color);
        // A warning or an error must not sit unseen inside a folded panel.
        if (color == Ui.WARN || color == Ui.BAD) {
            setPanelOpen(true);
        }
    }

    private void setConn(String label, int color) {
        connLabel = label;
        connColor = color;
        paintPill();
    }

    private void setPanelOpen(boolean open) {
        panelOpen = open;
        connPanel.setVisibility(open ? View.VISIBLE : View.GONE);
        paintPill();
    }

    private void paintPill() {
        Ui.pill(connPill, "\u25CF  " + connLabel + (panelOpen ? "  \u25B4" : "  \u25BE"), connColor);
    }

    /** Used by the tabs to complain in the header instead of silently failing. */
    void report(String text, int color) {
        setStatus(text, color);
    }

    /**
     * Called from the Fleet tab: point the main live session at one unit. Fills
     * the address field, jumps to the Vehicle screen, and connects the same way
     * the Connect button does.
     */
    public void connectTo(String addr) {
        if (addr == null || addr.trim().isEmpty()) {
            return;
        }
        address.setText(addr.trim());
        selectTab(0);
        onConnectClicked();
    }

    /** Jump to the mod installer (Tools → ADB) from the Home dashboard. */
    public void openInstaller() {
        ((GroupTab) tabs[6]).startAt(0);
        selectTab(6);
    }

    /** Jump to the self-updater (Tools → Update). */
    public void openUpdater() {
        ((GroupTab) tabs[6]).showChild(9);
        selectTab(6);
    }

    /**
     * Checks GitHub's latest-debug release once on launch. Silent when offline,
     * up to date, rate-limited, or skipped by the user for this build marker.
     */
    private void checkUpdateOnStartup() {
        final String skipMarker = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_UPDATE_SKIP, "");
        Thread t = new Thread(() -> {
            UpdateTab.ReleaseCheck res = UpdateTab.fetchRelease(getApplicationContext(), null);
            if (!res.available || res.updatedAt == null || res.updatedAt.equals(skipMarker)) {
                return;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                pendingUpdateMarker = res.updatedAt;
                if (!Lock.anySet(this) || !Lock.isLocked()) {
                    showPendingUpdateDialog();
                }
            });
        }, "startup-update");
        t.setDaemon(true);
        t.start();
    }

    private void showOnboardingDialog() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        LinearLayout body = Ui.column(this);
        int pad = Ui.dp(this, 18);
        body.setPadding(pad, Ui.dp(this, 12), pad, Ui.dp(this, 4));
        String[] steps = {
                "Turn on Personal Hotspot on your phone.",
                "On the scooter, open Settings \u2192 Wi-Fi and join that hotspot.",
                "Come back here and open BT \u2192 Scan (or paste the scooter's IPv4 / MAC above).",
                "Keep the side stand UP and scooter screen awake, then tap Connect."
        };
        for (int i = 0; i < steps.length; i++) {
            LinearLayout row = Ui.row(this);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView num = Ui.text(this, String.valueOf(i + 1), 12, Ui.ACCENT);
            num.setGravity(android.view.Gravity.CENTER);
            num.setTypeface(null, android.graphics.Typeface.BOLD);
            num.setBackground(Ui.round(this, Ui.alpha(Ui.ACCENT, 0x1A), 14, Ui.alpha(Ui.ACCENT, 0x55)));
            int sz = Ui.dp(this, 26);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(sz, sz);
            np.rightMargin = Ui.dp(this, 12);
            row.addView(num, np);

            TextView txt = Ui.text(this, steps[i], 13, Ui.TEXT);
            row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                rp.topMargin = Ui.dp(this, 10);
            }
            body.addView(row, rp);
        }
        Runnable markSeen = () -> getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean(KEY_SEEN_ONBOARDING, true).apply();
        new AlertDialog.Builder(this)
                .setTitle("How to connect")
                .setView(body)
                .setPositiveButton("Got it", (d, w) -> markSeen.run())
                .setOnCancelListener(d -> markSeen.run())
                .show();
    }

    private void showPendingUpdateDialog() {
        if (pendingUpdateMarker == null || isFinishing() || isDestroyed()) {
            return;
        }
        if (Lock.anySet(this) && Lock.isLocked()) {
            return;
        }
        final String marker = pendingUpdateMarker;
        pendingUpdateMarker = null;
        new AlertDialog.Builder(this)
                .setTitle("Update available")
                .setMessage("A newer Pegasus build (" + marker + ") is available on GitHub.")
                .setPositiveButton("Install", (d, w) -> openUpdater())
                .setNegativeButton("Later", null)
                .setNeutralButton("Don't ask again", (d, w) ->
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putString(KEY_UPDATE_SKIP, marker).apply())
                .show();
    }

    /** Jump to live location (Cloud → Track) from the Home dashboard. */
    public void openTrack() {
        ((GroupTab) tabs[4]).startAt(2);
        selectTab(4);
    }

    @Override
    public void onBackPressed() {
        // The dash uses HOME to leave; nothing to unwind here.
        moveTaskToBack(true);
    }
}
