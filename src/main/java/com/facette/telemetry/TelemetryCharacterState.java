package com.facette.telemetry;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.IntUnaryOperator;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import net.runelite.api.NPC;

/**
 * The character observations the plugin writes to {@code character-v5.json}: Slayer points, streaks,
 * unlocks and block lists, the rune pouch, the character's random ID, what the Slayer task started
 * with, whether each of the plugin's switches is on, the general area the character is in, whether
 * it is a member, what dropped for it, its timed effects, and the sections added after those. A file of
 * its own, because a reader of the other documents may refuse one that gains a key.
 *
 * It behaves as {@link TelemetryAccountState} does: every observation belongs to one character
 * session and is discarded with it, a document is built only after something changed and at most once
 * per write interval, and its revision is consumed only when it reaches the file. Mutators run on the
 * client thread and the document is built on the publisher thread, so every method is synchronized,
 * and nothing here calls back into {@link TelemetryState}.
 */
final class TelemetryCharacterState
{
	static final String FILE_NAME = "character-v5.json";

	static final int MAX_DOCUMENT_BYTES = 24_576;

	/** The masters whose block lists are exported, in order. Spria (9) shares Turael's (1). */
	static final int[] BLOCKING_MASTER_IDS = {1, 2, 3, 4, 5, 6, 7, 8, 10};

	/** The 32-bit variables that hold the unlocks, one bit each. */
	static final int UNLOCK_VARIABLES = 3;

	static final int RUNE_POUCH_SLOTS = 6;

	// A block slot is an 8-bit variable, so nothing larger can be a task id.
	private static final int MAX_BLOCKED_TASK_ID = 255;

	private static final String NO_SLAYER_REWARDS =
		"\"points\":null,\"masterId\":null,\"tasksCompleted\":null,\"unlocks\":null,\"blocked\":null";

	private static final String NO_RUNES = "\"runes\":null";

	private static final String NO_SLAYER_TASK = "\"assigned\":null";

	private static final String NO_RECORDS =
		"\"counts\":null,\"combatAchievementTasks\":null,\"diaryTasks\":null,\"spellbook\":null";

	private static final String NO_DAILIES = "\"values\":null";

	private static final String NO_REGION = "\"region\":null,\"floor\":null";

	private static final String NO_PLACE = NO_REGION + ",\"wilderness\":null";

	private static final String NO_MEMBERSHIP = "\"member\":null,\"membersWorld\":null";

	private static final String NO_EFFECTS = "\"active\":null";

	private static final String NO_FIGHTS = "\"complete\":null,\"now\":null,\"killed\":null";

	private static final String NO_WEEKLY = "\"tearsOfGuthixAt\":null";

	/** A new region or floor counts on this many game ticks in a row, so a border does not flicker. */
	static final int TICKS_TO_ENTER = 5;

	/** A built document, its revision and the session it describes. */
	static final class Document
	{
		private final long revision;
		private final String characterSessionId;
		private final byte[] bytes;
		private final long changesAtBuild;

		private Document(long revision, String characterSessionId, byte[] bytes, long changesAtBuild)
		{
			this.revision = revision;
			this.characterSessionId = characterSessionId;
			this.bytes = bytes;
			this.changesAtBuild = changesAtBuild;
		}

		long getRevision()
		{
			return revision;
		}

		byte[] getBytes()
		{
			return bytes;
		}
	}

	/** One group's observation. The values are its JSON members, or null when it carries none. */
	private static final class Group
	{
		private String availability = TelemetryGroupObservation.NOT_OBSERVED;
		private Long observedAt;
		private String values;
	}

	/** The general area: the one in the document, and the one the latest ticks were in. */
	private static final class Place
	{
		private final Group group = new Group();
		private int area = MapArea.NOT_KNOWN;
		private long enteredAt;
		private int latest = MapArea.NOT_KNOWN;
		private long latestSince;
		private int latestTicks;
	}

	private final String instanceId;
	private final LongSupplier wallClockMillis;
	private final LongSupplier elapsedNanos;

	private String characterSessionId;

	// The revision of the last document that reached the file, and the session it described.
	private long committedRevision;
	private String committedSessionId;

	private boolean dirty;
	// Counts changes, so a commit can tell whether anything arrived after its document was built.
	private long changes;
	// The file holds something that is no longer current, so the next document goes out without
	// waiting for the write interval.
	private boolean clearingPending;
	private long lastAttemptAtElapsedNanos;
	private boolean attempted;
	// The run has stopped: no session can begin again, so the final clearing document stays final.
	private boolean closed;

	private Group slayerRewards = new Group();
	private Group runePouch = new Group();
	private Group slayerTask = new Group();
	private Group records = new Group();
	private Group dailies = new Group();
	private Place place = new Place();
	private Group membership = new Group();
	private LootTotals loot = new LootTotals();
	private Group fights = new Group();
	private FightTotals fightTotals = new FightTotals();
	private Group weekly = new Group();
	private WeeklyTears weeklyTears = new WeeklyTears();
	private Group questStages = new Group();
	private QuestStages quests = new QuestStages();
	private Group effects = new Group();
	private TimedEffects timedEffects = new TimedEffects();

	// The character's random ID, or null while it is not known or not wanted.
	private String characterId;

	// Whether each switch is on. They belong to the plugin, so no session boundary clears them.
	private boolean bankHighlights;
	private boolean rememberCharacter;
	private boolean shareArea;
	private boolean shareLoot;
	private boolean shareNotes;

	TelemetryCharacterState(String instanceId, LongSupplier wallClockMillis, LongSupplier elapsedNanos)
	{
		this.instanceId = Objects.requireNonNull(instanceId, "instanceId");
		this.wallClockMillis = Objects.requireNonNull(wallClockMillis, "wallClockMillis");
		this.elapsedNanos = Objects.requireNonNull(elapsedNanos, "elapsedNanos");
	}

	/** Starts collecting for a character session. Nothing observed yet, so nothing to write. */
	synchronized void beginSession(String sessionId)
	{
		Objects.requireNonNull(sessionId, "sessionId");
		if (closed || sessionId.equals(characterSessionId))
		{
			return;
		}
		endSession();
		characterSessionId = sessionId;
	}

	/**
	 * Discards every observation. When a document for the ending session already reached the file,
	 * the next document is a clearing one.
	 */
	synchronized void endSession()
	{
		if (characterSessionId == null)
		{
			return;
		}
		characterSessionId = null;
		slayerRewards = new Group();
		runePouch = new Group();
		slayerTask = new Group();
		records = new Group();
		dailies = new Group();
		place = new Place();
		membership = new Group();
		loot = new LootTotals();
		fights = new Group();
		fightTotals = new FightTotals();
		weekly = new Group();
		weeklyTears = new WeeklyTears();
		questStages = new Group();
		quests = new QuestStages();
		effects = new Group();
		timedEffects = new TimedEffects();
		characterId = null;
		if (committedSessionId != null)
		{
			clearingPending = true;
			changed();
		}
		else if (!clearingPending)
		{
			// Nothing of this session reached the file, so nothing needs clearing. A replacement
			// still pending from the run's start is kept: it has to land whatever happens.
			dirty = false;
		}
	}

	/**
	 * Queues a document at once, before anything is observed, so this run's first write replaces a
	 * document an earlier run left behind. Called once, as the run starts.
	 */
	synchronized void replacePreviousDocument()
	{
		clearingPending = true;
		changed();
	}

	/** Ends the session for good as the run stops, so a late game tick cannot refill the document. */
	synchronized void close()
	{
		endSession();
		closed = true;
	}

	/**
	 * Whether each switch is on. A change is written at once, logged in or not. With
	 * {@code rememberCharacter} off, no ID is held or accepted, with {@code shareArea} off, no area,
	 * and with {@code shareLoot} off, no loot. {@code shareNotes} is about {@link NotesFile}.
	 */
	synchronized void updateSettings(boolean bankHighlights, boolean rememberCharacter,
		boolean shareArea, boolean shareLoot, boolean shareNotes)
	{
		if (this.bankHighlights == bankHighlights && this.rememberCharacter == rememberCharacter
			&& this.shareArea == shareArea && this.shareLoot == shareLoot
			&& this.shareNotes == shareNotes)
		{
			return;
		}
		this.bankHighlights = bankHighlights;
		this.rememberCharacter = rememberCharacter;
		if (!rememberCharacter)
		{
			characterId = null;
		}
		this.shareArea = shareArea;
		if (!shareArea)
		{
			place = new Place();
		}
		this.shareLoot = shareLoot;
		if (!shareLoot)
		{
			loot = new LootTotals();
		}
		this.shareNotes = shareNotes;
		clearingPending = true;
		changed();
	}

	/** Drops the loot totals at once. Counting goes on from nothing if the switch is on. */
	synchronized void clearLoot()
	{
		loot = new LootTotals();
		clearingPending = true;
		changed();
	}

	/** This character's random ID, or null when RuneLite has no profile for the character yet. */
	synchronized void observeCharacterId(String sessionId, String id)
	{
		if (!isSession(sessionId) || !rememberCharacter || Objects.equals(id, characterId))
		{
			return;
		}
		characterId = id;
		changed();
	}

	private void changed()
	{
		dirty = true;
		changes++;
	}

	/**
	 * One reading of the Slayer rewards variables. Any number that is negative, or that its field
	 * cannot hold, makes the whole group unavailable. The unlock variables are the exception: each is
	 * 32 separate bits, so a negative one only has its top bit set.
	 *
	 * @param masterId the master of the last assigned task, or 0 when none has given one
	 * @param unlocks the {@link #UNLOCK_VARIABLES} unlock variables, in order
	 * @param blocked each master's block slots, in {@link #BLOCKING_MASTER_IDS} order; 0 is empty
	 */
	synchronized void observeSlayerRewards(String sessionId, int points, int masterId,
		int standardTasks, int wildernessTasks, int mortimerTasks, int[] unlocks, int[][] blocked,
		long atMillis)
	{
		if (!isSession(sessionId))
		{
			return;
		}
		if (points < 0 || masterId < 0 || standardTasks < 0 || wildernessTasks < 0 || mortimerTasks < 0
			|| unlocks.length != UNLOCK_VARIABLES || blocked.length != BLOCKING_MASTER_IDS.length)
		{
			observe(slayerRewards, null, atMillis);
			return;
		}
		StringBuilder sb = new StringBuilder(1_024);
		sb.append("\"points\":").append(points)
			.append(",\"masterId\":").append(masterId == 0 ? "null" : Integer.toString(masterId))
			.append(",\"tasksCompleted\":{\"standard\":").append(standardTasks)
			.append(",\"wilderness\":").append(wildernessTasks)
			.append(",\"mortimer\":").append(mortimerTasks)
			.append("},\"unlocks\":[");
		String separator = "";
		for (int id = 0; id < UNLOCK_VARIABLES * Integer.SIZE; id++)
		{
			if ((unlocks[id / Integer.SIZE] >>> (id % Integer.SIZE) & 1) != 0)
			{
				sb.append(separator).append(id);
				separator = ",";
			}
		}
		sb.append("],\"blocked\":[");
		for (int i = 0; i < blocked.length; i++)
		{
			sb.append(i == 0 ? "" : ",").append("{\"masterId\":").append(BLOCKING_MASTER_IDS[i])
				.append(",\"taskIds\":[");
			separator = "";
			for (int taskId : blocked[i])
			{
				if (taskId < 0 || taskId > MAX_BLOCKED_TASK_ID)
				{
					observe(slayerRewards, null, atMillis);
					return;
				}
				if (taskId != 0)
				{
					sb.append(separator).append(taskId);
					separator = ",";
				}
			}
			sb.append("]}");
		}
		observe(slayerRewards, sb.append(']').toString(), atMillis);
	}

	/**
	 * One reading of the rune pouch, slot by slot. A slot whose type or amount is 0 is empty. A
	 * negative reading, or a type with no item, makes the whole group unavailable.
	 *
	 * @param itemIdOfType the item a rune type stands for; 0 or less when there is no answer
	 */
	synchronized void observeRunePouch(String sessionId, int[] types, int[] quantities,
		IntUnaryOperator itemIdOfType, long atMillis)
	{
		if (!isSession(sessionId))
		{
			return;
		}
		StringBuilder sb = new StringBuilder(256).append("\"runes\":[");
		String separator = "";
		for (int slot = 0; slot < RUNE_POUCH_SLOTS; slot++)
		{
			if (types[slot] < 0 || quantities[slot] < 0)
			{
				observe(runePouch, null, atMillis);
				return;
			}
			if (types[slot] == 0 || quantities[slot] == 0)
			{
				continue;
			}
			int itemId = itemIdOfType.applyAsInt(types[slot]);
			if (itemId <= 0)
			{
				observe(runePouch, null, atMillis);
				return;
			}
			sb.append(separator).append("{\"itemId\":").append(itemId)
				.append(",\"quantity\":").append(quantities[slot]).append('}');
			separator = ",";
		}
		observe(runePouch, sb.append(']').toString(), atMillis);
	}

	/**
	 * What the current Slayer task started with. No task, or a start of 0, is a confirmed none.
	 *
	 * @param remaining how many are left, which says whether there is a task
	 */
	synchronized void observeSlayerTask(String sessionId, int assigned, int remaining, long atMillis)
	{
		if (!isSession(sessionId))
		{
			return;
		}
		if (assigned < 0 || remaining < 0)
		{
			observe(slayerTask, null, atMillis);
			return;
		}
		observe(slayerTask, assigned == 0 || remaining == 0
			? NO_SLAYER_TASK : "\"assigned\":" + assigned, atMillis);
	}

	/**
	 * One reading of the game's own counts and tasks.
	 *
	 * @param varps the client's player variables, by number
	 * @param varbits the client's varbits, by number
	 */
	synchronized void observeRecords(String sessionId, IntUnaryOperator varps, IntUnaryOperator varbits,
		long atMillis)
	{
		if (isSession(sessionId))
		{
			observe(records, GameRecords.read(varps, varbits), atMillis);
		}
	}

	/** One reading of today's claims, from the client's varbits, by number. */
	synchronized void observeDailies(String sessionId, IntUnaryOperator varbits, long atMillis)
	{
		if (isSession(sessionId))
		{
			observe(dailies, DailyClaims.read(varbits), atMillis);
		}
	}

	/**
	 * One game tick's reading of the general area. A new region or floor counts after
	 * {@link #TICKS_TO_ENTER} ticks in it and is dated from the first of them. Not known, and the
	 * Wilderness, count at once.
	 *
	 * @param area from {@link MapArea}
	 */
	synchronized void observePlace(String sessionId, int area, boolean wilderness, long atMillis)
	{
		if (!isSession(sessionId) || !shareArea)
		{
			return;
		}
		if (area != place.latest || place.latestTicks == 0)
		{
			place.latest = area;
			place.latestSince = atMillis;
			place.latestTicks = 0;
		}
		place.latestTicks = Math.min(place.latestTicks + 1, TICKS_TO_ENTER);
		if (place.group.values == null)
		{
			// Not known since the first look, until an area counts.
			place.enteredAt = atMillis;
		}
		if (area != place.area && (area == MapArea.NOT_KNOWN || place.latestTicks == TICKS_TO_ENTER))
		{
			place.area = area;
			place.enteredAt = place.latestSince;
		}
		String values = place.area == MapArea.NOT_KNOWN ? NO_REGION
			: "\"region\":" + MapArea.region(place.area) + ",\"floor\":" + MapArea.floor(place.area);
		observe(place.group, values + ",\"wilderness\":" + wilderness, place.enteredAt);
	}

	/**
	 * Whether this character is a member, and whether its world is a members' one.
	 *
	 * @param member false is written as null, not known: it can also mean that the game has not sent it
	 */
	synchronized void observeMembership(String sessionId, boolean member, boolean membersWorld,
		long atMillis)
	{
		if (isSession(sessionId))
		{
			observe(membership, "\"member\":" + (member ? "true" : "null")
				+ ",\"membersWorld\":" + membersWorld, atMillis);
		}
	}

	/**
	 * One drop, from a monster or a person.
	 *
	 * @param quantities how many of each item, in the order of {@code itemIds}
	 */
	synchronized void observeLoot(String sessionId, int npcId, int[] itemIds, int[] quantities,
		long atMillis)
	{
		if (isSession(sessionId) && shareLoot && loot.add(npcId, itemIds, quantities, atMillis))
		{
			changed();
		}
		if (isSession(sessionId) && shareLoot)
		{
			fightTotals.loot(npcId);
			observeFights(atMillis);
		}
	}

	/**
	 * One game tick's reading of the timed effects.
	 *
	 * @param varps the client's player variables, by number
	 * @param varbits the client's varbits, by number
	 */
	synchronized void observeEffects(String sessionId, IntUnaryOperator varps, IntUnaryOperator varbits,
		long atMillis)
	{
		if (isSession(sessionId))
		{
			observe(effects, timedEffects.read(varps, varbits, atMillis), atMillis);
		}
	}

	/** Forgets the timed effects, because game ticks were missed. The next reading starts over. */
	synchronized void clearEffects()
	{
		timedEffects = new TimedEffects();
		if (effects.values != null)
		{
			effects = new Group();
			changed();
		}
	}

	/** A hit on a monster, by the player or by somebody else. */
	synchronized void observeHit(String sessionId, NPC npc, boolean mine, Predicate<NPC> dying,
		long atMillis)
	{
		if (isSession(sessionId))
		{
			fightTotals.hit(npc, mine, dying, atMillis);
			observeFights(atMillis);
		}
	}

	/** One game tick, for the monsters being fought. */
	synchronized void observeFightTick(String sessionId, Predicate<NPC> dying, long atMillis)
	{
		if (isSession(sessionId))
		{
			fightTotals.tick(dying, atMillis);
			observeFights(atMillis);
		}
	}

	/** A monster is no longer there. */
	synchronized void observeDespawn(String sessionId, NPC npc, long atMillis)
	{
		if (isSession(sessionId))
		{
			fightTotals.despawn(npc, atMillis);
			observeFights(atMillis);
		}
	}

	/** Forgets the fights that are going on, because game ticks were missed. The totals stay. */
	synchronized void dropOpenFights()
	{
		fightTotals.dropOpen();
		observeFights(wallClockMillis.getAsLong());
	}

	/** One game tick's count in Tears of Guthix. */
	synchronized void observeTears(String sessionId, int count, long atMillis)
	{
		if (isSession(sessionId))
		{
			observe(weekly, weeklyTears.read(count, atMillis), atMillis);
		}
	}

	/** Takes the next count as a starting point only, because game ticks were missed. */
	synchronized void restartTears()
	{
		weeklyTears.missedTicks();
	}

	/**
	 * One quest was read.
	 *
	 * @param stage its number, or a negative one when it has none
	 */
	synchronized void observeQuestStage(String sessionId, int questId, int stage, long atMillis)
	{
		if (isSession(sessionId))
		{
			quests.observe(questId, stage);
			observe(questStages, quests.values(), atMillis);
		}
	}

	private void observeFights(long atMillis)
	{
		String values = fightTotals.values();
		if (values != null)
		{
			observe(fights, values, atMillis);
		}
	}

	// Records a reading, null when it could not be trusted. The same reading again changes nothing.
	private void observe(Group group, String values, long atMillis)
	{
		String availability = values == null
			? TelemetryGroupObservation.UNAVAILABLE : TelemetryGroupObservation.CURRENT;
		if (availability.equals(group.availability) && Objects.equals(values, group.values))
		{
			return;
		}
		group.availability = availability;
		group.observedAt = values == null ? null : Long.valueOf(atMillis);
		group.values = values;
		changed();
	}

	private boolean isSession(String sessionId)
	{
		return sessionId != null && sessionId.equals(characterSessionId);
	}

	/**
	 * The next document to write, or null when none is due: nothing changed, or the last attempt was
	 * less than the interval ago. A clearing document is due at once. The revision is the next one
	 * after the last committed, and is consumed only by {@link #markCommitted(Document)}.
	 */
	synchronized Document prepareDocument(long writeIntervalMillis)
	{
		if (!dirty)
		{
			return null;
		}
		long now = elapsedNanos.getAsLong();
		if (!clearingPending && attempted
			&& now - lastAttemptAtElapsedNanos < TimeUnit.MILLISECONDS.toNanos(writeIntervalMillis))
		{
			return null;
		}
		attempted = true;
		lastAttemptAtElapsedNanos = now;
		long revision = committedRevision + 1;
		return new Document(revision, characterSessionId,
			toJson(revision).getBytes(StandardCharsets.UTF_8), changes);
	}

	/** Records that a document reached the file. Changes made since it was built stay pending. */
	synchronized void markCommitted(Document document)
	{
		if (document.revision <= committedRevision)
		{
			return;
		}
		committedRevision = document.revision;
		committedSessionId = document.characterSessionId;
		if (!Objects.equals(document.characterSessionId, characterSessionId))
		{
			// The session ended or changed while this document was being written, so the file now
			// holds a character that is no longer current. Replace it at once.
			clearingPending = true;
			changed();
			return;
		}
		clearingPending = false;
		// Anything that changed after the document was built is still waiting for the next one.
		dirty = changes != document.changesAtBuild;
	}

	/** The document for one revision of the current observations. Key order is fixed. */
	synchronized String toJson(long revision)
	{
		StringBuilder sb = new StringBuilder(2_048);
		sb.append("{\"schema\":").append(TelemetrySnapshot.SCHEMA_5)
			.append(",\"source\":\"").append(TelemetrySnapshot.SOURCE)
			.append("\",\"kind\":\"character\",\"instanceId\":");
		TelemetrySnapshot.appendString(sb, instanceId, TelemetrySnapshot.MAX_INSTANCE_ID_CHARS);
		sb.append(",\"characterSessionId\":");
		if (characterSessionId == null)
		{
			sb.append("null");
		}
		else
		{
			TelemetrySnapshot.appendString(sb, characterSessionId,
				TelemetrySnapshot.MAX_INSTANCE_ID_CHARS);
		}
		sb.append(",\"revision\":").append(revision)
			.append(",\"writtenAt\":").append(wallClockMillis.getAsLong());
		appendGroup(sb, "slayerRewards", slayerRewards, NO_SLAYER_REWARDS);
		appendGroup(sb, "runePouch", runePouch, NO_RUNES);
		sb.append(",\"identity\":{\"availability\":\"")
			.append(characterId == null
				? TelemetryGroupObservation.NOT_OBSERVED : TelemetryGroupObservation.CURRENT)
			.append("\",\"characterId\":");
		if (characterId == null)
		{
			sb.append("null");
		}
		else
		{
			TelemetrySnapshot.appendString(sb, characterId, TelemetrySnapshot.MAX_INSTANCE_ID_CHARS);
		}
		sb.append('}');
		appendGroup(sb, "slayerTask", slayerTask, NO_SLAYER_TASK);
		sb.append(",\"settings\":{\"bankHighlights\":").append(bankHighlights)
			.append(",\"rememberCharacter\":").append(rememberCharacter)
			.append(",\"area\":").append(shareArea)
			.append(",\"loot\":").append(shareLoot)
			.append(",\"notes\":").append(shareNotes).append('}');
		appendGroup(sb, "place", place.group, NO_PLACE);
		appendGroup(sb, "membership", membership, NO_MEMBERSHIP);
		sb.append(shareLoot ? loot.getSection() : LootTotals.OFF);
		appendGroup(sb, "effects", effects, NO_EFFECTS);
		appendGroup(sb, "fights", fights, NO_FIGHTS);

		// Added later. A reader ignores a section it doesn't know, so any one can be left out again.
		appendGroup(sb, "dailies", dailies, NO_DAILIES);
		appendGroup(sb, "records", records, NO_RECORDS);
		appendGroup(sb, "weekly", weekly, NO_WEEKLY);
		appendGroup(sb, "questStages", questStages, QuestStages.NO_VALUES);

		return sb.append('}').toString();
	}

	private static void appendGroup(StringBuilder sb, String name, Group group, String noValues)
	{
		sb.append(",\"").append(name).append("\":{\"availability\":\"").append(group.availability)
			.append("\",\"observedAt\":").append(group.observedAt == null ? "null" : group.observedAt)
			.append(',').append(group.values == null ? noValues : group.values).append('}');
	}
}
