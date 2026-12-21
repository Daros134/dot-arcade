package io.github.daros134.dotarcade;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.nothing.ketchum.Common;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String SOURCE = "https://github.com/Daros134/dot-arcade";
    private static final int GAMES = 0, TOYS = 1, SETTINGS = 2, COLUMNS = 3;
    private static final int BG = Color.rgb(20, 20, 20), TILE = Color.rgb(40, 40, 42), DIM = Color.rgb(165, 165, 165);

    private static final class Tile { LinearLayout box; MatrixView view; TextView text; }

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Map<String, Tile> tiles = new LinkedHashMap<>();
    private final TextView[] tabs = new TextView[3];
    private final View[] pages = new View[3];
    private final SharedPreferences.OnSharedPreferenceChangeListener onPrefs = (p, key) -> refresh();
    private SharedPreferences prefs;
    private Motion motion;
    private LinearLayout panel;
    private TextView name, help;
    private Button play, alwaysOn;
    private int tab;
    private boolean supported;

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = Prefs.of(this);
        motion = new Motion(this, new Handler(Looper.getMainLooper()));
        supported = matrixLength() == Toy.N;
        Catalog.localize(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return in;
        });

        LinearLayout bar = new LinearLayout(this);
        int[] titles = {R.string.games, R.string.toys, R.string.settings};
        for (int i = 0; i < titles.length; i++) {
            int n = i;
            TextView t = tabs[i] = new TextView(this);
            t.setText(titles[i]);
            t.setTextSize(15);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(v -> showTab(n));
            bar.addView(t, new LinearLayout.LayoutParams(0, dp(52), 1));
        }
        root.addView(bar);

        pages[GAMES] = gridPage(Games.IDS);
        pages[TOYS] = gridPage(Toy.IDS);
        pages[SETTINGS] = settingsPage();
        for (View p : pages) root.addView(p, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(panel());
        setContentView(root);

        for (String id : Toy.IDS) tiles.get(id).view.setToy(Toy.create(id), motion);
        for (String id : Games.IDS) io.execute(() -> {
            int[][] demo = Catalog.demo(this, id);
            runOnUiThread(() -> {
                if (demo != null) tiles.get(id).view.setDemo(demo); else tiles.get(id).view.setToy(Toy.create(id), motion);
            });
        });

        showTab(b == null ? GAMES : b.getInt("tab"));
        if (b == null && !prefs.getBoolean("welcomed", false)) welcome();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override protected void onResume() {
        super.onResume();
        PlayerService.onChange = this::refresh;
        prefs.registerOnSharedPreferenceChangeListener(onPrefs);         // records change while you play
        refresh();
    }

    @Override protected void onPause() {
        PlayerService.onChange = null;
        prefs.unregisterOnSharedPreferenceChangeListener(onPrefs);
        super.onPause();
    }

    @Override protected void onDestroy() { io.shutdown(); super.onDestroy(); }

    private static int matrixLength() {
        try { return Common.getDeviceMatrixLength(); } catch (RuntimeException | LinkageError e) { return 0; }
    }

    // ---- views

    private LinearLayout column() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(12), dp(12), dp(12));
        return col;
    }

    private View scroll(View content) {
        ScrollView s = new ScrollView(this);
        s.addView(content);
        return s;
    }

    private View gridPage(String[] ids) {
        LinearLayout col = column(), row = null;
        for (int i = 0; i < ids.length; i++) {
            if (i % COLUMNS == 0) col.addView(row = new LinearLayout(this), new LinearLayout.LayoutParams(-1, -2));
            tile(row, ids[i]);
        }
        return scroll(col);
    }

    private void tile(LinearLayout row, String id) {
        Tile t = new Tile();
        t.box = new LinearLayout(this);
        t.box.setOrientation(LinearLayout.VERTICAL);
        t.box.setGravity(Gravity.CENTER_HORIZONTAL);
        t.box.setPadding(dp(8), dp(8), dp(8), dp(8));
        t.box.setOnClickListener(v -> select(id));
        t.view = new MatrixView(this, 160);
        t.box.addView(t.view, new LinearLayout.LayoutParams(-2, -2));
        t.text = new TextView(this);
        t.text.setTextSize(13);
        t.text.setSingleLine();
        t.text.setEllipsize(TextUtils.TruncateAt.END);
        t.text.setPadding(0, dp(6), 0, 0);
        t.box.addView(t.text, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        row.addView(t.box, lp);
        tiles.put(id, t);
    }

    /** What is picked on the current tab, how to play it, and the buttons. */
    private View panel() {
        panel = column();
        name = text(panel, "", 18, Color.WHITE, 0);
        name.setTypeface(null, Typeface.BOLD);
        help = text(panel, "", 14, DIM, 4);
        alwaysOn = button(panel, R.string.use_always_on, v -> useAlwaysOn());
        play = button(panel, R.string.play, v -> toggle());
        if (!supported) {
            play.setEnabled(false);
            alwaysOn.setEnabled(false);
            text(panel, getString(R.string.unsupported), 14, Color.rgb(255, 180, 90), 4);
        }
        return panel;
    }

    private View settingsPage() {
        LinearLayout col = column();
        text(col, getString(R.string.brightness), 15, Color.WHITE, 4);
        SeekBar bar = new SeekBar(this);
        bar.setMin(10);
        bar.setMax(100);
        bar.setProgress(Prefs.brightness(this));
        bar.setContentDescription(getString(R.string.brightness));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {}
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { prefs.edit().putInt(Prefs.BRIGHTNESS, s.getProgress()).apply(); }
        });
        col.addView(bar, new LinearLayout.LayoutParams(-1, dp(48)));
        CheckBox buzz = new CheckBox(this);
        buzz.setText(R.string.vibration);
        buzz.setChecked(Haptics.enabled(this));
        buzz.setOnCheckedChangeListener((v, on) -> {
            prefs.edit().putBoolean("haptics", on).apply();
            if (on) new Haptics(this).play(Games.Buzz.POINT);
        });
        col.addView(buzz, new LinearLayout.LayoutParams(-1, dp(48)));
        button(col, R.string.how_to_play, v -> welcome());
        button(col, R.string.open_always_on, v -> openToysManager());
        button(col, R.string.source, v -> open(new Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE)), SOURCE));
        text(col, getString(R.string.about, version()), 13, DIM, 16);
        return scroll(col);
    }

    private String version() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException e) { return ""; }
    }

    private TextView text(LinearLayout parent, String s, int size, int color, int top) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        t.setPadding(dp(6), dp(top), dp(6), 0);
        parent.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    private Button button(LinearLayout parent, int label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        parent.addView(b, lp);
        return b;
    }

    // ---- actions

    private void showTab(int n) {
        tab = n;
        for (int i = 0; i < pages.length; i++) {
            boolean on = i == n;
            pages[i].setVisibility(on ? View.VISIBLE : View.GONE);
            tabs[i].setSelected(on);
            tabs[i].setTextColor(on ? Color.WHITE : DIM);
            tabs[i].setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(on ? TILE : BG);
            bg.setCornerRadius(dp(12));
            tabs[i].setBackground(bg);
        }
        refresh();
    }

    private String picked() { return tab == TOYS ? Prefs.toy(this) : Prefs.game(this); }

    private void select(String id) {
        SharedPreferences.Editor e = prefs.edit().putString(tab == TOYS ? Prefs.TOY : Prefs.GAME, id);
        if (PlayerService.running && !id.equals(Prefs.playing(this))) {
            e.putString(Prefs.PLAYING, id).apply();
            startForegroundService(new Intent(this, PlayerService.class));
        } else e.apply();
        refresh();
    }

    private void toggle() {
        Intent i = new Intent(this, PlayerService.class);
        if (PlayerService.running) { stopService(i); return; }
        prefs.edit().putString(Prefs.PLAYING, picked()).apply();
        startForegroundService(i);
    }

    private void useAlwaysOn() {
        String id = Prefs.toy(this);
        prefs.edit().putString(Prefs.AOD, id).apply();
        if (AlwaysOnToyService.bound) {
            Toast.makeText(this, getString(R.string.always_on_changed, Catalog.name(this, id)), Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle(R.string.always_on_title)
                .setMessage(getString(R.string.always_on_steps, Catalog.name(this, id)))
                .setPositiveButton(R.string.open_settings, (d, w) -> openToysManager())
                .setNegativeButton(R.string.later, null).show();
    }

    private void openToysManager() {
        open(new Intent().setComponent(new ComponentName("com.nothing.thirdparty",
                "com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity")), getString(R.string.always_on_path));
    }

    /** Opens a screen outside the app; if that fails, shows where to find it. */
    private void open(Intent i, String fallback) {
        try { startActivity(i); } catch (RuntimeException e) { Toast.makeText(this, fallback, Toast.LENGTH_LONG).show(); }
    }

    private void welcome() {
        new AlertDialog.Builder(this).setTitle(R.string.how_to_play).setMessage(R.string.how_to_play_text)
                .setPositiveButton(R.string.got_it, null)
                .setOnDismissListener(d -> {
                    prefs.edit().putBoolean("welcomed", true).apply();
                    // needed only for the Stop button in the notification
                    if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 0);
                }).show();
    }

    private void refresh() {
        String id = picked(), playing = Prefs.playing(this), aod = Prefs.aod(this);
        boolean running = PlayerService.running;
        panel.setVisibility(tab == SETTINGS ? View.GONE : View.VISIBLE);
        int best = Prefs.best(this, id);
        name.setText(best > 0 ? getString(R.string.name_best, Catalog.name(this, id), best) : Catalog.name(this, id));
        help.setText(Catalog.help(this, id));
        play.setText(running ? getString(R.string.stop_playing, Catalog.name(this, playing)) : getString(R.string.play));
        alwaysOn.setVisibility(tab == TOYS ? View.VISIBLE : View.GONE);
        alwaysOn.setText(id.equals(aod) ? R.string.is_always_on : R.string.use_always_on);
        for (Map.Entry<String, Tile> e : tiles.entrySet()) {
            boolean on = e.getKey().equals(id);
            Tile t = e.getValue();
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(TILE);
            bg.setCornerRadius(dp(16));
            bg.setStroke(dp(2), on ? Color.WHITE : TILE);
            t.box.setBackground(bg);
            t.box.setSelected(on);
            t.text.setTextColor(on ? Color.WHITE : DIM);
            int score = Prefs.best(this, e.getKey());
            String label = Catalog.name(this, e.getKey());
            t.text.setText(score > 0 ? label + " · " + score : label);
            t.box.setContentDescription(score > 0 ? getString(R.string.name_best, label, score) : label);
        }
    }
}
