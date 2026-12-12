package com.waterbill.model;

/**
 * Factory for instantiating the appropriate {@link Connection} subclass
 * based on connectionType.
 */
public final class ConnectionFactory {

    private ConnectionFactory() {
    }

    public static Connection create(int connectionId, String consumerName, String address, String connectionType, String status) {
        if (connectionType == null || connectionType.isBlank()) {
            throw new IllegalArgumentException("Connection type is required (DOMESTIC or COMMERCIAL)");
        }
        String normalized = connectionType.trim().toUpperCase();
        switch (normalized) {
            case DomesticConnection.TYPE:
                return new DomesticConnection(connectionId, consumerName, address, status);
            case CommercialConnection.TYPE:
                return new CommercialConnection(connectionId, consumerName, address, status);
            default:
                throw new IllegalArgumentException("Unsupported connection type: " + connectionType);
        }
    }
}
