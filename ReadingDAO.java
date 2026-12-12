package com.waterbill.dao;

import com.waterbill.model.Reading;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC Data Access Object for {@link Reading} records.
 */
public class ReadingDAO {

    public List<Reading> findAll() throws SQLException {
        String sql = "SELECT r.reading_id, r.connection_id, r.previous_reading, r.current_reading, "
                   + "r.units_consumed, r.reading_date, c.consumer_name, c.connection_type "
                   + "FROM readings r "
                   + "JOIN connections c ON r.connection_id = c.connection_id "
                   + "ORDER BY r.reading_date DESC, r.reading_id DESC";
        List<Reading> list = new ArrayList<>();
        try (java.sql.Connection db = DatabaseManager.getConnection();
             PreparedStatement ps = db.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        }
        return list;
    }

    public Reading findLatestByConnectionId(int connectionId) throws SQLException {
        String sql = "SELECT r.reading_id, r.connection_id, r.previous_reading, r.current_reading, "
                   + "r.units_consumed, r.reading_date, c.consumer_name, c.connection_type "
                   + "FROM readings r "
                   + "JOIN connections c ON r.connection_id = c.connection_id "
                   + "WHERE r.connection_id = ? "
                   + "ORDER BY r.reading_date DESC, r.reading_id DESC LIMIT 1";
        try (java.sql.Connection db = DatabaseManager.getConnection();
             PreparedStatement ps = db.prepareStatement(sql)) {
            ps.setInt(1, connectionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public Reading insert(java.sql.Connection db, Reading reading) throws SQLException {
        String sql = "INSERT INTO readings (connection_id, previous_reading, current_reading, units_consumed, reading_date) "
                   + "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = db.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, reading.getConnectionId());
            ps.setInt(2, reading.getPreviousReading());
            ps.setInt(3, reading.getCurrentReading());
            ps.setInt(4, reading.getUnitsConsumed());
            ps.setDate(5, Date.valueOf(reading.getReadingDate()));
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    reading.setReadingId(keys.getInt(1));
                }
            }
        }
        return reading;
    }

    private Reading mapRow(ResultSet rs) throws SQLException {
        Reading reading = new Reading(
            rs.getInt("reading_id"),
            rs.getInt("connection_id"),
            rs.getInt("previous_reading"),
            rs.getInt("current_reading"),
            rs.getDate("reading_date").toLocalDate()
        );
        reading.setConsumerName(rs.getString("consumer_name"));
        reading.setConnectionType(rs.getString("connection_type"));
        return reading;
    }
}
