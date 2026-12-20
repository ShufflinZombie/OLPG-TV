package com.homestead.launcher;

import java.util.*;
public class SportsFeedTest {
    public static void main(String[] args) throws Exception {
        String sample = "{'events':[{'name':'Example College vs Other',"
            + "'status':{'type':{'state':'in'}},'competitions':[{'broadcasts':[{'names':['ESPN+']}],"
            + "'competitors':[{'team':{'abbreviation':'XYZ'},'score':'50','homeAway':'home'},"
            + "{'team':{'abbreviation':'ABC'},'score':'42'}]}]}]}";
        List<SportsFeed> rows = new ArrayList<>();
        SportsFeed.parse("football/college-football", sample, rows);
        if (rows.size() != 1 || !"ABC 42  @  XYZ 50".equals(rows.get(0).title)
                || !"com.espn.gtv".equals(rows.get(0).service()[1])) throw new AssertionError();
        rows.clear();
        SportsFeed.parse("basketball/nba", sample.replace("ESPN+", "NFL Network"), rows);
        if (!rows.isEmpty()) throw new AssertionError();
        SportsFeed.parse("basketball/nba", sample.replace("Example College", "NBA Finals")
            .replace("ESPN+", "NFL Network"), rows);
        if (rows.size() != 1 || rows.get(0).service() != null) throw new AssertionError();
        rows.clear();
        String tbd = "{'events':[{'shortName':'TBD vs TBD','date':'2027-02-14T23:30Z',"
            + "'competitions':[{'notes':[{'headline':'Super Bowl'}]}]}]}";
        SportsFeed.parse("football/nfl", tbd, rows);
        if (rows.size() != 1 || !"Super Bowl LXI".equals(rows.get(0).title)) throw new AssertionError();
        SportsFeed.parse("football/nfl", tbd.replace("Super Bowl",""), rows);
        if (rows.size() != 1) throw new AssertionError("Unknown matchup");
        SportsFeed.parse("football/nfl", tbd.replace("TBD vs TBD","BUF @ NYJ")
            .replace("Super Bowl","").replace("2027-02-14","2026-12-20"), rows);
        SportsFeed.parse("football/nfl", tbd.replace("TBD vs TBD","AAA @ BBB")
            .replace("Super Bowl","").replace("2027-02-14","2026-12-23").replace("shortName","name").replace("AAA @ BBB","Example Team at Minnesota Vikings"), rows);
        SportsFeed.prioritize(rows, java.time.Instant.parse("2026-12-20T16:00:00Z").toEpochMilli());
        if (rows.size() != 2 || !rows.get(0).title.equals("BUF @ NYJ")) throw new AssertionError("Schedule order");
        rows.clear();
        String branded = sample.replace("'events'", "'leagues':[{'logos':[{'href':'league'}]}],'events'")
                .replace("'XYZ'", "'XYZ','logo':'home'").replace("'ABC'", "'ABC','logo':'away'");
        SportsFeed.parse("football/college-football", branded, rows);
        SportsFeed g = rows.get(0);
        if (!"league".equals(g.leagueLogo) || !"away".equals(g.logos[0]) || !"home".equals(g.logos[1])
                || !"ABC 42".equals(g.labels[0]) || !"XYZ 50".equals(g.labels[1]))
            throw new AssertionError("Logo order and scores");
        System.out.println("SportsFeed tests passed");
    }
}
