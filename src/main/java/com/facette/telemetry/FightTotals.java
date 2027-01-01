package com.facette.telemetry;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.runelite.api.NPC;

/**
 * The monsters the player hit that then died, as totals for each NPC id in one login, and the one being
 * fought now: the {@code fights} section of {@code character-v5.json}. Of other players it knows only that
 * somebody else hit the same monster. No list of single kills is kept, and the section has a fixed amount of
 * room. When that runs out, the monster killed longest ago goes. Used only under
 * {@link TelemetryCharacterState}'s lock.
 */
final class FightTotals
{
	/** The whole section as written, with its name and the comma before it. */
	static final int MAX_BYTES = 1_200;

	static final int MAX_MONSTERS = 12;

	/** A monster not hit for longer than this is not the one being fought now. */
	static final int RECENT_TICKS = 100;

	/** How far apart a monster going and its loot may be. */
	static final int LOOT_TICKS = 5;

	// What the section needs besides the values written here, at its widest.
	private static final int FRAME_BYTES = (",\"fights\":{\"availability\":\""
		+ TelemetryGroupObservation.CURRENT + "\",\"observedAt\":" + Long.MAX_VALUE + ",}").length();

	/** One monster that somebody has hit, for as long as it is there. */
	private static final class Body
	{
		// The id at the player's first hit, which is the one counted, and the latest one.
		private int id;
		private int latestId;
		private boolean mine;
		private boolean shared;
		private boolean dead;
		private long firstHitTick;
		private long firstHitAt;
		private long lastHitTick;
		private long endTick;
		// Its place among all the ends so far. Two on one game tick still have an order.
		private long endOrder;
		private long endAt;
		// Once it is gone, the last tick on which loot can still be its own.
		private long lootUntil = Long.MAX_VALUE;

		private boolean isCalled(int npcId)
		{
			return npcId == id || npcId == latestId;
		}
	}

	private static final class Kills
	{
		private int kills;
		private int shared;
		private long lastOrder;
		private long lastAt;
		private long lastTicks;
	}

	/** Loot that no kill has been found for yet. */
	private static final class Loot
	{
		private final int npcId;
		private final long until;

		private Loot(int npcId, long until)
		{
			this.npcId = npcId;
			this.until = until;
		}
	}

	// By the monster itself, which stays the same when its id changes. Its index isn't enough: a boat is a
	// small world of its own, where another monster can have the same one.
	private final Map<NPC, Body> bodies = new LinkedHashMap<>();
	// Counted, with their loot still to come.
	private final List<Body> waitingForLoot = new ArrayList<>();
	// Gone with health left. Loot says that one died rather than was left behind.
	private final List<Body> gone = new ArrayList<>();
	private final List<Loot> unclaimed = new ArrayList<>();
	// By id, the one killed longest ago first.
	private final Map<Integer, Kills> killed = new LinkedHashMap<>();
	private boolean complete = true;
	private boolean fought;
	private long tick;
	private long ends;

	/**
	 * A hit on a monster, a 0 included, by the player or by somebody else.
	 *
	 * @param dying RuneLite's own test for a monster that is dying
	 */
	void hit(NPC npc, boolean mine, Predicate<NPC> dying, long atMillis)
	{
		Body body = bodies.get(npc);
		if (body != null && body.dead)
		{
			if (dying.test(npc))
			{
				return;
			}
			// It came back to life without leaving.
			body.lootUntil = tick + LOOT_TICKS;
			body = null;
		}
		if (body == null)
		{
			body = new Body();
			bodies.put(npc, body);
		}
		if (!mine)
		{
			body.shared = true;
			return;
		}
		if (!body.mine)
		{
			body.mine = true;
			body.id = npc.getId();
			body.latestId = body.id;
			body.firstHitTick = tick;
			body.firstHitAt = atMillis;
			fought = true;
		}
		body.lastHitTick = tick;
	}

	/** One game tick, after its hits. */
	void tick(Predicate<NPC> dying, long atMillis)
	{
		for (Map.Entry<NPC, Body> entry : bodies.entrySet())
		{
			NPC npc = entry.getKey();
			Body body = entry.getValue();
			if (body.dead)
			{
				continue;
			}
			body.latestId = npc.getId();
			if (dying.test(npc))
			{
				die(body, atMillis);
			}
		}
		tick++;
		waitingForLoot.removeIf(body -> body.lootUntil < tick);
		gone.removeIf(body -> body.lootUntil < tick);
		unclaimed.removeIf(loot -> loot.until < tick);
	}

	/** A monster is no longer there: it died, or it is out of sight. */
	void despawn(NPC npc, long atMillis)
	{
		Body body = bodies.remove(npc);
		if (body == null || !body.mine)
		{
			return;
		}
		if (!body.dead && npc.isDead())
		{
			die(body, atMillis);
		}
		body.lootUntil = tick + LOOT_TICKS;
		if (!body.dead)
		{
			end(body, atMillis);
			if (claimLoot(body))
			{
				count(body);
			}
			else
			{
				gone.add(body);
			}
		}
	}

	/** Loot of the player's own. It belongs to a counted kill first, then to a monster that just went. */
	void loot(int npcId)
	{
		if (take(waitingForLoot, npcId) != null)
		{
			return;
		}
		Body body = take(gone, npcId);
		if (body != null)
		{
			count(body);
		}
		else
		{
			unclaimed.add(new Loot(npcId, tick + LOOT_TICKS));
		}
	}

	/** Forgets what is being fought, because game ticks were missed. The totals stay. */
	void dropOpen()
	{
		bodies.clear();
		waitingForLoot.clear();
		gone.clear();
		unclaimed.clear();
	}

	/** The section's values, or null before the first fight. All of it is ASCII. */
	String values()
	{
		if (!fought)
		{
			return null;
		}
		String values = write();
		while (killed.size() > MAX_MONSTERS || values.length() + FRAME_BYTES > MAX_BYTES)
		{
			complete = false;
			killed.remove(killed.keySet().iterator().next());
			values = write();
		}
		return values;
	}

	private void die(Body body, long atMillis)
	{
		body.dead = true;
		if (!body.mine)
		{
			return;
		}
		end(body, atMillis);
		count(body);
		if (!claimLoot(body))
		{
			waitingForLoot.add(body);
		}
	}

	private void end(Body body, long atMillis)
	{
		body.endTick = tick;
		body.endOrder = ++ends;
		body.endAt = atMillis;
	}

	private void count(Body body)
	{
		Kills kills = killed.computeIfAbsent(body.id, id -> new Kills());
		kills.kills++;
		kills.shared += body.shared ? 1 : 0;
		// Loot can confirm a death after a later one was counted. That one stays the latest.
		if (body.endOrder < kills.lastOrder)
		{
			return;
		}
		kills.lastOrder = body.endOrder;
		kills.lastAt = body.endAt;
		kills.lastTicks = body.endTick - body.firstHitTick;
		// Put back at the end, and then whatever died after it behind it.
		killed.remove(body.id);
		killed.put(body.id, kills);
		for (Integer id : new ArrayList<>(killed.keySet()))
		{
			if (killed.get(id).lastOrder > kills.lastOrder)
			{
				killed.put(id, killed.remove(id));
			}
		}
	}

	private boolean claimLoot(Body body)
	{
		for (Iterator<Loot> loot = unclaimed.iterator(); loot.hasNext(); )
		{
			if (body.isCalled(loot.next().npcId))
			{
				loot.remove();
				return true;
			}
		}
		return false;
	}

	private static Body take(List<Body> bodies, int npcId)
	{
		for (Iterator<Body> each = bodies.iterator(); each.hasNext(); )
		{
			Body body = each.next();
			if (body.isCalled(npcId))
			{
				each.remove();
				return body;
			}
		}
		return null;
	}

	private String write()
	{
		Body now = null;
		for (Body body : bodies.values())
		{
			if (body.mine && !body.dead && tick - body.lastHitTick <= RECENT_TICKS
				&& (now == null || body.firstHitTick < now.firstHitTick))
			{
				now = body;
			}
		}
		StringBuilder sb = new StringBuilder(MAX_BYTES);
		sb.append("\"complete\":").append(complete).append(",\"now\":");
		if (now == null)
		{
			sb.append("null");
		}
		else
		{
			sb.append("{\"npcId\":").append(now.id)
				.append(",\"startedAt\":").append(now.firstHitAt).append('}');
		}
		sb.append(",\"killed\":[");
		String separator = "";
		for (Map.Entry<Integer, Kills> entry : killed.entrySet())
		{
			Kills kills = entry.getValue();
			sb.append(separator).append("{\"npcId\":").append(entry.getKey())
				.append(",\"kills\":").append(kills.kills)
				.append(",\"shared\":").append(kills.shared)
				.append(",\"lastAt\":").append(kills.lastAt)
				.append(",\"lastTicks\":").append(kills.lastTicks).append('}');
			separator = ",";
		}
		return sb.append(']').toString();
	}
}
