# The worldwide leaderboard

This adds up the rounds everyone plays with Matchpoint, whoever hosts them, and shows the best players in the mod's
**Stats** page. It runs on Cloudflare's free plan. That's enough for 100,000 visits a day, and it never costs anything:
past that it pauses until the next day, and the mod keeps what it couldn't send.

## Set up your own

Matchpoint already comes with a leaderboard, so you only need this for one of your own. You do it once, and your
friends don't have to do anything.

1. Make a free account at [dash.cloudflare.com](https://dash.cloudflare.com/sign-up).
2. Press this button and sign in:

   [![Deploy to Cloudflare](https://deploy.workers.cloudflare.com/button)](https://deploy.workers.cloudflare.com/?url=https://github.com/spielmanren-pixel/minecraft-mods/tree/leaderboard/leaderboard)

   Under **Git account**, pick your GitHub. Cloudflare makes a new repository there by itself, so you don't have to make
   one first. Keep everything else as it is and press **Create and deploy**.
3. When it's done, copy the address it shows. It looks like `https://matchpoint-leaderboard.yourname.workers.dev`.
4. In Minecraft, type `/mp leaderboard` and that address.

Everything you played before is brought along, and every round counts from then on. When friends join your world, their
own mod learns the address, so the games they host count too.

## What it knows

Names, player ids and scores. Nothing else is ever sent. Anyone can take themselves off with the switch on the
worldwide page, or with `/mp leaderboard hide`, and whoever hosts can turn it off for all their games with
`/mp leaderboard off`.

Scores that can't be real are cut down to what one round can give, and the same round never counts twice. It's made for
playing with friends, so someone who really wants to cheat still can.

## For whoever changes it

`npm test` runs the tests, which need nothing but Node 22. `src/index.js` is all there is.

| | |
|---|---|
| `GET /top?by=wins&goal=BEDWARS&limit=100` | The best, by `xp`, `wins`, `kills`, `rate`, `ratio`, `streak`, `beds`, `nights`, `shot`, `seconds` and more |
| `GET /player/<id>` | One player, and their place |
| `POST /round` | One finished round |
| `POST /bring` | What a host's players did before there was a leaderboard, once |
| `GET /bests` | The ten best at everything in the lobby |
| `POST /best` | The best some players ever did there |
| `POST /hide` | Takes someone off, or puts them back |
