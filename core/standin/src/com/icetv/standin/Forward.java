package com.icetv.standin;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import java.io.InputStream;
import java.util.Scanner;

/** Opens the app named in assets/target.txt and disappears. */
public class Forward extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try (InputStream in = getAssets().open("target.txt")) {
            String target = new Scanner(in, "UTF-8").next();
            Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(target);
            if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) { }
        finish();
    }
}
