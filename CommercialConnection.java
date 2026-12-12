package com.waterbill.model;

/**
 * Commercial / industrial water service connection with higher-capacity tariff slabs.
 */
public class CommercialConnection extends Connection {

    public static final String TYPE = "COMMERCIAL";
    private static final double FIXED_CHARGE = 200.00;
    private static final double[][] SLABS = {
        { 25, 10.00 },
        { 60, 16.00 },
        { 100, 24.00 },
        { Double.POSITIVE_INFINITY, 32.00 }
    };

    public CommercialConnection(int connectionId, String consumerName, String address, String status) {
        super(connectionId, consumerName, address, TYPE, status);
    }

    @Override
    public double getFixedCharge() {
        return FIXED_CHARGE;
    }

    @Override
    protected double[][] getTariffSlabs() {
        return SLABS;
    }

    @Override
    public String getTariffDescription() {
        return "Fixed Rs.200 | 1-25: Rs.10/u | 26-60: Rs.16/u | 61-100: Rs.24/u | >100: Rs.32/u";
    }
}
