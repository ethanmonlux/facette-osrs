/*
 * Copyright (c) 2026, Ethan Monlux
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.facette.telemetry;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import org.junit.Test;

/**
 * Holds the committed state fixtures and the serializer to the same contract, and measures the state
 * document's worst case against its bound. The account document's own fixtures are in {@link TelemetryAccountSchemaTest}.
 */
public class TelemetrySchema5Test
{
	static final String SESSION_ID = "6a1f0c2e-9b3d-4e57-8c11-3d2a5e7f9b40";

	static final long SAMPLE_AT = 1_769_999_999_400L;

	private static final String READY_FIXTURE = "src/test/resources/facette-osrs-state-v5.json";
	private static final String PARTIAL_FIXTURE =
		"src/test/resources/facette-osrs-state-v5-partial.json";
	private static final String LOGGED_OUT_FIXTURE =
		"src/test/resources/facette-osrs-state-v5-logged-out.json";

	private static final String[] ALL_FIXTURES = {READY_FIXTURE, PARTIAL_FIXTURE, LOGGED_OUT_FIXTURE};

	// --- the canonical documents ---------------------------------------------------------------

	static List<TelemetryGroupObservation> allGroups(TelemetryGroupObservation observation)
	{
		return new ArrayList<>(Collections.nCopies(TelemetrySnapshot.SCHEMA_5_GROUPS.size(), observation));
	}

	static TelemetrySnapshot readyFixture()
	{
		return TelemetrySnapshotTest.populatedFixtureBuilder()
			.slayer(12, TelemetrySnapshot.SLAYER_BOSS_TASK_ID, 23, null)
			.schema5(SESSION_ID, TelemetrySnapshot.READY, Collections.emptyList(),
				allGroups(TelemetryGroupObservation.current(SAMPLE_AT)), 3L)
			.build();
	}

	/**
	 * The live login reproduction as schema 5 carries it: a full backpack, nothing worn, no
	 * experience gained, no target and no prayers, and a client that has not provided the worn-items
	 * container. The character is recognized; the worn items are not observed rather than empty.
	 */
	static TelemetrySnapshot partialFixture()
	{
		List<TelemetryItemSlot> inventory = new ArrayList<>();
		for (int i = 0; i < 27; i++)
		{
			inventory.add(TelemetryItemSlot.of(3101 + i, 1, "Sample item " + i));
		}
		inventory.add(TelemetryItemSlot.of(995, 10_000, "Sample coin pile"));
		List<TelemetryGroupObservation> groups = allGroups(TelemetryGroupObservation.current(SAMPLE_AT));
		groups.set(TelemetrySnapshot.SCHEMA_5_GROUPS.indexOf("equipment"),
			TelemetryGroupObservation.NONE_NOT_OBSERVED);
		return TelemetrySnapshotTest.populatedFixtureBuilder()
			.envelope(TelemetrySnapshotTest.INSTANCE_ID, 3L, TelemetrySnapshotTest.EMITTED_AT)
			.session(true, "LOGGED_IN", true, 302, 87, 1_769_999_998_800L)
			.combat("accurate", Collections.emptyList(), null)
			.equipment(null)
			.inventory(28, 0, inventory)
			.xp(null, null, null, Collections.emptyList())
			.slayer(0, null, null, null)
			.schema5(SESSION_ID, TelemetrySnapshot.PARTIAL, Collections.singletonList("equipment"),
				groups, null)
			.build();
	}

	static TelemetrySnapshot loggedOutFixture()
	{
		return TelemetrySnapshot.builder()
			.envelope(TelemetrySnapshotTest.INSTANCE_ID, 42L, TelemetrySnapshotTest.EMITTED_AT)
			.session(true, "LOGIN_SCREEN", false, null, null, null)
			.vitals(null, null, null, null, null, null, null)
			.combat(null, null, null)
			.equipment(null)
			.inventory(null, null, null)
			.xp(null, null, null, null)
			.skills(null)
			.account(null)
			.quests(null)
			.slayer(null, null)
			.grandExchange(null)
			.schema5(null, TelemetrySnapshot.LOGGED_OUT, Collections.emptyList(),
				allGroups(TelemetryGroupObservation.NONE_UNAVAILABLE), null)
			.build();
	}

	@Test
	public void theCommittedStateFixturesAreExactlyWhatTheSerializerProduces() throws IOException
	{
		assertArrayEquals(READY_FIXTURE + " no longer matches the serializer",
			readyFixture().toJsonBytes(), readProjectFile(READY_FIXTURE));
		assertArrayEquals(PARTIAL_FIXTURE + " no longer matches the serializer",
			partialFixture().toJsonBytes(), readProjectFile(PARTIAL_FIXTURE));
		assertArrayEquals(LOGGED_OUT_FIXTURE + " no longer matches the serializer",
			loggedOutFixture().toJsonBytes(),
			readProjectFile(LOGGED_OUT_FIXTURE));
	}

	@Test
	public void aSnapshotWithoutAReadinessStateCannotBeBuilt()
	{
		try
		{
			TelemetrySnapshot.builder()
				.envelope(TelemetrySnapshotTest.INSTANCE_ID, 0L, TelemetrySnapshotTest.EMITTED_AT)
				.session(true, "LOGGED_IN", true, 302, 87, null)
				.build();
			fail("every document says how complete it is");
		}
		catch (NullPointerException expected)
		{
			assertEquals("readinessState", expected.getMessage());
		}
	}

	@Test
	public void readinessNamesOnlyTheClosedListInItsOrder()
	{
		for (List<String> bad : Arrays.asList(
			Arrays.asList("equipment", "vitals"),
			Collections.singletonList("bank"),
			Arrays.asList("inventory", "inventory")))
		{
			try
			{
				TelemetrySnapshotTest.populatedFixtureBuilder()
					.schema5(SESSION_ID, TelemetrySnapshot.PARTIAL, bad,
						allGroups(TelemetryGroupObservation.current(SAMPLE_AT)), null)
					.build();
				fail("readiness must refuse " + bad);
			}
			catch (IllegalArgumentException expected)
			{
				// A diagnostic can only ever name a fixed group.
			}
		}
	}

	@Test
	public void anObservationIsNeverLaterThanTheDocument()
	{
		TelemetrySnapshot snapshot = TelemetrySnapshotTest.populatedFixtureBuilder()
			.schema5(SESSION_ID, TelemetrySnapshot.READY, Collections.emptyList(),
				allGroups(TelemetryGroupObservation.current(TelemetrySnapshotTest.EMITTED_AT + 5_000L)),
				null)
			.build();
		String json = snapshot.toJson();
		assertFalse(json.contains(Long.toString(TelemetrySnapshotTest.EMITTED_AT + 5_000L)));
		assertTrue(json.contains("\"observedAt\":" + TelemetrySnapshotTest.EMITTED_AT));
	}

	/** The widest state document against its bound, with 2 KiB of headroom. */
	@Test
	public void theLargestReachableStateDocumentFitsItsBound()
	{
		TelemetrySnapshot.Builder widest = TelemetrySnapshotTest.widestBuilder()
			.schema5(TelemetrySnapshotTest.repeat('C', TelemetrySnapshot.MAX_INSTANCE_ID_CHARS),
				TelemetrySnapshot.LOADING, TelemetrySnapshot.READINESS_ITEMS,
				allGroups(TelemetryGroupObservation.observed(9_999_999_999_999L)), Long.MAX_VALUE);
		// A boss rides only on the two-digit boss task, so the widest document is whichever of the two
		// slayer shapes is longer.
		int widestBoss = widest.slayer(Integer.MAX_VALUE, TelemetrySnapshot.SLAYER_BOSS_TASK_ID,
			Integer.MAX_VALUE, Integer.MAX_VALUE).build().toJsonBytes().length;
		int widestArea = widest.slayer(Integer.MAX_VALUE, Integer.MAX_VALUE, null,
			Integer.MAX_VALUE).build().toJsonBytes().length;
		int size = Math.max(widestBoss, widestArea);
		assertTrue("the worst case of " + size + " bytes leaves less than 2 KiB of headroom under "
				+ ManagedExport.MAX_STATE_BYTES,
			ManagedExport.MAX_STATE_BYTES - size >= 2_048);
	}

	@Test
	public void theFixturesCarryNoIdentityPathOrNetworkContentAndNoTrailingNewline()
		throws IOException
	{
		for (String path : ALL_FIXTURES)
		{
			assertNoIdentityPathOrNetworkContent(path);
		}
	}

	static void assertNoIdentityPathOrNetworkContent(String path) throws IOException
	{
		byte[] bytes = readProjectFile(path);
		String json = new String(bytes, StandardCharsets.UTF_8);
		for (String forbidden : new String[]{"http", "://", "C:\\", "/home/", "/Users/",
			"USERPROFILE", ".runelite", "@", "password", "token", "accountHash", "profileKey",
			"username", "displayName"})
		{
			assertFalse(path + " must not contain " + forbidden, json.contains(forbidden));
		}
		assertEquals(path + " must end with the closing brace", '}', (char) bytes[bytes.length - 1]);
	}

	/**
	 * Only the ready fixture references an account document, and exactly revision 3, the committed
	 * account fixture. A character whose worn items are missing has no account revision yet, and a
	 * logged-out snapshot never references one.
	 */
	@Test
	public void onlyTheReadyFixtureReferencesAnAccountDocument() throws IOException
	{
		assertTrue(new String(readProjectFile(READY_FIXTURE), StandardCharsets.UTF_8)
			.endsWith(",\"accountData\":{\"file\":\"account-v5.json\",\"revision\":3}}"));
		for (String path : new String[]{PARTIAL_FIXTURE, LOGGED_OUT_FIXTURE})
		{
			String json = new String(readProjectFile(path), StandardCharsets.UTF_8);
			assertTrue(path + " must carry no account reference", json.endsWith(",\"accountData\":null}"));
		}
	}

	@Test
	public void theSchemaDocumentLinksToEverySchemaFiveFixture() throws IOException
	{
		String text = new String(readProjectFile("SCHEMA.md"), StandardCharsets.UTF_8);
		for (String fixture : ALL_FIXTURES)
		{
			assertTrue("SCHEMA.md must link to " + fixture, text.contains(fixture));
		}
	}

	static byte[] readProjectFile(String relativePath) throws IOException
	{
		File directory = new File("").getAbsoluteFile();
		for (int up = 0; up < 5 && directory != null; up++)
		{
			File attempt = new File(directory, relativePath);
			if (attempt.isFile())
			{
				return Files.readAllBytes(attempt.toPath());
			}
			directory = directory.getParentFile();
		}
		fail("could not locate " + relativePath);
		return null;
	}
}
