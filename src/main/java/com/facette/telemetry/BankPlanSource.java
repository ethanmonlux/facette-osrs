package com.facette.telemetry;

/**
 * Where the plan to show comes from. Everything that shows it knows only this, so the same list works
 * from a file another program writes or from text the player pastes.
 */
interface BankPlanSource
{
	/** Looks for a newer plan. Called off the client thread, and only while the bank is open. */
	void refresh();

	/** The plan to show now, or null. Cheap: called on the client thread many times a second. */
	BankPlan getPlan();
}
