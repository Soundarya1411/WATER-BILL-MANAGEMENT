package com.waterbill.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Abstract base domain class representing a Water Service Connection.
 * Subclasses ({@link DomesticConnection} and {@link CommercialConnection})
 * provide polymorphic tariff slab logic and fixed service charges.
 */
public abstract class Connection {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_INACTIVE = "INACTIVE";

    private int connectionId;
    private String consumerName;
    private String address;
    private final String connectionType;
    private String status;

    protected Connection(int connectionId, String consumerName, String address, String connectionType, String status) {
        this.connectionId = connectionId;
        setConsumerName(consumerName);
        setAddress(address);
        this.connectionType = Objects.requireNonNull(connectionType, "connectionType is required").toUpperCase();
        setStatus(status);
    }

    /**
     * Polymorphic fixed monthly meter maintenance fee for this connection type.
     */
    public abstract double getFixedCharge();

    /**
     * Polymorphic slab configuration: each row is {slabMaxUnits, ratePerUnit}.
     * Use Double.POSITIVE_INFINITY for the unbounded upper slab.
     */
    protected abstract double[][] getTariffSlabs();

    /**
     * Human-readable summary of the tariff schedule for UI display.
     */
    public abstract String getTariffDescription();

    /**
     * Computes itemized slab charges (including the fixed maintenance charge)
     * for the given number of consumed water units.
     */
    public List<SlabCharge> calculateSlabBreakdown(int unitsConsumed) {
        if (unitsConsumed < 0) {
            throw new IllegalArgumentException("unitsConsumed cannot be negative");
        }
        return computeTieredSlabs(unitsConsumed, getFixedCharge(), getTariffSlabs());
    }

    /**
     * Template method summing the itemized slab breakdown into the final bill amount.
     */
    public double calculateTotalBill(int unitsConsumed) {
        double total = 0.0;
        for (SlabCharge slab : calculateSlabBreakdown(unitsConsumed)) {
            total += slab.getCharge();
        }
        return Math.round(total * 100.0) / 100.0;
    }

    /**
     * Shared tiered slab calculator reused by all Connection subclasses.
     */
    protected static List<SlabCharge> computeTieredSlabs(int unitsConsumed, double fixedCharge, double[][] tiers) {
        List<SlabCharge> breakdown = new ArrayList<>();
        breakdown.add(new SlabCharge("Fixed Meter Charge", 0, fixedCharge, fixedCharge, true));

        int remaining = unitsConsumed;
        int lowerBound = 0;

        for (double[] tier : tiers) {
            if (remaining <= 0) {
                break;
            }
            double upperBound = tier[0];
            double rate = tier[1];

            int tierCapacity = Double.isInfinite(upperBound)
                ? remaining
                : (int) (upperBound - lowerBound);
            int unitsInTier = Math.min(remaining, tierCapacity);

            if (unitsInTier > 0) {
                String label = Double.isInfinite(upperBound)
                    ? String.format("Above %d units", lowerBound)
                    : String.format("Slab %d - %d units", lowerBound + 1, (int) upperBound);
                breakdown.add(new SlabCharge(label, unitsInTier, rate, unitsInTier * rate, false));
                remaining -= unitsInTier;
            }
            if (!Double.isInfinite(upperBound)) {
                lowerBound = (int) upperBound;
            }
        }
        return breakdown;
    }

    public int getConnectionId() {
        return connectionId;
    }

    public void setConnectionId(int connectionId) {
        this.connectionId = connectionId;
    }

    public String getConsumerName() {
        return consumerName;
    }

    public void setConsumerName(String consumerName) {
        if (consumerName == null || consumerName.trim().isEmpty()) {
            throw new IllegalArgumentException("Consumer name cannot be empty");
        }
        this.consumerName = consumerName.trim();
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        if (address == null || address.trim().isEmpty()) {
            throw new IllegalArgumentException("Address cannot be empty");
        }
        this.address = address.trim();
    }

    public String getConnectionType() {
        return connectionType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        if (status == null || status.isBlank()) {
            this.status = STATUS_ACTIVE;
            return;
        }
        String normalized = status.trim().toUpperCase();
        if (!STATUS_ACTIVE.equals(normalized) && !STATUS_INACTIVE.equals(normalized)) {
            throw new IllegalArgumentException("Status must be ACTIVE or INACTIVE");
        }
        this.status = normalized;
    }

    public boolean isActive() {
        return STATUS_ACTIVE.equals(status);
    }

    @Override
    public String toString() {
        return String.format("#%d %s (%s, %s)", connectionId, consumerName, connectionType, status);
    }
}
