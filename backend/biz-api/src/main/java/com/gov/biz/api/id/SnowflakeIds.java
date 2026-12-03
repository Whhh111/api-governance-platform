package com.gov.biz.api.id;

import java.util.concurrent.locks.LockSupport;

/** 41-bit timestamp, 10-bit worker ID, and 12-bit sequence. */
public final class SnowflakeIds {
    private static final long EPOCH_MILLIS = 1704038400000L;
    private static final long MAX_TIMESTAMP = (1L << 41) - 1;
    private static final int MAX_WORKER = (1 << 10) - 1;
    private static final int MAX_SEQUENCE = (1 << 12) - 1;

    private final long workerBits;
    private long lastMillis = -1;
    private int sequence;

    public SnowflakeIds(int workerId) {
        if (workerId < 0 || workerId > MAX_WORKER) {
            throw new IllegalArgumentException("Snowflake worker ID must be between 0 and 1023");
        }
        workerBits = (long) workerId << 12;
    }

    public synchronized long nextId() {
        long now = System.currentTimeMillis();
        while (now == lastMillis && sequence == MAX_SEQUENCE) {
            LockSupport.parkNanos(100_000L);
            now = System.currentTimeMillis();
        }
        long elapsed = now - EPOCH_MILLIS;
        if (now < lastMillis || elapsed < 0 || elapsed > MAX_TIMESTAMP) {
            throw new IllegalStateException("System clock is outside the usable Snowflake timeline");
        }

        sequence = now == lastMillis ? sequence + 1 : 0;
        lastMillis = now;
        return (elapsed << 22) | workerBits | sequence;
    }
}
