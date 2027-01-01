package com.facette.telemetry;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

/**
 * Every switch the plugin has, in the order RuneLite shows them. A name wider than about 185 pixels is
 * cut off in its panel.
 */
@ConfigGroup(FacetteCompanionConfig.GROUP)
public interface FacetteCompanionConfig extends Config
{
	String GROUP = "facette-companion";

	String REMEMBER_CHARACTER = "rememberCharacter";

	String SHARE_LOOT = "shareLoot";

	@ConfigItem(
		keyName = "highlightBankPlan",
		name = "Show your list in the bank",
		description = "With a list from Facette, your bank shows only what's still to take, and how many. "
			+ "It uses RuneLite's own Bank Tags. Press any bank tab to see everything. Our plugin never "
			+ "clicks or moves anything. Turn this off and the list isn't read.",
		position = 0
	)
	default boolean highlightBankPlan()
	{
		return true;
	}

	@ConfigItem(
		keyName = REMEMBER_CHARACTER,
		name = "Remember each character",
		description = "Gives each character a random ID, kept in RuneLite's settings, so Facette can pick "
			+ "up where you left off. Turning this off deletes the IDs.",
		position = 1
	)
	default boolean rememberCharacter()
	{
		return true;
	}

	@ConfigItem(
		keyName = "shareArea",
		name = "Share your area",
		description = "Tells Facette the general area you're in, such as a town or dungeon, and whether "
			+ "it's the Wilderness. Never your exact position. Turning it off stops reading it.",
		position = 2
	)
	default boolean shareArea()
	{
		return true;
	}

	@ConfigItem(
		keyName = SHARE_LOOT,
		name = "Share your loot",
		description = "Tells Facette what monsters and pickpockets dropped for you in this login, as "
			+ "totals for each. No prices or times. Turning it off stops counting and clears the totals.",
		position = 3
	)
	default boolean shareLoot()
	{
		return true;
	}

	@ConfigItem(
		keyName = "shareNotes",
		name = "Share notes from other plugins",
		description = "Passes on what other RuneLite plugins saved: farming, bird houses, Miscellania, item "
			+ "charges, best times, kill counts, loot, "
			+ "pets, "

			+ "past Grand Exchange trades, "

			+ "what's in your house and STASH units, "
			+ "and your Inventory Setups with their names and notes. "
			+ "Turning it off stops reading them.",
		position = 4
	)
	default boolean shareNotes()
	{
		return true;
	}
}
