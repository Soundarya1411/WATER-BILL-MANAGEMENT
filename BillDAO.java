package com.waterbill.dao;

import com.waterbill.model.Bill;
import com.waterbill.model.Connection;
import com.waterbill.model.ConnectionFactory;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC Data Access Object for {@link Bill} records.
 */
public class BillDAO {

    private static final String BASE_SELECT =
        "SELECT b.bill_id, b.connection_id, b.reading_id, b.amount, b.due_date, b.status, "
      + "r.units_consumed, c.consumer_name, c.address, c.connection_type, c.status AS conn_status "
      + "FROM bills b "
      + "JOIN readings r ON b.reading_id = r.reading_id "
      + "JOIN connections c ON b.connection_id = c.connection_id ";

    public List<Bill> findAll(String statusFilter) throws SQLException {
        boolean hasFilter = statusFilter != null && !statusFilter.isBlank()
            && !"ALL".equalsIgnoreCase(statusFilter.trim());
        String sql = BASE_SELECT
            + (hasFilter ? "WHERE b.status = ? " : "")
            + "ORDER BY b.bill_id DESC";

        List<Bill> list = new ArrayList<>();
        try (java.sql.Connection db = DatabaseManager.getConnection();
             PreparedStatement ps = db.prepareStatement(sql)) {
            if (hasFilter) {
                ps.setString(1, statusFilter.trim());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    public Bill findById(int billId) throws SQLException {
        String sql = BASE_SELECT + "WHERE b.bill_id = ?";
        try (java.sql.Connection db = DatabaseManager.getConnection();
             PreparedStatement ps = db.prepareStatement(sql)) {
            ps.setInt(1, billId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public Bill insert(java.sql.Connection db, Bill bill) throws SQLException {
        String sql = "INSERT INTO bills (connection_id, reading_id, amount, due_date, status) "
                   + "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = db.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, bill.getConnectionId());
            ps.setInt(2, bill.getReadingId());
            ps.setDouble(3, bill.getAmount());
            ps.setDate(4, Date.valueOf(bill.getDueDate()));
            ps.setString(5, bill.getStatus());
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    bill.setBillId(keys.getInt(1));
                }
            }
        }
        return bill;
    }

    public boolean markPaid(java.sql.Connection db, int billId) throws SQLException {
        String sql = "UPDATE bills SET status = 'Paid' WHERE bill_id = ? AND status = 'Unpaid'";
        try (PreparedStatement ps = db.prepareStatement(sql)) {
            ps.setInt(1, billId);
            return ps.executeUpdate() > 0;
        }
    }

    private Bill mapRow(ResultSet rs) throws SQLException {
        int units = rs.getInt("units_consumed");
        String type = rs.getString("connection_type");
        String consumerName = rs.getString("consumer_name");

        Bill bill = new Bill(
            rs.getInt("bill_id"),
            rs.getInt("connection_id"),
            rs.getInt("reading_id"),
            rs.getDouble("amount"),
            rs.getDate("due_date").toLocalDate(),
            rs.getString("status")
        );
        bill.setUnitsConsumed(units);
        bill.setConsumerName(consumerName);
        bill.setConnectionType(type);

        Connection conn = ConnectionFactory.create(
            rs.getInt("connection_id"),
            consumerName,
            rs.getString("address"),
            type,
            rs.getString("conn_status")
        );
        bill.setSlabBreakdown(conn.calculateSlabBreakdown(units));
        return bill;
    }
}
