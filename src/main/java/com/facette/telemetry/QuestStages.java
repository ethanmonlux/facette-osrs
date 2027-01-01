package com.facette.telemetry;

import java.util.Map;
import java.util.TreeMap;
import net.runelite.api.Client;

/**
 * How far along each quest in progress is, as the game's own number: the {@code questStages} section of
 * {@code character-v5.json}. Which number means which step is different for every quest, and is up to a reader.
 */
final class QuestStages
{
	/** The whole section as written, with its name and the comma before it. */
	static final int MAX_BYTES = 1_500;

	static final int MAX_QUESTS = 100;

	static final String NO_VALUES = "\"values\":null";

	// The game's own quest_progress_get, which quest_status_get, the one behind Quest.getState, runs too.
	private static final int QUEST_PROGRESS_GET = 4024;

	static final int NOT_KNOWN = -1;

	// The section's name, availability and time at their widest, and its brackets.
	private static final int HEAD_BYTES = 100;

	private final Map<Integer, Integer> stages = new TreeMap<>();

	/** One quest's number, on the client thread, or a negative one when the game gives none. */
	static int read(Client client, int questId)
	{
		try
		{
			client.runScript(QUEST_PROGRESS_GET, questId);
			return client.getIntStack()[0];
		}
		catch (RuntimeException e)
		{
			return NOT_KNOWN;
		}
	}

	/** One quest was read. Without a number it's left out. */
	void observe(int questId, int stage)
	{
		if (stage < 0)
		{
			stages.remove(questId);
		}
		else
		{
			stages.put(questId, stage);
		}
	}

	/** The section's values, with the quests read so far. */
	String values()
	{
		StringBuilder sb = new StringBuilder(256).append("\"values\":[");
		int pairs = 0;
		for (Map.Entry<Integer, Integer> stage : stages.entrySet())
		{
			String pair = (pairs == 0 ? "[" : ",[") + stage.getKey() + "," + stage.getValue() + "]";
			if (pairs == MAX_QUESTS || sb.length() + pair.length() > MAX_BYTES - HEAD_BYTES)
			{
				break;
			}
			sb.append(pair);
			pairs++;
		}
		return sb.append(']').toString();
	}
}
