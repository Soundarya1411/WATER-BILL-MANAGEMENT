package com.waterbill.model;

/**
 * Immutable value object representing a single itemized line
 * in a water bill calculation (either a fixed meter charge or a tariff slab).
 */
public final class SlabCharge {

    private final String label;
    private final int units;
    private final double ratePerUnit;
    private final double charge;
    private final boolean fixedCharge;

    public SlabCharge(String label, int units, double ratePerUnit, double charge, boolean fixedCharge) {
        this.label = label;
        this.units = units;
        this.ratePerUnit = ratePerUnit;
        this.charge = roundCurrency(charge);
        this.fixedCharge = fixedCharge;
    }

    public String getLabel() {
        return label;
    }

    public int getUnits() {
        return units;
    }

    public double getRatePerUnit() {
        return ratePerUnit;
    }

    public double getCharge() {
        return charge;
    }

    public boolean isFixedCharge() {
        return fixedCharge;
    }

    private static double roundCurrency(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
