package com.facette.telemetry;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

/**
 * The plan another program on this PC writes to {@code bank-plan-v1.json} in the plugin's managed
 * directory. SCHEMA.md has the format and its limits.
 *
 * A plan counts only when it names this plugin run and this login. Both ids are random, new each
 * time, and only in files on this PC, so naming them shows that the writer can read those files. It
 * also has to be seconds old and have every documented field. A field this version doesn't know is read
 * past, and nothing of it is kept. Anything else is dropped whole and its reason logged once, never its
 * contents.
 */
@Slf4j
final class BankPlanFile implements BankPlanSource
{
	static final String FILE_NAME = "bank-plan-v1.json";
	static final int MAX_BYTES = 8_192;
	static final int MAX_ITEMS = 67;
	static final int MAX_ITEM_ID = 100_000;
	static final int MAX_QUANTITY = 1_000_000;
	/** How many lists and objects inside each other the value of an unknown field may be. */
	static final int MAX_UNKNOWN_DEPTH = 3;
	static final long MAX_AGE_MILLIS = 15_000L;
	static final long MAX_AHEAD_MILLIS = 5_000L;

	// Half as often as the publisher ticks: on Windows the writer can't replace the file while it is
	// being read.
	static final long READ_INTERVAL_MILLIS = 500L;

	private static final long NANOS_PER_MILLI = 1_000_000L;

	private static final Pattern PLAN_ID = Pattern.compile("[A-Za-z0-9-]{1,40}");
	// Short enough for a long. No sign, fraction, exponent or leading zero.
	private static final Pattern WHOLE_NUMBER = Pattern.compile("0|[1-9][0-9]{0,17}");

	enum Refusal
	{
		TOO_BIG("it is too big"),
		MALFORMED("it does not have the documented shape"),
		OTHER_RUN("it is not for this run of the plugin"),
		OTHER_LOGIN("it is not for this login"),
		TOO_OLD("it is too old"),
		TOO_NEW("its time is in the future");

		private final String reason;

		Refusal(String reason)
		{
			this.reason = reason;
		}
	}

	static final class RefusedException extends Exception
	{
		private static final long serialVersionUID = 1L;

		final Refusal refusal;

		RefusedException(Refusal refusal)
		{
			super(refusal.reason, null, false, false);
			this.refusal = refusal;
		}
	}

	/** One whole file: the plan, and who it says it is for. */
	private static final class Message
	{
		private String instanceId;
		private String characterSessionId;
		private long writtenAt;
		private BankPlan plan;
		// When this plugin first saw this writtenAt, on a clock that never jumps.
		private long seenAtNanos;
	}

	private final SnapshotStore store;
	private final String instanceId;
	private final Supplier<String> characterSessionId;
	private final LongSupplier wallClockMillis;
	private final LongSupplier elapsedNanos;

	private volatile Message accepted;

	// Used by refresh only.
	private Message last;
	private boolean everRead;
	private long readAtNanos;
	private final Set<Refusal> logged = EnumSet.noneOf(Refusal.class);

	BankPlanFile(SnapshotStore store, String instanceId, Supplier<String> characterSessionId,
		LongSupplier wallClockMillis, LongSupplier elapsedNanos)
	{
		this.store = Objects.requireNonNull(store, "store");
		this.instanceId = Objects.requireNonNull(instanceId, "instanceId");
		this.characterSessionId = Objects.requireNonNull(characterSessionId, "characterSessionId");
		this.wallClockMillis = Objects.requireNonNull(wallClockMillis, "wallClockMillis");
		this.elapsedNanos = Objects.requireNonNull(elapsedNanos, "elapsedNanos");
	}

	@Override
	public void refresh()
	{
		long now = elapsedNanos.getAsLong();
		if (characterSessionId.get() == null
			|| everRead && now - readAtNanos < READ_INTERVAL_MILLIS * NANOS_PER_MILLI)
		{
			return;
		}
		everRead = true;
		readAtNanos = now;

		byte[] bytes;
		try
		{
			// One byte over the limit is enough to know, so a huge file is never read whole.
			bytes = store.read(FILE_NAME, MAX_BYTES + 1);
		}
		catch (IOException e)
		{
			// Missing, or being replaced right now. The last plan stands until it is too old.
			return;
		}
		try
		{
			Message message = parse(bytes);
			boolean seen = last != null && last.writtenAt == message.writtenAt;
			message.seenAtNanos = seen ? last.seenAtNanos : now;
			last = message;
			Refusal refusal = check(message);
			if (refusal != null)
			{
				throw new RefusedException(refusal);
			}
			accepted = message;
		}
		catch (RefusedException e)
		{
			accepted = null;
			if (logged.add(e.refusal))
			{
				log.info("Facette's bank plan is ignored: {}", e.getMessage());
			}
		}
	}

	@Override
	public BankPlan getPlan()
	{
		// Checked again for every frame, so a plan ends with its login, and when its time is up.
		Message message = accepted;
		return message != null && check(message) == null ? message.plan : null;
	}

	private Refusal check(Message message)
	{
		if (!instanceId.equals(message.instanceId))
		{
			return Refusal.OTHER_RUN;
		}
		if (!message.characterSessionId.equals(characterSessionId.get()))
		{
			return Refusal.OTHER_LOGIN;
		}
		long age = wallClockMillis.getAsLong() - message.writtenAt;
		if (age < -MAX_AHEAD_MILLIS)
		{
			return Refusal.TOO_NEW;
		}
		// The second clock is for a plan dated ahead and for a PC clock that is set back: neither may
		// keep a plan that stopped arriving on screen for longer.
		if (age > MAX_AGE_MILLIS || elapsedNanos.getAsLong() - message.seenAtNanos
			> MAX_AGE_MILLIS * NANOS_PER_MILLI)
		{
			return Refusal.TOO_OLD;
		}
		return null;
	}

	private static Message parse(byte[] bytes) throws RefusedException
	{
		if (bytes.length > MAX_BYTES)
		{
			throw new RefusedException(Refusal.TOO_BIG);
		}
		// A strict reader: anything missing, repeated, of another type or too deep ends it.
		try (JsonReader json = new JsonReader(new StringReader(StandardCharsets.UTF_8.newDecoder()
			.decode(ByteBuffer.wrap(bytes)).toString())))
		{
			Message message = readMessage(json);
			require(json.peek() == JsonToken.END_DOCUMENT);
			return message;
		}
		catch (IOException | IllegalArgumentException | IllegalStateException e)
		{
			// Not kept as a cause: the parser's own message can quote the file.
			throw new RefusedException(Refusal.MALFORMED);
		}
	}

	private static Message readMessage(JsonReader json) throws IOException
	{
		Message message = new Message();
		String planId = null;
		String start = null;
		List<BankPlan.Item> items = null;
		Set<String> keys = new HashSet<>();
		int unknown = 0;
		json.beginObject();
		while (json.hasNext())
		{
			String key = json.nextName();
			require(keys.add(key));
			switch (key)
			{
				case "schema":
					require(number(json) == 1);
					break;
				case "kind":
					require("bank-plan".equals(string(json)));
					break;
				case "instanceId":
					message.instanceId = string(json);
					break;
				case "characterSessionId":
					message.characterSessionId = string(json);
					break;
				case "writtenAt":
					message.writtenAt = number(json);
					break;
				case "planId":
					planId = string(json);
					require(PLAN_ID.matcher(planId).matches());
					break;
				case "start":
					start = string(json);
					require("fresh".equals(start) || "changes".equals(start));
					break;
				case "items":
					items = readItems(json);
					break;
				default:
					unknown++;
					skipUnknown(json, MAX_UNKNOWN_DEPTH);
			}
		}
		json.endObject();
		require(keys.size() - unknown == 8);
		message.plan = new BankPlan(planId, "fresh".equals(start), items);
		return message;
	}

	private static List<BankPlan.Item> readItems(JsonReader json) throws IOException
	{
		List<BankPlan.Item> items = new ArrayList<>();
		json.beginArray();
		while (json.hasNext())
		{
			require(items.size() < MAX_ITEMS);
			items.add(readItem(json));
		}
		json.endArray();
		return items;
	}

	private static BankPlan.Item readItem(JsonReader json) throws IOException
	{
		long id = 0;
		long quantity = 0;
		String where = null;
		Set<String> keys = new HashSet<>();
		int unknown = 0;
		json.beginObject();
		while (json.hasNext())
		{
			String key = json.nextName();
			require(keys.add(key));
			switch (key)
			{
				case "itemId":
					id = number(json);
					require(id >= 1 && id <= MAX_ITEM_ID);
					break;
				case "quantity":
					quantity = number(json);
					require(quantity <= MAX_QUANTITY);
					break;
				case "where":
					where = string(json);
					require("backpack".equals(where) || "worn".equals(where));
					break;
				default:
					unknown++;
					skipUnknown(json, MAX_UNKNOWN_DEPTH);
			}
		}
		json.endObject();
		require(keys.size() - unknown == 3);
		boolean worn = "worn".equals(where);
		require(!worn || quantity >= 1);
		return new BankPlan.Item((int) id, (int) quantity, worn);
	}

	/** Reads past the value of a field that a later version added. Nothing of it is kept. */
	private static void skipUnknown(JsonReader json, int levelsLeft) throws IOException
	{
		JsonToken token = json.peek();
		if (token == JsonToken.BEGIN_ARRAY)
		{
			require(levelsLeft > 0);
			json.beginArray();
			while (json.hasNext())
			{
				skipUnknown(json, levelsLeft - 1);
			}
			json.endArray();
		}
		else if (token == JsonToken.BEGIN_OBJECT)
		{
			require(levelsLeft > 0);
			Set<String> keys = new HashSet<>();
			json.beginObject();
			while (json.hasNext())
			{
				require(keys.add(json.nextName()));
				skipUnknown(json, levelsLeft - 1);
			}
			json.endObject();
		}
		else
		{
			json.skipValue();
		}
	}

	private static String string(JsonReader json) throws IOException
	{
		// The reader would hand a number over as text, and the other way round.
		require(json.peek() == JsonToken.STRING);
		return json.nextString();
	}

	private static long number(JsonReader json) throws IOException
	{
		require(json.peek() == JsonToken.NUMBER);
		String text = json.nextString();
		require(WHOLE_NUMBER.matcher(text).matches());
		return Long.parseLong(text);
	}

	private static void require(boolean asDocumented)
	{
		if (!asDocumented)
		{
			throw new IllegalArgumentException();
		}
	}
}
