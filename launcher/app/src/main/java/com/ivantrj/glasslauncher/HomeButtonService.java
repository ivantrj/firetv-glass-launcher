package com.ivantrj.glasslauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * Fire OS protects its launcher, so it can't be disabled and stays the system
 * home. This service makes Glass the effective home screen instead:
 *  - the remote's Home button is consumed and opens Glass (if Fire OS delivers it);
 *  - whenever the Amazon launcher comes to the front anyway (Home, after boot,
 *    when an app exits), Glass is brought straight back on top.
 *
 * The "Fire TV" button in Glass sets {@link #bypass}: the Amazon launcher is then
 * left alone until you open an app (from either launcher), come back to Glass, or
 * the screen turns off. After that, Home leads to Glass again.
 *
 * Event-driven only: window changes and key events, nothing in between.
 */
public class HomeButtonService extends AccessibilityService {

    static final String AMAZON_LAUNCHER = "com.amazon.tv.launcher";

    /** True while the user chose the Amazon launcher via the Fire TV button. */
    static volatile boolean bypass;

    /**
     * When Glass last opened an app. Some Amazon apps (Appstore, profiles, Kids, ambient...)
     * are just shortcuts into the Amazon launcher; if it shows up right after a launch, that's
     * where the user meant to go, so it's treated like the Fire TV button.
     */
    static volatile long launchedAt;
    private static final long HANDOFF_MS = 1500;

    private long lastLaunch;
    private final Map<String, Boolean> launchable = new HashMap<>();

    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { bypass = false; }
    };

    @Override
    protected void onServiceConnected() {
        registerReceiver(screenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        try {
            unregisterReceiver(screenOff);
        } catch (IllegalArgumentException ignored) {
        }
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event.getKeyCode() != KeyEvent.KEYCODE_HOME || bypass) return false;
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) openGlass();
        return true; // swallow both down and up so Fire OS never sees Home
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || event.getPackageName() == null) return;
        String pkg = event.getPackageName().toString();
        if (pkg.equals(AMAZON_LAUNCHER)) {
            if (SystemClock.uptimeMillis() - launchedAt < HANDOFF_MS) bypass = true;
            if (!bypass) openGlass();
        } else if (bypass && isApp(pkg) && SystemClock.uptimeMillis() - launchedAt >= HANDOFF_MS) {
            // An app opened from the Amazon launcher: next time Home goes to Glass again.
            // System overlays (Alexa, notifications, Settings panels) don't count.
            bypass = false;
        }
    }

    /** Apps with a launcher entry; cached because window events can be frequent. */
    private boolean isApp(String pkg) {
        Boolean cached = launchable.get(pkg);
        if (cached == null) {
            PackageManager pm = getPackageManager();
            cached = !pkg.equals(getPackageName())
                    && (pm.getLeanbackLaunchIntentForPackage(pkg) != null || pm.getLaunchIntentForPackage(pkg) != null);
            launchable.put(pkg, cached);
        }
        return cached;
    }

    private void openGlass() {
        long now = SystemClock.uptimeMillis();
        if (now - lastLaunch < 600) return; // one launch per Home press / launcher flash
        lastLaunch = now;
        startActivity(new Intent(this, HomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }

    @Override public void onInterrupt() {}
}
