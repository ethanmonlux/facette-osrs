# Contributing

Thanks for looking at Facette Companion. [README.md](README.md) describes what the plugin does and
[SCHEMA.md](SCHEMA.md) is the exported contract.

## Building and testing

Requires **JDK 11** (Eclipse Temurin recommended). The Gradle wrapper is included.

```sh
./gradlew clean test    # run the test suite
./gradlew clean build   # compile and test
./gradlew run           # launch a RuneLite development client with the plugin loaded
```

The tests need no account, credential, network service, Facette installation, or game session.

## Plugin Hub build

The project is a standard RuneLite plugin at the repository root, declared as `build=standard` in
`runelite-plugin.properties`. The Plugin Hub replaces `build.gradle` and `settings.gradle` with its
own, compiling production sources against RuneLite, Lombok, and JetBrains annotations only. Your
change must build under that replacement, so production code cannot use anything the local build
file adds.

## Architecture

The plugin reads RuneLite client state on the client thread and writes one local JSON snapshot,
as `state-v5.json` in its RuneLite-managed directory, plus separately bounded files for the account, the character and what other plugins saved. A separately installed reader picks the files up on its own.

It keeps one thing: a random ID for each character, in RuneLite's own per-character settings, which one
setting turns off and deletes. `CharacterIds` is the only class that touches it.

`MapArea` is the only class that reads where the player is. It gives back the map region and the floor,
and the exact square never leaves it: not to a file, a log or another class.

`GameRecords` lists the variables in which the game keeps its own kill counts, tasks and spellbook, and
writes them down as they are.

`DailyClaims` does the same for ten daily claims, one line for each.

`LootTotals` adds up what dropped, by source, and keeps that inside a fixed size. It knows totals only.

`FightTotals` follows the monsters the player hits until they die or go, and adds up the kills by NPC id. It
has no special case for any monster: RuneLite's `NpcUtil` decides what is dying.

`WeeklyTears` notes when the game's count in Tears of Guthix starts to go up, and forgets it at logout.

`TimedEffects` reads which effects are on for the local player and works out when each ends. Every effect is
one line in one table, so taking one out is taking out its line there and in [SCHEMA.md](SCHEMA.md).

`BorrowedNotes` passes on what other RuneLite plugins saved in RuneLite's settings, and `NotesFile` writes it
to `notes-v1.json`. The table at the top says which plugins and keys, and it takes nothing else. It only reads,
and gives the lines no meaning: that is up to a reader.

One thing can come back. It is on by default, and one setting turns it off: a small plan file that a
program on the same PC writes, whose list the plugin shows in the open bank. `BankPlanFile` decides whether
a file counts, `BankWork` works out what is left to do, and `BankList` shows that through one tag in RuneLite's
Bank Tags, gives the player's own tag tab back afterwards, and tells the overlays what to write. They know the
plan only through `BankPlanSource`, so it can come from somewhere else without changing the rest. Nothing is
ever saved in Bank Tags' settings: `BankList` keeps the name of the player's tab in the plugin's own.

The plugin still never acts in the game: it performs no gameplay input, adds no menu entry, and makes no
network requests. Nothing in a plan can start anything but showing that list.

Keep contributions inside that shape.

## Changing the exported schema

Each file contains only the fields documented in [SCHEMA.md](SCHEMA.md). A future schema may add
fields after separate review, but contributors must not add them opportunistically.

Open an issue before writing the code. A schema change needs:

1. a version bump, since new fields, removed fields, renamed keys, changed types, changed
   nullability, and changed ordering are all schema changes;
2. [SCHEMA.md](SCHEMA.md) updated in the same change;
3. the affected fixtures under `src/test/resources/` regenerated, since tests hold the serializer
   and the fixtures to the same bytes;
4. coordination with the consuming application, which reads those fixtures as its contract.

## Dependencies

Adding, removing, or upgrading a dependency needs maintainer review first, so open an issue rather
than sending a pull request that adds one. Dependencies outside RuneLite's own transitives also
slow a Plugin Hub review, so the bar is high.

## Testing expectations

A meaningful behavior change needs a test. The existing suite pins lifecycle, privacy, and
concurrency behavior, including startup on a non-client thread, disable and re-enable, world hops,
logout nulling, shutdown bounds, stale-write refusal, and the closed schema. Those tests should not
get weaker. Avoid `Thread.sleep`; the suite is deterministic.

## CI and live validation

CI runs a Linux compile-and-unit-test job. It does not show that the plugin loads in a real
RuneLite client, that it behaves correctly on Windows, or that the exported file is produced and
consumed correctly in a live session. Manual validation against a real client covers that, and is
required before any publication.

## Reporting a security issue

Open an issue describing what you observed and how to reproduce it, or contact the maintainer
privately first if you prefer.

Never include an account credential, password, authentication token, session file, or other private
account material in a report, an issue, a pull request, or a log. Nothing here needs one.

Before attaching a snapshot, read it and decide whether you are comfortable sharing the gameplay
state it contains. No file includes account identity or credentials, but each includes the
gameplay fields documented in [SCHEMA.md](SCHEMA.md), and `account-v5.json` includes your bank and
Seed Vault contents when you have opened them, your quest states, and your diary and Combat Achievement tier completion.
`character-v5.json` includes your Slayer rewards and block lists, your rune pouch, what dropped for you, your active potions and spells, whether you are a member, the general area you
were in, the rest of what [SCHEMA.md](SCHEMA.md) lists for it, and your character's random ID, which is the same in every file you share from that character.
`notes-v1.json` includes what other plugins saved, with every name and note you typed in Inventory Setups.
