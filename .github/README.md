# OLPG TV

**A Fire TV home screen with live scores above your apps.** Follow your teams, see which games are close, and open a streaming app from the same row.

OLPG TV is an independent fork of [Homestead](https://github.com/Sarg338/Homestead). [Sarg338](https://github.com/Sarg338) and the Homestead contributors built the ad-free launcher, Home button integration, app dock, backgrounds, and Fire TV tools. This fork adds the sports row and the controls for personalizing it.

![OLPG TV sports row showing a close football game, a live basketball game, and an upcoming hockey game](sports-preview.svg)

*Illustration with fictional teams and scores. Live cards use team logos and colors when available.*

## What OLPG TV adds

| On the home screen | What you can do |
| --- | --- |
| **Live scores** | See the score, game clock, and broadcaster at a glance. A **Close** label flags tight finishes using rules for each sport. |
| **Upcoming games** | See local start times and a countdown in the final hour. Hold **OK** on a game to show or hide pregame spreads and totals. |
| **Your teams first** | Rank favorites, include major championships, and choose coverage for each league. Live games lead the row. |
| **Streaming shortcuts** | A green ▶ marks a broadcaster match with a selected, installed app. Select the card to open that app. |
| **NFL RedZone** | Opt in to a Sunday afternoon shortcut. It appears after live favorite NFL teams and before other live NFL games. Availability is estimated from games in progress. |

The scoreboard covers **NFL, college football, NBA, men's college basketball, NHL, and MLB**. It refreshes about every two minutes while the home screen is visible. ESPN supplies the schedule and scores. Coverage, logos, and odds vary by event.

## Set up your sports row

1. Open **Settings → Sports → Favorite teams** and choose a league. Press **OK** to add or remove a team.
2. Open **Favorite order** and press **OK** to move a team to the top.
3. Under **Leagues**, choose **All games**, **Favorites & finals**, or **Off**. Set the schedule window to 1, 3, or 7 days.
4. Choose your **Streaming services**. The shortcut opens the provider's app. You may still need to find the game or sign in, and regional restrictions can apply.

**Your selections stay on the TV.** The public build starts with no favorite teams or subscriptions selected. OLPG TV matches your choices against league data locally. See the [sports settings guide](../SPORTS.md) for details.

## Builds and updates

OLPG TV is currently distributed as source. There is no signed public OLPG TV release yet. The [Homestead releases](https://github.com/Sarg338/Homestead/releases) contain the original launcher without this fork's sports features.

The [GitHub Actions workflow](workflows/olpg.yml) checks for stable Homestead releases, runs sports tests, and builds an APK before merging compatible changes. [Build and release setup](../AUTOMATION.md) explain signing, package identity, and update checks.

For the underlying launcher, see the [original Homestead documentation](https://github.com/Sarg338/Homestead#readme). OLPG TV retains Homestead's [GPL-3.0-or-later license](../LICENSE).
