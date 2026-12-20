package com.homestead.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import java.util.*;
import org.json.*;

final class SportsSettings {
    private static final String[] NAMES = {"NFL", "College football", "Men’s college basketball", "NBA", "NHL", "MLB"};
    private static final String[] MODES = {"Off", "Favorites & finals", "All games"};
    private final Context context;
    private final SettingsPanel.Host host;
    private final SharedPreferences prefs;
    private final SportsFeed.Options options;
    private boolean changed;

    static SportsFeed.Options read(Context c) {
        SharedPreferences p = c.getSharedPreferences("sports", 0);
        SportsFeed.Options o = new SportsFeed.Options();
        String order = p.getString("favorites", "");
        if (!order.isEmpty()) Collections.addAll(o.teams, order.split(","));
        for (String l : SportsFeed.LEAGUES) o.leagues.put(l, p.getInt(l, o.mode(l)));
        for (String[] s : SportsFeed.SERVICES)
            if (p.getBoolean("service:" + s[0], false)) o.services.add(s[0]);
        o.days = p.getInt("days", 7);
        o.redZone = p.getBoolean("redzone", false);
        o.finals = p.getBoolean("finals", true);
        o.closeGames = p.getBoolean("close", true);
        return o;
    }

    SportsSettings(Context c, SettingsPanel.Host h) {
        context = c;
        host = h;
        prefs = c.getSharedPreferences("sports", 0);
        options = read(c);
    }

    private Panel page(String title, String hint) {
        return new Panel(context, title, hint, Panel.SHEET);
    }

    private void toggle(Panel p, String name, String key, boolean initial) {
        Panel.Row r = p.addRow(name, prefs.getBoolean(key, initial) ? "On" : "Off", null).asSwitch();
        r.cell.setOnClickListener(v -> {
            boolean on = !prefs.getBoolean(key, initial);
            prefs.edit().putBoolean(key, on).apply();
            r.setValue(on ? "On" : "Off");
            changed = true;
        });
    }

    View build() {
        Panel p = page("Sports", "Saved on this TV");
        p.addRow("Favorite teams", "Choose teams", () -> host.showPanel(leagues(true))).opens();
        p.addRow("Favorite order", "Move or remove", () -> host.showPanel(order())).opens();
        p.addRow("Leagues", "Choose games", () -> host.showPanel(leagues(false))).opens();
        p.addRow("Streaming services", "Subscriptions", () -> host.showPanel(services())).opens();
        p.addHeader("Game priorities");
        toggle(p, "Highlight close games", "close", true);
        toggle(p, "Include major finals in favorites", "finals", true);
        toggle(p, "NFL RedZone on live Sundays", "redzone", false);
        p.addNote("Estimated from live regular-season games. Appears after favorite NFL teams.");
        toggle(p, "Pregame odds", "odds", true);
        Panel.Row window = p.addRow("Look ahead", days(), null);
        window.cell.setOnClickListener(v -> {
            options.days = options.days == 1 ? 3 : options.days == 3 ? 7 : 1;
            prefs.edit().putInt("days", options.days).apply();
            window.setValue(days());
            changed = true;
        });
        p.addNote("The available schedule varies by league and date.");
        p.root.setTag((HomeGrid.BackHandler) () -> {
            if (changed) host.rebuildGrid();
            return false;
        });
        return p.root;
    }

    private String days() { return options.days + (options.days == 1 ? " day" : " days"); }

    private View services() {
        Panel p = page("Streaming services", "A match does not guarantee access");
        for (String[] service : SportsFeed.SERVICES)
            toggle(p, service[0], "service:" + service[0], false);
        return p.root;
    }

    private View leagues(boolean choose) {
        Panel p = page(choose ? "Favorite teams" : "Leagues", choose ? "Select a league" : "Press OK to change coverage");
        for (int i = 0; i < NAMES.length; i++) {
            String league = SportsFeed.LEAGUES[i], name = NAMES[i];
            if (choose) {
                p.addRow(name, "Teams", () -> host.showPanel(directory(league, name))).opens();
            } else {
                Panel.Row row = p.addRow(name, MODES[options.mode(league)], null);
                row.cell.setOnClickListener(v -> {
                    int mode = (options.mode(league) + 1) % MODES.length;
                    options.leagues.put(league, mode);
                    prefs.edit().putInt(league, mode).apply();
                    row.setValue(MODES[mode]);
                    changed = true;
                });
            }
        }
        return p.root;
    }

    private void save() {
        prefs.edit().putString("favorites", android.text.TextUtils.join(",", options.teams)).apply();
        changed = true;
    }

    private void remove(String key) {
        options.teams.remove(key);
        prefs.edit().remove("name:" + key).apply();
        save();
    }

    private View order() {
        Panel p = page("Favorite order", "OK moves to first • Hold OK to remove");
        if (options.teams.isEmpty()) p.addRow("Choose favorite teams", "", () -> host.showPanel(leagues(true)));
        List<Panel.Row> rows = new ArrayList<>();
        Runnable paint = () -> {
            for (int j = 0; j < rows.size(); j++) {
                Panel.Row r = rows.get(j);
                if (j >= options.teams.size()) { r.cell.setVisibility(View.GONE); continue; }
                String key = options.teams.get(j);
                r.setLabel(prefs.getString("name:" + key, key));
            }
        };
        for (int j = 0; j < options.teams.size(); j++) {
            final int index = j;
            Panel.Row row = p.addRow("Team", "#" + (j + 1), () -> {
                options.teams.add(0, options.teams.remove(index));
                save();
                paint.run();
                rows.get(0).cell.requestFocus();
            });
            rows.add(row);
            row.cell.setOnLongClickListener(v -> {
                remove(options.teams.get(index));
                if (options.teams.isEmpty()) host.closePanel();
                else {
                    paint.run();
                    rows.get(Math.min(index, options.teams.size()-1)).cell.requestFocus();
                }
                return true;
            });
        }
        paint.run();
        return p.root;
    }

    private View directory(String league, String name) {
        Panel p = page(name, "Choose favorite teams");
        Panel.Row message = p.addRow("Loading teams…", "", null);
        new Thread(() -> {
            List<String[]> teams = new ArrayList<>();
            try {
                JSONObject root = new JSONObject(SportsRow.fetchPath(league + "/teams?limit=1000"));
                JSONArray data = root.getJSONArray("sports").getJSONObject(0).getJSONArray("leagues")
                        .getJSONObject(0).getJSONArray("teams");
                for (int i = 0; i < data.length(); i++) {
                    JSONObject t = data.getJSONObject(i).getJSONObject("team");
                    String id = t.optString("id"), label = t.optString("displayName");
                    if (id.matches("[0-9]+") && !label.isEmpty()) teams.add(new String[]{league + ":" + id, label});
                }
                teams.sort((a,b) -> a[1].compareToIgnoreCase(b[1]));
            } catch (java.io.IOException | JSONException ex) { teams.clear(); }
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                if (!p.root.isAttachedToWindow()) return;
                if (teams.isEmpty()) {
                    message.setLabel("Unable to load teams");
                    message.setValue("Retry");
                    message.cell.setOnClickListener(v -> { host.closePanel(); host.showPanel(directory(league, name)); });
                    return;
                }
                List<Panel.Row> rows = new ArrayList<>();
                if (teams.size() <= 40) addTeams(p, teams, rows);
                else for (int i = 0; i < teams.size(); i += 25) {
                    List<String[]> group = teams.subList(i, Math.min(i + 25, teams.size()));
                    String label = group.get(0)[1] + " – " + group.get(group.size()-1)[1];
                    rows.add(p.addRow(label, "", () -> {
                        Panel sub = page(name, "Press OK to select or remove");
                        addTeams(sub, group, new ArrayList<>());
                        host.showPanel(sub.root);
                    }).opens());
                }
                message.cell.setVisibility(View.GONE);
                rows.get(0).cell.requestFocus();
            });
        }, "SportsTeams").start();
        return p.root;
    }

    private void addTeams(Panel p, List<String[]> teams, List<Panel.Row> rows) {
        for (String[] team : teams) {
            String key = team[0];
            Panel.Row r = p.addRow(team[1], options.teams.contains(key) ? "On" : "Off", null).asSwitch();
            rows.add(r);
            r.cell.setOnClickListener(v -> {
                if (options.teams.contains(key)) remove(key);
                else {
                    options.teams.add(key);
                    prefs.edit().putString("name:" + key, team[1]).apply();
                    save();
                }
                r.setValue(options.teams.contains(key) ? "On" : "Off");
            });
        }
    }
}
