package com.icetv.dock;

import android.content.Context;
import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

/** The user's profile (users/&lt;name&gt;/user.json), packed into the APK as assets/config.json. */
class Config {
    static class Wallpaper {
        String file;
        boolean light;
        int[] colors;
    }

    private static final String[] COLOR_KEYS = {"primary", "clock", "container", "onContainer", "surface", "onSurface"};

    final List<String[]> dock = new ArrayList<>();       // {package or @tv / @settings, label}
    final List<Wallpaper> wallpapers = new ArrayList<>();
    long rotateMs;

    static Config load(Context context) {
        try (InputStream in = context.getAssets().open("config.json")) {
            JSONObject json = new JSONObject(new Scanner(in, "UTF-8").useDelimiter("\\A").next());
            Config c = new Config();
            c.rotateMs = Math.max(10, json.optInt("rotateSeconds", 60)) * 1000L;
            JSONArray apps = json.getJSONArray("dock");
            for (int n = 0; n < apps.length(); n++) {
                JSONObject a = apps.getJSONObject(n);
                c.dock.add(new String[]{a.getString("app"), a.getString("label")});
            }
            JSONArray walls = json.getJSONArray("wallpapers");
            for (int n = 0; n < walls.length(); n++) {
                JSONObject w = walls.getJSONObject(n);
                Wallpaper item = new Wallpaper();
                item.file = w.getString("file");
                item.light = w.optBoolean("light");
                item.colors = new int[COLOR_KEYS.length];
                for (int k = 0; k < COLOR_KEYS.length; k++) item.colors[k] = Color.parseColor(w.getString(COLOR_KEYS[k]));
                c.wallpapers.add(item);
            }
            return c;
        } catch (Exception e) {
            throw new IllegalStateException("invalid config.json", e);   // build.py validates it first
        }
    }
}
