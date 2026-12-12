package com.waterbill.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Central configuration for MySQL JDBC connection and HTTP server settings.
 * Update DB_PASSWORD below with your local MySQL Workbench password,
 * or set environment variables (WATERBILL_DB_PASS) / config/db.properties.
 */
public final class DatabaseConfig {

    // -------------------------------------------------------------------------
    // Local MySQL Workbench Credentials (Edit DB_PASSWORD to match your setup)
    // -------------------------------------------------------------------------
    public static final String DB_HOST = "localhost";
    public static final int DB_PORT = 3306;
    public static final String DB_NAME = "water_bill_db";
    public static final String DB_USER = "root";
    public static final String DB_PASSWORD = "YOUR_MYSQL_PASSWORD";

    public static final int SERVER_PORT = 8080;

    private static final Properties FILE_PROPS = loadPropertiesFile();

    private DatabaseConfig() {
        // Utility class
    }

    private static Properties loadPropertiesFile() {
        Properties props = new Properties();
        try (InputStream in = new FileInputStream("config/db.properties")) {
            props.load(in);
        } catch (IOException ignored) {
            // Optional file; falls back to constants / environment variables
        }
        return props;
    }

    public static String getHost() {
        return resolve("WATERBILL_DB_HOST", "db.host", DB_HOST);
    }

    public static int getPort() {
        String raw = resolve("WATERBILL_DB_PORT", "db.port", String.valueOf(DB_PORT));
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return DB_PORT;
        }
    }

    public static String getDatabaseName() {
        return resolve("WATERBILL_DB_NAME", "db.name", DB_NAME);
    }

    public static String getUsername() {
        return resolve("WATERBILL_DB_USER", "db.user", DB_USER);
    }

    public static String getPassword() {
        return resolve("WATERBILL_DB_PASS", "db.password", DB_PASSWORD);
    }

    public static int getServerPort() {
        String raw = resolve("WATERBILL_SERVER_PORT", "server.port", String.valueOf(SERVER_PORT));
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return SERVER_PORT;
        }
    }

    public static String getJdbcUrl() {
        return String.format(
            "jdbc:mysql://%s:%d/%s?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC",
            getHost(), getPort(), getDatabaseName()
        );
    }

    private static String resolve(String envKey, String propKey, String defaultValue) {
        String envVal = System.getenv(envKey);
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }
        String propVal = FILE_PROPS.getProperty(propKey);
        if (propVal != null && !propVal.isBlank()) {
            return propVal.trim();
        }
        return defaultValue;
    }
}
