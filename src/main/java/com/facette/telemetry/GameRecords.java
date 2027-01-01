package com.facette.telemetry;

import java.util.function.IntUnaryOperator;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;

/**
 * What the game itself keeps for the character: its kill and completion counts, each Combat Achievement and
 * diary task, and the spellbook it is on. The {@code records} section of {@code character-v5.json}. Every
 * value is one of the game's own variables, as it is, and nothing here gives one a name.
 */
final class GameRecords
{
	/** The whole section as written, with its name and the comma before it. */
	static final int MAX_BYTES = 2_600;

	// The game's totals of kills and completions. Not in it: totals of something smaller, such as waves,
	// levels and speedruns.
	static final int[] COUNT_VARPS = {
		VarPlayerID.TOTAL_BARROWS_CHESTS, VarPlayerID.TOTAL_ARMADYL_KILLS,
		VarPlayerID.TOTAL_BANDOS_KILLS, VarPlayerID.TOTAL_SARADOMIN_KILLS,
		VarPlayerID.TOTAL_ZAMORAK_KILLS, VarPlayerID.TOTAL_PRIME_KILLS, VarPlayerID.TOTAL_REX_KILLS,
		VarPlayerID.TOTAL_SUPREME_KILLS, VarPlayerID.TOTAL_CALLISTO_KILLS,
		VarPlayerID.TOTAL_VENENATIS_KILLS, VarPlayerID.TOTAL_VETION_KILLS,
		VarPlayerID.TOTAL_CHAOSELE_KILLS, VarPlayerID.TOTAL_KBD_KILLS, VarPlayerID.TOTAL_MOLE_KILLS,
		VarPlayerID.TOTAL_KALPHITE_KILLS, VarPlayerID.TOTAL_CORP_KILLS,
		VarPlayerID.TOTAL_SNAKEBOSS_KILLS, VarPlayerID.TOTAL_CHAOSFANATIC_KILLS,
		VarPlayerID.TOTAL_SCORPIA_KILLS, VarPlayerID.TOTAL_CRAZYARCHAEOLOGIST_KILLS,
		VarPlayerID.TOTAL_JAD_KILLS, VarPlayerID.TOTAL_KRAKEN_BOSS_KILLS, VarPlayerID.TOTAL_THERMY_KILLS,
		VarPlayerID.TOTAL_CERBERUS_KILLS, VarPlayerID.TOTAL_ABYSSALSIRE_KILLS,
		VarPlayerID.TOTAL_CATA_BOSS_KILLS, VarPlayerID.TOTAL_WINTERTODT_KILLS,
		VarPlayerID.TOTAL_HILLGIANT_BOSS_KILLS, VarPlayerID.TOTAL_COMPLETED_XERICCHAMBERS,
		VarPlayerID.TOTAL_ZUK_KILLS, VarPlayerID.TOTAL_DERANGEDARCHAEOLOGIST_KILLS,
		VarPlayerID.TOTAL_GARGBOSS_KILLS, VarPlayerID.TOTAL_VORKATH_KILLS,
		VarPlayerID.TOTAL_BRYOPHYTA_KILLS, VarPlayerID.TOTAL_COMPLETED_XERICCHAMBERS_CHALLENGE,
		VarPlayerID.TOTAL_COMPLETED_THEATREOFBLOOD, VarPlayerID.TOTAL_HYDRABOSS_KILLS,
		VarPlayerID.TOTAL_HESPORI_KILLS, VarPlayerID.TOTAL_MIMIC_KILLS,
		VarPlayerID.TOTAL_SARACHNIS_KILLS, VarPlayerID.TOTAL_ZALCANO_KILLS,
		VarPlayerID.TOTAL_COMPLETED_GAUNTLET, VarPlayerID.TOTAL_COMPLETED_GAUNTLET_HM,
		VarPlayerID.TOTAL_NIGHTMARE_KILLS, VarPlayerID.TOTAL_NIGHTMARE_CHALLENGE_KILLS,
		VarPlayerID.TOTAL_TEMPOROSS_KILLS, VarPlayerID.TOTAL_COMPLETED_THEATREOFBLOOD_HARD,
		VarPlayerID.TOTAL_COMPLETED_THEATREOFBLOOD_STORY, VarPlayerID.TOTAL_NEX_KILLS,
		VarPlayerID.TOTAL_GOTR_KILLS, VarPlayerID.TOTAL_COMPLETED_TOMBSOFAMASCUT_ENTRY,
		VarPlayerID.TOTAL_COMPLETED_TOMBSOFAMASCUT, VarPlayerID.TOTAL_COMPLETED_TOMBSOFAMASCUT_EXPERT,
		VarPlayerID.TOTAL_MUSPAH_KILLS, VarPlayerID.TOTAL_ARTIO_KILLS, VarPlayerID.TOTAL_SPINDEL_KILLS,
		VarPlayerID.TOTAL_CALVARION_KILLS, VarPlayerID.TOTAL_DUKE_SUCELLUS_KILLS,
		VarPlayerID.TOTAL_LEVIATHAN_KILLS, VarPlayerID.TOTAL_WHISPERER_KILLS,
		VarPlayerID.TOTAL_VARDORVIS_KILLS, VarPlayerID.TOTAL_VARDORVIS_AWAKENED_KILLS,
		VarPlayerID.TOTAL_WHISPERER_AWAKENED_KILLS, VarPlayerID.TOTAL_LEVIATHAN_AWAKENED_KILLS,
		VarPlayerID.TOTAL_DUKE_SUCELLUS_AWAKENED_KILLS, VarPlayerID.TOTAL_RAT_BOSS_KILLS,
		VarPlayerID.TOTAL_PMOON_CHESTS, VarPlayerID.TOTAL_SOL_KILLS, VarPlayerID.TOTAL_ARAXXOR_KILLS,
		VarPlayerID.TOTAL_AMOXLIATL_KILLS, VarPlayerID.TOTAL_HUEY_KILLS,
		VarPlayerID.TOTAL_MIXOLOGY_ORDERS, VarPlayerID.TOTAL_ROYAL_TITAN_KILLS,
		VarPlayerID.TOTAL_YAMA_KILLS, VarPlayerID.TOTAL_GEMSTONE_CRAB_KILLS,
		VarPlayerID.TOTAL_GRYPHON_BOSS_KILLS, VarPlayerID.TOTAL_COWBOSS_KILLS,
		VarPlayerID.TOTAL_COWBOSS_HARDMODE_KILLS, VarPlayerID.TOTAL_MAGGOT_KING_KILLS,
		VarPlayerID.TOTAL_MAD_ANGEL_KILLS, VarPlayerID.TOTAL_COMPLETED_THEFRACTUREDARCHIVE,
		VarPlayerID.TOTAL_POR_COMPLETIONS,
	};

	// One bit for each task, 32 to a variable, in the game's own order.
	static final int[] COMBAT_ACHIEVEMENT_TASK_VARPS = {
		VarPlayerID.CA_TASK_COMPLETED_0, VarPlayerID.CA_TASK_COMPLETED_1,
		VarPlayerID.CA_TASK_COMPLETED_2, VarPlayerID.CA_TASK_COMPLETED_3,
		VarPlayerID.CA_TASK_COMPLETED_4, VarPlayerID.CA_TASK_COMPLETED_5,
		VarPlayerID.CA_TASK_COMPLETED_6, VarPlayerID.CA_TASK_COMPLETED_7,
		VarPlayerID.CA_TASK_COMPLETED_8, VarPlayerID.CA_TASK_COMPLETED_9,
		VarPlayerID.CA_TASK_COMPLETED_10, VarPlayerID.CA_TASK_COMPLETED_11,
		VarPlayerID.CA_TASK_COMPLETED_12, VarPlayerID.CA_TASK_COMPLETED_13,
		VarPlayerID.CA_TASK_COMPLETED_14, VarPlayerID.CA_TASK_COMPLETED_15,
		VarPlayerID.CA_TASK_COMPLETED_16, VarPlayerID.CA_TASK_COMPLETED_17,
		VarPlayerID.CA_TASK_COMPLETED_18, VarPlayerID.CA_TASK_COMPLETED_19,
		VarPlayerID.CA_TASK_COMPLETED_20,
	};

	// Each region's own variables, and the game's counts of tasks done.
	static final int[] DIARY_TASK_VARPS = {
		VarPlayerID.ARDOUNGE_ACHIEVEMENT_DIARY, VarPlayerID.ARDOUNGE_ACHIEVEMENT_DIARY2,
		VarPlayerID.DESERT_ACHIEVEMENT_DIARY, VarPlayerID.DESERT_ACHIEVEMENT_DIARY2,
		VarPlayerID.FALADOR_ACHIEVEMENT_DIARY, VarPlayerID.FALADOR_ACHIEVEMENT_DIARY2,
		VarPlayerID.FREMENNIK_ACHIEVEMENT_DIARY, VarPlayerID.FREMENNIK_ACHIEVEMENT_DIARY2,
		VarPlayerID.KANDARIN_ACHIEVEMENT_DIARY, VarPlayerID.KANDARIN_ACHIEVEMENT_DIARY2,
		VarPlayerID.ATJUN_TASKS_1, VarPlayerID.ATJUN_TASKS_2, VarPlayerID.ATJUN_TASKS_3,
		VarPlayerID.KOUREND_ACHIEVEMENT_DIARY, VarPlayerID.KOUREND_ACHIEVEMENT_DIARY2,
		VarPlayerID.KOUREND_ACHIEVEMENT_DIARY_MULTISTAGE, VarPlayerID.LUMB_DRAY_ACHIEVEMENT_DIARY,
		VarPlayerID.LUMB_DRAY_ACHIEVEMENT_DIARY2, VarPlayerID.MORYTANIA_ACHIEVEMENT_DIARY,
		VarPlayerID.MORYTANIA_ACHIEVEMENT_DIARY2, VarPlayerID.VARROCK_ACHIEVEMENT_DIARY,
		VarPlayerID.VARROCK_ACHIEVEMENT_DIARY2, VarPlayerID.WESTERN_ACHIEVEMENT_DIARY,
		VarPlayerID.WESTERN_ACHIEVEMENT_DIARY2, VarPlayerID.WILDERNESS_ACHIEVEMENT_DIARY,
		VarPlayerID.WILDERNESS_ACHIEVEMENT_DIARY2, VarPlayerID.ACHIEVEMENT_DIARY_TASKCOUNTS,
		VarPlayerID.ACHIEVEMENT_DIARY_TASKCOUNTS2, VarPlayerID.ACHIEVEMENT_DIARY_TASKCOUNTS3,
		VarPlayerID.ACHIEVEMENT_DIARY_TASKCOUNTS4, VarPlayerID.ACHIEVEMENT_DIARY_TASKCOUNTS5,
		VarPlayerID.ACHIEVEMENT_DIARY_TASKCOUNTS6,
	};

	private GameRecords()
	{
	}

	/**
	 * Reads the section's values.
	 *
	 * @param varps the client's player variables, by number
	 * @param varbits the client's varbits, by number
	 */
	static String read(IntUnaryOperator varps, IntUnaryOperator varbits)
	{
		StringBuilder sb = new StringBuilder(MAX_BYTES).append("\"counts\":[");
		String separator = "";
		for (int varp : COUNT_VARPS)
		{
			int count = varps.applyAsInt(varp);
			if (count > 0)
			{
				appendPair(sb.append(separator), varp, count);
				separator = ",";
			}
		}
		sb.append("],\"combatAchievementTasks\":[");
		separator = "";
		for (int varp : COMBAT_ACHIEVEMENT_TASK_VARPS)
		{
			sb.append(separator).append(varps.applyAsInt(varp));
			separator = ",";
		}
		sb.append("],\"diaryTasks\":[");
		separator = "";
		for (int varp : DIARY_TASK_VARPS)
		{
			appendPair(sb.append(separator), varp, varps.applyAsInt(varp));
			separator = ",";
		}
		return sb.append("],\"spellbook\":").append(varbits.applyAsInt(VarbitID.SPELLBOOK)).toString();
	}

	private static void appendPair(StringBuilder sb, int varp, int value)
	{
		sb.append('[').append(varp).append(',').append(value).append(']');
	}
}
