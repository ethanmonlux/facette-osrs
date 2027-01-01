package com.facette.telemetry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;

/**
 * Which of a fixed list of effects are on for the local player, and when each ends: the {@code effects}
 * section of {@code character-v5.json}. It reads the same variables as RuneLite's own Timers &amp; Buffs,
 * Poison and Cannon plugins, once per game tick, and nothing about another player, an enemy or the chat.
 * A hop, a logout and a profile change each start a new one. Used only under
 * {@link TelemetryCharacterState}'s lock.
 */
final class TimedEffects
{
	static final int MAX_ACTIVE = 12;

	private static final long TICK_MILLIS = 600L;

	// An end time is written again only when it moves by more than this.
	private static final long SLACK_MILLIS = 2 * TICK_MILLIS;

	// One variable for all four: above 0 is poisoned, from a million on envenomed, below 0 protected
	// from poison, and below -38 from venom too.
	private static final int VENOM = 1_000_000;
	private static final int VENOM_PROTECTION = 38;

	private static final int CANNON_PLACED = 4;

	// Every effect there is, one line each: the word in the file, game ticks for one unit of its counter
	// (0 for on and off only), and the counter, which is on above 0. The words are listed in SCHEMA.md.
	private static final Effect[] EFFECTS = {
		new Effect("poison", 0, v -> v.varp(VarPlayerID.POISON) < VENOM ? v.varp(VarPlayerID.POISON) : 0),
		new Effect("venom", 0, v -> v.varp(VarPlayerID.POISON) >= VENOM ? 1 : 0),
		new Effect("antipoison", 30, v -> -v.varp(VarPlayerID.POISON)),
		new Effect("antivenom", 30, v -> -v.varp(VarPlayerID.POISON), VENOM_PROTECTION),
		new Effect("antifire", 30, v -> v.varbit(VarbitID.ANTIFIRE_POTION)),
		new Effect("super_antifire", 20, v -> v.varbit(VarbitID.SUPER_ANTIFIRE_POTION)),
		// The duration can stand above 0 while stamina is off.
		new Effect("stamina", 10,
			v -> v.varbit(VarbitID.STAMINA_ACTIVE) == 1 ? v.varbit(VarbitID.STAMINA_DURATION) : 0),
		new Effect("prayer_regeneration", 12, v -> v.varbit(VarbitID.PRAYER_REGENERATION_POTION_TIMER)),
		new Effect("goading", 6, v -> v.varbit(VarbitID.GOADING_POTION_TIMER)),
		new Effect("divine_combat", 1, v -> v.varbit(VarbitID.DIVINECOMBAT_POTION_TIME)),
		new Effect("divine_bastion", 1, v -> v.varbit(VarbitID.DIVINEBASTION_POTION_TIME)),
		new Effect("divine_battlemage", 1, v -> v.varbit(VarbitID.DIVINEBATTLEMAGE_POTION_TIME)),
		new Effect("moonlight", 1, v -> v.varbit(VarbitID.MOONLIGHT_POTION_TIME)),
		// A combined potion sets these too, so one counts only when it lasts longer.
		new Effect("divine_attack", 1, v -> longer(v.varbit(VarbitID.DIVINEATTACK_POTION_TIME),
			v.varbit(VarbitID.DIVINECOMBAT_POTION_TIME))),
		new Effect("divine_strength", 1, v -> longer(v.varbit(VarbitID.DIVINESTRENGTH_POTION_TIME),
			v.varbit(VarbitID.DIVINECOMBAT_POTION_TIME))),
		// Moonlight's own part of it can run one tick longer than moonlight.
		new Effect("divine_defence", 1, v -> longer(v.varbit(VarbitID.DIVINEDEFENCE_POTION_TIME),
			v.varbit(VarbitID.DIVINECOMBAT_POTION_TIME), v.varbit(VarbitID.DIVINEBASTION_POTION_TIME),
			v.varbit(VarbitID.DIVINEBATTLEMAGE_POTION_TIME), v.varbit(VarbitID.MOONLIGHT_POTION_TIME) + 1)),
		new Effect("divine_ranging", 1, v -> longer(v.varbit(VarbitID.DIVINERANGE_POTION_TIME),
			v.varbit(VarbitID.DIVINEBASTION_POTION_TIME))),
		new Effect("divine_magic", 1, v -> longer(v.varbit(VarbitID.DIVINEMAGIC_POTION_TIME),
			v.varbit(VarbitID.DIVINEBATTLEMAGE_POTION_TIME))),
		new Effect("imbued_heart", 10, v -> v.varbit(VarbitID.IMBUED_HEART_TIMER)),
		new Effect("surge", 10, v -> v.varbit(VarbitID.SURGE_POTION_TIMER)),
		new Effect("charge", 2, v -> v.varp(VarPlayerID.MAGEARENA_CHARGE)),
		new Effect("magic_imbue", 10, v -> v.varbit(VarbitID.MAGIC_IMBUE_ACTIVE)),
		new Effect("dragonfire_shield", 8, v -> v.varbit(VarbitID.DRAGONFIRE_SHIELD_RECHARGE)),
		new Effect("thrall", 0, v -> v.varbit(VarbitID.ARCEUUS_RESURRECTION_ACTIVE)),
		new Effect("thrall_cooldown", 0, v -> v.varbit(VarbitID.ARCEUUS_RESURRECTION_COOLDOWN)),
		new Effect("death_charge", 0, v -> v.varbit(VarbitID.ARCEUUS_DEATH_CHARGE_ACTIVE)),
		new Effect("death_charge_cooldown", 0, v -> v.varbit(VarbitID.ARCEUUS_DEATH_CHARGE_COOLDOWN)),
		new Effect("vengeance", 0, v -> v.varbit(VarbitID.VENGEANCE_REBOUND)),
		new Effect("vengeance_cooldown", 0, v -> v.varbit(VarbitID.VENGEANCE_TIMELIMIT)),
		new Effect("shadow_veil", 0, v -> v.varbit(VarbitID.ARCEUUS_SHADOW_VEIL_ACTIVE)),
		new Effect("shadow_veil_cooldown", 0, v -> v.varbit(VarbitID.ARCEUUS_SHADOW_VEIL_COOLDOWN)),
		new Effect("ward_cooldown", 0, v -> v.varbit(VarbitID.ARCEUUS_WARD_COOLDOWN)),
		new Effect("corruption_cooldown", 0, v -> v.varbit(VarbitID.ARCEUUS_CORRUPTION_COOLDOWN)),
		new Effect("spellbook_swap", 0, v -> v.varbit(VarbitID.LUNAR_SPELLBOOK_CHANGE)),
		new Effect("cannon", v -> v.varp(VarPlayerID.DROPCANNON) == CANNON_PLACED ? 1 : 0,
			v -> v.varp(VarPlayerID.ROCKTHROWER)),
		new Effect("cannon_broken", 0, v -> v.varp(VarPlayerID.DROPCANNON) == CANNON_PLACED
			? v.varbit(VarbitID.MCANNON_DECAYED) : 0),
	};

	/** The game's variables, by number. */
	private static final class Values
	{
		private final IntUnaryOperator varps;
		private final IntUnaryOperator varbits;

		private Values(IntUnaryOperator varps, IntUnaryOperator varbits)
		{
			this.varps = varps;
			this.varbits = varbits;
		}

		private int varp(int number)
		{
			return varps.applyAsInt(number);
		}

		private int varbit(int number)
		{
			return varbits.applyAsInt(number);
		}
	}

	private static final class Effect
	{
		private final String id;
		private final int ticksPerUnit;
		private final ToIntFunction<Values> counter;
		// On while the counter is above this.
		private final int above;
		// What is loaded, or null for an effect without an amount.
		private final ToIntFunction<Values> amount;

		private Effect(String id, int ticksPerUnit, ToIntFunction<Values> counter)
		{
			this(id, ticksPerUnit, counter, 0);
		}

		private Effect(String id, int ticksPerUnit, ToIntFunction<Values> counter, int above)
		{
			this(id, ticksPerUnit, counter, above, null);
		}

		private Effect(String id, ToIntFunction<Values> counter, ToIntFunction<Values> amount)
		{
			this(id, 0, counter, 0, amount);
		}

		private Effect(String id, int ticksPerUnit, ToIntFunction<Values> counter, int above,
			ToIntFunction<Values> amount)
		{
			this.id = id;
			this.ticksPerUnit = ticksPerUnit;
			this.counter = counter;
			this.above = above;
			this.amount = amount;
		}
	}

	/** What is known of one effect from the ticks so far. */
	private static final class Clock
	{
		private int counter;
		// The game tick of the counter's next step, and whether that is known or only the soonest it can be.
		private long nextStep;
		private boolean known;
		private Long endsAt;
		private String json;
	}

	private final Clock[] clocks = new Clock[EFFECTS.length];
	private long tick;

	TimedEffects()
	{
		for (int i = 0; i < clocks.length; i++)
		{
			clocks[i] = new Clock();
		}
	}

	/** Reads one game tick and returns the section's values: what is on now, in the table's order. */
	String read(IntUnaryOperator varps, IntUnaryOperator varbits, long nowMillis)
	{
		Values values = new Values(varps, varbits);
		tick++;
		List<Clock> active = new ArrayList<>();
		for (int i = 0; i < EFFECTS.length; i++)
		{
			Effect effect = EFFECTS[i];
			Clock clock = clocks[i];
			int counter = effect.counter.applyAsInt(values);
			if (effect.ticksPerUnit > 0)
			{
				follow(clock, counter, effect.ticksPerUnit);
			}
			if (counter <= effect.above)
			{
				clock.endsAt = null;
				continue;
			}
			if (effect.ticksPerUnit > 0)
			{
				long ticksLeft = clock.nextStep - tick
					+ (counter - effect.above - 1L) * effect.ticksPerUnit;
				long endsAt = nowMillis + ticksLeft * TICK_MILLIS;
				if (clock.endsAt == null || Math.abs(endsAt - clock.endsAt) > SLACK_MILLIS)
				{
					clock.endsAt = endsAt;
				}
			}
			clock.json = "{\"id\":\"" + effect.id + "\",\"endsAt\":" + clock.endsAt + ",\"amount\":"
				+ (effect.amount == null ? "null" : Integer.toString(effect.amount.applyAsInt(values)))
				+ '}';
			active.add(clock);
		}
		while (active.size() > MAX_ACTIVE)
		{
			// One without an end never counts as ending last.
			active.remove(active.stream().max(
				Comparator.comparingLong(clock -> clock.endsAt == null ? Long.MIN_VALUE : clock.endsAt))
				.get());
		}
		StringBuilder sb = new StringBuilder(128).append("\"active\":[");
		String separator = "";
		for (Clock clock : active)
		{
			sb.append(separator).append(clock.json);
			separator = ",";
		}
		return sb.append(']').toString();
	}

	/** Works out when the counter steps next. */
	private void follow(Clock clock, int counter, int ticksPerUnit)
	{
		int before = clock.counter;
		clock.counter = counter;
		if (counter <= 0)
		{
			clock.known = false;
		}
		else if (tick > 1 && (before == 0 || counter == before - 1))
		{
			// It started, or it stepped.
			clock.nextStep = tick + ticksPerUnit;
			clock.known = true;
		}
		else if (counter != before)
		{
			if (!clock.known)
			{
				// Seen at login, or protection drunk while poisoned: the step may be nearly over.
				clock.nextStep = tick + 1;
			}
			// Another dose partway keeps the game's rhythm.
			while (clock.nextStep <= tick)
			{
				clock.nextStep += ticksPerUnit;
			}
		}
	}

	// A single potion's counter, or 0 when one of the combined ones lasts as long.
	private static int longer(int single, int... combined)
	{
		for (int other : combined)
		{
			if (other >= single)
			{
				return 0;
			}
		}
		return single;
	}
}
