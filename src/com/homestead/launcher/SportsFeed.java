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

    static final class Options {
        final List<String> teams = new ArrayList<>();
        final Map<String, Integer> leagues = new HashMap<>();
        final Set<String> services = new HashSet<>();
        boolean closeGames = true, finals = true, redZone;
        int days = 7;
        int mode(String league) {
            return leagues.getOrDefault(league, league.startsWith("football/") ? 2 : 1);
        }
        int priority(String league, JSONObject game) {
            int best = Integer.MAX_VALUE;
            JSONArray sides = game.optJSONArray("competitors");
            for (int i = 0; sides != null && i < sides.length(); i++) {
                JSONObject side = sides.optJSONObject(i);
                JSONObject team = side == null ? null : side.optJSONObject("team");
                if (team == null || !team.has("id")) continue;
                int order = teams.indexOf(league + ":" + team.optString("id"));
                if (order >= 0) best = Math.min(best, order);
            }
            return best;
        }
    }

    final String title, detail, network, date;
    final int rank;
    private final Options options;
    final int[] colors = new int[2];
    final String odds, id;
    final boolean close, favorite, regularSeason, playing;

    String countdown(long now) {
        long left = start - now;
        if (!"pre".equals(state) || left > HOUR || left <= 0) return "";
        return "IN " + ((left + 59999) / 60000) + " MIN";
    }

    private static String odds(JSONArray lines) {
        for (int i = 0; lines != null && i < lines.length(); i++) {
            JSONObject line = lines.optJSONObject(i);
            if (line == null) continue;
            String spread = line.optString("details", "").trim();
            if (!spread.matches("(?i)([a-z0-9.]{1,10} [+-]?[0-9]+([.][0-9]+)?|pick|pk|even)")) spread = "";
            double total = line.optDouble("overUnder", 0);
            if (total > 0 && total < 1000)
                return spread + (spread.isEmpty() ? "" : "   ·   ") + "O/U " +
                        java.math.BigDecimal.valueOf(total).stripTrailingZeros().toPlainString();
            if (!spread.isEmpty()) return spread;
        }
        return "";
    }

    static boolean lateGame(String sport, int period, double clock, int margin) {
        if ("MLB".equals(sport)) return period > 9 || (period >= 8 && margin <= 2);
        int last, seconds, gap;
        switch (sport) {
            case "NFL": case "NCAAF": last = 4; seconds = 300; gap = 8; break;
            case "NBA": last = 4; seconds = 180; gap = 6; break;
            case "NCAAM": last = 2; seconds = 180; gap = 6; break;
            case "NHL": last = 3; seconds = 300; gap = 1; break;
            default: return false;
        }
        return period > last || (period == last && clock >= 0 && clock <= seconds && margin <= gap);
    }

    private boolean isClose(JSONObject status) {
        if (!"in".equals(state) || !hasScores() || status == null) return false;
        try {
            int gap = Math.abs(Integer.parseInt(scores[0]) - Integer.parseInt(scores[1]));
            return lateGame(sport, status.optInt("period"), status.optDouble("clock", -1), gap);
        } catch (NumberFormatException ignored) { return false; }
    }
    final String sport, state, leagueLogo;
    final String[] logos = {"", ""};
    final String[] labels = {"", ""};
    final String[] scores = {"", ""};

    boolean hasScores() {
        return !scores[0].isEmpty() && !scores[1].isEmpty();
    }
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
        games.removeIf(g -> g.start < now - 12 * HOUR || g.start > now + g.options.days * 24L * HOUR
                || ("pre".equals(g.state) && g.start < now - HOUR));
        games.sort(Comparator.comparingInt((SportsFeed g) -> "in".equals(g.state) ? 0 :
                "post".equals(g.state) ? 2 : g.start < now + 24 * HOUR ? 1 : 3)
                .thenComparingLong(g -> g.start < now + 24 * HOUR ? 0 : (g.start-now)/(24*HOUR))
                .thenComparingInt(g -> g.rank)
                .thenComparingInt(g -> g.close ? 0 : 1)
                .thenComparingLong(g -> "post".equals(g.state) ? -g.start : g.start));
    }

    // ESPN has game status, not channel telemetry. Restrict the estimate to
    // Sunday afternoon Eastern, excluding morning international and night games.
    static int redZoneIndex(List<SportsFeed> games, long now) {
        Calendar east = Calendar.getInstance(TimeZone.getTimeZone("America/New_York"), Locale.US);
        east.setTimeInMillis(now);
        int hour = east.get(Calendar.HOUR_OF_DAY);
        if (east.get(Calendar.DAY_OF_WEEK) != Calendar.SUNDAY || hour < 13 || hour >= 20) return -1;
        east.set(Calendar.HOUR_OF_DAY, 13);
        east.set(Calendar.MINUTE, 0);
        east.set(Calendar.SECOND, 0);
        east.set(Calendar.MILLISECOND, 0);
        long first = east.getTimeInMillis();
        boolean active = false;
        int slot = -1;
        for (int i = 0; i < games.size(); i++) {
            SportsFeed game = games.get(i);
            if (!"NFL".equals(game.sport) || !"in".equals(game.state)) continue;
            if (!game.options.redZone) return -1;
            if (slot < 0) slot = i;
            if (game.favorite) slot = i + 1;
            if (game.regularSeason && game.playing && game.start >= first &&
                    game.start < first + 4 * HOUR && game.start <= now) active = true;
        }
        if (!active) return -1;
        return slot;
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

    private SportsFeed(JSONObject event, JSONObject game, int priority, String league, String special, String mark, Options options) {
        this.options = options;
        favorite = priority != Integer.MAX_VALUE;
        leagueLogo = mark;
        JSONObject status = event.optJSONObject("status");
        JSONObject type = status == null ? null : status.optJSONObject("type");
        state = type == null ? "pre" : type.optString("state","pre");
        sport = league.endsWith("college-football") ? "NCAAF" : league.endsWith("college-basketball") ? "NCAAM" :
            league.substring(league.indexOf('/')+1).toUpperCase(Locale.US);
        JSONObject season = event.optJSONObject("season");
        regularSeason = season != null && season.optInt("type") == 2;
        playing = "in".equals(state) && type != null && "STATUS_IN_PROGRESS".equals(type.optString("name"));
        rank = favorite ? priority : !special.isEmpty() && options.finals ? Integer.MAX_VALUE - 1 : Integer.MAX_VALUE;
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
                String hex = team.optString("color");
                if (hex.matches("[0-9a-fA-F]{6}")) colors[index] = 0xff000000 | Integer.parseInt(hex, 16);
                logos[index] = logo(team);
                labels[index] = team.optString("abbreviation");
                if (("in".equals(state) || "post".equals(state)) && side.has("score"))
                    scores[index] = side.optString("score", "").trim();
            }
        }
        id = sport + ":" + event.optString("id", date + event.optString("name"));
        close = options.closeGames && isClose(status);
        odds = "pre".equals(state) ? odds(game.optJSONArray("odds")) : "";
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

    String channel() {
        String[] service = service();
        if (service != null) {
            for (String name : network.split(", ")) {
                if (name.toLowerCase(Locale.US).contains(service[0].toLowerCase(Locale.US))) return name;
            }
        }
        return network.split(", ")[0].replace("NBA League Pass", "League Pass");
    }

    String[] service() {
        if ("post".equals(state)) return null;
        String label = network.toLowerCase(Locale.US);
        for (String[] service : SERVICES)
            if (options.services.contains(service[0]) && label.contains(service[0].toLowerCase(Locale.US))) return service;
        return null;
    }

    static void parse(String league, String json, List<SportsFeed> out, Options options) throws JSONException {
        if (options.mode(league) == 0) return;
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
            int priority = options.priority(league, game);
            String notes = game.optString("notes").toLowerCase(Locale.US);
            String special = championship(notes + " " + name + " " + event.optString("shortName"), event.optString("date"));
            if (priority != Integer.MAX_VALUE || (options.finals && !special.isEmpty()) || options.mode(league) == 2) {
                SportsFeed row = new SportsFeed(event, game, priority, league, special, mark, options);
                if (!row.title.isEmpty()) out.add(row);
            }
        }
    }
}
