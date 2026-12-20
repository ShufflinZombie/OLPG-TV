package com.homestead.launcher;

import java.util.*;
import org.json.*;

final class SportsFeed {
    static final String[] LEAGUES = {"football/nfl", "football/college-football",
        "basketball/mens-college-basketball", "basketball/nba", "hockey/nhl", "baseball/mlb"};
    static final String[][] SERVICES = {
        {"ESPN", "com.espn.gtv"}, {"Prime Video", "com.amazon.firebat"},
        {"Peacock", "com.peacock.peacockfiretv"}, {"NFL+", "com.gotv.nflgamecenter.us.lite"},
        {"Apple TV", "com.apple.atve.amazon.appletv"}, {"F1 TV", "com.formulaone.production"}
    };

    final String title, detail, network, date;
    final int rank;
    final String sport, state, leagueLogo;
    final String[] logos = {"", ""};
    final String[] labels = {"", ""};
    static final String[] REDZONE = {"NFL RedZone", "com.gotv.nflgamecenter.us.lite"};

    private static String logo(JSONObject obj) {
        if (obj == null) return "";
        String direct = obj.optString("logo");
        if (!direct.isEmpty()) return direct;
        JSONArray list = obj.optJSONArray("logos");
        JSONObject first = list == null ? null : list.optJSONObject(0);
        return first == null ? "" : first.optString("href");
    }
    final long start;
    private static final long HOUR = 3600000L;

    static void prioritize(List<SportsFeed> games, long now) {
        games.removeIf(g -> g.start < now - 12 * HOUR || g.start > now + 168 * HOUR
                || ("pre".equals(g.state) && g.start < now - HOUR));
        games.sort(Comparator.comparingInt((SportsFeed g) -> "in".equals(g.state) ? 0 :
                "post".equals(g.state) ? 2 : g.start < now + 24 * HOUR ? 1 : 3)
                .thenComparingLong(g -> g.start < now + 24 * HOUR ? 0 : (g.start-now)/(24*HOUR))
                .thenComparingInt(g -> g.rank)
                .thenComparingLong(g -> "post".equals(g.state) ? -g.start : g.start));
    }

    private static String championship(String notes, String date) {
        String[] titles = {"Super Bowl", "NBA Finals", "Stanley Cup Final", "World Series", "National Championship"};
        for (String title : titles) {
            if (!notes.toLowerCase(Locale.US).contains(title.toLowerCase(Locale.US))) continue;
            if (!title.equals("Super Bowl")) return title;
            java.util.regex.Matcher match = java.util.regex.Pattern.compile("(?i)super bowl +([IVXLCDM]+|[0-9]+)\\b").matcher(notes);
            if (match.find()) return title + " " + match.group(1).toUpperCase(Locale.US);
            if (date.matches("[0-9]{4}-.*")) {
                int n = Integer.parseInt(date.substring(0,4)) - 1966;
                if (n > 0 && n < 100) return title + " " +
                    new String[]{"","X","XX","XXX","XL","L","LX","LXX","LXXX","XC"}[n/10] +
                    new String[]{"","I","II","III","IV","V","VI","VII","VIII","IX"}[n%10];
            }
            return title;
        }
        return "";
    }

    private SportsFeed(JSONObject event, JSONObject game, boolean favorite, String league, String special, String mark) {
        leagueLogo = mark;
        JSONObject status = event.optJSONObject("status");
        JSONObject type = status == null ? null : status.optJSONObject("type");
        state = type == null ? "pre" : type.optString("state","pre");
        sport = league.endsWith("college-football") ? "NCAAF" : league.endsWith("college-basketball") ? "NCAAM" :
            league.substring(league.indexOf('/')+1).toUpperCase(Locale.US);
        rank = ("in".equals(state) ? 0 : "post".equals(state) ? 4 : 2) + (favorite ? 0 : 1);
        date = event.optString("date");
        long time;
        try {
            java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US);
            fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
            time = fmt.parse(date).getTime();
        } catch (java.text.ParseException e) { time = 0; }
        start = time;
        JSONArray teams = game.optJSONArray("competitors");
        String matchup = event.optString("shortName", event.optString("name"));
        if (teams != null && teams.length() == 2 && ("in".equals(state) || "post".equals(state))) {
            JSONObject a = teams.optJSONObject(0), b = teams.optJSONObject(1);
            if (a != null && b != null && a.has("score") && b.has("score")) {
                boolean home = "home".equals(a.optString("homeAway"));
                matchup = score(home ? b : a) + "  @  " + score(home ? a : b);
            }
        }
        title = matchup.isEmpty() || matchup.toUpperCase(Locale.US).contains("TBD") || matchup.toLowerCase(Locale.US).contains("to be determined") ? special : matchup;
        if (teams != null && teams.length() == 2 && !title.equals(special)) {
            for (int i = 0; i < 2; i++) {
                JSONObject side = teams.optJSONObject(i);
                JSONObject team = side == null ? null : side.optJSONObject("team");
                if (team == null) continue;
                int index = "home".equals(side.optString("homeAway")) ? 1 : 0;
                logos[index] = logo(team);
                labels[index] = team.optString("abbreviation");
                if (("in".equals(state) || "post".equals(state)) && side.has("score"))
                    labels[index] += " " + side.optString("score");
            }
        }
        detail = type == null ? date : type.optString("shortDetail", date);
        JSONArray broadcasts = game.optJSONArray("broadcasts");
        List<String> names = new ArrayList<>();
        for (int i = 0; broadcasts != null && i < broadcasts.length(); i++) {
            JSONObject broadcast = broadcasts.optJSONObject(i);
            JSONArray channels = broadcast == null ? null : broadcast.optJSONArray("names");
            for (int j = 0; channels != null && j < channels.length(); j++)
                names.add(channels.optString(j));
        }
        network = String.join(", ", names);
    }

    private static String score(JSONObject side) {
        JSONObject team = side.optJSONObject("team");
        return (team == null ? "" : team.optString("abbreviation")) + " " + side.optString("score");
    }

    String[] service() {
        String label = network.toLowerCase(Locale.US);
        for (String[] service : SERVICES)
            if (label.contains(service[0].toLowerCase(Locale.US))) return service;
        return null;
    }

    static void parse(String league, String json, List<SportsFeed> out) throws JSONException {
        JSONObject root = new JSONObject(json);
        JSONArray leagues = root.optJSONArray("leagues");
        String mark = logo(leagues == null ? null : leagues.optJSONObject(0));
        JSONArray events = root.getJSONArray("events");
        for (int i = 0; i < events.length(); i++) {
            JSONObject event = events.optJSONObject(i);
            JSONArray games = event == null ? null : event.optJSONArray("competitions");
            JSONObject game = games == null ? null : games.optJSONObject(0);
            if (game == null) continue;
            String name = event.optString("name");
            boolean favorite = false;
            String notes = game.optString("notes").toLowerCase(Locale.US);
            String special = championship(notes + " " + name + " " + event.optString("shortName"), event.optString("date"));
            if (favorite || !special.isEmpty() || league.startsWith("football/")) {
                SportsFeed row = new SportsFeed(event, game, favorite || !special.isEmpty(), league, special, mark);
                if (!row.title.isEmpty()) out.add(row);
            }
        }
    }
}
