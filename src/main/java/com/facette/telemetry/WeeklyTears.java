package com.facette.telemetry;

/**
 * When the character was last seen collecting in Tears of Guthix in this login: the {@code weekly} section of
 * {@code character-v5.json}. It follows one of the game's variables and remembers nothing from one login to the
 * next. Used only under {@link TelemetryCharacterState}'s lock.
 */
final class WeeklyTears
{
	/** The whole section as written, with its name and the comma before it. */
	static final int MAX_BYTES = 120;

	private static final int NOT_KNOWN = -1;

	private int collected = NOT_KNOWN;
	// This visit has its time already. A visit ends when the count goes back to 0.
	private boolean counted;
	private Long collectedAt;

	/** One game tick's count, as the section's values. The first one is only where it starts from. */
	String read(int count, long nowMillis)
	{
		if (count == 0)
		{
			counted = false;
		}
		else if (collected != NOT_KNOWN && count > collected && !counted)
		{
			counted = true;
			collectedAt = nowMillis;
		}
		collected = count;
		return "\"tearsOfGuthixAt\":" + collectedAt;
	}

	/** Game ticks were missed, so the next count is where it starts from again. The time stays. */
	void missedTicks()
	{
		collected = NOT_KNOWN;
	}
}
