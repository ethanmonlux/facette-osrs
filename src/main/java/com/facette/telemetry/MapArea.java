package com.facette.telemetry;

import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.Player;
import net.runelite.api.WorldEntity;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;

/**
 * The general area the player is in: the map region, a block of 64 by 64 squares, and the floor. The
 * exact square is known only inside {@link #read(Client)}. It is never returned, kept or logged.
 */
final class MapArea
{
	/** Some part of the way from the player to a region is missing. */
	static final int NOT_KNOWN = -1;

	private static final int REGION_BITS = 16;
	private static final int MAX_REGION = (1 << REGION_BITS) - 1;

	private MapArea()
	{
	}

	static int region(int area)
	{
		return area & MAX_REGION;
	}

	static int floor(int area)
	{
		return area >>> REGION_BITS;
	}

	/** The region and floor in one number, or {@link #NOT_KNOWN}. Client thread only. */
	static int read(Client client)
	{
		Player me = client.getLocalPlayer();
		WorldView top = client.getTopLevelWorldView();
		WorldView mine = me == null ? null : me.getWorldView();
		LocalPoint point = me == null ? null : me.getLocalLocation();
		if (top == null || mine == null || point == null)
		{
			return NOT_KNOWN;
		}
		if (!mine.isTopLevel())
		{
			// On a boat, which is a small world of its own: where the boat is.
			WorldEntity boat = top.worldEntities().byIndex(mine.getId());
			point = boat == null ? null : boat.transformToMainWorld(point);
			if (point == null)
			{
				return NOT_KNOWN;
			}
		}
		if (top.isInstance() && !isCopied(top, point))
		{
			return NOT_KNOWN;
		}
		// Undoes private copies, so a copy of a lair is the lair.
		WorldPoint square = WorldPoint.fromLocalInstance(client, point);
		int region = square.getRegionID();
		int floor = square.getPlane();
		return region < 0 || region > MAX_REGION || floor < 0 || floor >= Constants.MAX_Z
			? NOT_KNOWN : floor << REGION_BITS | region;
	}

	// Whether this part of a private copy was copied from anywhere. RuneLite's own conversion turns an
	// empty part into a place that does not exist.
	private static boolean isCopied(WorldView top, LocalPoint point)
	{
		int[][][] chunks = top.getInstanceTemplateChunks();
		int x = point.getSceneX() >> 3;
		int y = point.getSceneY() >> 3;
		int floor = top.getPlane();
		return chunks != null && floor >= 0 && floor < chunks.length && x >= 0 && x < chunks[floor].length
			&& y >= 0 && y < chunks[floor][x].length && chunks[floor][x][y] != -1;
	}
}
