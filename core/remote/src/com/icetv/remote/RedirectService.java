package com.icetv.remote;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.Scanner;

/**
 * Redirects the screens that remote buttons open. What to watch comes from assets/remote.json, which
 * build.py makes from the TV profile and the user profile.
 *
 * It must NOT filter key events: on the Sony BRAVIA VU3 that stops a held volume button from
 * repeating, even though the volume keys never reach the service.
 */
public class RedirectService extends AccessibilityService {
    private static final String TAG = "icetv";
    private static final String DOCK = "com.icetv.dock";
    private JSONArray rules = new JSONArray();
    private long redirectedAt;

    private void loadRules() {
        try (InputStream in = getAssets().open("remote.json")) {
            rules = new JSONArray(new Scanner(in, "UTF-8").useDelimiter("\\A").next());
        } catch (Exception e) {
            Log.e(TAG, "no rules", e);
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        String pkg = String.valueOf(event.getPackageName()), screen = String.valueOf(event.getClassName());
        try {
            for (int n = 0; n < rules.length(); n++) {
                JSONObject rule = rules.getJSONObject(n);
                if (!pkg.equals(rule.getString("package"))) continue;
                if (rule.has("screen") && !screen.equals(rule.getString("screen"))) continue;
                run(rule);
                return;
            }
        } catch (Exception x) {
            Log.w(TAG, "could not redirect " + screen, x);
        }
    }

    private void run(JSONObject rule) throws Exception {
        long now = SystemClock.elapsedRealtime();
        if (now - redirectedAt < rule.optInt("debounceMs", 0)) return;
        String action = rule.getString("action");
        Intent i = null;
        if (action.equals("dock")) {
            i = new Intent().setClassName(DOCK, DOCK + ".HomeActivity");
            if (getPackageManager().resolveActivity(i, 0) == null) return;
        } else if (action.equals("input")) {
            String input = findBox();   // nothing known: leave the TV's own picker on screen
            if (input != null) i = new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(input));
        } else if (action.equals("app")) {
            i = getPackageManager().getLeanbackLaunchIntentForPackage(rule.getString("target"));
        }
        if (i == null) return;
        redirectedAt = now;
        Log.i(TAG, "redirect: " + rule.getString("id"));
        startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** The connected HDMI input (remembered), else the last one seen connected, else null. */
    private String findBox() {
        TvInputManager tv = (TvInputManager) getSystemService(Context.TV_INPUT_SERVICE);
        SharedPreferences p = getSharedPreferences("stb", MODE_PRIVATE);
        String last = p.getString("last", null), connected = null;
        boolean lastExists = false;
        for (TvInputInfo i : tv.getTvInputList()) {
            if (i.getType() != TvInputInfo.TYPE_HDMI || i.getParentId() != null) continue;
            if (i.getId().equals(last)) lastExists = true;
            if (tv.getInputState(i.getId()) == TvInputManager.INPUT_STATE_CONNECTED
                    && (connected == null || i.getId().equals(last))) connected = i.getId();
        }
        if (connected != null) {
            p.edit().putString("last", connected).apply();
            return connected;
        }
        return lastExists ? last : null;
    }

    @Override protected void onServiceConnected() {
        loadRules();
        Log.i(TAG, "connected, rules = " + rules.length() + ", box = " + findBox());
    }
    @Override public void onInterrupt() {}
}
