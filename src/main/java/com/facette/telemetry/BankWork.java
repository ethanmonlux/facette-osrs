package com.facette.telemetry;

import java.util.ArrayList;
import java.util.List;

/** What is left to do to get from what the player has to what a plan asks for. */
final class BankWork
{
	enum Kind
	{
		/** Take from the bank into the backpack. */
		TAKE,
		/** Take from the bank to wear. */
		TAKE_TO_WEAR,
		/** Wear, from the backpack. */
		WEAR,
		/** Put back, from the backpack into the bank. */
		PUT_BACK
	}

	/** An amount still to move, and how many there are where it is moved from. */
	static final class Want
	{
		final int need;
		final int have;

		private Want(int need, int have)
		{
			this.need = need;
			this.have = have;
		}
	}

	static final class Task
	{
		final Kind kind;
		final int itemId;
		/** How many to move, and how many there are where they are moved from. */
		final Want want;
		/** Nothing can be taken into a full backpack, unless it stacks onto something there. */
		final boolean waiting;

		private Task(Kind kind, int itemId, int need, int have, boolean waiting)
		{
			this.kind = kind;
			this.itemId = itemId;
			this.want = new Want(need, have);
			this.waiting = waiting;
		}

		boolean isInBank()
		{
			return kind == Kind.TAKE || kind == Kind.TAKE_TO_WEAR;
		}
	}

	static final class Shortage
	{
		final int itemId;
		final int missing;

		private Shortage(int itemId, int missing)
		{
			this.itemId = itemId;
			this.missing = missing;
		}
	}

	final List<Task> tasks = new ArrayList<>();
	final List<Shortage> shortages = new ArrayList<>();
	/** Backpack slots that hold something that doesn't belong. */
	int strays;

	private final BankContents contents;

	BankWork(BankPlan plan, BankContents contents)
	{
		this.contents = contents;
		for (BankPlan.Item item : plan.getItems())
		{
			if (item.worn)
			{
				addWorn(item, plan.isFresh());
			}
			else
			{
				addCarried(item);
			}
		}
		if (plan.isFresh())
		{
			for (int itemId : contents.backpackItems())
			{
				if (!plan.names(itemId))
				{
					putBack(itemId, contents.inBackpack(itemId));
				}
			}
		}
	}

	private void addCarried(BankPlan.Item item)
	{
		int need = item.quantity - contents.inBackpack(item.id);
		if (need > 0)
		{
			take(Kind.TAKE, item.id, need);
		}
		else if (need < 0)
		{
			putBack(item.id, -need);
		}
	}

	private void addWorn(BankPlan.Item item, boolean fresh)
	{
		if (contents.isStackable(item.id))
		{
			addWornStack(item);
			return;
		}
		int carried = contents.inBackpack(item.id);
		int spare = carried;
		if (!contents.isWorn(item.id))
		{
			if (carried == 0)
			{
				take(Kind.TAKE_TO_WEAR, item.id, 1);
				return;
			}
			tasks.add(new Task(Kind.WEAR, item.id, 1, carried, false));
			spare = carried - 1;
		}
		if (fresh && spare > 0)
		{
			putBack(item.id, spare);
		}
	}

	// A stack is worn whole, so the backpack has to hold exactly what is missing first.
	private void addWornStack(BankPlan.Item item)
	{
		int carried = contents.inBackpack(item.id);
		int missing = Math.max(0, item.quantity - contents.wornCount(item.id));
		if (carried > missing)
		{
			putBack(item.id, carried - missing);
			return;
		}
		if (carried < missing)
		{
			take(Kind.TAKE_TO_WEAR, item.id, missing - carried);
		}
		if (carried > 0 && (carried == missing || contents.inBank(item.id) == 0))
		{
			tasks.add(new Task(Kind.WEAR, item.id, 1, carried, false));
		}
	}

	private void take(Kind kind, int itemId, int need)
	{
		int have = contents.inBank(itemId);
		if (have > 0)
		{
			boolean fits = contents.hasFreeSlot()
				|| contents.isStackable(itemId) && contents.inBackpack(itemId) > 0;
			tasks.add(new Task(kind, itemId, need, have, !fits));
		}
		if (have < need)
		{
			shortages.add(new Shortage(itemId, need - have));
		}
	}

	private void putBack(int itemId, int count)
	{
		tasks.add(new Task(Kind.PUT_BACK, itemId, count, contents.inBackpack(itemId), false));
		strays += contents.isStackable(itemId) ? 1 : count;
	}
}
