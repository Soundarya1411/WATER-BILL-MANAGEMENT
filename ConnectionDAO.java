package com.waterbill.dao;

import com.waterbill.model.Connection;
import com.waterbill.model.ConnectionFactory;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * JDBC Data Access Object for {@link Connection} records.
 */
public class ConnectionDAO {

    public List<Connection> findAll() throws SQLException {
        String sql = "SELECT connection_id, consumer_name, address, connection_type, status "
                   + "FROM connections ORDER BY connection_id DESC";
        List<Connection> list = new ArrayList<>();
        try (java.sql.Connection db = DatabaseManager.getConnection();
             PreparedStatement ps = db.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        }
        return list;
    }

    public Connection findById(int connectionId) throws SQLException {
        String sql = "SELECT connection_id, consumer_name, address, connection_type, status "
                   + "FROM connections WHERE connection_id = ?";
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

    public Connection insert(Connection connection) throws SQLException {
        String sql = "INSERT INTO connections (consumer_name, address, connection_type, status) "
                   + "VALUES (?, ?, ?, ?)";
        try (java.sql.Connection db = DatabaseManager.getConnection();
             PreparedStatement ps = db.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, connection.getConsumerName());
            ps.setString(2, connection.getAddress());
            ps.setString(3, connection.getConnectionType());
            ps.setString(4, connection.getStatus());
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    connection.setConnectionId(keys.getInt(1));
                }
            }
        }
        return connection;
    }

    public boolean updateStatus(int connectionId, String status) throws SQLException {
        String sql = "UPDATE connections SET status = ? WHERE connection_id = ?";
        try (java.sql.Connection db = DatabaseManager.getConnection();
             PreparedStatement ps = db.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setInt(2, connectionId);
            return ps.executeUpdate() > 0;
        }
    }

    private Connection mapRow(ResultSet rs) throws SQLException {
        return ConnectionFactory.create(
            rs.getInt("connection_id"),
            rs.getString("consumer_name"),
            rs.getString("address"),
            rs.getString("connection_type"),
            rs.getString("status")
        );
    }
}
