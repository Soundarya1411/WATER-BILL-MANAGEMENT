package com.waterbill.model;

import java.time.LocalDate;

/**
 * Represents a meter reading recorded for a water service connection.
 */
public class Reading {

    private int readingId;
    private int connectionId;
    private int previousReading;
    private int currentReading;
    private LocalDate readingDate;
    private int unitsConsumed;

    // Optional joined display fields
    private String consumerName;
    private String connectionType;

    public Reading(int readingId, int connectionId, int previousReading, int currentReading, LocalDate readingDate) {
        if (connectionId <= 0) {
            throw new IllegalArgumentException("Valid connectionId is required");
        }
        if (previousReading < 0) {
            throw new IllegalArgumentException("Previous reading cannot be negative");
        }
        if (currentReading < previousReading) {
            throw new IllegalArgumentException(
                String.format("Current reading (%d) cannot be less than previous reading (%d)", currentReading, previousReading)
            );
        }
        if (readingDate == null) {
            throw new IllegalArgumentException("Reading date is required");
        }
        this.readingId = readingId;
        this.connectionId = connectionId;
        this.previousReading = previousReading;
        this.currentReading = currentReading;
        this.readingDate = readingDate;
        this.unitsConsumed = currentReading - previousReading;
    }

    public int getReadingId() {
        return readingId;
    }

    public void setReadingId(int readingId) {
        this.readingId = readingId;
    }

    public int getConnectionId() {
        return connectionId;
    }

    public int getPreviousReading() {
        return previousReading;
    }

    public int getCurrentReading() {
        return currentReading;
    }

    public LocalDate getReadingDate() {
        return readingDate;
    }

    public int getUnitsConsumed() {
        return unitsConsumed;
    }

    public String getConsumerName() {
        return consumerName;
    }

    public void setConsumerName(String consumerName) {
        this.consumerName = consumerName;
    }

    public String getConnectionType() {
        return connectionType;
    }

    public void setConnectionType(String connectionType) {
        this.connectionType = connectionType;
    }

    @Override
    public String toString() {
        return String.format("Reading #%d (Conn #%d: %d -> %d = %d units)",
            readingId, connectionId, previousReading, currentReading, unitsConsumed);
    }
}
