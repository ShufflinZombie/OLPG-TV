package com.homestead.launcher;

import java.util.*;
public class SportsFeedTest {
    public static void main(String[] args) throws Exception {
        SportsFeed.Options options = new SportsFeed.Options();
        options.teams.add("basketball/mens-college-basketball:101");
        options.services.add("ESPN");
        options.redZone = true;
        String sample = "{'events':[{'name':'Example College vs Other',"
            + "'status':{'type':{'state':'in'}},'competitions':[{'broadcasts':[{'names':['ESPN+']}],"
            + "'competitors':[{'team':{'id':'101','abbreviation':'XYZ'},'score':'50','homeAway':'home'},"
            + "{'team':{'abbreviation':'ABC'},'score':'42'}]}]}]}";
        List<SportsFeed> rows = new ArrayList<>();
        SportsFeed.parse("basketball/mens-college-basketball", sample, rows, options);
        if (rows.size() != 1 || !"ABC 42  @  XYZ 50".equals(rows.get(0).title)
                || !"com.espn.gtv".equals(rows.get(0).service()[1])) throw new AssertionError();
        rows.clear();
        SportsFeed.parse("basketball/nba", sample.replace("ESPN+", "NFL Network"), rows, options);
        if (!rows.isEmpty()) throw new AssertionError();
        SportsFeed.parse("basketball/nba", sample.replace("Example College", "NBA Finals")
            .replace("ESPN+", "NFL Network"), rows, options);
        if (rows.size() != 1 || rows.get(0).service() != null) throw new AssertionError();
        rows.clear();
        String tbd = "{'events':[{'shortName':'TBD vs TBD','date':'2027-02-14T23:30Z',"
            + "'competitions':[{'notes':[{'headline':'Super Bowl'}]}]}]}";
        SportsFeed.parse("football/nfl", tbd, rows, options);
        if (rows.size() != 1 || !"Super Bowl LXI".equals(rows.get(0).title)) throw new AssertionError();
        SportsFeed.parse("football/nfl", tbd.replace("Super Bowl",""), rows, options);
        if (rows.size() != 1) throw new AssertionError("Unknown matchup");
        SportsFeed.parse("football/nfl", tbd.replace("TBD vs TBD","BUF @ NYJ")
            .replace("Super Bowl","").replace("2027-02-14","2026-12-20"), rows, options);
        SportsFeed.parse("football/nfl", tbd.replace("TBD vs TBD","XYZ @ ABC")
            .replace("Super Bowl","").replace("2027-02-14","2026-12-23").replace("shortName","name").replace("XYZ @ ABC","Example City at Visitors"), rows, options);
        SportsFeed.prioritize(rows, java.time.Instant.parse("2026-12-20T16:00:00Z").toEpochMilli());
        if (rows.size() != 2 || !rows.get(0).title.equals("BUF @ NYJ")) throw new AssertionError("Schedule order");
        rows.clear();
        String branded = sample.replace("'events'", "'leagues':[{'logos':[{'href':'league'}]}],'events'")
                .replace("'XYZ'", "'XYZ','logo':'home'").replace("'ABC'", "'ABC','logo':'away'");
        SportsFeed.parse("basketball/mens-college-basketball", branded, rows, options);
        SportsFeed g = rows.get(0);
        if (!"league".equals(g.leagueLogo) || !"away".equals(g.logos[0]) || !"home".equals(g.logos[1])
                || !"ABC".equals(g.labels[0]) || !"XYZ".equals(g.labels[1])
                || !g.hasScores() || !"42".equals(g.scores[0]) || !"50".equals(g.scores[1]))
            throw new AssertionError("Logo order and scores");
        rows.clear();
        SportsFeed.parse("basketball/mens-college-basketball", branded.replace("'in'", "'post'")
            .replace("'42'", "'100'").replace("'50'", "'0'"), rows, options);
        if (!rows.get(0).hasScores() || !"100".equals(rows.get(0).scores[0])
                || !"0".equals(rows.get(0).scores[1])) throw new AssertionError("Final scores");
        rows.clear();
        SportsFeed.parse("basketball/mens-college-basketball", branded.replace("'in'", "'pre'"), rows, options);
        if (rows.get(0).hasScores()) throw new AssertionError("Pregame score");
        String scheduled = branded.replace("'in'", "'pre'").replace("'status'", "'date':'2026-12-20T21:00Z','status'")
            .replace("'broadcasts'", "'odds':[{'details':'XYZ -3.5','overUnder':145.5}],'broadcasts'")
            .replace("'ESPN+'", "'ABC','ESPN+'").replace("'XYZ','logo'", "'XYZ','color':'204e32','logo'");
        rows.clear();
        SportsFeed.parse("basketball/mens-college-basketball", scheduled, rows, options);
        g = rows.get(0);
        if (!g.odds.equals("XYZ -3.5   ·   O/U 145.5") || !g.countdown(g.start-720000).equals("IN 12 MIN")
                || !g.countdown(g.start).isEmpty() || !g.countdown(g.start-3600001).isEmpty()
                || g.colors[1] != 0xff204e32 || !"ESPN+".equals(g.channel())) throw new AssertionError("Pregame");
        rows.clear();
        SportsFeed.parse("basketball/mens-college-basketball", scheduled.replace("'pre'", "'in'")
                .replace("'type':", "'period':2,'clock':180,'type':").replace("'42'", "'44'"), rows, options);
        if (!rows.get(0).close || !rows.get(0).odds.isEmpty()) throw new AssertionError("Late basketball");
        if (!SportsFeed.lateGame("NFL",4,300,8) || SportsFeed.lateGame("NCAAF",4,301,8)
            || SportsFeed.lateGame("NBA",4,180,7) || !SportsFeed.lateGame("NBA",5,295,9)
            || !SportsFeed.lateGame("NHL",3,299,1) || SportsFeed.lateGame("NHL",3,200,2)
            || !SportsFeed.lateGame("MLB",8,-1,2) || SportsFeed.lateGame("MLB",7,-1,1))
            throw new AssertionError("Close game boundaries");
        String sunday = "{'events':[{'name':'Buffalo Bills','date':'2026-12-20T18:00Z','season':{'type':2},"
            + "'status':{'type':{'state':'in','name':'STATUS_IN_PROGRESS'}},'competitions':[{}]}]}";
        long afternoon = java.time.Instant.parse("2026-12-20T19:00:00Z").toEpochMilli();
        rows.clear();
        SportsFeed.parse("football/nfl", sunday, rows, options);
        if (SportsFeed.redZoneIndex(rows, afternoon) != 0) throw new AssertionError("RedZone first");
        options.teams.add("football/nfl:202");
        SportsFeed.parse("football/nfl", sunday.replace("Buffalo Bills","Example Team").replace("[{}]", "[{'competitors':[{'team':{'id':'202'}}]}]"), rows, options);
        SportsFeed.prioritize(rows, afternoon);
        if (!rows.get(0).favorite || SportsFeed.redZoneIndex(rows, afternoon) != 1)
            throw new AssertionError("Favorite first");
        if (SportsFeed.redZoneIndex(rows, afternoon + 6 * 3600000L) != -1)
            throw new AssertionError("Sunday night");
        for (String off : new String[]{sunday.replace("18:00","14:30"), sunday.replace("IN_PROGRESS","DELAYED"),
                sunday.replace("'in'","'post'"), sunday.replace("'in'","'pre'"), sunday.replace("type':2","type':3")}) {
            rows.clear();
            SportsFeed.parse("football/nfl", off, rows, options);
            if (SportsFeed.redZoneIndex(rows, afternoon) != -1) throw new AssertionError(off);
        }
        SportsFeed.Options profile = new SportsFeed.Options();
        rows.clear();
        String league = "basketball/mens-college-basketball";
        SportsFeed.parse(league, scheduled, rows, profile);
        if (!rows.isEmpty()) throw new AssertionError("Fresh profile must not select favorites");
        profile.teams.add(league + ":101");
        SportsFeed.parse(league, scheduled, rows, profile);
        if (rows.size() != 1 || rows.get(0).service() != null) throw new AssertionError("Local subscription");
        profile.days = 1;
        SportsFeed.prioritize(rows, afternoon - 86400000L);
        if (!rows.isEmpty()) throw new AssertionError("Look ahead");
        profile.leagues.put(league, 0);
        SportsFeed.parse(league, scheduled, rows, profile);
        if (!rows.isEmpty()) throw new AssertionError("League off");
        profile.leagues.put(league, 2);
        profile.teams.clear();
        profile.closeGames = false;
        SportsFeed.parse(league, scheduled.replace("'pre'", "'in'").replace("'type':", "'period':3,'type':"), rows, profile);
        if (rows.size() != 1 || rows.get(0).close) throw new AssertionError("Close toggle");
        rows.clear();
        SportsFeed.parse("football/nfl", sunday, rows, profile);
        if (SportsFeed.redZoneIndex(rows, afternoon) != -1) throw new AssertionError("RedZone disabled");
        rows.clear();
        profile.finals = false;
        SportsFeed.parse("basketball/nba", sample.replace("Example College", "NBA Finals"), rows, profile);
        if (!rows.isEmpty()) throw new AssertionError("Finals disabled");
        rows.clear();
        profile.teams.add("football/nfl:302");
        profile.teams.add("football/nfl:303");
        for (String id : new String[]{"303","302"})
            SportsFeed.parse("football/nfl", sunday.replace("[{}]", "[{'competitors':[{'team':{'id':'" + id + "'}}]}]"), rows, profile);
        SportsFeed.prioritize(rows, afternoon);
        if (rows.get(0).rank != 0 || rows.get(1).rank != 1) throw new AssertionError("Custom order");
        if (args.length > 0) {
            rows.clear();
            SportsFeed.parse("football/nfl", java.nio.file.Files.readString(java.nio.file.Path.of(args[0])), rows, options);
            System.out.println(rows.size()+" games, "+rows.stream().filter(r -> !r.odds.isEmpty()).count()+" with lines");
            System.out.println(rows.get(0).odds);
        }
        System.out.println("SportsFeed tests passed");
    }
}
