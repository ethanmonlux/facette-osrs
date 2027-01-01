package com.facette.telemetry;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Lock;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * {@code notes-v1.json}: what {@link BorrowedNotes} read for the character that is logged in. A file of its
 * own, because what other plugins save can be long and can hold anything. There is a file only while there is a
 * character and the switch is on. Otherwise it is removed, and so is one that an earlier run left behind.
 *
 * {@link #observe} and {@link #clear} come from the client thread, {@link #publish} from the publisher's.
 */
final class NotesFile
{
	static final String FILE_NAME = "notes-v1.json";

	static final int MAX_BYTES = 262_144;

	private final SnapshotStore store;
	private final ManagedFileWriter writer;
	private final String instanceId;
	private final LongSupplier wallClockMillis;
	private final LongSupplier elapsedNanos;

	// What the file should say and for which session, or both null for no file.
	private String session;
	private String values;

	// What the file says. Used by the publisher only.
	private boolean mayExist = true;
	private String writtenSession;
	private String writtenValues;
	private long revision;
	// The session of the last write, or null when there has been none since the file was last cleared.
	private String triedSession;
	private long triedAtElapsedNanos;

	NotesFile(SnapshotStore store, String instanceId, LongSupplier wallClockMillis,
		LongSupplier elapsedNanos)
	{
		this.store = Objects.requireNonNull(store, "store");
		this.instanceId = Objects.requireNonNull(instanceId, "instanceId");
		this.wallClockMillis = Objects.requireNonNull(wallClockMillis, "wallClockMillis");
		this.elapsedNanos = Objects.requireNonNull(elapsedNanos, "elapsedNanos");
		writer = new ManagedFileWriter(store, FILE_NAME, MAX_BYTES, wallClockMillis);
	}

	/** Every plugin's entry, for this session. */
	synchronized void observe(String session, String values)
	{
		this.session = session;
		this.values = values;
	}

	/** Nothing to pass on: the file goes at the next turn. */
	synchronized void clear()
	{
		session = null;
		values = null;
	}

	/**
	 * Brings the file up to date. Removing it is always due, writing it at most once per interval, except the
	 * first time for a session. What fails is tried again.
	 *
	 * @param currentSession the character session there is now, or null
	 */
	void publish(String currentSession, long intervalMillis, Lock commitLock, BooleanSupplier commitAuthorized)
		throws IOException
	{
		String newSession;
		String newValues;
		synchronized (this)
		{
			newSession = session;
			newValues = values;
		}
		if (newSession == null || !newSession.equals(currentSession))
		{
			triedSession = null;
			remove(commitLock, commitAuthorized);
			return;
		}
		if (newSession.equals(writtenSession) && newValues.equals(writtenValues))
		{
			return;
		}
		if (!newSession.equals(writtenSession))
		{
			// Never another character's while this one's is being written.
			remove(commitLock, commitAuthorized);
		}
		long now = elapsedNanos.getAsLong();
		if (newSession.equals(triedSession)
			&& now - triedAtElapsedNanos < TimeUnit.MILLISECONDS.toNanos(intervalMillis))
		{
			return;
		}
		triedSession = newSession;
		triedAtElapsedNanos = now;
		StringBuilder sb = new StringBuilder(newValues.length() + 256);
		sb.append("{\"schema\":1,\"source\":\"").append(TelemetrySnapshot.SOURCE)
			.append("\",\"kind\":\"notes\",\"instanceId\":");
		TelemetrySnapshot.appendString(sb, instanceId, TelemetrySnapshot.MAX_INSTANCE_ID_CHARS)
			.append(",\"characterSessionId\":");
		TelemetrySnapshot.appendString(sb, newSession, TelemetrySnapshot.MAX_INSTANCE_ID_CHARS)
			.append(",\"revision\":").append(revision + 1)
			.append(",\"writtenAt\":").append(wallClockMillis.getAsLong())
			.append(',').append(newValues).append('}');
		mayExist = true;
		writer.write(sb.toString().getBytes(StandardCharsets.UTF_8), commitLock, commitAuthorized);
		revision++;
		writtenSession = newSession;
		writtenValues = newValues;
	}

	private void remove(Lock commitLock, BooleanSupplier commitAuthorized) throws IOException
	{
		if (!mayExist)
		{
			return;
		}
		commitLock.lock();
		try
		{
			// A newer run's file is not this one's to remove.
			if (commitAuthorized.getAsBoolean())
			{
				store.deleteIfExists(FILE_NAME);
			}
		}
		finally
		{
			commitLock.unlock();
		}
		mayExist = false;
		writtenSession = null;
		writtenValues = null;
	}
}
