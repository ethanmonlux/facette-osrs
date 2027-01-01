package com.facette.telemetry;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;

/**
 * What other RuneLite plugins saved in RuneLite's own settings, passed on exactly as it is in
 * {@code notes-v1.json} (see {@link NotesFile}). The table below is all it takes: these groups, and in them
 * only these keys. Any other key is counted and its value is never asked for. It only reads. It never writes a
 * setting and never switches, starts or installs a plugin, and it knows nothing about what a line means.
 *
 * RuneLite's events only say when to look again, on whatever thread they come. The looking happens in
 * {@link #read}, on the client thread.
 */
final class BorrowedNotes
{
	/** One group's lines are read at most once in this many game ticks. */
	static final int TICKS_APART = 5;

	/** Everything is read again after this many game ticks, in case an event was missed. */
	static final int TICKS_UNTIL_ALL = 100;

	// Every plugin and every key there is. Nothing else is passed on.
	private static final Source[] TABLE = {
		character("timeTracking", "net.runelite.client.plugins.timetracking.TimeTrackingPlugin",
			"timetracking", 12, "([0-9.]+|birdhouse\\..+?)(\\.compost|\\.protected)?"
				+ "|autoweed|contract|farmTickOffset|farmTickOffsetPrecision"),
		character("kingdom", "net.runelite.client.plugins.kingdomofmiscellania.KingdomPlugin",
			"kingdomofmiscellania", 1, "approval|coffer|lastChanged"),
		character("itemCharges", "net.runelite.client.plugins.itemcharges.ItemChargePlugin",
			"itemCharge", 2, "[A-Za-z]+"),
		character("bestTimes", "net.runelite.client.plugins.chatcommands.ChatCommandsPlugin",
			"personalbest", 8, ".*"),
		character("killCounts", "net.runelite.client.plugins.chatcommands.ChatCommandsPlugin",
			"killcount", 8, ".*"),
		// Never drops_PLAYER_, which has another player's name in it.
		character("lootTracker", "net.runelite.client.plugins.loottracker.LootTrackerPlugin",
			"loottracker", 40, "drops_(NPC|EVENT|PICKPOCKET)_.*"),
		// Its group also holds buy limits, which pile up, so the key is exact.
		character("grandExchange", "net.runelite.client.plugins.grandexchange.GrandExchangePlugin",
			"grandexchange", 120, "tradeHistory"),
		// From the Plugin Hub. Saved for the computer, and asked for by the start of a key, so its other
		// settings are never seen.
		new Source("inventorySetups", "inventorysetups.InventorySetupsPlugin", true,
			"inventorysetups", 40, "setupsV3_.*|setupsOrderV3_", "setupsV3_", "setupsOrderV3_"),
		// From the Plugin Hub. The costume room in the player's house, and the STASH units.
		new Source("houseAndStash", "com.wastedbankspace.WastedBankSpacePlugin", true,
			"Wasted Bank Space", 16, "pohCostumeRoomItems|stashFilledUnits|stashChartState"),
		character("pets", "net.runelite.client.plugins.chatcommands.ChatCommandsPlugin",
			"chatcommands", 1, "pets2"),
		// Only whether it's on.
		character("bankTags", "net.runelite.client.plugins.banktags.BankTagsPlugin", null, 0, ""),
	};

	private static final String LOOT_TRACKER = "lootTracker";

	/** One plugin: its word in the file, its class, and the group and the keys of its lines. */
	private static final class Source
	{
		private final String word;
		private final String className;
		private final boolean fromPluginHub;
		private final String group;
		private final int maxBytes;
		private final Pattern keys;
		// How the computer's own keys start. Empty for a group that is saved for each character.
		private final String[] computerKeys;

		private Source(String word, String className, boolean fromPluginHub, String group, int maxKilobytes,
			String keys, String... computerKeys)
		{
			this.word = word;
			this.className = className;
			this.fromPluginHub = fromPluginHub;
			this.group = group;
			this.maxBytes = maxKilobytes * 1_024;
			this.keys = Pattern.compile(keys, Pattern.DOTALL);
			this.computerKeys = computerKeys;
		}

		private boolean isForComputer()
		{
			return computerKeys.length > 0;
		}
	}

	private static Source character(String word, String className, String group, int maxKilobytes, String keys)
	{
		return new Source(word, className, false, group, maxKilobytes, keys);
	}

	/** What the latest look at one plugin found. */
	private static final class Entry
	{
		private final Source source;
		// Set on any thread, cleared on the client thread just before the lines are read.
		private volatile boolean changed;
		private long readAt;
		private String plugin;
		private String saved;
		private int skipped;
		private String lines;

		private Entry(Source source)
		{
			this.source = source;
		}

		private void notKnown()
		{
			saved = "not_known";
			skipped = 0;
			lines = "";
		}
	}

	private final ConfigManager settings;
	private final PluginManager plugins;
	private final Entry[] entries = new Entry[TABLE.length];

	// Set on any thread.
	private volatile boolean pluginsChanged;
	// This character's own RuneScape profile, or null while nothing is read.
	private volatile String profile;

	private String session;
	private boolean withLoot;
	private long tick;
	private long allReadAt;
	private String values;

	BorrowedNotes(ConfigManager settings, PluginManager plugins)
	{
		this.settings = settings;
		this.plugins = plugins;
		for (int i = 0; i < entries.length; i++)
		{
			entries[i] = new Entry(TABLE[i]);
		}
	}

	/** A plugin was switched, installed or removed. Any thread. */
	void pluginsChanged()
	{
		pluginsChanged = true;
	}

	/**
	 * A setting changed. Only which group and whose it is counts, never the setting itself. Any thread.
	 *
	 * @param changedProfile the character's, or null for a setting of the computer
	 */
	void settingsChanged(String group, String changedProfile)
	{
		String current = profile;
		if (current == null || changedProfile != null && !changedProfile.equals(current))
		{
			return;
		}
		for (Entry entry : entries)
		{
			if (group.equals(entry.source.group) && entry.source.isForComputer() == (changedProfile == null))
			{
				entry.changed = true;
			}
		}
	}

	/** Stops until the next {@link #read}, which then starts over. */
	void stop()
	{
		profile = null;
	}

	/**
	 * One game tick. Looks at what is due and returns every plugin's entry, or null while RuneLite has no
	 * profile for the character.
	 *
	 * @param loot whether the loot tracker's lines are read too
	 */
	String read(String currentSession, boolean loot)
	{
		String currentProfile = settings.getRSProfileKey();
		if (currentProfile == null)
		{
			stop();
			return null;
		}
		tick++;
		boolean start = !currentProfile.equals(profile) || !currentSession.equals(session) || loot != withLoot;
		if (start || tick - allReadAt >= TICKS_UNTIL_ALL)
		{
			session = currentSession;
			profile = currentProfile;
			withLoot = loot;
			allReadAt = tick;
			pluginsChanged = true;
			for (Entry entry : entries)
			{
				entry.changed = true;
				if (start)
				{
					entry.readAt = tick - TICKS_APART;
				}
			}
		}
		boolean looked = false;
		if (pluginsChanged)
		{
			pluginsChanged = false;
			looked = true;
			for (Entry entry : entries)
			{
				entry.plugin = readPlugin(entry.source);
			}
		}
		for (Entry entry : entries)
		{
			if (entry.source.group != null && entry.changed && tick - entry.readAt >= TICKS_APART)
			{
				entry.changed = false;
				entry.readAt = tick;
				looked = true;
				readLines(entry, currentProfile);
			}
		}
		if (looked)
		{
			values = write();
		}
		return values;
	}

	private String readPlugin(Source source)
	{
		try
		{
			for (Plugin plugin : plugins.getPlugins())
			{
				if (plugin.getClass().getName().equals(source.className))
				{
					return plugins.isPluginActive(plugin) ? "on" : "off";
				}
			}
			return source.fromPluginHub ? "not_installed" : "not_known";
		}
		catch (RuntimeException e)
		{
			return "not_known";
		}
	}

	private void readLines(Entry entry, String currentProfile)
	{
		entry.notKnown();
		if (!withLoot && LOOT_TRACKER.equals(entry.source.word))
		{
			return;
		}
		Map<String, String> found = new TreeMap<>();
		int skipped = 0;
		try
		{
			for (String key : readKeys(entry.source, currentProfile))
			{
				if (!entry.source.keys.matcher(key).matches())
				{
					skipped++;
					continue;
				}
				String value = entry.source.isForComputer()
					? settings.getConfiguration(entry.source.group, key)
					: settings.getConfiguration(entry.source.group, currentProfile, key);
				// Null when it was removed just now.
				if (value != null)
				{
					found.put(key, value);
				}
			}
		}
		catch (RuntimeException e)
		{
			return;
		}
		entry.saved = found.isEmpty() && skipped == 0 ? "nothing_yet" : "some";
		StringBuilder lines = new StringBuilder();
		int used = 0;
		for (Map.Entry<String, String> line : found.entrySet())
		{
			StringBuilder sb = new StringBuilder(lines.length() == 0 ? "[" : ",[");
			TelemetrySnapshot.appendString(sb, line.getKey(), Integer.MAX_VALUE).append(',');
			TelemetrySnapshot.appendString(sb, line.getValue(), Integer.MAX_VALUE).append(']');
			int bytes = sb.toString().getBytes(StandardCharsets.UTF_8).length;
			if (used + bytes > entry.source.maxBytes)
			{
				skipped++;
				continue;
			}
			used += bytes;
			lines.append(sb);
		}
		entry.skipped = skipped;
		entry.lines = lines.toString();
	}

	private List<String> readKeys(Source source, String currentProfile)
	{
		if (!source.isForComputer())
		{
			return settings.getRSProfileConfigurationKeys(source.group, currentProfile, "");
		}
		List<String> keys = new ArrayList<>();
		for (String start : source.computerKeys)
		{
			// These come with their group in front.
			for (String whole : settings.getConfigurationKeys(source.group + "." + start))
			{
				keys.add(whole.substring(source.group.length() + 1));
			}
		}
		return keys;
	}

	private String write()
	{
		StringBuilder sb = new StringBuilder(8_192);
		for (Entry entry : entries)
		{
			sb.append(sb.length() == 0 ? "\"" : ",\"").append(entry.source.word)
				.append("\":{\"plugin\":\"").append(entry.plugin).append('"');
			if (entry.source.group != null)
			{
				sb.append(",\"saved\":\"").append(entry.saved)
					.append("\",\"complete\":").append(entry.skipped == 0 && !"not_known".equals(entry.saved))
					.append(",\"skipped\":").append(entry.skipped)
					.append(",\"lines\":[").append(entry.lines).append(']');
			}
			sb.append('}');
		}
		return sb.toString();
	}
}
