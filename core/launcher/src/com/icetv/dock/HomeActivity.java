package com.icetv.dock;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Rotating wallpaper, centred clock, one dock, Material colours per wallpaper. Idle work: clock and wallpaper, once a minute. */
public class HomeActivity extends Activity {
    private static final String TAG = "icetv";
    private static final String TV = "@tv", SETTINGS = "@settings";

    private static final float CORNER = .34f;
    private float d;
    private LinearLayout dock;
    private Label label;
    private String shown = "";


    private static final int PRIMARY = 0, PRIMARY_FIXED = 1, CONTAINER = 2, ON_CONTAINER = 3, SURFACE = 4, ON_SURFACE = 5;
    private static final String GLYPH_TV = "\ue63a", GLYPH_SETTINGS = "\ue8b8";

    private Config config;
    private int[] colors;
    private boolean light;
    private Typeface symbols;
    private TextClock clock, date;
    private final Glass glass = new Glass();
    private GradientDrawable shading;
    private final Handler ui = new Handler();
    private final Runnable rotate = this::nextWallpaper;
    private ImageView back, front;
    private int wallIndex;
    private long wallSince;
    private boolean visible, loading;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        d = getResources().getDisplayMetrics().density;
        config = Config.load(this);
        wallIndex = getPreferences(MODE_PRIVATE).getInt("wall", 0) % config.wallpapers.size();

        Typeface sans = Typeface.createFromAsset(getAssets(), "sans.ttf");
        symbols = Typeface.createFromAsset(getAssets(), "symbols.ttf");
        FrameLayout root = new FrameLayout(this);
        root.setClipChildren(false);

        back = picture();
        front = picture();
        root.addView(back, new FrameLayout.LayoutParams(-1, -1));
        root.addView(front, new FrameLayout.LayoutParams(-1, -1));
        front.setVisibility(View.GONE);
        back.setImageBitmap(wallpaper(wallIndex));
        wallSince = SystemClock.elapsedRealtime();

        View shade = new View(this);
        shading = new GradientDrawable();
        shading.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        shade.setBackground(shading);
        root.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        clock = text(sans, "h:mm", 176, 650, 0);
        clock.setLetterSpacing(-0.02f);
        date = text(sans, "EEEE, d MMMM", 26, 550, 0);
        head.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        head.addView(date, new LinearLayout.LayoutParams(-2, -2));
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        hp.bottomMargin = px(56);
        root.addView(head, hp);

        label = new Label(this, sans);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, px(30), Gravity.BOTTOM);
        lp.bottomMargin = px(3);
        root.addView(label, lp);

        dock = new LinearLayout(this);
        dock.setBackground(glass);
        dock.setPadding(px(20), px(8), px(20), px(8));
        dock.setClipChildren(false);
        dock.setClipToPadding(false);
        FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        dp.bottomMargin = px(34);
        root.addView(dock, dp);
        applyColors(wallIndex);
        setContentView(root);
    }

    private TextClock text(Typeface font, String format, int sp, int weight, int color) {
        TextClock t = new TextClock(this);
        t.setFormat12Hour(format);
        t.setFormat24Hour(format.equals("h:mm") ? "HH:mm" : format);
        t.setTypeface(font);
        t.setFontVariationSettings("'wght' " + weight);
        t.setFontFeatureSettings("tnum");
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setShadowLayer(px(8), 0, px(2), 0x80000000);
        return t;
    }

    @Override protected void onResume() {
        super.onResume();
        buildDock();   // no-op unless an app was installed or removed
        visible = true;
        ui.removeCallbacks(rotate);
        ui.postDelayed(rotate, Math.max(1000, wallSince + config.rotateMs - SystemClock.elapsedRealtime()));
    }

    /** No wallpaper work while another app is in front. */
    @Override protected void onPause() {
        super.onPause();
        visible = false;
        ui.removeCallbacks(rotate);
    }

    /** Re-tints the clock, dock, label and the two built-in tiles to match a wallpaper. */
    private void applyColors(int index) {
        colors = config.wallpapers.get(index).colors;
        light = config.wallpapers.get(index).light;
        // dark scenes are dimmed, bright ones washed with white, so the clock stays readable
        shading.setColors(light ? new int[]{0x1AFFFFFF, 0x24FFFFFF, 0x00FFFFFF}
                                : new int[]{0x33000000, 0x40000000, 0x99000000});
        for (TextClock t : new TextClock[]{clock, date})
            t.setShadowLayer(px(light ? 14 : 8), 0, light ? 0 : px(2), light ? 0xE6FFFFFF : 0x80000000);
        clock.setTextColor(colors[PRIMARY_FIXED]);
        date.setTextColor(colors[ON_SURFACE]);
        // medium glass in the photo's own colour: its dark surface, or on bright photos its mid-tone primary
        glass.set(blurred(index), ((light ? colors[PRIMARY] : colors[SURFACE]) & 0x00FFFFFF) | (light ? 0x80000000 : 0x8C000000));
        label.invalidate();
        for (int n = 0; n < dock.getChildCount(); n++) dock.getChildAt(n).invalidate();
    }

    /** A tiny, heavily blurred copy of a wallpaper (240x135, software), for the frosted dock. */
    private Bitmap blurred(int index) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 8;
        try (InputStream in = getAssets().open("wallpapers/" + config.wallpapers.get(index).file)) {
            Bitmap small = BitmapFactory.decodeStream(in, null, o);
            Bitmap tiny = Bitmap.createScaledBitmap(small, 48, 27, true);
            Bitmap soft = Bitmap.createScaledBitmap(tiny, 240, 135, true);
            small.recycle();
            tiny.recycle();
            return soft;
        } catch (Exception e) {
            Log.w(TAG, "no blur for wallpaper " + index, e);
            return null;
        }
    }

    /** Frosted pill: the part of the blurred wallpaper behind the dock, a colour tint and a thin edge.
     *  Drawn once per wallpaper; no live blur. */
    private class Glass extends Drawable {
        private final Paint frost = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private BitmapShader shader;
        private int bitmapWidth, tint;

        void set(Bitmap blur, int color) {
            shader = blur == null ? null : new BitmapShader(blur, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            bitmapWidth = blur == null ? 1 : blur.getWidth();
            tint = color;
            invalidateSelf();
        }

        @Override public void draw(Canvas c) {
            RectF r = new RectF(getBounds());
            float radius = r.height() / 2;
            if (shader != null) {        // line the blur up with the full-screen wallpaper behind
                Matrix m = new Matrix();
                float k = getResources().getDisplayMetrics().widthPixels / (float) bitmapWidth;
                m.setScale(k, k);
                m.postTranslate(-dock.getLeft(), -dock.getTop());
                shader.setLocalMatrix(m);
                frost.setShader(shader);
                c.drawRoundRect(r, radius, radius, frost);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(tint);
            c.drawRoundRect(r, radius, radius, paint);
            float w = Math.max(1, px(1));
            r.inset(w / 2, w / 2);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(w);
            paint.setColor(0x4DFFFFFF);
            c.drawRoundRect(r, radius, radius, paint);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter filter) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private ImageView picture() {
        ImageView v = new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        return v;
    }

    /** Decodes off the UI thread, then cross-fades. Only the picture on screen stays referenced. */
    private void nextWallpaper() {
        if (loading || config.wallpapers.size() < 2) return;
        loading = true;
        final int next = (wallIndex + 1) % config.wallpapers.size();
        new Thread(() -> {
            final Bitmap b = wallpaper(next);
            ui.post(() -> {
                loading = false;
                if (!visible || isDestroyed()) return;
                wallSince = SystemClock.elapsedRealtime();
                ui.postDelayed(rotate, config.rotateMs);
                if (b == null) { wallIndex = next; return; }
                applyColors(next);
                front.setImageBitmap(b);
                front.setAlpha(0f);
                front.setVisibility(View.VISIBLE);
                front.animate().alpha(1f).setDuration(700).withEndAction(() -> {
                    back.setImageBitmap(b);
                    front.setVisibility(View.GONE);
                    front.setImageDrawable(null);
                }).start();
                wallIndex = next;
                getPreferences(MODE_PRIVATE).edit().putInt("wall", next).apply();
            });
        }).start();
    }

    /** Home pressed while already home: back to the first tile. */
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        int wanted = i.getIntExtra("wall", 0);
        if (wanted >= 1 && wanted <= config.wallpapers.size()) {
            wallIndex = wanted - 1;
            wallSince = SystemClock.elapsedRealtime();
            back.setImageBitmap(wallpaper(wallIndex));
            applyColors(wallIndex);
            return;
        }
        if (hasWindowFocus() && dock.getChildCount() > 0) dock.getChildAt(0).requestFocus();
    }

    private Intent launchIntent(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        return i != null ? i : pm.getLaunchIntentForPackage(pkg);
    }

    private void buildDock() {
        List<String[]> found = new ArrayList<>();
        StringBuilder sig = new StringBuilder();
        for (String[] a : config.dock) {
            if (a[0].startsWith("@") || launchIntent(a[0]) != null) {
                found.add(a);
                sig.append(a[0]).append(' ');
            }
        }
        if (sig.toString().equals(shown)) return;
        shown = sig.toString();
        dock.removeAllViews();
        for (final String[] a : found) {
            String glyph = a[0].equals(TV) ? GLYPH_TV : a[0].equals(SETTINGS) ? GLYPH_SETTINGS : null;
            Tile t = new Tile(this, glyph == null ? icon(a[0]) : null, glyph, a[1]);
            t.setId(View.generateViewId());
            t.setOnClickListener(v -> open(a[0]));
            dock.addView(t, new LinearLayout.LayoutParams(px(78), px(78)));
        }
        // Left/right stop at the ends instead of wandering off.
        View first = dock.getChildAt(0), last = dock.getChildAt(dock.getChildCount() - 1);
        first.setNextFocusLeftId(first.getId());
        last.setNextFocusRightId(last.getId());
        first.requestFocus();
    }

    private void open(String id) {
        try {
            Intent i;
            if (id.equals(SETTINGS)) i = new Intent(Settings.ACTION_SETTINGS);
            else if (id.equals(TV)) {
                String input = boxInput();
                i = input != null
                    ? new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(input))
                    : launchIntent("com.android.tv");
            } else i = launchIntent(id);
            if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            Log.w(TAG, "could not open " + id, e);
        }
    }

    /** The connected HDMI input (remembered), else the one last seen connected. */
    private String boxInput() {
        TvInputManager tv = (TvInputManager) getSystemService(Context.TV_INPUT_SERVICE);
        String last = getPreferences(MODE_PRIVATE).getString("input", null), connected = null;
        for (TvInputInfo i : tv.getTvInputList()) {
            if (i.getType() != TvInputInfo.TYPE_HDMI || i.getParentId() != null) continue;
            if (tv.getInputState(i.getId()) == TvInputManager.INPUT_STATE_CONNECTED
                    && (connected == null || i.getId().equals(last))) connected = i.getId();
        }
        if (connected == null) return last;
        getPreferences(MODE_PRIVATE).edit().putString("input", connected).apply();
        return connected;
    }

    /** One rounded-square bitmap per app, drawn once. */
    private Bitmap icon(String id) {
        int s = px(56);
        Bitmap raw = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(raw);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        {
            try {
                Drawable art = getPackageManager().getApplicationIcon(id);
                if (art instanceof AdaptiveIconDrawable) {
                    AdaptiveIconDrawable a = (AdaptiveIconDrawable) art;
                    int o = s / 4;         // layers are 108 units wide, 72 of them visible
                    for (Drawable layer : new Drawable[]{a.getBackground(), a.getForeground()}) {
                        if (layer == null) continue;
                        layer.setBounds(-o, -o, s + o, s + o);
                        layer.draw(c);
                    }
                } else {
                    art.setBounds(0, 0, s, s);
                    art.draw(c);
                    int edge = s / 16, mid = s / 2;
                    boolean square = Color.alpha(raw.getPixel(edge, edge)) == 255
                            && Color.alpha(raw.getPixel(s - 1 - edge, s - 1 - edge)) == 255
                            && Color.alpha(raw.getPixel(mid, edge)) == 255;
                    if (!square) {         // shaped icon: sit it on a dark tile
                        raw.eraseColor(0xFF1D1D1D);
                        int in = s / 12;
                        art.setBounds(in, in, s - in, s - in);
                        art.draw(c);
                    }
                }
            } catch (PackageManager.NameNotFoundException e) {
                Log.w(TAG, "no icon for " + id);
            }
        }
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(out).drawRoundRect(0, 0, s, s, s * CORNER, s * CORNER, fill);
        raw.recycle();
        Bitmap gpu = out.copy(Bitmap.Config.HARDWARE, false);
        if (gpu == null) return out;
        out.recycle();
        return gpu;
    }

    /** Hardware bitmaps live in GPU memory only. */
    private Bitmap wallpaper(int index) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPreferredConfig = Bitmap.Config.HARDWARE;
        try (InputStream in = getAssets().open("wallpapers/" + config.wallpapers.get(index).file)) {
            return BitmapFactory.decodeStream(in, null, o);
        } catch (Exception e) {
            Log.w(TAG, "no wallpaper " + index, e);
            return null;
        }
    }

    private int px(float dp) { return Math.round(dp * d); }

    /** A home screen has nowhere to go back to. */
    @Override public void onBackPressed() { }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_MENU) { open(SETTINGS); return true; }
        return super.onKeyDown(code, e);
    }

    /** One view per app: icon plus focus ring. The zoom runs on the render thread. */
    private class Tile extends View {
        private final Bitmap art;          // null for the built-in tiles, which draw a glyph
        private final String glyph;
        private final String name;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        Tile(Context c, Bitmap art, String glyph, String name) {
            super(c);
            this.art = art;
            this.glyph = glyph;
            this.name = name;
            setFocusable(true);
            setClickable(true);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription(name);
        }

        @Override protected void onDraw(Canvas c) {
            int s = px(56);
            float x = (getWidth() - s) / 2f, y = (getHeight() - s) / 2f, r = s * CORNER;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF000000);
            if (art != null) c.drawBitmap(art, x, y, paint);
            else {
                paint.setColor(colors[CONTAINER]);
                c.drawRoundRect(x, y, x + s, y + s, r, r, paint);
                paint.setColor(colors[ON_CONTAINER]);
                paint.setTypeface(symbols);
                paint.setTextSize(s * .56f);
                paint.setTextAlign(Paint.Align.CENTER);
                Paint.FontMetrics m = paint.getFontMetrics();
                c.drawText(glyph, getWidth() / 2f, getHeight() / 2f - (m.ascent + m.descent) / 2, paint);
            }
            if (!isFocused()) return;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(px(3));
            paint.setColor(light ? Color.WHITE : colors[PRIMARY]);
            float g = px(4);
            c.drawRoundRect(x - g, y - g, x + s + g, y + s + g, r + g, r + g, paint);
        }

        @Override protected void onFocusChanged(boolean on, int direction, Rect previous) {
            super.onFocusChanged(on, direction, previous);
            invalidate();
            animate().scaleX(on ? 1.18f : 1f).scaleY(on ? 1.18f : 1f).translationY(on ? -px(5) : 0)
                    .setDuration(180).setInterpolator(new PathInterpolator(.2f, 0, 0, 1)).start();
            if (on) label.show(this);
        }
    }

    /** The focused app's name, centred under its tile; drawing it never triggers a layout. */
    private class Label extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Tile tile;

        Label(Context c, Typeface font) {
            super(c);
            paint.setTypeface(font);
            paint.setFontVariationSettings("'wght' 600");
            paint.setTextSize(px(13));
            paint.setTextAlign(Paint.Align.CENTER);
        }

        void show(Tile t) { tile = t; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            if (tile == null) return;   // positions are read at draw time, after layout
            float x = dock.getLeft() + tile.getLeft() + tile.getWidth() / 2f;
            float half = paint.measureText(tile.name) / 2 + px(14), h = getHeight() - px(4);
            paint.setColor(colors[PRIMARY]);       // Material chip
            c.drawRoundRect(x - half, px(2), x + half, px(2) + h, h / 2, h / 2, paint);
            paint.setColor(colors[SURFACE]);
            Paint.FontMetrics m = paint.getFontMetrics();
            c.drawText(tile.name, x, px(2) + h / 2 - (m.ascent + m.descent) / 2, paint);
        }
    }
}
