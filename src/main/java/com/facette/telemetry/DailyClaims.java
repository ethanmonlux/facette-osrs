package com.facette.telemetry;

import java.util.function.IntUnaryOperator;
import net.runelite.api.gameval.VarbitID;

/**
 * What the character has claimed, bought or used today, in the game's own numbers: the {@code dailies} section
 * of {@code character-v5.json}. The same variables as RuneLite's own Daily Task Indicator and Item Charges
 * plugins read.
 */
final class DailyClaims
{
	/** The whole section as written, with its name and the comma before it. */
	static final int MAX_BYTES = 330;

	// Every daily there is, one line each: the word in the file and its variable.
	private static final Daily[] DAILIES = {
		new Daily("herbBoxes", VarbitID.NZONE_HERBBOXES_PURCHASED),
		new Daily("battlestaves", VarbitID.ZAFF_LAST_CLAIMED),
		new Daily("lundailRunes", VarbitID.LUNDAIL_LAST_CLAIMED),
		new Daily("bonemeal", VarbitID.MORYTANIA_SLIME_CLAIMED),
		new Daily("essence", VarbitID.ARDOUGNE_FREE_ESSENCE),
		new Daily("sand", VarbitID.YANILLE_SAND_CLAIMED),
		new Daily("explorerRingAlchs", VarbitID.LUMBRIDGE_FREE_ALCHS),
		new Daily("flax", VarbitID.SEERS_FREE_FLAX),
		new Daily("ogreArrows", VarbitID.WESTERN_RANTZ_ARROWS),
		new Daily("dynamite", VarbitID.KOUREND_FREE_DYNAMITE),
	};

	private static final class Daily
	{
		private final String word;
		private final int varbit;

		private Daily(String word, int varbit)
		{
			this.word = word;
			this.varbit = varbit;
		}
	}

	private DailyClaims()
	{
	}

	/** Reads the section's values from the client's varbits, by number. */
	static String read(IntUnaryOperator varbits)
	{
		StringBuilder sb = new StringBuilder(MAX_BYTES).append("\"values\":{");
		String separator = "";
		for (Daily daily : DAILIES)
		{
			sb.append(separator).append('"').append(daily.word).append("\":")
				.append(varbits.applyAsInt(daily.varbit));
			separator = ",";
		}
		return sb.append('}').toString();
	}
}
