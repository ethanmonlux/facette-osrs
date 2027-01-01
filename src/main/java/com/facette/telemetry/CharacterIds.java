package com.facette.telemetry;

import java.util.UUID;
import java.util.regex.Pattern;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.RuneScapeProfile;

/**
 * A random ID for each character, kept in RuneLite's own per-character settings, which RuneLite
 * matches to the account and the kind of world. Nothing here reads, logs or passes on the profile
 * key, the account hash or the name. Client thread only, so making an ID and deleting them all never
 * overlap.
 */
final class CharacterIds
{
	static final String KEY = "characterId";

	private static final Pattern CANONICAL_UUID =
		Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");

	private final ConfigManager settings;

	CharacterIds(ConfigManager settings)
	{
		this.settings = settings;
	}

	/** This character's ID, made now if it has none, or null while RuneLite has no profile for it. */
	String current()
	{
		if (settings.getRSProfileKey() == null)
		{
			return null;
		}
		String id = settings.getRSProfileConfiguration(FacetteCompanionConfig.GROUP, KEY);
		if (!isValid(id))
		{
			id = UUID.randomUUID().toString();
			settings.setRSProfileConfiguration(FacetteCompanionConfig.GROUP, KEY, id);
		}
		return id;
	}

	/** Deletes every character's ID, not only the current one's. */
	void forgetAll()
	{
		for (RuneScapeProfile profile : settings.getRSProfiles())
		{
			settings.unsetConfiguration(FacetteCompanionConfig.GROUP, profile.getKey(), KEY);
		}
	}

	private static boolean isValid(String id)
	{
		return id != null && CANONICAL_UUID.matcher(id).matches();
	}
}
