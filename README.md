# Facette Companion

A RuneLite plugin that never acts in the game and exports a bounded view of your live game state to
documented local JSON files. [Facette](https://facette.gg) can read those files as an optional separately
distributed companion. It can also show a list in your bank, on by default, and one
setting turns it off.

While enabled, the plugin keeps a small set of JSON files up to date with a bounded view of your own
character. Any local tool on the same machine can read it. Facette is a Windows-first second-screen
companion for games, and this plugin is the Old School RuneScape side of it.

## Distribution

Facette Companion is intended to be installed through the RuneLite Plugin Hub. This repository
does not distribute prebuilt JAR files.

Contributor build instructions are included below for development and review. They are not an
end-user installation path.

The source is published so that anyone whose game state the plugin reads can read the code doing
the reading.

## Facette is an optional reader

Facette is an optional reader of the exported file. It is distributed separately and is not
required for the plugin to load, run, or write its documented output. Any local tool can read the
documented JSON file.

This plugin **does not launch, download, install, bundle, or execute Facette**, and its export is the
same whether Facette is installed, running, or absent. The two never connect to each other: they only
leave files in the plugin's own directory. The plugin writes the ones below, and reads one, a bank
plan, only while you have [that setting](#showing-a-list-in-your-bank) on.

## What it does and does not do

**Read-only in the game.** The plugin reads supported RuneLite client state and writes one local snapshot as
four files, all in the plugin's own RuneLite-managed directory, written through
RuneLite's managed file API. It performs no clicks, no keystrokes, no menu actions, no
automation, and no window manipulation, and never opens an interface. Nothing it reads can make it act
in the game. Per-quest state is read through RuneLite's own `Quest`
API, which runs the game's read-only quest-status script; those reads are limited to a small batch
per game tick.

**No network communication.** Your game state does not leave your computer because of this
plugin. The plugin contains no network client or server code and makes no network requests.

**No account credentials.** The plugin does not read, store, or export your account name, account
hash, email, password, session token, or any other credential.

### Showing a list in your bank

The setting **Show your list in the bank** is **on by default**, and turning it off is all it takes to stop this.
While it is off, the plugin reads nothing that another program writes. With no list there is nothing to
see, on or off.

With it on, and only while your bank is open, the plugin reads one small file in its own directory,
`bank-plan-v1.json`. A program on the same PC writes it: Facette, if you use it. The file says which
items to end up with, how many, and whether to carry or wear them. The plugin compares that with your
bank, backpack and worn items, and then:

- your bank shows only what is still to take, through RuneLite's own **Bank Tags**. Something you've taken
  goes from view at once, and when nothing is left the bank is back as it was;
- each of those items says how many to take, with "noted" after it for notes and "Wear" for what to wear.
  In your backpack, "Wear", "back" or a minus says what to wear or put back;
- one line in place of the bank's title says "All packed", or what your bank is short of.

**Press any bank tab, or search, to see everything.** The list then stays away until there is another one,
and the numbers stay. If a tag tab of your own was open, it comes back when the list ends or the bank closes.
Until then the plugin keeps that tab's name in its own settings. It saves no tag, tab or layout in Bank Tags.
With Bank Tags off, or while another plugin has its own filter open, you only get the numbers and the line.

It never clicks, types, withdraws, deposits, equips or scrolls, and never adds or changes a menu entry.
Every amount is the plan's own. Things in potion storage aren't in the bank and don't show.

The plugin accepts a plan only when it names this run of the plugin and this login, is at most 15 seconds
old, and has every field [SCHEMA.md](SCHEMA.md#the-bank-plan-file) documents. A field the plugin doesn't
know is skipped. Both of those ids are
random, new each time, and only in files on your PC. Any other plan is ignored whole, with one line in
the log that says why and never what was in it. The plan is never exported or passed on.

### Remembering each character

The setting **Remember each character** is **on by default**. The first time the plugin sees a character,
it makes a random ID and keeps it in RuneLite's own settings for that character. RuneLite matches those
settings to the account and the kind of world, so a character has another ID on a seasonal or Deadman
world. The plugin itself never reads your account name, account hash or RuneLite profile details for
this, and the ID says nothing about them.

Turning it off deletes every character's ID and makes no new ones. Turn it on again and every character
gets a new one. Disabling the whole plugin doesn't delete the IDs, so turn this setting off first if you
want them gone.

If you are signed in to a RuneLite account, RuneLite copies its settings to its own service, and this ID
with them. That is RuneLite's doing, not the plugin's, and it makes the ID follow you to another PC.

### Sharing your area

The setting **Share your area** is **on by default**. It tells a reader the general area you're in, and
whether it's the Wilderness. Turning it off stops the plugin reading your position at all, and clears the
area from the file.

### What is exported

Your own character only: session and world number, combat level, hitpoints, prayer points, run
energy, special attack energy, weight, selected attack style, active prayers, the NPC you are
interacting with, your eleven equipment slots, your twenty-eight inventory slots (item id,
quantity, name), and experience *gained during the current tracked session*.

Also, still about your own character only: every skill's level, boosted level, and
lifetime experience; your account's mode, such as normal or ironman; your quest point total; your
current Slayer task's remaining count and creature id, with which boss on a boss task and which area when
the task was assigned to one, as identifiers and never names; and your own Grand Exchange offer slots.
Each of those groups reports whether it is carrying values, so a reader can tell "there is nothing
there" from "this could not be read".

A logged-in character is recognized even before the
client has provided its worn-items or backpack container: each group says whether it is current, a
retained earlier reading, not yet observed, or unavailable, together with when it was observed.
The game doesn't send an empty backpack at login, so a few seconds after it a backpack that never came is
reported as empty, as long as your worn items did come, and the other way round.
A random character-session identifier, made fresh at each login and never derived from your
account, ties the readings together.

The plugin also writes a separate account document, updated only when something in it changes:

- your **bank** and **Seed Vault** item ids and quantities (with placeholders and bank fillers
  labelled), recorded only when the game sends them because you opened the bank or the Seed Vault
  yourself. Until you do, they are reported as not observed, which says nothing about what they
  hold. They are not a list of everything you own;
- the state of each quest in RuneLite's quest list (not started, in progress, finished, or
  unavailable when it could not be read);
- whether each tier of the twelve Achievement Diary regions is complete, and whether each of the
  six Combat Achievement tiers is complete. No Combat Achievement points total is exported.

And it writes a separate character document, also updated only when something in it changes:

- your **Slayer** reward points, the master who gave your last task, your task streaks (standard,
  Wilderness and Mortimer), which rewards you have unlocked, and each master's block list. They are
  numbers only, never names, and are read without the rewards window being open;
- the runes in your **rune pouch**, as item ids and quantities;
- how many your current Slayer **task started with**, so a reader can say "55 of 160";
- a **random ID for each character**, so a reader can tell that this is the character from yesterday. It
  is kept in RuneLite's settings, isn't made from your account name or number, and is the same at the
  next login. One switch, [Remember each character](#remembering-each-character), turns it off;
- whether each of the plugin's own switches is on. A reader can only read that, not change a switch.

It also holds the general area you're in: the number of the map region (64 by 64 squares) and the floor,
and whether it's the Wilderness. The plugin works this out inside RuneLite, and your exact position is
never written. One switch, [Share your area](#sharing-your-area), turns it off.

It also says whether you are **a member**, as yes or not known, and whether the world you're on is a
members' one. How many days you have left is never written.

It also holds what the game itself keeps for your character: its own kill and completion counts for bosses,
raids and some minigames, which single Combat Achievement and diary tasks are done, and which spellbook
you're on. They are the game's own numbers without names. No window has to be open and no chat is read.

It also holds which of ten **daily claims** you've used today, such as battlestaves, sand, flax and herb boxes, in
the game's own numbers. It doesn't say which of them you have unlocked.

It also holds what monsters and pickpockets dropped for you in this login, as item ids and totals for
each. No prices, no times, and no list of single drops. It is what dropped, not what you picked up. The
setting **Share your loot** is **on by default**. Turning it off stops the plugin counting it at all, and
clears the totals from the file. Look at it too before you share that file with anyone.

It also holds which monsters you fight: the one you're fighting now and since when, and for each kind you
hit that then died in this login, how many, when the latest died and how long that one took. They are
numbers and totals, with no list of single kills. Of other players it says only how many of those monsters
somebody else also hit, never who.

It also holds when you last collected in **Tears of Guthix** in this login. The plugin doesn't remember it after
you log out, and until it sees you there it says that it hasn't, never that you haven't been.

For each quest you have started and not finished, it holds the game's own number for how far along you are. The
plugin doesn't know what a number means.

It also holds which timed effects are on for your own character, and when each ends if the game says so:
potions such as antifire, stamina and the divine ones, spells such as Vengeance and a thrall, whether you're
poisoned or protected from it, and how many cannonballs your cannon has loaded. Nothing about an opponent,
a boss or another player, and chat is never read. The plugin doesn't show or warn about any of it.

It also passes on what other RuneLite plugins saved in RuneLite's own settings, in a file of its own,
`notes-v1.json`: **Time Tracking** (farming patches, compost and protection, bird houses), **Kingdom of
Miscellania** (approval, coffer and when they changed), **Item Charges**, **Chat Commands** (your best times and
kill counts, and your pets),
**Loot Tracker** (what monsters, pickpockets and events such as Barrows dropped, never what came
from another player),
**Grand Exchange** (your past trades: item, amount, price and time)
and, if you have installed it from the Plugin Hub,
**Wasted Bank Space** (what's in your house's costume room, and your filled STASH units) and
**Inventory Setups**, with the names and
notes you gave them. Those lines are passed on as they are, and only those: none of those plugins' other
settings, and nothing of another character. Inventory Setups saves for your computer, so those are the same for
every character. It also says whether each of these plugins, and **Bank Tags**, is on. The plugin never changes
what they saved and never switches, starts or installs one. The setting **Share notes from other plugins** is
**on by default**. Turning it off stops the plugin reading them, and removes the file. With **Share your loot**
off, Loot Tracker's lines aren't read either.

Until they have been read they are reported as not observed, which is never the same as having none.

All of it belongs to the current login only. It is cleared when you log out or change to a
different RuneScape profile, and as you disable the plugin (that last write is best-effort, like the
final snapshot described below). Apart from the character's random ID, nothing is carried into the next login. If RuneLite closes or
crashes while you are logged in, the last account and character documents can stay on disk until the
plugin next starts and can write its folder, when its first write of each replaces it with one in
which nothing is observed. To remove them sooner, delete the files (see below).

### Not exported

Account name or hash, RuneLite profile keys, credentials, chat,
collection log apart from your pets,
friends, clan data, other players, any player target,
market prices or valuations,
aggregate wealth,
storage other than the bank, Seed Vault, rune pouch, your house's costume room and STASH units,
how much membership you have left, and your exact position. Bank, Seed Vault and per-quest state appear only in schema 5's account
document, and everything listed for the character document only there, and only as described above.

The field lists are closed and documented in **[SCHEMA.md](SCHEMA.md)**,
with committed byte-exact examples:
[a ready snapshot](src/test/resources/facette-osrs-state-v5.json),
[a snapshot of a character whose worn items the client has not provided](src/test/resources/facette-osrs-state-v5-partial.json),
[a logged-out snapshot](src/test/resources/facette-osrs-state-v5-logged-out.json),
[an account document](src/test/resources/facette-osrs-account-v5.json) and
[a character document](src/test/resources/facette-osrs-character-v5.json).

## Where the files are written

On Windows, through RuneLite's managed file API:

```text
%USERPROFILE%\.runelite\plugin-data\facette-companion\state-v5.json
%USERPROFILE%\.runelite\plugin-data\facette-companion\account-v5.json
%USERPROFILE%\.runelite\plugin-data\facette-companion\character-v5.json
%USERPROFILE%\.runelite\plugin-data\facette-companion\notes-v1.json
```

On other platforms it is the same location relative to RuneLite's own data directory,
`~/.runelite/plugin-data/facette-companion/`.

Those are the only four documents the plugin writes. The bank plan, `bank-plan-v1.json` in the same
directory, is written by another program; the plugin never writes, changes or deletes it. Each one is first written to a temporary file
beside it, such as `account-v5-<random>.tmp`, and then moved into place, so a reader never sees a
half-written document. If RuneLite is closed in between, the temporary file can stay behind. Each
time the plugin writes, and at most about once a minute, it removes its own leftovers that are more
than a minute old, so a leftover is gone a minute or two after the plugin next publishes. Newer ones
are left alone because they may belong to another RuneLite client that is writing at that moment.
The plugin has RuneLite create the directory if it is missing, writes nothing inside your Old
School RuneScape installation, does not scan your filesystem beyond its own directory, and has no
configurable output path.

Earlier versions also wrote older copies of the state file, `state-v1.json` to `state-v4.json`. The plugin
removes any it finds in its own directory. The first versions wrote to `.runelite/facette`. If that
directory exists and the plugin's own directory does not yet, RuneLite moves the old directory
into place when the plugin first writes. Otherwise the old directory is left as it was and no
longer updated; you can delete it.

Values are resampled each game tick and the state file is written when they change, at most once a
second (60 times a minute, about 7 KB and never more than 24 KB each), plus a heartbeat at least every
two seconds so a reader can tell a live plugin from a stale file. If the game stops responding, the
plugin stops writing after about ten seconds. The account document (at most 256 KB)
and the character document (at most 24 KB) have no heartbeat: each is written only after a change, at
most once every two seconds. `notes-v1.json` (at most 256 KB), which is there only while you are logged
in, is written only after a change too, at most once every ten seconds. Every file is replaced whole
each time, so a reader never sees a half-written document.

## Stopping the export and removing the data

To stop the export, **disable the Facette Companion plugin** in RuneLite's plugin list. The plugin
queues one final snapshot on the way out, reporting `pluginActive: false`, `loggedIn: false`, and
every gameplay-derived field `null`, and then writes nothing further.

That final write is asynchronous and best-effort. It is handed to the plugin's own publisher thread
so that disabling the plugin never makes the client wait on the filesystem, and that thread is a
daemon, so it cannot hold the client open. Closing RuneLite is not disabling the plugin: RuneLite
does not stop plugins when it exits, so no final snapshot is written and the files stay at their
last active snapshot. If RuneLite is killed, no final snapshot is written either. In every one of those
cases the file simply stops being updated, so treat it as stale once `emittedAt` stops advancing
rather than waiting for an inactive snapshot that may never arrive. What the plugin never does is
report an orderly shutdown that did not happen.

To remove the exported data, delete the plugin's directory (and, if an earlier version left one,
`%USERPROFILE%\.runelite\facette`):

```text
%USERPROFILE%\.runelite\plugin-data\facette-companion
```

Deleting it removes the exported files, including the account, character and notes documents, and the bank plan
if there is one, and nothing else. It doesn't delete the characters' random IDs, which are in RuneLite's
settings: turn off [Remember each character](#remembering-each-character) to delete those, before you
disable the plugin. The ID is the one thing the plugin keeps, apart from the name of your
bank tag tab while the list is open over it. The plugin keeps no history, database, log
of your play, or copy of the data anywhere else. If the plugin is still enabled, it recreates the
directory and the files on its next publication.

## Contributor workflow

This section is for people working on the plugin. It is a development and review workflow, **not**
an installation path.

Requires JDK 11 (Eclipse Temurin recommended). The Gradle wrapper is included, so no separate
Gradle install is needed.

```sh
./gradlew clean test    # run the test suite
./gradlew clean build   # build the plugin
./gradlew run           # launch a RuneLite development client with the plugin loaded
```

Then enable **Facette Companion** in the client's plugin list and confirm that
`state-v5.json` appears at the path above. `account-v5.json` and
`character-v5.json` appear as the plugin starts, with nothing observed, and fill in a few seconds
after you log in.

If your account requires Jagex Account authorization for the development client, that is yours to
handle privately in your own environment. **Never paste an account credential, token, or session
file into an issue, a pull request, a log, or this repository.** The plugin and this contributor
workflow do not require account credentials to be placed in any of them.

See [CONTRIBUTING.md](CONTRIBUTING.md) for the boundaries a change has to stay inside.

## Reporting a problem

Open an issue. Before attaching a snapshot, read it and decide whether you are comfortable sharing
the gameplay state it contains. No file includes account identity or credentials, but each includes
the fields documented in [SCHEMA.md](SCHEMA.md), and `account-v5.json` includes your bank and Seed
Vault contents when you have opened them, your quest states, and your diary and Combat Achievement tier completion.
`character-v5.json` includes your Slayer rewards and block lists, your rune pouch, the general area you
were in, whether you are a member, what dropped for you, your active potions and spells, the rest of what is listed above for it, and your character's random ID, which is the same in every file you share from that character.
`notes-v1.json` includes what the other plugins listed above saved, with every name and note you typed in Inventory Setups.

## License and affiliation

Source code in this repository is licensed under the BSD 2-Clause License. See [LICENSE](LICENSE).

"Facette" and associated branding are not granted under this license.

Old School RuneScape is a trademark of Jagex Ltd. RuneLite is an independent open-source project.
Facette Companion is an independent third-party project and is **not affiliated with or endorsed
by Jagex Ltd. or the RuneLite project**.
