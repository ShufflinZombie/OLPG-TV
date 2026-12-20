package com.homestead.launcher;

import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import java.util.concurrent.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.net.*;
import java.io.*;
import java.util.*;

final class SportsRow extends HorizontalScrollView {
    private static final ExecutorService LOGO_POOL = Executors.newFixedThreadPool(3);
    private static final LruCache<String, Bitmap> LOGOS = new LruCache<String, Bitmap>(3072) {
        @Override protected int sizeOf(String key, Bitmap image) {
            return 1 + image.getByteCount() / 1024;
        }
    };

    private static Bitmap logo(String url) throws IOException {
        Bitmap cached = LOGOS.get(url);
        if (cached != null) return cached;
        URL source = new URL(url);
        if (!"https".equals(source.getProtocol()) || !"a.espncdn.com".equals(source.getHost())
                || source.getUserInfo() != null || source.getPort() != -1) return null;
        HttpURLConnection conn = (HttpURLConnection)source.openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(4000);
        conn.setReadTimeout(5000);
        try (InputStream in = conn.getInputStream()) {
            if (conn.getResponseCode() != 200) return null;
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                if (data.size() + n > 800000) return null;
                data.write(buf, 0, n);
            }
            byte[] bytes = data.toByteArray();
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
            if (opts.outWidth <= 0 || opts.outHeight <= 0 || Math.max(opts.outWidth, opts.outHeight) > 2048) return null;
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = 1;
            while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 160) opts.inSampleSize *= 2;
            Bitmap image = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
            if (image != null) LOGOS.put(url, image);
            return image;
        } finally { conn.disconnect(); }
    }

    private ImageView mark(String url, int size) {
        return mark(url, size, null);
    }

    private ImageView mark(String url, int size, TextView fallback) {
        ImageView icon = new ImageView(getContext());
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        Bitmap cached = LOGOS.get(url);
        if (cached != null) {
            icon.setImageBitmap(cached);
            if (fallback != null) fallback.setVisibility(GONE);
        }
        else if (!url.isEmpty()) LOGO_POOL.execute(() -> {
            try {
                Bitmap image = logo(url);
                if (image != null) post(() -> {
                    icon.setImageBitmap(image);
                    if (fallback != null) fallback.setVisibility(GONE);
                });
            } catch (IOException ignored) { /* The text remains available offline. */ }
        });
        return icon;
    }

    private View teamMark(SportsFeed game, int index) {
        if (!game.hasScores()) return mark(game.logos[index], 38);
        FrameLayout slot = new FrameLayout(getContext());
        slot.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView fallback = line(game.labels[index], 14, 0xffe1dce9, true);
        fallback.setGravity(Gravity.CENTER);
        slot.addView(fallback, new FrameLayout.LayoutParams(-1, -1));
        slot.addView(mark(game.logos[index], 42, fallback), new FrameLayout.LayoutParams(-1, -1));
        return slot;
    }

    private final LinearLayout cards;
    private final float density;
    private boolean loading;
    private final List<Runnable> timers = new ArrayList<>();
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            for (Runnable update : timers) update.run();
            postDelayed(this, 15000);
        }
    };

    private boolean showOdds() {
        return getContext().getSharedPreferences("sports", 0).getBoolean("odds", true);
    }

    private void toggleOdds() {
        boolean enabled = !showOdds();
        getContext().getSharedPreferences("sports", 0).edit().putBoolean("odds", enabled).apply();
        for (Runnable update : timers) update.run();
        Toast.makeText(getContext(), enabled ? "Pregame odds on" : "Pregame odds off", Toast.LENGTH_SHORT).show();
    }

    private final Runnable refresh = this::load;

    SportsRow(Context ctx) {
        super(ctx);
        density = getResources().getDisplayMetrics().density;
        setFocusable(false);
        setHorizontalScrollBarEnabled(false);
        cards = new LinearLayout(ctx);
        addView(cards);
        card(null, "SPORTS", "Loading games…", "", null, false);
    }

    private int dp(int value) { return Math.round(value * density); }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        removeCallbacks(refresh);
        removeCallbacks(tick);
        if (visibility == VISIBLE) post(tick);
        if (visibility == VISIBLE && !loading) post(refresh);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(refresh);
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    private static String fetch(String league) throws IOException {
        String query = league.endsWith("mens-college-basketball") ? "?groups=50&limit=500" : "";
        return fetchPath(league + "/scoreboard" + query);
    }

    static String fetchPath(String path) throws IOException {
        URL url = new URL("https://site.api.espn.com/apis/site/v2/sports/" + path);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(3500);
        connection.setReadTimeout(5000);
        try (Reader reader = new InputStreamReader(connection.getInputStream(), "UTF-8")) {
            StringBuilder data = new StringBuilder();
            char[] buffer = new char[8192];
            int n;
            while ((n = reader.read(buffer)) != -1) {
                if (data.length() + n > 6000000) throw new IOException("Scoreboard too large");
                data.append(buffer, 0, n);
            }
            return data.toString();
        } finally {
            connection.disconnect();
        }
    }

    private void load() {
        if (loading || !isAttachedToWindow() || getWindowVisibility() != VISIBLE) return;
        SportsFeed.Options options = SportsSettings.read(getContext());
        loading = true;
        new Thread(() -> {
            List<SportsFeed> results = new ArrayList<>();
            int failures = 0;
            for (String league : SportsFeed.LEAGUES) {
                if (options.mode(league) == 0) continue;
                try {
                    SportsFeed.parse(league, fetch(league), results, options);
                } catch (IOException | org.json.JSONException ex) {
                    failures++;
                }
            }
            SportsFeed.prioritize(results, System.currentTimeMillis());
            boolean incomplete = failures > 0;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                loading = false;
                if (!isAttachedToWindow() || getWindowVisibility() != VISIBLE) return;
                render(results, incomplete, options);
                postDelayed(refresh, 120000);
            });
        }, "SportsScores").start();
    }

    boolean focusCard() {
        for (int i = 0; i < cards.getChildCount(); i++) {
            View card = cards.getChildAt(i);
            if (card.getRight() > getScrollX() + dp(12) && card.requestFocus()) return true;
        }
        return false;
    }

    private void render(List<SportsFeed> results, boolean incomplete, SportsFeed.Options options) {
        View old = cards.getFocusedChild();
        int selected = cards.indexOfChild(old);
        int scroll = getScrollX();
        timers.clear();
        cards.removeAllViews();
        scrollTo(0, 0);
        for (SportsFeed game : results.subList(0, Math.min(24, results.size()))) {
            String[] service = game.service();
            boolean live = "in".equals(game.state);
            String when = game.close ? "● CLOSE" : live ? "●  LIVE" : "post".equals(game.state) ? "FINAL" : day(game.start);
            String info = "pre".equals(game.state)
                    ? new java.text.SimpleDateFormat("h:mm a", Locale.US).format(new Date(game.start))
                    : game.detail;
            if (!game.network.isEmpty()) info += "   ·   " + game.channel();
            card(game, game.sport, game.title, info, service, live, when);
        }
        int slot = SportsFeed.redZoneIndex(results, System.currentTimeMillis());
        if (slot >= 0 && slot <= cards.getChildCount()) {
            card(null, "NFL", "RedZone", "Open NFL app  ›", SportsFeed.REDZONE, true, "●  LIVE");
            View redZone = cards.getChildAt(cards.getChildCount() - 1);
            cards.removeView(redZone);
            cards.addView(redZone, slot);
        }
        if (incomplete || results.isEmpty())
            card(null, "SPORTS", incomplete ? "Scores unavailable" : "No matching games", "Checking again soon", null, false);
        for (String[] service : SportsFeed.SERVICES)
            if (options.services.contains(service[0])) card(null, "STREAMING", service[0], "Open app  ›", service, false);
        card(null, "PREFERENCES", "Pregame odds", "Press OK to toggle", null, false);
        View setting = cards.getChildAt(cards.getChildCount() - 1);
        setting.setFocusable(true);
        setting.setOnClickListener(v -> toggleOdds());
        if (old != null) {
            View target = cards.findViewWithTag(old.getTag());
            if (target == null) target = cards.getChildAt(Math.max(0, Math.min(selected, cards.getChildCount()-1)));
            target.requestFocus();
            scrollTo(scroll, 0);
        }
    }

    private String day(long time) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.add(Calendar.DATE, 1);
        if (time < cal.getTimeInMillis()) return "TODAY";
        cal.add(Calendar.DATE, 1);
        if (time < cal.getTimeInMillis()) return "TOMORROW";
        return new java.text.SimpleDateFormat("EEE, MMM d", Locale.US).format(new Date(time)).toUpperCase(Locale.US);
    }

    private TextView line(String text, int size, int color, boolean bold) {
        TextView t = new TextView(getContext());
        t.setText(text);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private int shade(int color, int base) {
        if (color == 0) return base;
        return android.graphics.Color.rgb(14 + android.graphics.Color.red(color) * 36 / 100,
                13 + android.graphics.Color.green(color) * 36 / 100,
                28 + android.graphics.Color.blue(color) * 36 / 100);
    }

    private void paint(View v, boolean focused, int tint, SportsFeed game) {
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            game == null ? new int[]{focused ? 0xff544267 : tint, 0xf2151226} :
                new int[]{shade(game.colors[0], tint), 0xf5191729, shade(game.colors[1], tint)});
        bg.setCornerRadius(dp(15));
        bg.setStroke(dp(focused ? 3 : 1), focused ? 0xffffedd2 : 0x38ffffff);
        v.setBackground(bg);
    }

    private final Map<String,Boolean> available = new HashMap<>();
    private boolean installed(String pkg) {
        if (!available.containsKey(pkg)) {
            android.content.pm.PackageManager pm = getContext().getPackageManager();
            available.put(pkg, pm.getLeanbackLaunchIntentForPackage(pkg) != null ||
                    pm.getLaunchIntentForPackage(pkg) != null);
        }
        return available.get(pkg);
    }

    private void card(SportsFeed game, String sport, String title, String info, String[] service, boolean live, String... when) {
        LinearLayout v = new LinearLayout(getContext());
        v.setTag(game == null ? title : game.id);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(12), 0, dp(12), 0);
        int tint = sport.equals("NHL") ? 0xee204763 : sport.equals("NBA") ? 0xee763951 :
                sport.equals("NFL") ? 0xee284d49 : 0xee43365b;
        boolean red = service == SportsFeed.REDZONE;
        LinearLayout meta = new LinearLayout(getContext());
        meta.setGravity(Gravity.CENTER_VERTICAL);
        String league = red ? "https://a.espncdn.com/i/teamlogos/leagues/500/nfl.png" :
                game == null ? "" : game.leagueLogo;
        if (!league.isEmpty()) meta.addView(mark(league, 22));
        TextView badge = line(sport, 13, 0xffffd69f, true);
        badge.setPadding(dp(5), 0, 0, 0);
        badge.setLetterSpacing(0.09f);
        meta.addView(badge, new LinearLayout.LayoutParams(0, -2, 1));
        String status = when.length == 0 ? "" : when[0];
        TextView flag = line(status, 12, game != null && game.close ? 0xffffbd69 : live ? 0xff78ffd2 : 0xffe5dfea, true);
        meta.addView(flag);
        v.addView(meta);
        LinearLayout matchup = new LinearLayout(getContext());
        matchup.setGravity(Gravity.CENTER);
        if (game != null && !game.labels[0].isEmpty() && !game.labels[1].isEmpty()) {
            for (int i = 0; i < 2; i++) {
                if (i == 0) matchup.addView(teamMark(game, 0));
                int size = game.hasScores() ? 26 : 20;
                TextView team = line(game.hasScores() ? game.scores[i] : game.labels[i], size, 0xffffffff, true);
                if (android.os.Build.VERSION.SDK_INT >= 26) team.setAutoSizeTextTypeUniformWithConfiguration(11, size, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
                team.setGravity(Gravity.CENTER);
                matchup.addView(team, new LinearLayout.LayoutParams(0, dp(38), 1));
                if (i == 0) matchup.addView(line(game.hasScores() ? "–" : "@", 14, 0xffd6cfe1, false));
                else matchup.addView(teamMark(game, 1));
            }
        } else {
            TextView heading = line(title, red ? 26 : 20, 0xffffffff, true);
            if (red) heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD_ITALIC);
            matchup.addView(heading);
        }
        boolean pre = game != null && "pre".equals(game.state);
        v.addView(matchup, new LinearLayout.LayoutParams(-1, 0, 1));
        if (pre) {
            TextView odds = line(game.odds, 13, 0xffffdba8, true);
            odds.setGravity(Gravity.CENTER);
            v.addView(odds);
            Runnable update = () -> {
                long now = System.currentTimeMillis();
                String countdown = game.countdown(now);
                flag.setText(countdown.isEmpty() ? status : countdown);
                odds.setVisibility(!game.odds.isEmpty() && now < game.start && showOdds() ? VISIBLE : GONE);
            };
            timers.add(update);
            update.run();
        }
        if (game != null) v.setOnLongClickListener(view -> { toggleOdds(); return true; });
        LinearLayout footer = new LinearLayout(getContext());
        footer.setGravity(Gravity.CENTER_VERTICAL);
        if (game != null && service != null && installed(service[1])) {
            footer.addView(line("▶  ", 13, 0xff79ffc4, true));
        }
        footer.addView(line(info, 14, 0xffe1dce9, false), new LinearLayout.LayoutParams(0, -2, 1));
        v.addView(footer);
        v.setPadding(dp(12), dp(6), dp(12), dp(6));
        final int color = red ? 0xffbe1639 : tint;
        paint(v, false, color, game);
        v.setContentDescription(title + ", " + info);
        v.setFocusable(service != null || when.length > 0);
        v.setOnFocusChangeListener((view, focused) -> paint(view, focused, color, game));
        if (service != null) {
            v.setContentDescription(title + ", " + info + ", open " + service[0]);
        }
        if (service != null) v.setOnClickListener(view -> {
            Context ctx = getContext();
            android.content.pm.PackageManager pm = ctx.getPackageManager();
            Intent intent = pm.getLeanbackLaunchIntentForPackage(service[1]);
            if (intent == null) intent = pm.getLaunchIntentForPackage(service[1]);
            try {
                if (intent == null) throw new ActivityNotFoundException();
                ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (ActivityNotFoundException | SecurityException ex) {
                Toast.makeText(ctx, "Cannot open " + service[0], Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((getResources().getDisplayMetrics().widthPixels - dp(100)) / 4, dp(112));
        lp.setMargins(0, dp(6), dp(10), dp(6));
        cards.addView(v, lp);
    }
}
