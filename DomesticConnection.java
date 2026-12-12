package com.waterbill.model;

/**
 * Domestic residential water service connection with subsidized tiered tariff slabs.
 */
public class DomesticConnection extends Connection {

    public static final String TYPE = "DOMESTIC";
    private static final double FIXED_CHARGE = 50.00;
    private static final double[][] SLABS = {
        { 15, 4.00 },
        { 30, 7.50 },
        { 50, 12.00 },
        { Double.POSITIVE_INFINITY, 18.00 }
    };

    public DomesticConnection(int connectionId, String consumerName, String address, String status) {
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
        return "Fixed Rs.50 | 1-15: Rs.4/u | 16-30: Rs.7.50/u | 31-50: Rs.12/u | >50: Rs.18/u";
    }
}
