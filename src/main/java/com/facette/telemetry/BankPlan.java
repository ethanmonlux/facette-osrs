package com.facette.telemetry;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the player should end up with: exact item ids and amounts, in the backpack or worn. It says
 * nothing about where it came from, and holds nothing that could start an action.
 */
final class BankPlan
{
	static final class Item
	{
		final int id;
		/**
		 * The exact amount to end up with. 0 means none in the backpack. Worn, it is at least 1, and
		 * more than that counts only for what stacks, such as ammo.
		 */
		final int quantity;
		final boolean worn;

		Item(int id, int quantity, boolean worn)
		{
			this.id = id;
			this.quantity = quantity;
			this.worn = worn;
		}
	}

	private final String planId;
	private final boolean fresh;
	private final Map<Integer, Item> items;

	/** @param fresh whether anything in the backpack that is not named goes back */
	BankPlan(String planId, boolean fresh, List<Item> items)
	{
		this.planId = planId;
		this.fresh = fresh;
		Map<Integer, Item> byId = new LinkedHashMap<>();
		for (Item item : items)
		{
			if (byId.put(item.id, item) != null)
			{
				throw new IllegalArgumentException("an item is named twice");
			}
		}
		this.items = Collections.unmodifiableMap(byId);
	}

	String getPlanId()
	{
		return planId;
	}

	boolean isFresh()
	{
		return fresh;
	}

	Collection<Item> getItems()
	{
		return items.values();
	}

	boolean names(int itemId)
	{
		return items.containsKey(itemId);
	}

	/** Whether following the other plan would end the same way. The plan's own id doesn't count. */
	boolean asksForTheSameAs(BankPlan other)
	{
		if (fresh != other.fresh || items.size() != other.items.size())
		{
			return false;
		}
		for (Item item : items.values())
		{
			Item theirs = other.items.get(item.id);
			if (theirs == null || theirs.quantity != item.quantity || theirs.worn != item.worn)
			{
				return false;
			}
		}
		return true;
	}
}
