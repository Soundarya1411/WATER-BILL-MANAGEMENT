package com.waterbill.model;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/**
 * Represents a generated water bill associated with a Connection and Reading.
 * Automatically calculates tariff amounts polymorphically via {@link Connection}.
 */
public class Bill {

    public static final String STATUS_PAID = "Paid";
    public static final String STATUS_UNPAID = "Unpaid";
    private static final int DEFAULT_DUE_DAYS = 15;

    private int billId;
    private int connectionId;
    private int readingId;
    private double amount;
    private LocalDate dueDate;
    private String status;

    // Enriched fields for tariff breakdown inspection
    private int unitsConsumed;
    private String consumerName;
    private String connectionType;
    private List<SlabCharge> slabBreakdown;

    public Bill(int billId, int connectionId, int readingId, double amount, LocalDate dueDate, String status) {
        if (connectionId <= 0) {
            throw new IllegalArgumentException("Valid connectionId is required");
        }
        if (readingId <= 0) {
            throw new IllegalArgumentException("Valid readingId is required");
        }
        if (amount < 0) {
            throw new IllegalArgumentException("Bill amount cannot be negative");
        }
        if (dueDate == null) {
            throw new IllegalArgumentException("Due date is required");
        }
        this.billId = billId;
        this.connectionId = connectionId;
        this.readingId = readingId;
        this.amount = Math.round(amount * 100.0) / 100.0;
        this.dueDate = dueDate;
        setStatus(status);
        this.slabBreakdown = Collections.emptyList();
    }

    /**
     * Generates a new unpaid Bill using polymorphic tariff calculation from the Connection.
     */
    public static Bill generateForReading(Connection connection, Reading reading) {
        if (connection == null || reading == null) {
            throw new IllegalArgumentException("Both connection and reading are required to generate a bill");
        }
        int units = reading.getUnitsConsumed();
        List<SlabCharge> breakdown = connection.calculateSlabBreakdown(units);
        double total = connection.calculateTotalBill(units);
        LocalDate dueDate = reading.getReadingDate().plusDays(DEFAULT_DUE_DAYS);

        Bill bill = new Bill(0, connection.getConnectionId(), reading.getReadingId(), total, dueDate, STATUS_UNPAID);
        bill.setUnitsConsumed(units);
        bill.setConsumerName(connection.getConsumerName());
        bill.setConnectionType(connection.getConnectionType());
        bill.setSlabBreakdown(breakdown);
        return bill;
    }

    /**
     * Marks this bill as Paid after a successful payment transaction.
     */
    public void markAsPaid() {
        if (STATUS_PAID.equalsIgnoreCase(this.status)) {
            throw new IllegalStateException("Bill #" + billId + " is already Paid");
        }
        this.status = STATUS_PAID;
    }

    public boolean isPaid() {
        return STATUS_PAID.equalsIgnoreCase(this.status);
    }

    public int getBillId() {
        return billId;
    }

    public void setBillId(int billId) {
        this.billId = billId;
    }

    public int getConnectionId() {
        return connectionId;
    }

    public int getReadingId() {
        return readingId;
    }

    public double getAmount() {
        return amount;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        if (status == null || status.isBlank()) {
            this.status = STATUS_UNPAID;
            return;
        }
        if (STATUS_PAID.equalsIgnoreCase(status.trim())) {
            this.status = STATUS_PAID;
        } else if (STATUS_UNPAID.equalsIgnoreCase(status.trim())) {
            this.status = STATUS_UNPAID;
        } else {
            throw new IllegalArgumentException("Bill status must be Paid or Unpaid");
        }
    }

    public int getUnitsConsumed() {
        return unitsConsumed;
    }

    public void setUnitsConsumed(int unitsConsumed) {
        this.unitsConsumed = unitsConsumed;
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

    public List<SlabCharge> getSlabBreakdown() {
        return slabBreakdown;
    }

    public void setSlabBreakdown(List<SlabCharge> slabBreakdown) {
        this.slabBreakdown = slabBreakdown != null ? slabBreakdown : Collections.emptyList();
    }

    @Override
    public String toString() {
        return String.format("Bill #%d | Conn #%d | Rs.%.2f [%s]", billId, connectionId, amount, status);
    }
}
