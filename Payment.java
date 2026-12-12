package com.waterbill.model;

import java.time.LocalDate;

/**
 * Represents a payment transaction against a Bill.
 * Applying a payment updates the target {@link Bill}'s status to Paid.
 */
public class Payment {

    public static final String MODE_CASH = "Cash";
    public static final String MODE_UPI = "UPI";
    public static final String MODE_CARD = "Card";

    private int paymentId;
    private int billId;
    private double amountPaid;
    private LocalDate paymentDate;
    private String paymentMode;

    // Optional joined display fields
    private int connectionId;
    private String consumerName;

    public Payment(int paymentId, int billId, double amountPaid, LocalDate paymentDate, String paymentMode) {
        if (billId <= 0) {
            throw new IllegalArgumentException("Valid billId is required");
        }
        if (amountPaid <= 0) {
            throw new IllegalArgumentException("Amount paid must be greater than zero");
        }
        if (paymentDate == null) {
            throw new IllegalArgumentException("Payment date is required");
        }
        this.paymentId = paymentId;
        this.billId = billId;
        this.amountPaid = Math.round(amountPaid * 100.0) / 100.0;
        this.paymentDate = paymentDate;
        setPaymentMode(paymentMode);
    }

    /**
     * Validates and applies this payment to the given Bill, marking it Paid.
     */
    public void applyTo(Bill bill) {
        if (bill == null) {
            throw new IllegalArgumentException("Target bill cannot be null");
        }
        if (bill.getBillId() != this.billId) {
            throw new IllegalArgumentException("Payment billId does not match target Bill");
        }
        if (bill.isPaid()) {
            throw new IllegalStateException("Bill #" + bill.getBillId() + " is already Paid");
        }
        if (Math.abs(this.amountPaid - bill.getAmount()) > 0.01) {
            throw new IllegalArgumentException(
                String.format("Payment amount (%.2f) must match bill amount (%.2f)", this.amountPaid, bill.getAmount())
            );
        }
        bill.markAsPaid();
    }

    public int getPaymentId() {
        return paymentId;
    }

    public void setPaymentId(int paymentId) {
        this.paymentId = paymentId;
    }

    public int getBillId() {
        return billId;
    }

    public double getAmountPaid() {
        return amountPaid;
    }

    public LocalDate getPaymentDate() {
        return paymentDate;
    }

    public String getPaymentMode() {
        return paymentMode;
    }

    public void setPaymentMode(String paymentMode) {
        if (paymentMode == null || paymentMode.isBlank()) {
            throw new IllegalArgumentException("Payment mode is required (Cash, UPI, or Card)");
        }
        String trimmed = paymentMode.trim();
        if (MODE_CASH.equalsIgnoreCase(trimmed)) {
            this.paymentMode = MODE_CASH;
        } else if (MODE_UPI.equalsIgnoreCase(trimmed)) {
            this.paymentMode = MODE_UPI;
        } else if (MODE_CARD.equalsIgnoreCase(trimmed)) {
            this.paymentMode = MODE_CARD;
        } else {
            throw new IllegalArgumentException("Payment mode must be Cash, UPI, or Card");
        }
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
        this.consumerName = consumerName;
    }

    @Override
    public String toString() {
        return String.format("Payment #%d | Bill #%d | Rs.%.2f (%s)", paymentId, billId, amountPaid, paymentMode);
    }
}
