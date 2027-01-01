package com.facette.telemetry;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What dropped for the player in one login, as totals for each monster or person it came from: the
 * {@code loot} section of {@code character-v5.json}. No single drop, time, price or name is kept. The
 * section has a fixed amount of room. When that runs out, the source seen longest ago goes. Holds no
 * RuneLite types, and is used only under {@link TelemetryCharacterState}'s lock.
 */
final class LootTotals
{
	/** The whole section as written, with its name and the comma before it. */
	static final int MAX_BYTES = 4_800;

	static final int MAX_ITEM_LINES = 120;

	private static final String NO_VALUES = ",\"observedAt\":null,\"complete\":null,\"sources\":null}";

	/** Nothing has dropped yet. */
	private static final String NOT_OBSERVED = ",\"loot\":{\"availability\":\""
		+ TelemetryGroupObservation.NOT_OBSERVED + '"' + NO_VALUES;

	/** The player has switched it off. */
	static final String OFF = ",\"loot\":{\"availability\":\"off\"" + NO_VALUES;

	private static final class Source
	{
		private int drops;
		// Each item's total, in the order the items were first seen.
		private final Map<Integer, Integer> items = new LinkedHashMap<>();
	}

	// By id, the one seen longest ago first.
	private final Map<Integer, Source> sources = new LinkedHashMap<>();
	private boolean complete = true;
	private String section = NOT_OBSERVED;

	/** Adds one drop. Returns whether it had anything in it to count. */
	boolean add(int npcId, int[] itemIds, int[] quantities, long atMillis)
	{
		Map<Integer, Integer> items = new LinkedHashMap<>();
		for (int i = 0; i < itemIds.length; i++)
		{
			if (itemIds[i] >= 0 && quantities[i] > 0)
			{
				items.merge(itemIds[i], quantities[i], LootTotals::sum);
			}
		}
		if (items.isEmpty())
		{
			return false;
		}
		// Taken out and put back, so the source seen last is the last one.
		Source source = sources.remove(npcId);
		if (source == null)
		{
			source = new Source();
		}
		sources.put(npcId, source);
		source.drops = sum(source.drops, 1);
		for (Map.Entry<Integer, Integer> item : items.entrySet())
		{
			source.items.merge(item.getKey(), item.getValue(), LootTotals::sum);
		}
		section = write(atMillis);
		while (section.length() > MAX_BYTES || lines() > MAX_ITEM_LINES)
		{
			complete = false;
			if (sources.size() > 1)
			{
				sources.remove(sources.keySet().iterator().next());
			}
			else
			{
				removeLastItem(source);
			}
			section = write(atMillis);
		}
		return true;
	}

	/** The section, from the comma before its name to its closing brace. All of it is ASCII. */
	String getSection()
	{
		return section;
	}

	// A total past the largest number stops there.
	private static int sum(int total, int more)
	{
		return (int) Math.min(Integer.MAX_VALUE, (long) total + more);
	}

	private static void removeLastItem(Source source)
	{
		Iterator<Integer> items = source.items.keySet().iterator();
		while (items.hasNext())
		{
			items.next();
		}
		items.remove();
	}

	private int lines()
	{
		return sources.values().stream().mapToInt(source -> source.items.size()).sum();
	}

	private String write(long atMillis)
	{
		StringBuilder sb = new StringBuilder(MAX_BYTES);
		sb.append(",\"loot\":{\"availability\":\"").append(TelemetryGroupObservation.CURRENT)
			.append("\",\"observedAt\":").append(atMillis)
			.append(",\"complete\":").append(complete).append(",\"sources\":[");
		String separator = "";
		for (Map.Entry<Integer, Source> source : sources.entrySet())
		{
			sb.append(separator).append("{\"npcId\":").append(source.getKey())
				.append(",\"drops\":").append(source.getValue().drops).append(",\"items\":[");
			separator = "";
			for (Map.Entry<Integer, Integer> item : source.getValue().items.entrySet())
			{
				sb.append(separator).append("{\"itemId\":").append(item.getKey())
					.append(",\"quantity\":").append(item.getValue()).append('}');
				separator = ",";
			}
			sb.append("]}");
			separator = ",";
		}
		return sb.append("]}").toString();
	}
}
