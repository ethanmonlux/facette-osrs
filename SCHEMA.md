# Facette Companion export schema

The plugin writes four JSON files, each replaced whole. This document is the complete contract for them, and
for the one file the plugin reads, [the bank plan](#the-bank-plan-file).

- **`state-v5.json`**: the character right now. Everything down to [Publication and freshness](#publication-and-freshness)
  describes it.
- **[`account-v5.json`](#account-v5json)**: what changes slowly or is large, such as the bank and the quests.
- **[`character-v5.json`](#character-v5json)**: the character's own progress, settings and totals.
- **[`notes-v1.json`](#notes-v1json)**: what other plugins saved.

| | `state-v5.json` | `account-v5.json` | `character-v5.json` |
|---|---|---|---|
| Path (Windows) | `%USERPROFILE%\.runelite\plugin-data\facette-companion\state-v5.json` | `%USERPROFILE%\.runelite\plugin-data\facette-companion\account-v5.json` | `%USERPROFILE%\.runelite\plugin-data\facette-companion\character-v5.json` |
| Path (other platforms) | `~/.runelite/plugin-data/facette-companion/state-v5.json` | `~/.runelite/plugin-data/facette-companion/account-v5.json` | `~/.runelite/plugin-data/facette-companion/character-v5.json` |
| Written by | RuneLite's managed file API (`Plugin.getPluginDirectory()`, internal name `facette-companion`) | the same |
| Cadence | every change, and a heartbeat at least every two seconds ([how often](#publication-and-freshness)) | only when an exported account observation changes, at most once every two seconds, plus one write as the plugin starts and one clearing write at a session end | as `account-v5.json`, for its own observations, plus one write at once when a switch changes |
| Maximum size | 32,768 bytes | 262,144 bytes | 24,576 bytes |
| Configurable | No | No | No |

All four are written by one plugin run with the same `instanceId`.

Seven committed files are the canonical byte examples, and a test fails if the serializer and any of
them disagree:

- [`src/test/resources/facette-osrs-state-v5.json`](src/test/resources/facette-osrs-state-v5.json), a ready snapshot referencing account revision 3
- [`src/test/resources/facette-osrs-state-v5-partial.json`](src/test/resources/facette-osrs-state-v5-partial.json), a logged-in character whose worn-items container the client has not provided (full inventory, nothing worn)
- [`src/test/resources/facette-osrs-state-v5-logged-out.json`](src/test/resources/facette-osrs-state-v5-logged-out.json), no player data
- [`src/test/resources/facette-osrs-account-v5.json`](src/test/resources/facette-osrs-account-v5.json), account revision 3 for the ready snapshot's character session
- [`src/test/resources/facette-osrs-account-v5-cleared.json`](src/test/resources/facette-osrs-account-v5-cleared.json), the clearing write at a session end
- [`src/test/resources/facette-osrs-character-v5.json`](src/test/resources/facette-osrs-character-v5.json), character revision 3 for the same character session, with made-up values
- [`src/test/resources/facette-osrs-character-v5-cleared.json`](src/test/resources/facette-osrs-character-v5-cleared.json), its clearing write at a session end

## Serialization rules

**`state-v5.json` contains only the fields documented below.** No other key appears in it. How a later
version may change a file is under [How formats change from now on](#how-formats-change-from-now-on).

**Key order is fixed** and matches the order of the sections and fields below. Each key is written
once, so a duplicate key cannot occur. Readers may rely on the order but do not have to.

**The document is bounded.** Every collection is fixed-size or bounded by a game enumeration, and
every exported string has a maximum length, so the document does not grow with play time. The
maximum size above is a write guard rather than the bound: the largest document the plugin can
produce is measured in the test suite and sits well below it.

**Serialization is deterministic.** The same state produces the same bytes, and collections follow
the game's own enumeration order.

## Envelope

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `schema` | integer | n/a | `5`. |
| `source` | string | n/a | Always `"runelite"`. |
| `instanceId` | string | 36 chars | A random UUID generated fresh each time the plugin starts. Not derived from your account, profile, machine, or game state; it only lets a reader notice a restart. |
| `seq` | integer | n/a | Increases by one for each snapshot that reached the file, starting at `0`. A refused or failed write does not consume a number, so the next attempt reuses it. |
| `emittedAt` | integer | n/a | Unix time in milliseconds when the snapshot was built. |

## `session`

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `session.pluginActive` | boolean | n/a | Whether the plugin is running. `false` only in the final snapshot queued as the plugin is disabled or the client shuts down. That snapshot is best-effort and is not guaranteed to be written; see [Session boundaries](#session-boundaries). |
| `session.gameState` | string | 32 chars | The RuneLite game-state name, for example `LOGGED_IN`, `LOGIN_SCREEN`, `LOGGING_IN`, `HOPPING`. |
| `session.loggedIn` | boolean | n/a | Whether the client is logged in and this run has sampled the session. Not a copy of `gameState`; see [Logged-in completeness](#logged-in-completeness). |
| `session.world` | integer or null | n/a | World number. |
| `session.combatLevel` | integer or null | n/a | Your combat level. `null` before the local player has resolved. |
| `session.trackingStartedAt` | integer or null | n/a | Unix time in milliseconds when this plugin instance established its comparison points for the current session. This is not your login time: enabling the plugin an hour into a session sets it to that moment. Never later than `emittedAt`. |
| `session.characterSessionId` | string or null | 36 chars | A random UUID minted when this plugin run first samples a logged-in character, and discarded at the next session boundary: logout, a new login, or a RuneScape profile change (for example moving between a standard and a seasonal world). A world hop or loading screen keeps it. Never derived from the account, its name, its hash, or RuneLite's profile key; two sessions of the same character get unrelated values. `null` whenever `pluginActive` is `false` or no session has been sampled. |

## `vitals`

| Field | Type | Meaning |
|---|---|---|
| `vitals.hitpointsCurrent` | integer or null | Current Hitpoints level, boosted or drained. |
| `vitals.hitpointsBase` | integer or null | Base Hitpoints level. |
| `vitals.prayerCurrent` | integer or null | Current Prayer points. |
| `vitals.prayerBase` | integer or null | Base Prayer level. |
| `vitals.runEnergyPercent` | integer or null | Run energy, `0` to `100`, normalized from the client's 1/100th-of-a-percent reading. |
| `vitals.specialAttackPercent` | integer or null | Special attack energy, `0` to `100`, normalized from the client's 1/10th-of-a-percent reading. |
| `vitals.weightKg` | integer or null | Weight in kilograms, negative when weight-reducing equipment outweighs what you carry. `null` when the client reports a value outside `-1000` to `1000000`, which is reported as unavailable rather than clamped. |

## `combat`

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `combat.attackStyle` | string or null | 32 chars | The selected attack style, lowercased, for example `accurate`, `aggressive`, `controlled`, `defensive`, `ranging`, `longrange`, `casting`. |
| `combat.activePrayers` | array of strings, or null | 32 chars each | Lowercase RuneLite prayer names for the active prayers, in RuneLite's prayer order, with no duplicates. An empty array means no prayer is active; `null` means the snapshot carries no player data. |
| `combat.target` | object or null | n/a | Populated only when the local player is interacting with an NPC. Otherwise `null`. |

`combat.attackStyle` is the game's own label, read from the style data for your equipped weapon.
It is `null` when no trustworthy reading exists, which is a normal state rather than an error: when
any step of that lookup fails, when the game's data marks the position as having no style, and for
the weapon categories the game's style enumeration has no entry for.

### `combat.target`, when present

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `target.kind` | string | n/a | Always `"npc"`. There is no other permitted kind. |
| `target.id` | integer | n/a | The NPC's identifier. |
| `target.name` | string or null | 48 chars | The NPC's display name, or `null` when it has none. |
| `target.combatLevel` | integer or null | n/a | The NPC's combat level, or `null` when it has none. |
| `target.healthRatio` | integer or null | n/a | The health the server transmits, in `healthScale` units. |
| `target.healthScale` | integer or null | n/a | The maximum `healthRatio` can be for this actor. |
| `target.dead` | boolean | n/a | The observable dead state of the actor. |

Only an NPC can appear as a target. A player target is never exported.

The document has `healthRatio` and `healthScale`, not exact target hitpoints. Both are present or
both are `null`, since a ratio without its scale means nothing. Both are `null` when the server
transmits no health for that actor, when the scale is non-positive, or when the ratio exceeds its
scale.

## `equipment`

`equipment.slots` is `null` when the snapshot carries no player data, and otherwise an array of
**exactly eleven** entries, always in this order:

`head`, `cape`, `amulet`, `weapon`, `body`, `shield`, `legs`, `gloves`, `boots`, `ring`, `ammo`

Each entry's `slot` label comes from this list rather than from the entry, so a slot name cannot
disagree with its position. The three RuneLite positions that exist only on the player model (arms,
hair, and jaw) are never read and never appear.

## `inventory`

| Field | Type | Meaning |
|---|---|---|
| `inventory.usedSlots` | integer or null | Inventory slots holding an item, `0` to `28`. Slot occupancy, never item quantity. |
| `inventory.freeSlots` | integer or null | Empty inventory slots. `usedSlots` and `freeSlots` always sum to `28`. |
| `inventory.slots` | array or null | **Exactly twenty-eight** entries, in ascending slot order `0` to `27`. Each entry's `slot` is written from its own position. |

## Item slot entries

Every equipment and inventory entry has the same four fields, in this order:

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `slot` | string or integer | n/a | The canonical slot name for equipment, or the position `0` to `27` for inventory. |
| `itemId` | integer or null | n/a | The item's identifier. |
| `quantity` | integer or null | n/a | The stack size. A stack of a million coins is still one occupied slot. |
| `name` | string or null | 48 chars | The item's name as the game reports it, for presentation only. |

An **empty** slot has `itemId`, `quantity`, and `name` all `null`. An **occupied** slot has an
`itemId` of `0` or greater and a positive `quantity`. There is nothing in between.

> **Decide occupancy from nullability, `itemId !== null`, never from `itemId > 0`.**

Item identity `0` is a real item, so a slot holding it is occupied and counts towards `usedSlots`.
The client's internal negative identity for an empty slot never appears here.

An occupied slot can carry `name: null` when the client has no name for the item. A blank name, and
the four characters the game cache uses to mean "no name", both become `null`. Identity is always
the numeric `itemId`; `name` is the item's members' name, so the same item reads the same on a free
and a members world. Item entries carry no price, value, Grand Exchange data, tradeability, examine
text, or artwork.

## `xp`

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `xp.lastSkill` | string or null | 24 chars | Lowercase name of the skill that most recently gained experience. |
| `xp.lastDelta` | integer or null | n/a | Size of that most recent gain. |
| `xp.lastChangedAt` | integer or null | n/a | Unix time in milliseconds of that gain. Never later than `emittedAt`. |
| `xp.skills` | array or null | 32 entries | One entry per skill that has gained experience during the current tracked session, in RuneLite's skill order. Possibly empty. |

Each `xp.skills` entry:

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `skill` | string | 24 chars | Lowercase skill name. |
| `gained` | integer | n/a | Experience gained in that skill during this tracked session. Always positive. |
| `lastDelta` | integer | n/a | That skill's most recent single gain. Always positive and never larger than `gained`. |
| `lastChangedAt` | integer | n/a | Unix time in milliseconds of that gain. Never later than `emittedAt`. |

## Session experience behavior

Every number under `xp` is a difference between two readings this plugin instance took itself:
experience gained during the current tracked session, not a lifetime total. Starting totals,
historical experience, level history, and the aggregate `overall` sentinel are not exported here.

Lifetime totals are exported, once, under [`skills`](#skills), where they are the client's own
current figures rather than anything this plugin accumulated. The two are kept apart deliberately:
`xp` is what happened while a reader was watching, and `skills` is where the account stands.

`xp.skills` is the only place anything accumulates. The other sections describe the game right now
and are replaced wholesale on the next sample.

**An observation for a skill with no comparison point yet is not reported as a gain.** Events carry
a running total rather than a delta, so an observation with nothing to subtract from can only set
the comparison point. This is not the common case: the first live sample of a session seeds a
comparison point for every skill from the client's current totals, including when the plugin is
enabled mid-session, so the next real gain is exported. A total of zero never becomes a comparison
point, because a skill can read zero while the client is still initializing.

**Experience arriving while the plugin is starting is preserved only when it can be measured.**
Startup runs on RuneLite's client thread, so events can arrive before a comparison point exists,
and those totals are retained. A retained window is exported only when it holds two or more
distinct increasing totals, since the span between them is the only measurable part: `gained`
receives the whole span and `lastDelta` only the most recent increase. A window holding exactly one
total exports nothing, and experience earned between the last retained total and the live seed is
absorbed into the baseline rather than exported. If the retained evidence disagrees with the total
the live client then reports, nothing is exported for that skill.

**Recency follows arrival order, not `lastChangedAt`.** Events arriving in one tick commonly share
a millisecond, and a backward clock adjustment would make an older event look newer. Arrival order
is not exported. Exported timestamps come from wall-clock time; publication intervals are measured
against a monotonic clock.

`instanceId` changes on every plugin start and `seq` restarts at `0` with it, so a lower `seq`
under a new `instanceId` is a restart rather than a rewind.

## `capabilities`

Always present, never `null`, and always carrying exactly one entry for each of these five groups, in this
order: `skills`, `account`, `quests`, `slayer`, `grandExchange`.

| Value | Meaning |
|---|---|
| `"supported"` | The producer read this group and the group is carrying its values. |
| `"unavailable"` | The producer could not read this group. Every field in it is `null`. |

**A group says `supported` exactly when it is carrying values.** Nothing is ever filled in with a
default or a last-known reading to make a group look supported, and no group is reported unavailable
while it holds a value. A test asserts both halves of that for every group.

**A group whose fresh read fails becomes unavailable immediately**, even mid-session with the player
still logged in. It does not keep what the last successful read saw. This is deliberately different
from equipment and inventory: a block the client will not answer for keeps its last value there, and
[`groups`](#groups) says `observed`, because blinking to empty would read as the player having taken
everything off.

**Groups fail independently.** One group the client would not answer for does not null the rest of
the document, and does not make the snapshot stop reporting player data. That is the whole reason
this block exists.

**Treat an unrecognized value as not supported.** A later schema may name a state this one does not,
so a reader should compare against `"supported"` rather than against `"unavailable"`.

Freshness is not one of the values. How old the document is, is what `emittedAt` answers; see
[Publication and freshness](#publication-and-freshness). When a group was read is in [`groups`](#groups).

## `skills`

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `skills.entries` | array or null | one per skill | One entry per skill the client enumerates, in the client's own skill order. |

Each entry:

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `skill` | string | 24 chars | Lowercase skill name, from the client's own enumeration. |
| `level` | integer | at least 1 | The base level, unaffected by boosts and drains. |
| `boostedLevel` | integer | n/a | The current level, boosted or drained. Equal to `level` when neither applies. |
| `xp` | integer | n/a | Lifetime experience in that skill, as the client reports it. |

This is not `xp.skills`. That collection carries differences between two readings this plugin took
itself during one session; this one carries the client's current totals. The two answer different
questions and are exported side by side.

The list is bounded by the client's own skill enumeration, so a skill added to the game grows it by
one entry and changes nothing else. **The set of skills is not fixed by this document** — read the
entries rather than assuming a count or an order beyond "the client's own".

`vitals.hitpointsCurrent` and `vitals.prayerCurrent` are the same readings as the `boostedLevel` of
the corresponding entries here, and `vitals.hitpointsBase` and `vitals.prayerBase` the same as their
`level`.

**One unreadable skill makes the whole group unavailable.** A skill whose level or experience the
client will not report cannot be told apart from a skill at zero, so `entries` becomes `null` rather
than carrying a list that looks complete.

**A base level of zero counts as unreadable.** Every skill starts at level 1, so zero is not a low
reading — it is the client's skill arrays before they have been filled in. A `boostedLevel` of zero
is real, because a skill can be drained to nothing, and an `xp` of zero is real, because an untrained
skill has none. Only the base level is treated this way.

## `account`

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `account.type` | string or null | 32 chars | The account mode's name, or `null` when the exporting build has no name for the reading. |
| `account.typeId` | integer or null | n/a | The client's own account-mode reading. |

The names this build knows are `normal`, `ironman`, `ultimate_ironman`, `hardcore_ironman`,
`group_ironman`, `hardcore_group_ironman`, and `unranked_group_ironman`.

**The reading is exported beside the name on purpose.** A mode this build has never heard of reaches
a reader as an identifier with a `null` name, rather than being rounded down to `normal`. The group
is still `supported` in that case, because the reading is real.

This is the account's **mode**, never its identity. No name, hash, handle, or anything else that
could say which account this is passes through here or anywhere else in the document.

## `quests`

| Field | Type | Meaning |
|---|---|---|
| `quests.points` | integer or null | Your quest point total. |

**Per-quest state is not part of this document.** Reading it means running one client script per
quest, over two hundred of them — a cost that grows with the game rather than with what the player
is doing — so this document carries only the quest point total, one variable read, on every sample.
Per-quest state is in [`account-v5.json`](#account-v5json), read in a
bounded batch per tick and rewritten only when a value changes.

## `slayer`

| Field | Type | Meaning |
|---|---|---|
| `slayer.remaining` | integer or null | Creatures remaining on the assigned task. `0` when no task is assigned. |
| `slayer.taskCreatureId` | integer or null | The assigned task's creature identifier, or `null` when no task is assigned. |
| `slayer.taskBossId` | integer or null | Which boss, on the boss task. `null` otherwise, and `null` when not reported. |
| `slayer.taskAreaId` | integer or null | Which area the task was assigned to, when it was. `null` otherwise, and `null` when not reported. |

The client reports the assigned creature only while a task is running, so **`taskCreatureId` is
`null` whenever `remaining` is `0`**. A `remaining` of `0` is a supported answer — "no task" — not an
unavailable group.

**In a `supported` group, a `null` `taskCreatureId` therefore means "no task".** A running task whose
creature will not read makes the whole group unavailable, with every field `null`, rather than
publishing the count on its own: the identifier is the only fact naming which task is running, and a
count beside a null identifier would be indistinguishable from the no-task state a reader is meant to
recognize. So a `supported` slayer group with `remaining` above `0` always carries an identifier.

Read the capability first. An `unavailable` slayer group also carries `null` in every field, and
those nulls say nothing about whether a task exists — reading one as "no task" is the mistake this
group is shaped to prevent.

**No task name is exported.** The client has no stable first-party mapping from the creature
identifier to a name, and the only other route to one is reading the chat, which this plugin does
not do. The identifier is the trustworthy fact; naming it belongs to the reader.

**`taskBossId`** is the game's boss variable (`VarbitID.SLAYER_TARGET_BOSSID`), exported as it reads.
It is carried only when the group is `supported`, `remaining` is above `0`, and `taskCreatureId` is
`98`, the game's boss task. On any other task it is `null` whatever the variable holds, because the
game leaves the last boss in that variable after the boss task ends. A boss task whose boss variable
will not read carries `null`, and the group stays `supported`: the task is still named by
`taskCreatureId`, and the boss is reported as not reported rather than guessed. Zero is exported as
zero, not as `null`. Whether a value names a boss is the reader's catalog to decide.

**`taskAreaId`** is the game's area variable (`VarPlayerID.SLAYER_AREA`), exported as it reads.
It is carried only when the group is `supported`, `remaining` is above `0`, and the reading is above
`0`. Zero is the game's "no area" (the same rule RuneLite's own Slayer plugin applies), so it is
`null`, never an area called zero.

**Neither ever decides whether the group is supported.** Both refine a task `taskCreatureId`
already names, so a missing boss or area is a `null` beside a supported group, never an unavailable
one. An `unavailable` group carries `null` in all four fields, and those nulls say nothing about any
of them. Logout, world hop, finishing a task, and a task changing all clear both keys on the same
sample as everything else in the group.

**No boss or area name is exported**, for the reason no task name is: there is no first-party name
this plugin can read without walking game data it does not otherwise touch. The identifiers are
the facts, and a reader names them from a catalog it trusts. An identifier the reader cannot name is
unknown, not a guess.

## `grandExchange`

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `grandExchange.slots` | array or null | one per slot | One entry per Grand Exchange slot the client exposes, in the client's own slot order. Eight today. |

Each entry:

| Field | Type | Bound | Meaning |
|---|---|---|---|
| `slot` | integer | n/a | The position, written from the entry's own place in the list. |
| `state` | string or null | 24 chars | Lowercase offer state: `empty`, `buying`, `bought`, `selling`, `sold`, `cancelled_buy`, `cancelled_sell`. `null` only for a slot the client would not answer for. |
| `itemId` | integer or null | n/a | The item the offer is for. |
| `price` | integer or null | n/a | The offer's own price per item, as you set it. |
| `totalQuantity` | integer or null | n/a | The whole quantity the offer is for. |
| `quantityTransacted` | integer or null | n/a | How much has changed hands so far: bought for a buy offer, sold for a sell offer. |
| `spent` | integer or null | n/a | Coins exchanged so far on this offer. |

**An `empty` slot carries its state and nothing else**; its other fields are all `null`. The client
reports zeros for a slot holding no offer, and a zero price or quantity is a claim about an offer
that does not exist. A slot whose readings contradict each other — more transacted than ordered, a
negative price — is exported with every field `null`, including `state`, rather than as an offer
carrying a figure that cannot be true.

These are **your own open offers**, read from the client's own view of them. No price guide, market
history, other player's trading, or valuation of anything you own is looked up or derived. The
client updates this view when the server tells it to, so it is your offers as the client currently
understands them rather than a live query.

`price` appears here and nowhere else in the document. A test pins that.

## `readiness`

| Field | Type | Meaning |
|---|---|---|
| `readiness.state` | string | `ready`, `partial`, `loading`, `logged_out`, or `inactive`. |
| `readiness.missing` | array of strings | The ordered subset of `combatLevel`, `vitals`, `combat`, `equipment`, `inventory` that is not current. Empty unless `state` is `partial` or `loading`. |

| `state` | When |
|---|---|
| `inactive` | `pluginActive` is `false`. |
| `logged_out` | `pluginActive` is `true` and `loggedIn` is `false` (login screen, loading, hopping, or not yet sampled). |
| `loading` | `loggedIn` is `true` and `missing` contains `combatLevel` or `vitals`. |
| `partial` | `loggedIn` is `true`, `missing` is not empty, and neither of the above. The character is recognized; the named groups are not current. |
| `ready` | `loggedIn` is `true` and `missing` is empty. |

The plugin logs, at info level, each change of `readiness.state` together with `missing`, and
never any part of the payload. That line is the diagnostic for a character that is logged in but
not fully read: it names the reading that is missing.

## `groups`

Always present, always carrying exactly one entry per group in this order: `vitals`, `combat`,
`equipment`, `inventory`, `skills`, `account`, `quests`, `slayer`, `grandExchange`. Each entry is
`{"availability": ..., "observedAt": ...}`.

| `availability` | Meaning | `observedAt` |
|---|---|---|
| `current` | Read on the latest sample, and every sample since `observedAt` read the same value. For a container that counts as empty by [the rule above](#logged-in-completeness): it still has not come. | the first sample that read the value it carries, or from which the container counts as empty |
| `observed` | Retained from an earlier sample; not re-read since. | the last sample that read it |
| `not_observed` | Not read since the character last came into view (login, world hop or loading screen). | `null` |
| `unavailable` | The latest read failed, or there is no session. | `null` |

`observedAt` is never later than `emittedAt` and never moves forward without a new read. A reader
must treat an unrecognized availability value as not current.

## `accountData`

`{"file":"account-v5.json","revision":N}`: the exact account revision that belongs to this snapshot. `null`
when none has been committed for this character session. See [`account-v5.json`](#account-v5json).

## Logged-in completeness

**Whenever `session.loggedIn` is `false`, every player-derived value is `null`**: every scalar,
`combat.activePrayers`, `combat.target`, `equipment.slots`, all three inventory fields, all four
experience fields, and every field of `skills`, `account`, `quests`, `slayer` and `grandExchange`. Every
entry in `capabilities` and `groups` is `unavailable`, with `observedAt: null`, `readiness.missing` is empty,
and `accountData` is `null`. Last known values are not carried past a logout, and the transition is atomic.

**`session.loggedIn` is `true` once the client is at `LOGGED_IN` and this run has sampled the session**: the
character is recognized. That is not the same question as which game state the client is in. For up to one
game tick after a login or world hop, `session.gameState` reads `LOGGED_IN` while `session.loggedIn` is still
`false`. A character with nothing worn, an empty backpack, no experience gained and no input since login is
`loggedIn: true` on its first sample, whatever containers the client has or has not provided.

**Whenever `loggedIn` is `true`**, `characterSessionId` and `trackingStartedAt` are non-null and
`world` is non-null. `xp` is there too. Every other player value follows its group:

| Group | Carried when | `null` when |
|---|---|---|
| `vitals` | the sample read it (`current`) | `unavailable` |
| `combat` | `activePrayers` was read (`current`) | `unavailable`; `attackStyle` and `target` are then `null` too |
| `equipment` | the client provided the worn-items container this sample (`current`), or did earlier since the character came into view and has not since (`observed`), or never did and it counts as empty by the rule below (`current`) | `not_observed`: the client has not provided the container since the character last came into view (login, world hop or loading screen), and the rule below doesn't apply |
| `inventory` | as `equipment`, for the backpack container | as `equipment` |
| `skills`, `account`, `quests`, `slayer`, `grandExchange` | the client answered: `supported` and `current` | `unavailable` |

**A container the client has not provided is reported as empty only by one rule.** RuneLite's
`Client.getItemContainer` is nullable, and nothing in its API distinguishes "not sent yet" from
"nothing in it". So the plugin first reports a missing container as `not_observed`, with `slots: null`,
and keeps the character recognized.

The rule: from the tenth game tick after a login or world hop (about six seconds) on, a backpack that
has not come is reported as twenty-eight empty entries, `current`, if the worn items have come. The
same holds the other way round: worn items that have not come are eleven empty entries if the backpack
has.

- **Why.** The game sends both within about a second of a login and leaves out the one with nothing in
  it. An empty backpack was seen to do that in a live game: the worn items came on the first tick, and
  the backpack never did, not even with the bank open. Nothing worn is taken to work the same way; that
  side has not been seen.
- **Neither has come.** Both stay `not_observed`, however long it takes. Nothing then shows that the
  game has sent them at all.
- **The count** starts again at a logout, a world hop and a RuneScape profile change. A loading screen
  doesn't restart it. If the plugin is switched on while logged in, it starts there.
- **The first real container** replaces the empty one at once, whenever it comes. A container that came
  since the login or hop and is no longer provided is never empty by this rule: it is `observed`, or
  `not_observed` after a loading screen.
- **The file doesn't mark it.** A reader may refuse a key or an availability it doesn't know, so an
  empty container looks the same whether the client provided it or this rule did.

A container the client provides with no items in it is a confirmed empty container: eleven or twenty-eight empty entries,
`current`. An empty container read in this session replaces any earlier populated one.

**`observed` is a retained reading, never a fresh one.** When a container the client provided
earlier stops being provided, the last reading stays, its `observedAt` becomes the last sample that
read it, and its availability becomes `observed`. It is never carried across a session boundary, a
world hop or a loading screen, and never refreshed by a heartbeat.

A snapshot with `loggedIn: true` can legitimately carry no attack style, no active prayers, no
target, empty equipment slots, an empty inventory, and no session experience. Those are real states,
and an empty array is not `null`.

## Session boundaries

| Event | Behaviour |
|---|---|
| Login | The first live sample establishes the session's experience comparison points and stamps `trackingStartedAt`. `loggedIn` becomes `true` with it, and [`readiness`](#readiness) says what is not read yet. |
| Logout | Every player-derived value is nulled in one atomic transition, and the session's comparison points and accumulated gains are discarded, so a later login cannot inherit them. Every group goes with them. |
| World hop | The session survives. Player-derived values, including every group, are nulled while the client is between states and re-read on the next live sample, but `xp.skills`, the latest-gain fields, and `trackingStartedAt` are kept. |
| Enabling mid-session | Comparison points are seeded from the client's current totals, so the next real gain is exported rather than consumed. `trackingStartedAt` is that moment, not the login. |
| Disable or shutdown | One final snapshot is queued with `pluginActive: false`, `loggedIn: false`, and every gameplay-derived field `null`. Nothing is written afterwards. That write is asynchronous and best-effort: it is handed to the plugin's own publisher thread so the client is never made to wait on the filesystem, and that thread is a daemon, so during an orderly client exit the JVM may terminate before the write completes and the file is left at its last active snapshot. Do not treat an inactive snapshot as guaranteed; fall back to the staleness rule in [Publication and freshness](#publication-and-freshness). |
| Client killed | No final snapshot is written. The file stays as it was and goes stale. |

Every login passes through the `LOGGING_IN` game state, which is what distinguishes a genuine
session boundary from a world hop or a loading screen.

## Publication and freshness

The plugin resamples each game tick and republishes when something changed, at most once a second, so a
change is in the file within about a second. An unchanged snapshot is republished at least every two
seconds as a heartbeat, measured against a monotonic clock so a system clock adjustment does not suspend
it. A reader can treat a file whose `emittedAt` has not advanced in appreciably more than two seconds as stale.
The plugin also stops writing when the game itself hasn't answered for about ten seconds, such as after a
crash that leaves the window open. It goes on when the game does.

That staleness rule is also how a reader learns the plugin has stopped. The final inactive snapshot
is best-effort and may never be written — see [Session boundaries](#session-boundaries) — so a reader
must not wait for `pluginActive: false` before concluding that a file is no longer live.

**How often each file is written, at most:**

| File | Writes | Size |
|---|---|---|
| `state-v5.json` | 60 a minute while things change, 40 a minute while nothing does | about 7 KB, at most 24 KB |
| `account-v5.json` | once every 2 seconds, only after a change | at most 256 KB |
| `character-v5.json` | once every 2 seconds, only after a change | at most 24 KB |
| `notes-v1.json` | once every 10 seconds, only after a change | at most 256 KB |

Each publication is written to a temporary file and then moved over the target, so **a reader that
opens the target sees either the previous snapshot or the new one, never a partial document.** No
partial-parse handling is needed.

That guarantee is about content, not availability. Where the filesystem supports `ATOMIC_MOVE` the
replacement is indivisible; otherwise it is a plain replacing move, and a reader can lose a race
with it and get a missing-file or sharing error. **Treat a failed open or a transient IO error as
"try again shortly", not as a fault.** A retry a few tens of milliseconds later succeeds.

## Schema history

- **Schemas 1 and 2** (`state-v1.json`, `state-v2.json`) were the prototypes, written until September 2026.
- **Schema 3** (`state-v3.json`) added skills, account mode, quest points, Slayer and the Grand Exchange slots,
  and **schema 4** (`state-v4.json`) the Slayer boss and area. Both were written beside schema 5 until January 2027.
- **None of them is written any more, and the plugin removes them** from its own directory when it opens it,
  with the temporary files of schemas 3 and 4, once they are more than a minute old. One that is in use goes at a later start.

The first versions wrote to `.runelite/facette`. The plugin
declares that directory as its `legacyDataDirectory`, so RuneLite moves it into the managed
directory when the plugin first opens it to write, if the managed directory does not exist yet.
The move takes everything in it, and the old state files are then removed as above, so a
reader watching `.runelite/facette` then finds its file gone rather than stale. When the managed
directory already exists, the old directory is left as it was and no longer updated, so a reader
still watching it sees its files go stale.

## How formats change from now on

1. **A small addition needs no new format.** It is a new section at the end of `character-v5.json`, where a reader
   ignores what it doesn't know. In `state-v5.json` and `account-v5.json` a new key goes after the known ones, and
   only once every active player has a Facette that reads past it: an older one refuses the whole file for one
   unknown key.
2. **A change that would break a reader is a new file beside the old one**, never a change inside it.
3. **Facette learns to read the new file first, and that Facette is out before the plugin is.** A plugin update
   reaches everybody within about a day by itself. A Facette update doesn't.
4. **The old file goes when no active player needs it.** One plugin update then stops writing it and removes what
   is left of it.

## The other files

### `account-v5.json`

```
{"schema":5,"source":"runelite","kind":"account","instanceId":…,"characterSessionId":…,"revision":N,"writtenAt":…,
 "bank":{…},"seedVault":{…},"questStates":{…},"diaries":{…},"combatAchievements":{…}}
```

| Field | Type | Meaning |
|---|---|---|
| `schema`, `source` | | `5`, `"runelite"`. |
| `kind` | string | Always `"account"`. |
| `instanceId` | string | The plugin run that wrote it; equal to the `state-v5.json` it belongs to. |
| `characterSessionId` | string or null | The character session these observations belong to. `null` only in the clearing write. |
| `revision` | integer | Increases by one for every account document this run commits, starting at `1`. Never reused within an `instanceId`. |
| `writtenAt` | integer | Unix time in milliseconds when this revision was built. Not an observation time. |

**Association is exact.** A reader uses an account document only when `state-v5.json` is the
selected source, its `accountData.revision` equals this document's `revision`, and both carry the
same `instanceId` and the same non-null `characterSessionId`. Anything else (an older revision, a
newer one the state file does not reference yet, a different run, a different or ended session) is
not used. The account file is always committed before the state file that references it, so a
state file never references a revision that is not on disk yet. A reader that loses a race (reads
the state file, then a newer account revision) finds no exact pairing and uses no account
document until the next state publication, normally within about a second.

At a session boundary (logout, a RuneScape profile change, or disabling the plugin) the plugin
commits one clearing revision with `characterSessionId: null` and every group `not_observed`, so a
previous character's bank does not remain on disk as if current. Nothing in this file survives into
the next character session.

If RuneLite closes, crashes or is killed while a character is logged in, the clearing write may
not happen (RuneLite does not stop plugins on exit) and the last revision can stay on disk. Its `instanceId` belongs to a run that has ended, so
no state file of a later run references it. When the plugin next starts and can write its managed
directory, its first account write replaces the file, on its first publication (retried until it
succeeds), with a revision of the new run in which every group
is `not_observed`.

**These groups are optional.** None of them is part of `readiness`, and none can make
`loggedIn` false.

#### `bank` and `seedVault`

| Field | Type | Meaning |
|---|---|---|
| `availability` | string | `observed`, `not_observed`, or `unavailable`. |
| `observedAt` | integer or null | When the game last delivered this container's contents in this character session. |
| `items` | array or null | Container order, empty positions omitted. At most 1,600 entries for `bank` and 1,000 for `seedVault`. |

Each item is `{"itemId": int, "quantity": int, "kind": "item" | "placeholder" | "filler"}`.
`kind` is `filler` for the bank filler item (id `20594`), `placeholder` when the item's own
composition is a placeholder variant (`ItemComposition.getPlaceholderTemplateId() != -1`; its
`quantity` is the client's, normally `0`), and `item` otherwise. `itemId` is always the raw id the
container holds; a placeholder's id is the placeholder variant's id, not the real item's.

The plugin never opens either interface. It records the container when the game delivers it, which
happens when the player opens the bank or the Seed Vault themselves, and when its contents change
while open. **Until that happens in this character session the group is `not_observed`**, which
says nothing about what the bank holds. A delivered container with no items is a confirmed empty
container: `items: []`. Closing the interface keeps the last observation and its original
`observedAt`; reopening it records a new one. A container over its bound becomes `unavailable` with
`items: null`, never truncated.

Neither group is a statement of everything the account owns: other storage, the Grand Exchange,
group storage and items held elsewhere are not included.

#### `questStates`

| Field | Type | Meaning |
|---|---|---|
| `availability` | string | `current`, `partial`, or `not_observed`. |
| `observedAt` | integer or null | The latest read that changed an entry or completed the first pass. Every read since found the same values. |
| `catalogueSize` | integer | The number of quests in the RuneLite `Quest` enumeration this build was compiled against. |
| `entries` | array or null | One entry per quest read so far, in catalogue order. At most 400. |

Each entry is `{"questId": int, "name": string (64 chars), "state": "not_started" | "in_progress" | "finished" | "unavailable"}`.
`questId` and `name` are RuneLite's `Quest.getId()` and `Quest.getName()`. `state` is RuneLite's
`Quest.getState(client)`, which runs the game's own read-only quest-status script; `unavailable`
means RuneLite's read threw or returned no state for that quest, and is never reported as
`not_started`. A value RuneLite does return is reported as RuneLite maps it.

Reads are bounded: at most 24 quests are read on a game tick, round-robin, so a complete pass of the
catalogue takes about ten ticks and never runs on the publication thread. Until the first complete
pass of a character session finishes, the group is `partial` and lists only the quests read so far.
Reading starts on the second game tick of a session and only while the skill group is current,
which is the signal that the login variable sync has arrived.

#### `diaries`

| Field | Type | Meaning |
|---|---|---|
| `availability` | string | `current` or `not_observed`. |
| `observedAt` | integer or null | When the current values were first read. |
| `regions` | array or null | Exactly twelve entries in this order: `ardougne`, `desert`, `falador`, `fremennik`, `kandarin`, `karamja`, `kourend`, `lumbridge`, `morytania`, `varrock`, `western`, `wilderness`. |

Each region is `{"region": string, "easy": bool, "medium": bool, "hard": bool, "elite": bool}`.
Each boolean is the game's own tier-completion variable, as named by RuneLite's `Varbits.DIARY_*`
constants (`*_DIARY_<TIER>_COMPLETE` in the game-value tables). For Karamja easy, medium and hard
(`ATJUN_<TIER>_DONE`) the variable reads `1` while a tier is only started and `2` once complete, so
only `2` is `true`; every other variable is `1` for complete. **This is tier completion only.** It
is not a claim that a reward was claimed. Single tasks are in [`records`](#records).

#### `combatAchievements`

| Field | Type | Meaning |
|---|---|---|
| `availability` | string | `current` or `not_observed`. |
| `observedAt` | integer or null | When the current values were first read. |
| `tiers` | array or null | Exactly six entries: `easy`, `medium`, `hard`, `elite`, `master`, `grandmaster`. |
| `points` | null | Always `null` in this revision. The current RuneLite API documents no Combat Achievement points variable, so points are not exported rather than derived. |

Each tier is `{"tier": string, "completed": bool}`, `true` exactly when the game's
`CA_TIER_STATUS_<TIER>` variable reads `2`, which RuneLite documents as completed. Any other value is
`false`. Single tasks are in [`records`](#records).

Diaries and Combat Achievements are re-read every ten game ticks while the conditions for quest
reads hold. A change is written within one refresh and one account write interval.

### `character-v5.json`

```
{"schema":5,"source":"runelite","kind":"character","instanceId":…,"characterSessionId":…,"revision":N,"writtenAt":…,
 "slayerRewards":{…},"runePouch":{…},"identity":{…},"slayerTask":{…},"settings":{…},"place":{…},"membership":{…},"loot":{…},"effects":{…}, …}
```

It is a file of its own because a reader of `state-v5.json` or `account-v5.json` may refuse a
document that carries a key it does not know. Those two are unchanged, and a reader that has not
moved never opens this one.

| Field | Type | Meaning |
|---|---|---|
| `schema`, `source` | | `5`, `"runelite"`. |
| `kind` | string | Always `"character"`. |
| `instanceId` | string | The plugin run that wrote it. |
| `characterSessionId` | string or null | The character session these observations belong to. `null` when there is none: the clearing write, and the write as the plugin starts before a login. |
| `revision` | integer | Increases by one for every character document this run commits, starting at `1`. Counted apart from `account-v5.json`'s. |
| `writtenAt` | integer | Unix time in milliseconds when this revision was built. Not an observation time. |

**How to match it.** Use it only when `state-v5.json` is the selected source and both carry the same
`instanceId` and the same non-null `characterSessionId`. Nothing else is needed: `state-v5.json`
does not reference this file, because that would add a key to it.

**A reader must ignore top-level sections it does not know after `runePouch`.** A later version may
add one there without another file. Everything up to and including `runePouch` is closed: no other
key appears in it, and key order is fixed. [`identity`](#identity), [`slayerTask`](#slayertask),
[`settings`](#settings), [`place`](#place), [`membership`](#membership), [`loot`](#loot) and [`effects`](#effects) were added after it, in that order, so a reader must also cope with a document
that lacks them. Any section after `effects` has its own heading below, with an example of it there rather
than in the committed files.

Every section except `identity` and `settings` carries `availability` and `observedAt`:

| `availability` | Meaning | `observedAt` |
|---|---|---|
| `current` | Read in this character session. `0` and `[]` mean the game says none. | when the current values were first read |
| `not_observed` | Not read yet, or there is no session. It says nothing about what the character has. | `null` |
| `unavailable` | The latest read gave a value that cannot be true, or a rune the game's own list does not name. | `null` |
| `off` | Only `loot`: the player has switched it off. | `null` |

**In `not_observed`, `unavailable` and `off`, every other field of the group is `null`**, lists and nested
objects included. A reader must treat an unrecognized availability value as not current.

These groups are plain reads, under the conditions for quest reads above: `slayerRewards` every
ten game ticks, `runePouch`, `slayerTask`, `place` and `effects` every tick. `membership` is read every tick from a
login's first one, without waiting for those conditions. `loot` is not read: RuneLite reports it. A session boundary, a run that ends without its clearing
write, and the first write of the next run are handled as for `account-v5.json`. A world hop keeps
the document, apart from `effects` and what a section below says it drops. Every section is optional: none is part of `readiness`, and a failure to write this
file never stops the others.

#### `slayerRewards`

| Field | Type | Meaning | Source |
|---|---|---|---|
| `points` | integer or null | Slayer reward points. | `VarbitID.SLAYER_POINTS` |
| `masterId` | integer or null | The master who gave the last task. In a `current` group, `null` means no master has given one yet. | `VarbitID.SLAYER_MASTER` |
| `tasksCompleted` | object or null | `{"standard": int, "wilderness": int, "mortimer": int}`: the game's three streaks of completed tasks, which it keeps apart. | `VarbitID.SLAYER_TASKS_COMPLETED`, `VarbitID.SLAYER_WILDERNESS_TASKS_COMPLETED`, `VarPlayerID.SLAYER_MORTIMER_TASKS_COMPLETED` |
| `unlocks` | array or null | The ids of the rewards unlocked, ascending, `0` to `95`. Bit `n` of the first variable is unlock `n`, of the second `32 + n`, of the third `64 + n`. | `VarPlayerID.SLAYER_REWARDS_UNLOCKS`, `SLAYER_REWARDS_UNLOCKS1`, `SLAYER_REWARDS_UNLOCKS2` |
| `blocked` | array or null | Exactly nine entries, `{"masterId": int, "taskIds": [int]}`, for masters `1`, `2`, `3`, `4`, `5`, `6`, `7`, `8`, `10` in that order. | `VarbitID.SLAYER_BLOCKED_<MASTER>_<SLOT>` |

The masters are `1` Turael, `2` Mazchna, `3` Vannaka, `4` Chaeldar, `5` Duradel, `6` Nieve,
`7` Krystilia, `8` Konar, `9` Spria and `10` Mortimer. Only the number is exported. Spria shares
Turael's block list, so `9` has no entry in `blocked`.

`taskIds` are the same identifiers as `slayer.taskCreatureId`, `1` to `255`, in slot order with
empty slots left out: up to six slots and then the diary slot, or up to two for Mortimer.

No unlock, task or cost is named, and a stored task is not exported: the client only knows it while
the rewards window is open.

#### `runePouch`

| Field | Type | Meaning | Source |
|---|---|---|---|
| `runes` | array or null | Up to six `{"itemId": int, "quantity": int}`, in slot order with empty slots left out. | `VarbitID.RUNE_POUCH_TYPE_1` to `_6` and `RUNE_POUCH_QUANTITY_1` to `_6` |

The game stores a rune type rather than an item. `itemId` is what the game's own list
(`EnumID.RUNEPOUCH_RUNE`) gives for it. A type that list does not answer for makes the group
`unavailable`, never a shorter list.

#### `identity`

| Field | Type | Meaning |
|---|---|---|
| `availability` | string | `current` with an ID, otherwise `not_observed`. |
| `characterId` | string (36 chars) or null | A random UUID, canonical and lowercase, the same at every login of this character. |

The plugin makes the ID the first time it sees a character and keeps it in RuneLite's own per-character
settings, group `facette-companion`, key `characterId`. It is not derived from the account, its name, its
hash or RuneLite's profile key, and none of those is read for it.

**The ID belongs to one character on one kind of world.** RuneLite keeps separate settings for a seasonal
or Deadman world, for example, so the same character has another ID there.

**It is not proof of who someone is.** Any program on the PC can read or write these files.

**A missing or changed ID means "unknown character", never "the last one".** It is `null` while nobody is
logged in, in every clearing document, for the first moments of a login until RuneLite has its settings for
the character, and for as long as the player has **Remember each character** off. Turning that off deletes
every ID, and turning it on again makes new ones. A character met for the first time shortly before
RuneLite is killed can also get a new one, because RuneLite saves its settings every few minutes.

#### `slayerTask`

| Field | Type | Meaning | Source |
|---|---|---|---|
| `assigned` | integer or null | How many the current task started with. In a `current` group, `null` means there is no task, or the game gives no starting amount for it. | `VarPlayerID.SLAYER_COUNT_ORIGINAL`, and `VarPlayerID.SLAYER_COUNT` for whether there is a task |

With `slayer.remaining` in `state-v5.json` it says "55 of 160". The two files are written apart, so for
about two seconds after a new task this one can still describe the old one.

#### `settings`

| Field | Type | Meaning |
|---|---|---|
| `bankHighlights` | boolean | Whether **Show your list in the bank** is on. |
| `rememberCharacter` | boolean | Whether **Remember each character** is on. |
| `area` | boolean | Whether **Share your area** is on. |
| `loot` | boolean | Whether **Share your loot** is on. |
| `notes` | boolean | Whether **Share notes from other plugins** is on. |

Always `true` or `false`, never `null`, in a clearing document too, so "off" and "not read yet" never look
the same. The document is written again when a switch changes, logged in or not. A reader can't change a
switch. A later version may add a key here for a new switch, or leave one out with its switch, so ignore
a key you do not know and treat a missing one as unknown.

A later version that understands more of [the bank plan file](#the-bank-plan-file) says so with a new key
here. No such key means that it reads what this document describes.

#### `place`

The general area the character is in, anywhere in the game.

| Field | Type | Meaning | Source |
|---|---|---|---|
| `observedAt` | integer or null | When this region or floor was entered. With a `null` region in a `current` group, since when it is not known. A change of `wilderness` alone keeps it. | |
| `region` | integer or null | The map region, a block of 64 by 64 squares: `0` to `65535`. In a `current` group, `null` means not known. | `WorldPoint.getRegionID()` |
| `floor` | integer or null | `0` to `3`, and `null` exactly when `region` is. | `WorldPoint.getPlane()` |
| `wilderness` | boolean or null | Whether the character is in the Wilderness. Never which level. | `VarbitID.INSIDE_WILDERNESS` |

The exact square is worked out inside RuneLite and never written: no coordinates, no place within the
region, no path, no earlier regions, and nothing about another player.

**Be ready for any region, `null` included.** The plugin has no list of regions and gives no names. A
region a reader has no name for says nothing.

A new region or floor counts after five game ticks in a row in it, about three seconds, so walking along a
border does not flicker. Until the first one counts, it is `null`. When the game can't say, it is `null` at
once, never the last region. `wilderness` changes at once. During a loading screen or a world hop nothing
is read and the document stays as it was.

In a private copy, such as a boss's lair, it is the region that was copied. On a boat it is the region the
boat is in.

**A region can't tell everything.** Two levels of one dungeon can share a region and a floor, and one region
can hold a dungeon's end and its neighbour, such as `12698` for Edgeville Dungeon and Varrock Sewers, or
`13623` for the Slayer Tower and the path at its door. Use the wider name there, or none.

With **Share your area** off, the position is not read at all and the group is `not_observed`.

**It is for planning and for how long things take.** Never use it for a live cue in a fight about where to
stand, what to pray or where multicombat starts.

#### `membership`

| Field | Type | Meaning | Source |
|---|---|---|---|
| `member` | boolean or null | `true`: this character is a member. In a `current` group, `null` means not known. | `VarPlayerID.ACCOUNT_CREDIT` above `0` |
| `membersWorld` | boolean or null | Whether the world it is on is a members' one. | `Client.getWorldType()` |

A member on a free world can't use members' things there, so a reader needs both.

**`member` is never `false` today.** The game's `0` can mean a free character or "not sent yet", and no
free character has been seen yet to tell those apart. So `0` is `null`, on any world. Take `null` as "ask,
or don't assume", never as "not a member". A later version may write `false` here, so be ready for it.

How much membership is left is never written, logged or kept. A world hop keeps the group until the first
tick on the new world.

#### `records`

What the game itself keeps for the character, in the game's own variables. It comes after `effects`.

```
{"availability":"current","observedAt":1770000001200,"counts":[[1502,3],[1514,12],[1522,1]],
 "combatAchievementTasks":[5,0,0,0,524288,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0],
 "diaryTasks":[[1196,-2147483648],[1197,0],[1198,0],[1199,0],[1186,0],[1187,0],[1184,0],[1185,0],
  [1178,0],[1179,0],[1000,0],[1001,0],[1002,0],[2085,0],[2086,0],[2087,0],
  [1194,0],[1195,0],[1180,0],[1181,0],[1176,6],[1177,0],[1182,0],[1183,0],
  [1192,0],[1193,0],[1719,65],[1720,0],[1721,0],[1722,0],[1723,0],[1724,0]],
 "spellbook":1}
```

| Field | Type | Meaning | Source |
|---|---|---|---|
| `counts` | array or null | The game's own totals of kills and completions above `0`, each as `[variable, number]`. | 82 of `VarPlayerID.TOTAL_*`: 67 `*_KILLS`, and the raids, the Gauntlet, Barrows, Moons and minigames |
| `combatAchievementTasks` | array or null | Exactly 21 numbers. Task `n` is bit `n % 32` of number `n / 32`, and a set bit means done. | `VarPlayerID.CA_TASK_COMPLETED_0` to `_20` |
| `diaryTasks` | array or null | Exactly 32 entries in a fixed order, each as `[variable, number]`, zeros included. | `VarPlayerID.<REGION>_ACHIEVEMENT_DIARY` and `2`, Kourend's three, `ATJUN_TASKS_1` to `_3` for Karamja, and the six `ACHIEVEMENT_DIARY_TASKCOUNTS` |
| `spellbook` | integer or null | The spellbook the character is on, as the game numbers it: `0` to `3`. | `VarbitID.SPELLBOOK` |

**The numbers are the game's, as they are,** and the plugin gives none of them a name. A variable's number
is its value in RuneLite's `VarPlayerID`. The task variables hold separate bits, so a negative one only has
its top bit set.

**A count that is missing means "0, or the game hasn't said",** never "not killed". Totals of something
smaller than a kill or a completion, such as Colosseum waves, delve levels and speedruns, are not in it.

It is read every ten game ticks, under the conditions for quest reads above. No window has to be open. A
world hop keeps it. A logout, a profile change and disabling the plugin clear it.

#### `dailies`

What the character has claimed, bought or used today, in the game's own numbers. It comes after `effects`.

```
{"availability":"current","observedAt":1770000001200,"values":{"herbBoxes":15,"battlestaves":1,
 "lundailRunes":0,"bonemeal":13,"essence":0,"sand":0,"explorerRingAlchs":30,"flax":0,"ogreArrows":0,"dynamite":0}}
```

| Word | Meaning | Source |
|---|---|---|
| `herbBoxes` | Herb boxes bought | `VarbitID.NZONE_HERBBOXES_PURCHASED` |
| `battlestaves` | Battlestaves from Zaff, above `0` once claimed | `VarbitID.ZAFF_LAST_CLAIMED` |
| `lundailRunes` | Runes from Lundail, above `0` once claimed | `VarbitID.LUNDAIL_LAST_CLAIMED` |
| `bonemeal` | How much bonemeal and slime was claimed | `VarbitID.MORYTANIA_SLIME_CLAIMED` |
| `essence` | Pure essence, above `0` once claimed | `VarbitID.ARDOUGNE_FREE_ESSENCE` |
| `sand` | Buckets of sand, above `0` once claimed | `VarbitID.YANILLE_SAND_CLAIMED` |
| `explorerRingAlchs` | Free alchemy casts used with the explorer's ring | `VarbitID.LUMBRIDGE_FREE_ALCHS` |
| `flax` | Flax, above `0` once claimed | `VarbitID.SEERS_FREE_FLAX` |
| `ogreArrows` | Ogre arrows from Rantz, above `0` once claimed | `VarbitID.WESTERN_RANTZ_ARROWS` |
| `dynamite` | Dynamite, above `0` once claimed | `VarbitID.KOUREND_FREE_DYNAMITE` |

**The game's day changes at midnight UTC,** and a value can stay as it was until the next login. So values with
an `observedAt` from before that midnight are yesterday's. A claim that leaves the same number there as
yesterday's, without a login in between, can't be seen. Whether the character has unlocked a claim isn't
here: that depends on its diaries and quests.

`values` is `null` unless the group is `current`. Ignore a word you don't know, and treat a missing one as
unknown. It is read every ten game ticks, under the conditions for quest reads above, and not within two ticks
of a world hop. A hop keeps it. A logout, a profile change and disabling the plugin clear it.

#### `loot`

What dropped for the player in this login, as totals for each monster or person it came from. It is what
dropped, not what was picked up.

| Field | Type | Meaning | Source |
|---|---|---|---|
| `observedAt` | integer or null | When the latest loot was added. | |
| `complete` | boolean or null | `false` once something was left out for lack of room, and from then on in this login. | |
| `sources` | array or null | One entry for each source, the one seen longest ago first. | RuneLite's `ServerNpcLoot` |

Each source is `{"npcId": int, "drops": int, "items": [{"itemId": int, "quantity": int}]}`, with each item
once. `npcId` is the monster or the person pickpocketed. `drops` is how many times loot came from it,
**not how many were killed**: the game doesn't report a kill that drops nothing. A total that would pass
`2147483647` stops there.

**There is a fixed amount of room:** at most 4,800 bytes for the section as written, and at most 120 item
lines. When it runs out, the source seen longest ago goes. If one source alone is too big, its last items
go. Either one counts from nothing if it drops again, so a total can go down, and with `complete` `false`
a total can be too low.

It is `not_observed` until the first loot of the login. Counting starts at the login's second game tick, or
when the plugin or the switch is turned on, and `complete` says nothing about loot from before that. A
world hop keeps the totals. A logout, a profile change and disabling the plugin clear them.

Chests, raids, clue caskets and minigame rewards are not in it, and neither is anything gathered, such as
ore or fish. There are no single drops, no times of them, no prices and no names.

With **Share your loot** off, nothing is counted, the totals are dropped and the group is `off`.

#### `fights`

The monsters the player hit in this login that then died, as totals for each NPC id, and the one being
fought now. It comes after `effects`.

```
{"availability":"current","observedAt":1770000058800,"complete":true,
 "now":{"npcId":7275,"startedAt":1770000058800},
 "killed":[{"npcId":3,"kills":1,"shared":0,"lastAt":1770000003000,"lastTicks":2},
  {"npcId":7275,"kills":2,"shared":1,"lastAt":1770000056400,"lastTicks":41}]}
```

| Field | Type | Meaning |
|---|---|---|
| `observedAt` | integer or null | When anything in it last changed. |
| `complete` | boolean or null | `false` once something was left out for lack of room, and from then on in this login. |
| `now` | object or null | `{"npcId": int, "startedAt": int}`: of the monsters the player has hit in the last 100 game ticks, the one being fought longest, and when the player first hit it. `null` when there is none. |
| `killed` | array or null | One entry for each NPC id, the one killed longest ago first. |

Each entry of `killed` is:

| Field | Type | Meaning |
|---|---|---|
| `npcId` | integer | The id it had at the player's first hit. A monster that changes form is one fight and one kill. |
| `kills` | integer | How many the player hit at least once that then died. |
| `shared` | integer | How many of those somebody else also hit, before or after the player. |
| `lastAt` | integer | When the latest one died. |
| `lastTicks` | integer | Game ticks from the player's first hit on the latest one to its death. |

**A kill means that the player hit it, a 0 included, and it died.** It counts when poison or somebody else
hit it last. One that only others hit is never counted. In a group this doesn't say who the game gives the
kill to.

**How it is read.** A fight starts with RuneLite's `HitsplatApplied` and is followed until that
monster goes, also when its id changes. Every game tick RuneLite's `NpcUtil.isDying` says whether it is dying, and `NpcDespawned` says when it
goes. One that goes alive was left behind, and isn't counted. Hits on a body start nothing.

**A few monsters die with health left,** such as rockslugs. They count when RuneLite reports loot from the
same id within five game ticks of going, so only with **Share your loot** on.

**A monster can count without being finished off.** A gargoyle left at 0 health counts once it is out of
sight.

**There is a fixed amount of room:** at most 12 entries, and at most 1,200 bytes for the section as written.
When it runs out, the one killed longest ago goes, and counts from nothing if it is killed again.

It is `not_observed` until the player's first hit of the login, or the first after the plugin is turned on.
A world hop or a lost connection keeps the totals and forgets the fights going on. A logout, a profile change
and disabling the plugin clear it. There is no list of single kills, no name and nothing about who else was
there.

#### `weekly`

When the character was last seen collecting in Tears of Guthix in this login. It comes after `effects`.

```
{"availability":"current","observedAt":1770000001800,"tearsOfGuthixAt":1770000001800}
```

| Field | Type | Meaning | Source |
|---|---|---|---|
| `tearsOfGuthixAt` | integer or null | When the count of tears first went up in the latest visit seen. | `VarbitID.TOG_TEARS_COLLECTED` |

**`null` in a `current` group means "not seen in this login",** never "not done". The plugin remembers nothing
from one login to the next, so a reader that wants to know when the next visit is has to remember the time
itself. The weekly wait itself isn't in the file.

It is read every game tick, under the conditions for quest reads above, and not within two ticks of a world
hop. The first count after a login, a hop or a lost connection is only where it starts from. A visit ends when
the count goes back to `0`. A login in the middle of a visit gives the time of the first rise after it. A hop
keeps the time. A logout, a profile change and disabling the plugin clear it.

#### `questStages`

How far along each quest in progress is, as the game's own number. It comes after `effects`.

```
{"availability":"current","observedAt":1770000004200,"values":[[1,20],[130,3]]}
```

| Field | Type | Meaning | Source |
|---|---|---|---|
| `values` | array or null | One `[questId, number]` for each quest in progress, in the order of their ids. `[]` means that none has been found. | The game's `quest_progress_get`, script `4024`, for quests that are in progress only |

`questId` is the one in `questStates` in [`account-v5.json`](#account-v5json). **What a number means is
different for every quest, and isn't in the file.** A higher one is mostly further along. A quest in progress
that is missing here has no number that could be read. That never means that it hasn't started: its state in
`questStates` is what counts.

It is read right after each quest's state, a few quests every game tick, so for about ten ticks after a login
some can still be missing. A number can be about ten ticks old. At most 100 quests and 1,500 bytes, and
those with the highest ids are left out first. A world hop keeps it. A logout, a profile change and disabling
the plugin clear it.

#### `effects`

Which timed effects are on for the player's own character now, and when each ends. It gives facts only: what
to say about them, and when, is up to a reader.

| Field | Type | Meaning |
|---|---|---|
| `observedAt` | integer or null | When the list last changed. |
| `active` | array or null | One `{"id": string, "endsAt": int or null, "amount": int or null}` for each effect that is on, each `id` once. `[]` means that none is. |

- **`id`** is one of the words below. Ignore one you don't know: a later version may add one or leave one out.
- **`endsAt`** is when it ends, as Unix time in milliseconds on this PC's clock. `null` means that it is on
  and the game doesn't say for how long.
- **`amount`** is the number of cannonballs loaded, for `cannon`. `null` for every other effect.

| `id` | Effect | Game ticks for one unit | Source |
|---|---|---|---|
| `poison` | Poisoned | on or off | `VarPlayerID.POISON` from `1` to `999999` |
| `venom` | Envenomed | on or off | `VarPlayerID.POISON` from `1000000` |
| `antipoison` | Protected from poison | 30 | `VarPlayerID.POISON` below `0` |
| `antivenom` | Protected from venom | 30 | `VarPlayerID.POISON` below `-38` |
| `antifire` | Antifire | 30 | `VarbitID.ANTIFIRE_POTION` |
| `super_antifire` | Super antifire | 20 | `VarbitID.SUPER_ANTIFIRE_POTION` |
| `stamina` | Stamina | 10 | `VarbitID.STAMINA_DURATION`, while `STAMINA_ACTIVE` is `1` |
| `prayer_regeneration` | Prayer regeneration | 12 | `VarbitID.PRAYER_REGENERATION_POTION_TIMER` |
| `goading` | Goading | 6 | `VarbitID.GOADING_POTION_TIMER` |
| `divine_combat` | Divine super combat | 1 | `VarbitID.DIVINECOMBAT_POTION_TIME` |
| `divine_bastion` | Divine bastion | 1 | `VarbitID.DIVINEBASTION_POTION_TIME` |
| `divine_battlemage` | Divine battlemage | 1 | `VarbitID.DIVINEBATTLEMAGE_POTION_TIME` |
| `moonlight` | Moonlight potion | 1 | `VarbitID.MOONLIGHT_POTION_TIME` |
| `divine_attack` | Divine super attack | 1 | `VarbitID.DIVINEATTACK_POTION_TIME` |
| `divine_strength` | Divine super strength | 1 | `VarbitID.DIVINESTRENGTH_POTION_TIME` |
| `divine_defence` | Divine super defence | 1 | `VarbitID.DIVINEDEFENCE_POTION_TIME` |
| `divine_ranging` | Divine ranging | 1 | `VarbitID.DIVINERANGE_POTION_TIME` |
| `divine_magic` | Divine magic | 1 | `VarbitID.DIVINEMAGIC_POTION_TIME` |
| `imbued_heart` | Imbued or saturated heart, until it can be used again | 10 | `VarbitID.IMBUED_HEART_TIMER` |
| `surge` | Surge potion, until another can be drunk | 10 | `VarbitID.SURGE_POTION_TIMER` |
| `charge` | Charge | 2 | `VarPlayerID.MAGEARENA_CHARGE` |
| `magic_imbue` | Magic Imbue | 10 | `VarbitID.MAGIC_IMBUE_ACTIVE` |
| `dragonfire_shield` | Dragonfire shield, until it has recharged | 8 | `VarbitID.DRAGONFIRE_SHIELD_RECHARGE` |
| `thrall` | A thrall is out | on or off | `VarbitID.ARCEUUS_RESURRECTION_ACTIVE` |
| `thrall_cooldown` | No new thrall yet | on or off | `VarbitID.ARCEUUS_RESURRECTION_COOLDOWN` |
| `death_charge` | Death Charge | on or off | `VarbitID.ARCEUUS_DEATH_CHARGE_ACTIVE` |
| `death_charge_cooldown` | No new Death Charge yet | on or off | `VarbitID.ARCEUUS_DEATH_CHARGE_COOLDOWN` |
| `vengeance` | Vengeance is waiting for a hit | on or off | `VarbitID.VENGEANCE_REBOUND` |
| `vengeance_cooldown` | No new Vengeance yet | on or off | `VarbitID.VENGEANCE_TIMELIMIT` |
| `shadow_veil` | Shadow Veil | on or off | `VarbitID.ARCEUUS_SHADOW_VEIL_ACTIVE` |
| `shadow_veil_cooldown` | No new Shadow Veil yet | on or off | `VarbitID.ARCEUUS_SHADOW_VEIL_COOLDOWN` |
| `ward_cooldown` | No new Ward of Arceuus yet | on or off | `VarbitID.ARCEUUS_WARD_COOLDOWN` |
| `corruption_cooldown` | No new Corruption yet | on or off | `VarbitID.ARCEUUS_CORRUPTION_COOLDOWN` |
| `spellbook_swap` | Spellbook Swap | on or off | `VarbitID.LUNAR_SPELLBOOK_CHANGE` |
| `cannon` | The player's cannon is set up | on or off | `VarPlayerID.DROPCANNON` is `4`, and `ROCKTHROWER` for `amount` |
| `cannon_broken` | That cannon is broken. `cannon` is listed too. | on or off | `VarbitID.MCANNON_DECAYED`, while `DROPCANNON` is `4` |

**How an end is worked out.** The game counts down in units, and one unit lasts the game ticks above. The end
is the next step plus the steps after it, at 0.6 seconds for a game tick. It is written again only when it
moves by more than two game ticks, so a little lag doesn't move it.

**An end can be too early, by less than one unit, until the first step has been seen:** after a login or a
world hop, when the plugin is turned on, or for protection drunk while poisoned. Nothing shows then how far
into its unit the game is, so the soonest end is given. So an entry can still be in the list a little
after its `endsAt`. An entry that has gone from the list is over.

**A combined divine potion is one entry.** Divine super combat also sets attack, strength and defence,
bastion ranging and defence, and battlemage magic and defence. A single one is listed only when it lasts
longer than the combined one. The moonlight potion also sets defence, for up to one tick longer, and that is
one entry too. So `divine_defence` leaves the list one tick early.

**At most 12 entries.** If more are on, the ones that end last are left out. One without an end doesn't
count as ending last. The order of the list means nothing.

It is `not_observed` until the second game tick of a login or a world hop. A hop, a lost connection, a logout,
a profile change and disabling the plugin clear it. A loading screen keeps it.

Nothing about an opponent, a boss or another player is in it, and nothing the game tells only in chat, such as
Mark of Darkness or when a cannon will fall apart.

### `notes-v1.json`

What other RuneLite plugins saved in RuneLite's own settings, passed on exactly as it is. This plugin doesn't
know what a line means. It is a file of its own, at most 262,144 bytes, in the same directory. It has its own
version number, and no other file refers to it.

```
{"schema":1,"source":"runelite","kind":"notes","instanceId":"instance-1","characterSessionId":"session-1",
 "revision":1,"writtenAt":1770000000600,
 "timeTracking":{"plugin":"on","saved":"some","complete":false,"skipped":1,
  "lines":[["11062.4774","32:1700000000"],["11062.4774.compost","ULTRACOMPOST"],
  ["birdhouse.1626","50:1700000900"]]},
 "kingdom":{"plugin":"off","saved":"nothing_yet","complete":true,"skipped":0,"lines":[]},
 "itemCharges":{"plugin":"on","saved":"some","complete":true,"skipped":0,"lines":[["dodgyNecklace","7"]]},
 "bestTimes":{"plugin":"on","saved":"some","complete":true,"skipped":0,"lines":[["tztok-jad","1834.6"]]},
 "killCounts":{"plugin":"on","saved":"some","complete":true,"skipped":0,"lines":[["zulrah","214"]]},
 "lootTracker":{"plugin":"on","saved":"some","complete":true,"skipped":0,
  "lines":[["drops_NPC_Goblin","{\"name\":\"Goblin\",\"kills\":3}"]]},
 "grandExchange":{"plugin":"on","saved":"some","complete":true,"skipped":0,
  "lines":[["tradeHistory",
  "[{\"b\":true,\"i\":4151,\"q\":1,\"p\":1500000,\"t\":{\"seconds\":1767000000,\"nanos\":0}}]"]]},
 "inventorySetups":{"plugin":"not_installed","saved":"nothing_yet","complete":true,"skipped":0,"lines":[]},
 "houseAndStash":{"plugin":"on","saved":"some","complete":true,"skipped":0,
  "lines":[["pohCostumeRoomItems","6570,10037"],["stashChartState","0,0,8"],
  ["stashFilledUnits","NEAR_A_SHED_IN_LUMBRIDGE_SWAMP"]]},
 "pets":{"plugin":"on","saved":"some","complete":true,"skipped":0,"lines":[["pets2","[13262,13320]"]]},
 "bankTags":{"plugin":"on"}}
```

**A reader must treat every line as untrusted, skip what it doesn't know, and never fail on one.** Another
plugin wrote it, the player may have typed it, and a later version of that plugin may write something else.
A value can hold any text: quotes, line breaks, other alphabets, or JSON of its own, which may be broken.

| Entry | Plugin | Settings group | Keys, and no others | Whose | At most |
|---|---|---|---|---|---|
| `timeTracking` | Time Tracking | `timetracking` | Digits and dots, or `birdhouse.` and more; either of them also with `.compost` or `.protected` after it; `autoweed`, `contract`, `farmTickOffset`, `farmTickOffsetPrecision` | The character's | 12 KB |
| `kingdom` | Kingdom of Miscellania | `kingdomofmiscellania` | `approval`, `coffer`, `lastChanged` | The character's | 1 KB |
| `itemCharges` | Item Charges | `itemCharge` | Letters only | The character's | 2 KB |
| `bestTimes` | Chat Commands | `personalbest` | All | The character's | 8 KB |
| `killCounts` | Chat Commands | `killcount` | All | The character's | 8 KB |
| `lootTracker` | Loot Tracker | `loottracker` | Those that start with `drops_NPC_`, `drops_EVENT_` or `drops_PICKPOCKET_`. Never `drops_PLAYER_`. | The character's | 40 KB |
| `grandExchange` | Grand Exchange | `grandexchange` | `tradeHistory` | The character's | 120 KB |
| `inventorySetups` | Inventory Setups, from the Plugin Hub | `inventorysetups` | `setupsV3_` and more, and `setupsOrderV3_` | The computer's: the same for every character | 40 KB |
| `houseAndStash` | Wasted Bank Space, from the Plugin Hub | `Wasted Bank Space` | `pohCostumeRoomItems`, `stashFilledUnits`, `stashChartState` | The character's | 16 KB |
| `pets` | Chat Commands | `chatcommands` | `pets2` | The character's | 1 KB |
| `bankTags` | Bank Tags | none | none. This entry has only `plugin`. | | |

Each entry stands alone: one that fails changes nothing in the others. A later version may add or leave out
an entry, so ignore one you don't know and treat a missing one as unknown.

| Field | Type | Meaning |
|---|---|---|
| `plugin` | string | `on`, `off`, `not_installed` (`inventorySetups` and `houseAndStash` only), or `not_known` when RuneLite didn't say. Lines saved earlier are there whichever it is. |
| `saved` | string | `some`; `nothing_yet` when nothing is saved; `not_known` when it couldn't be read, or wasn't because **Share your loot** is off. |
| `complete` | boolean | Whether `lines` is everything that is saved. |
| `skipped` | integer | How many saved lines were left out: their key isn't in the table, or there was no room. It counts that plugin's other settings for the character too, such as a patch's notification bell, so more than `0` alone doesn't mean that anything is wrong. Inventory Setups' other settings aren't looked for, so they aren't counted. |
| `lines` | array | Each as `["key", "value"]`, both strings and exactly as saved, in the order of their keys. |

**Room.** The limit is for the lines as written, in bytes of UTF-8 with their quotes and commas. A line that no
longer fits is left out whole, and a shorter one after it can still be there.

**When there is a file.** Only while a character is logged in and **Share notes from other plugins** is on.
It is removed at a logout, at a profile change, when that setting is turned off, and as the plugin is disabled or
starts. A world hop keeps it. If RuneLite is closed or killed it stays, so use it only when its `instanceId`
and `characterSessionId` equal `state-v5.json`'s and that file is fresh. A missing file says nothing about
what is saved.

**When it is read and written.** At a login, once RuneLite has its settings for the character, and then on the
next game tick after RuneLite says that a plugin was switched, installed or removed, or that one of these
groups changed: that group only, and at most once in five ticks. Everything is read again after 100 ticks.
The file is written only when something in it changed, at most once every ten seconds. The first write of a
login and every removal happen at once.

**`tradeHistory` is your past trades that RuneLite saw, never all of them.** It is one JSON list, oldest first:
`b` is `true` for bought and `false` for sold, `i` the item, `q` how many, `p` the average price for one, and `t`
when. RuneLite keeps at most 1,024, and none older than 365 days. A trade that finishes while the player is logged
out isn't in it. A cancelled offer is in it with the part that was traded. So a sum of it isn't the player's
profit. Whether `p` of a sale is before or after the Grand Exchange tax isn't known. A full list takes about
95,000 to 119,000 bytes here, because each quote in it is escaped. A longer one than fits is left out whole.

Nothing is ever written to those plugins' settings, and another character's, or the same character's on another
kind of world, are never read.

**What the house, STASH and pet lines do and don't say:**

- **`pohCostumeRoomItems`** is the whole costume room as item numbers with commas: treasure chest, armour case,
  magic wardrobe, cape rack, toy box and fancy dress box, as of the last time the player opened any part of it.
  There and empty means that nothing is in it. **Not there means not known, never "not owned".**
- **`stashFilledUnits`** is Wasted Bank Space's own names with commas. A unit in it is filled. **A unit that isn't
  in it counts as empty only when `stashChartState` is there too:** the plugin writes this list at the first login,
  before it can know.
- **`stashChartState`** is three numbers, saved only when the player opens the STASH chart or Watson's noticeboard.
- **`pets2`** is a list of item numbers. A pet in it is the player's. **One that isn't in it is not known:** the
  list is whole only after the player has opened "All Pets" in the collection log, and nothing in it says whether
  they have.

### Reader selection

1. Read `state-v5.json`. It is the source while it is valid and fresh by the rule in
   [Publication and freshness](#publication-and-freshness). A stale one is never used.
2. Recognize the character from `session.loggedIn` and present `readiness`; read each player group
   only through its `groups` entry.
3. Treat `not_observed` as unknown, never as empty. The plugin itself says when a container that never
   came is empty, a few seconds after the login, so a reader needs no rule of its own.
4. Read `account-v5.json` only through an exact `accountData` match, and treat every account group
   as optional and independently dated.
5. Read `character-v5.json` only when its `instanceId` and non-null `characterSessionId` equal
   `state-v5.json`'s, and ignore sections after `runePouch` you do not know. `settings` describes the
   plugin rather than a character, so it needs only the `instanceId`.

## The bank plan file

`bank-plan-v1.json` is the one file the plugin reads, and another program on the same PC writes it. It is
in the same directory as the files above, and is read through the same managed file API. The plugin reads
it only while the bank is open, at most twice a second. That is on by default, and one setting, **Show
your list in the bank**, turns it off. With no plan, nothing is shown. It never writes, changes or deletes it.

```
{"schema":1,"kind":"bank-plan","instanceId":…,"characterSessionId":…,"writtenAt":…,"planId":"…","start":"fresh",
 "items":[{"itemId":…,"quantity":…,"where":"backpack"},{"itemId":…,"quantity":1,"where":"worn"}]}
```

The plan is what the player should end up with. The plugin works out what to take, wear or put back.

| Field | Type | Accepted |
|---|---|---|
| `schema` | integer | `1` |
| `kind` | string | `"bank-plan"` |
| `instanceId` | string | Exactly the `instanceId` this run writes in `state-v5.json`. |
| `characterSessionId` | string | Exactly the `session.characterSessionId` in `state-v5.json` now. |
| `writtenAt` | integer | Unix time in milliseconds. At most 15 seconds old and at most 5 seconds ahead. |
| `planId` | string | 1 to 40 letters, digits or hyphens. A new one for each other plan, the same one while the plan is the same, with new amounts too. |
| `start` | string | `"fresh"`: anything in the backpack that is not named goes back. `"changes"`: it is left alone. |
| `items` | array | At most 67, and no `itemId` twice. |
| `items[].itemId` | integer | 1 to 100,000. The exact item: a note, another dose or another variant is a different one. For a note, the plugin shows the item it stands for in the bank, and says to take it noted. |
| `items[].quantity` | integer | 0 to 1,000,000, the amount to end up with. `0` means none in the backpack. At least `1` when worn. |
| `items[].where` | string | `"backpack"` or `"worn"`. A note can only be carried: one named as `"worn"` is something the bank doesn't have. |

- **Worn amounts.** For an item that doesn't stack, anything above `1` counts as `1`. For one that stacks,
  such as ammo or a thrown weapon, what is worn and what is in the backpack count together. More worn than
  the plan asks for is left alone.
- **Size.** At most 8,192 bytes of UTF-8, checked before anything is parsed.
- **Shape.** Every key above, once. Numbers are whole, without a sign, fraction or exponent.
- **Later fields.** A key that is not above, at the top level or on an item, is read past, and nothing of
  it is kept, logged or drawn. It never stands in for a missing key, no name may come twice, also inside
  its value, and its value may hold lists and objects at most three levels deep. The size limit counts it.
- **What a writer may add.** A key may be added to schema `1` only when a plugin that ignores it still
  shows a right list. Anything that changes what a plan means, such as a new `where` or a new `start`, is
  schema `2`. This version refuses that whole and shows nothing. What a plugin understands beyond this is
  in [`settings`](#settings).
- **The same plan, counted again.** A writer may send other amounts or items under the same `planId`, for
  example after each click. The list follows at once. It must send a new `planId` for another plan: a
  player who closed the list by hand gets it back only then.
- **Refusal.** A file that breaks any rule is ignored whole and nothing is shown. Each kind of reason is
  logged at most once per run, without anything from the file.
- **Repeating.** Write the file again every few seconds, with a new `writtenAt`, for as long as the plan
  holds. A plan that stops arriving is gone within 15 seconds.
- **Replacing.** Write a temporary file and move it over this one. On Windows the move can fail for a
  moment while the plugin reads. Try again half a second later.
- **Ending.** The plan is dropped at once when the bank closes, the login ends or the setting goes off.
