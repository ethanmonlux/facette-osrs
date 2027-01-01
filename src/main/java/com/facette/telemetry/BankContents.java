package com.facette.telemetry;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** What is really in the bank, the backpack and worn at one moment. */
final class BankContents
{
	static final int BACKPACK_SLOTS = 28;

	private final Map<Integer, Integer> bank = new HashMap<>();
	private final Map<Integer, Integer> backpack = new HashMap<>();
	private final Map<Integer, Integer> worn = new HashMap<>();
	private final Set<Integer> stackable = new HashSet<>();
	private final Map<Integer, Integer> unnoted = new HashMap<>();

	/** The item in each backpack slot, or -1. */
	final int[] slots = new int[BACKPACK_SLOTS];

	/** Whether the bank hands items out as notes. */
	boolean asNotes;

	BankContents()
	{
		Arrays.fill(slots, -1);
	}

	void putInBank(int itemId, int quantity)
	{
		bank.merge(itemId, quantity, Integer::sum);
	}

	void putInBackpack(int slot, int itemId, int quantity)
	{
		slots[slot] = itemId;
		backpack.merge(itemId, quantity, Integer::sum);
	}

	void wear(int itemId, int quantity)
	{
		worn.merge(itemId, quantity, Integer::sum);
	}

	void markStackable(int itemId)
	{
		stackable.add(itemId);
	}

	/** Marks an item as the note of another one. The bank only ever holds that other one. */
	void markNote(int noteId, int itemId)
	{
		unnoted.put(noteId, itemId);
	}

	boolean isNote(int itemId)
	{
		return unnoted.containsKey(itemId);
	}

	/** What the bank holds for an item: the item a note stands for, otherwise the item itself. */
	int bankIdOf(int itemId)
	{
		return unnoted.getOrDefault(itemId, itemId);
	}

	int inBank(int itemId)
	{
		return bank.getOrDefault(bankIdOf(itemId), 0);
	}

	int inBackpack(int itemId)
	{
		return backpack.getOrDefault(itemId, 0);
	}

	Set<Integer> backpackItems()
	{
		return backpack.keySet();
	}

	boolean isWorn(int itemId)
	{
		return worn.containsKey(itemId);
	}

	int wornCount(int itemId)
	{
		return worn.getOrDefault(itemId, 0);
	}

	boolean isStackable(int itemId)
	{
		return stackable.contains(itemId);
	}

	boolean hasFreeSlot()
	{
		for (int item : slots)
		{
			if (item == -1)
			{
				return true;
			}
		}
		return false;
	}
}
