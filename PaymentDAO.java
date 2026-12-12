package com.waterbill.dao;

import com.waterbill.model.Payment;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC Data Access Object for {@link Payment} records.
 */
public class PaymentDAO {

    public List<Payment> findAll() throws SQLException {
        String sql = "SELECT p.payment_id, p.bill_id, p.amount_paid, p.payment_date, p.payment_mode, "
                   + "b.connection_id, c.consumer_name "
                   + "FROM payments p "
                   + "JOIN bills b ON p.bill_id = b.bill_id "
                   + "JOIN connections c ON b.connection_id = c.connection_id "
                   + "ORDER BY p.payment_date DESC, p.payment_id DESC";
        List<Payment> list = new ArrayList<>();
        try (java.sql.Connection db = DatabaseManager.getConnection();
             PreparedStatement ps = db.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        }
        return list;
    }

    public Payment insert(java.sql.Connection db, Payment payment) throws SQLException {
        String sql = "INSERT INTO payments (bill_id, amount_paid, payment_date, payment_mode) "
                   + "VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = db.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, payment.getBillId());
            ps.setDouble(2, payment.getAmountPaid());
            ps.setDate(3, Date.valueOf(payment.getPaymentDate()));
            ps.setString(4, payment.getPaymentMode());
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    payment.setPaymentId(keys.getInt(1));
                }
            }
        }
        return payment;
    }

    private Payment mapRow(ResultSet rs) throws SQLException {
        Payment payment = new Payment(
            rs.getInt("payment_id"),
            rs.getInt("bill_id"),
            rs.getDouble("amount_paid"),
            rs.getDate("payment_date").toLocalDate(),
            rs.getString("payment_mode")
        );
        payment.setConnectionId(rs.getInt("connection_id"));
        payment.setConsumerName(rs.getString("consumer_name"));
        return payment;
    }
}
