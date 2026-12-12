package com.waterbill.service;

import com.waterbill.dao.BillDAO;
import com.waterbill.dao.ConnectionDAO;
import com.waterbill.dao.DatabaseManager;
import com.waterbill.dao.PaymentDAO;
import com.waterbill.dao.ReadingDAO;
import com.waterbill.ds.HashTable;
import com.waterbill.model.Bill;
import com.waterbill.model.CommercialConnection;
import com.waterbill.model.Connection;
import com.waterbill.model.ConnectionFactory;
import com.waterbill.model.DomesticConnection;
import com.waterbill.model.Payment;
import com.waterbill.model.Reading;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Core application service coordinating OOP domain logic, JDBC persistence,
 * O(1) in-memory indexing via our custom {@link HashTable}, and an automatic
 * in-memory sample dataset fallback when MySQL is unavailable.
 */
public class WaterBillService {

    public static final class LookupResult<T> {
        private final T value;
        private final boolean cacheHit;
        private final int bucketIndex;
        private final long elapsedNanos;

        public LookupResult(T value, boolean cacheHit, int bucketIndex, long elapsedNanos) {
            this.value = value;
            this.cacheHit = cacheHit;
            this.bucketIndex = bucketIndex;
            this.elapsedNanos = elapsedNanos;
        }

        public T getValue() { return value; }
        public boolean isCacheHit() { return cacheHit; }
        public int getBucketIndex() { return bucketIndex; }
        public long getElapsedNanos() { return elapsedNanos; }
    }

    public static final class ReadingBillResult {
        private final Reading reading;
        private final Bill bill;

        public ReadingBillResult(Reading reading, Bill bill) {
            this.reading = reading;
            this.bill = bill;
        }

        public Reading getReading() { return reading; }
        public Bill getBill() { return bill; }
    }

    private final ConnectionDAO connectionDAO = new ConnectionDAO();
    private final ReadingDAO readingDAO = new ReadingDAO();
    private final BillDAO billDAO = new BillDAO();
    private final PaymentDAO paymentDAO = new PaymentDAO();

    // Custom generic HashTables for O(1) in-memory lookup by ID
    private final HashTable<Integer, Connection> connectionCache = new HashTable<>("ConnectionsCache", 11, 0.75);
    private final HashTable<Integer, Bill> billCache = new HashTable<>("BillsCache", 11, 0.75);

    // Automatic in-memory fallback stores (used when MySQL cannot be reached)
    private final Object demoLock = new Object();
    private volatile boolean initialized = false;
    private volatile boolean demoMode = false;
    private volatile String demoReason = "";

    private final Map<Integer, Connection> demoConnections = new LinkedHashMap<>();
    private final List<Reading> demoReadings = new ArrayList<>();
    private final Map<Integer, Bill> demoBills = new LinkedHashMap<>();
    private final List<Payment> demoPayments = new ArrayList<>();
    private int nextDemoConnId = 109;
    private int nextDemoReadingId = 9;
    private int nextDemoBillId = 1009;
    private int nextDemoPaymentId = 5005;

    /**
     * Loads initial records from MySQL into the custom HashTables.
     * If MySQL is unreachable or rejects credentials, activates in-memory sample data.
     */
    public void warmUpCaches() {
        try {
            List<Connection> connections = connectionDAO.findAll();
            connectionCache.clear();
            for (Connection conn : connections) {
                connectionCache.put(conn.getConnectionId(), conn);
            }

            List<Bill> bills = billDAO.findAll("ALL");
            billCache.clear();
            for (Bill bill : bills) {
                billCache.put(bill.getBillId(), bill);
            }
            demoMode = false;
            demoReason = "";
            initialized = true;
        } catch (SQLException e) {
            activateDemoMode(e.getMessage());
        }
    }

    private void ensureInitialized() {
        if (!initialized) {
            synchronized (demoLock) {
                if (!initialized) {
                    warmUpCaches();
                }
            }
        }
    }

    private void activateDemoMode(String reason) {
        synchronized (demoLock) {
            if (demoMode && initialized) {
                return;
            }
            demoConnections.clear();
            demoReadings.clear();
            demoBills.clear();
            demoPayments.clear();
            connectionCache.clear();
            billCache.clear();

            seedDemoConnection(101, "Aarav Sharma",      "14 Lotus Enclave, Sector 4",     "DOMESTIC",   "ACTIVE");
            seedDemoConnection(102, "Priya Nair",        "22B Palm Grove Apartments",      "DOMESTIC",   "ACTIVE");
            seedDemoConnection(103, "GreenLeaf Cafe",    "88 MG Road, Ground Floor",       "COMMERCIAL", "ACTIVE");
            seedDemoConnection(104, "Vikram Deshmukh",   "7 Sunrise Villas, Phase 2",      "DOMESTIC",   "ACTIVE");
            seedDemoConnection(105, "Apex Diagnostics",  "410 Tech Park Avenue",           "COMMERCIAL", "ACTIVE");
            seedDemoConnection(106, "Meera Krishnan",    "19 Cedar Lane, Indiranagar",     "DOMESTIC",   "ACTIVE");
            seedDemoConnection(107, "BlueWave Car Wash", "5 Industrial Estate, Ring Road", "COMMERCIAL", "ACTIVE");
            seedDemoConnection(108, "Rohan Verma",       "302 Maple Heights (Vacant)",     "DOMESTIC",   "INACTIVE");

            seedDemoReadingAndBill(1, 1001, 101, 1200, 1228, LocalDate.of(2026, 10, 1), true);
            seedDemoReadingAndBill(2, 1002, 101, 1228, 1270, LocalDate.of(2026, 11, 1), false);
            seedDemoReadingAndBill(3, 1003, 102, 540,  552,  LocalDate.of(2026, 11, 2), true);
            seedDemoReadingAndBill(4, 1004, 103, 3100, 3145, LocalDate.of(2026, 11, 3), true);
            seedDemoReadingAndBill(5, 1005, 104, 890,  955,  LocalDate.of(2026, 11, 4), false);
            seedDemoReadingAndBill(6, 1006, 105, 4200, 4285, LocalDate.of(2026, 11, 5), false);
            seedDemoReadingAndBill(7, 1007, 106, 150,  178,  LocalDate.of(2026, 11, 6), true);
            seedDemoReadingAndBill(8, 1008, 107, 6000, 6120, LocalDate.of(2026, 11, 7), false);

            seedDemoPayment(5001, 1001, LocalDate.of(2026, 10, 10), "UPI");
            seedDemoPayment(5002, 1003, LocalDate.of(2026, 11, 10), "Card");
            seedDemoPayment(5003, 1004, LocalDate.of(2026, 11, 12), "Cash");
            seedDemoPayment(5004, 1007, LocalDate.of(2026, 11, 15), "UPI");

            nextDemoConnId = 109;
            nextDemoReadingId = 9;
            nextDemoBillId = 1009;
            nextDemoPaymentId = 5005;

            demoMode = true;
            demoReason = reason != null ? reason : "MySQL unavailable";
            initialized = true;
        }
    }

    private void seedDemoConnection(int id, String name, String address, String type, String status) {
        Connection conn = ConnectionFactory.create(id, name, address, type, status);
        demoConnections.put(id, conn);
        connectionCache.put(id, conn);
    }

    private void seedDemoReadingAndBill(
            int readingId, int billId, int connId, int prev, int curr, LocalDate date, boolean paid) {
        Connection conn = demoConnections.get(connId);
        Reading reading = new Reading(readingId, connId, prev, curr, date);
        reading.setConsumerName(conn.getConsumerName());
        reading.setConnectionType(conn.getConnectionType());
        demoReadings.add(reading);

        Bill bill = Bill.generateForReading(conn, reading);
        bill.setBillId(billId);
        if (paid) {
            bill.markAsPaid();
        }
        demoBills.put(billId, bill);
        billCache.put(billId, bill);
    }

    private void seedDemoPayment(int paymentId, int billId, LocalDate date, String mode) {
        Bill bill = demoBills.get(billId);
        Payment payment = new Payment(paymentId, billId, bill.getAmount(), date, mode);
        payment.setConnectionId(bill.getConnectionId());
        payment.setConsumerName(bill.getConsumerName());
        demoPayments.add(payment);
    }

    public boolean isDemoMode() {
        ensureInitialized();
        return demoMode;
    }

    public String getDemoReason() {
        return demoReason;
    }

    public List<Connection> getAllConnections() throws SQLException {
        ensureInitialized();
        if (demoMode) {
            synchronized (demoLock) {
                List<Connection> list = new ArrayList<>(demoConnections.values());
                list.sort((a, b) -> Integer.compare(b.getConnectionId(), a.getConnectionId()));
                return list;
            }
        }
        List<Connection> list = connectionDAO.findAll();
        for (Connection conn : list) {
            connectionCache.put(conn.getConnectionId(), conn);
        }
        return list;
    }

    /**
     * Retrieves a Connection by ID: checks custom HashTable first (O(1)),
     * falling back to MySQL (or the in-memory store in demo mode) on cache miss.
     */
    public LookupResult<Connection> lookupConnectionById(int connectionId) throws SQLException {
        ensureInitialized();
        long start = System.nanoTime();
        Connection cached = connectionCache.get(connectionId);
        if (cached != null) {
            long elapsed = System.nanoTime() - start;
            return new LookupResult<>(cached, true, connectionCache.getBucketIndexForKey(connectionId), elapsed);
        }

        Connection resolved = null;
        if (demoMode) {
            synchronized (demoLock) {
                resolved = demoConnections.get(connectionId);
            }
        } else {
            resolved = connectionDAO.findById(connectionId);
        }
        if (resolved != null) {
            connectionCache.put(resolved.getConnectionId(), resolved);
        }
        long elapsed = System.nanoTime() - start;
        int bucket = resolved != null ? connectionCache.getBucketIndexForKey(connectionId) : -1;
        return new LookupResult<>(resolved, false, bucket, elapsed);
    }

    public Connection registerConnection(String consumerName, String address, String connectionType, String status)
            throws SQLException {
        ensureInitialized();
        if (demoMode) {
            synchronized (demoLock) {
                int id = nextDemoConnId++;
                Connection conn = ConnectionFactory.create(id, consumerName, address, connectionType, status);
                demoConnections.put(id, conn);
                connectionCache.put(id, conn);
                return conn;
            }
        }
        Connection conn = ConnectionFactory.create(0, consumerName, address, connectionType, status);
        Connection saved = connectionDAO.insert(conn);
        connectionCache.put(saved.getConnectionId(), saved);
        return saved;
    }

    public Connection updateConnectionStatus(int connectionId, String status) throws SQLException {
        ensureInitialized();
        Connection existing = lookupConnectionById(connectionId).getValue();
        if (existing == null) {
            throw new IllegalArgumentException("Connection #" + connectionId + " not found");
        }
        existing.setStatus(status);
        if (demoMode) {
            synchronized (demoLock) {
                demoConnections.put(connectionId, existing);
                connectionCache.put(connectionId, existing);
                return existing;
            }
        }
        boolean updated = connectionDAO.updateStatus(connectionId, existing.getStatus());
        if (!updated) {
            throw new SQLException("Failed to update status for Connection #" + connectionId);
        }
        connectionCache.put(connectionId, existing);
        return existing;
    }

    public List<Reading> getAllReadings() throws SQLException {
        ensureInitialized();
        if (demoMode) {
            synchronized (demoLock) {
                List<Reading> list = new ArrayList<>(demoReadings);
                list.sort(Comparator.comparing(Reading::getReadingDate).reversed()
                    .thenComparing(Comparator.comparingInt(Reading::getReadingId).reversed()));
                return list;
            }
        }
        return readingDAO.findAll();
    }

    public int getLatestReadingValue(int connectionId) throws SQLException {
        ensureInitialized();
        Connection conn = lookupConnectionById(connectionId).getValue();
        if (conn == null) {
            throw new IllegalArgumentException("Connection #" + connectionId + " not found");
        }
        if (demoMode) {
            synchronized (demoLock) {
                Reading latest = findLatestDemoReading(connectionId);
                return latest != null ? latest.getCurrentReading() : 0;
            }
        }
        Reading latest = readingDAO.findLatestByConnectionId(connectionId);
        return latest != null ? latest.getCurrentReading() : 0;
    }

    private Reading findLatestDemoReading(int connectionId) {
        Reading best = null;
        for (Reading r : demoReadings) {
            if (r.getConnectionId() != connectionId) {
                continue;
            }
            if (best == null
                || r.getReadingDate().isAfter(best.getReadingDate())
                || (r.getReadingDate().equals(best.getReadingDate()) && r.getReadingId() > best.getReadingId())) {
                best = r;
            }
        }
        return best;
    }

    /**
     * Records a new meter reading (auto-fetching previous reading) and
     * atomically generates the corresponding Bill using polymorphic tariff slabs.
     */
    public ReadingBillResult recordReadingAndGenerateBill(int connectionId, int currentReading, LocalDate readingDate)
            throws SQLException {
        ensureInitialized();
        Connection connection = lookupConnectionById(connectionId).getValue();
        if (connection == null) {
            throw new IllegalArgumentException("Connection #" + connectionId + " not found");
        }
        if (!connection.isActive()) {
            throw new IllegalStateException(
                "Cannot record reading for INACTIVE Connection #" + connectionId + " (" + connection.getConsumerName() + ")"
            );
        }

        LocalDate effectiveDate = (readingDate != null) ? readingDate : LocalDate.now();
        if (demoMode) {
            synchronized (demoLock) {
                Reading latest = findLatestDemoReading(connectionId);
                int previousReading = (latest != null) ? latest.getCurrentReading() : 0;

                int readingId = nextDemoReadingId++;
                Reading reading = new Reading(readingId, connectionId, previousReading, currentReading, effectiveDate);
                reading.setConsumerName(connection.getConsumerName());
                reading.setConnectionType(connection.getConnectionType());

                Bill bill = Bill.generateForReading(connection, reading);
                int billId = nextDemoBillId++;
                bill.setBillId(billId);

                demoReadings.add(reading);
                demoBills.put(billId, bill);
                billCache.put(billId, bill);
                return new ReadingBillResult(reading, bill);
            }
        }

        Reading latest = readingDAO.findLatestByConnectionId(connectionId);
        int previousReading = (latest != null) ? latest.getCurrentReading() : 0;

        Reading reading = new Reading(0, connectionId, previousReading, currentReading, effectiveDate);
        reading.setConsumerName(connection.getConsumerName());
        reading.setConnectionType(connection.getConnectionType());

        try (java.sql.Connection db = DatabaseManager.getConnection()) {
            db.setAutoCommit(false);
            try {
                readingDAO.insert(db, reading);
                Bill bill = Bill.generateForReading(connection, reading);
                billDAO.insert(db, bill);
                db.commit();

                billCache.put(bill.getBillId(), bill);
                return new ReadingBillResult(reading, bill);
            } catch (Exception ex) {
                db.rollback();
                if (ex instanceof SQLException) {
                    throw (SQLException) ex;
                }
                throw new IllegalArgumentException(ex.getMessage(), ex);
            } finally {
                db.setAutoCommit(true);
            }
        }
    }

    public List<Bill> getAllBills(String statusFilter) throws SQLException {
        ensureInitialized();
        if (demoMode) {
            synchronized (demoLock) {
                boolean hasFilter = statusFilter != null && !statusFilter.isBlank()
                    && !"ALL".equalsIgnoreCase(statusFilter.trim());
                List<Bill> list = new ArrayList<>();
                for (Bill b : demoBills.values()) {
                    if (!hasFilter || b.getStatus().equalsIgnoreCase(statusFilter.trim())) {
                        list.add(b);
                    }
                }
                list.sort((a, b) -> Integer.compare(b.getBillId(), a.getBillId()));
                return list;
            }
        }
        List<Bill> bills = billDAO.findAll(statusFilter);
        for (Bill bill : bills) {
            billCache.put(bill.getBillId(), bill);
        }
        return bills;
    }

    /**
     * Retrieves a Bill by ID: checks custom HashTable first (O(1)),
     * falling back to MySQL (or the in-memory store in demo mode) on cache miss.
     */
    public LookupResult<Bill> lookupBillById(int billId) throws SQLException {
        ensureInitialized();
        long start = System.nanoTime();
        Bill cached = billCache.get(billId);
        if (cached != null) {
            long elapsed = System.nanoTime() - start;
            return new LookupResult<>(cached, true, billCache.getBucketIndexForKey(billId), elapsed);
        }

        Bill resolved = null;
        if (demoMode) {
            synchronized (demoLock) {
                resolved = demoBills.get(billId);
            }
        } else {
            resolved = billDAO.findById(billId);
        }
        if (resolved != null) {
            billCache.put(resolved.getBillId(), resolved);
        }
        long elapsed = System.nanoTime() - start;
        int bucket = resolved != null ? billCache.getBucketIndexForKey(billId) : -1;
        return new LookupResult<>(resolved, false, bucket, elapsed);
    }

    public List<Payment> getAllPayments() throws SQLException {
        ensureInitialized();
        if (demoMode) {
            synchronized (demoLock) {
                List<Payment> list = new ArrayList<>(demoPayments);
                list.sort(Comparator.comparing(Payment::getPaymentDate).reversed()
                    .thenComparing(Comparator.comparingInt(Payment::getPaymentId).reversed()));
                return list;
            }
        }
        return paymentDAO.findAll();
    }

    /**
     * Processes a bill payment atomically and automatically marks the Bill as Paid
     * in both MySQL (or demo store) and the in-memory HashTable cache.
     */
    public Payment processPayment(int billId, double amountPaid, LocalDate paymentDate, String paymentMode)
            throws SQLException {
        ensureInitialized();
        Bill bill = lookupBillById(billId).getValue();
        if (bill == null) {
            throw new IllegalArgumentException("Bill #" + billId + " not found");
        }

        LocalDate effectiveDate = (paymentDate != null) ? paymentDate : LocalDate.now();
        if (demoMode) {
            synchronized (demoLock) {
                Payment payment = new Payment(nextDemoPaymentId++, billId, amountPaid, effectiveDate, paymentMode);
                payment.setConnectionId(bill.getConnectionId());
                payment.setConsumerName(bill.getConsumerName());
                payment.applyTo(bill);
                demoPayments.add(payment);
                demoBills.put(bill.getBillId(), bill);
                billCache.put(bill.getBillId(), bill);
                return payment;
            }
        }

        Payment payment = new Payment(0, billId, amountPaid, effectiveDate, paymentMode);
        payment.setConnectionId(bill.getConnectionId());
        payment.setConsumerName(bill.getConsumerName());

        // Validate and transition bill state via domain model
        payment.applyTo(bill);

        try (java.sql.Connection db = DatabaseManager.getConnection()) {
            db.setAutoCommit(false);
            try {
                paymentDAO.insert(db, payment);
                boolean updated = billDAO.markPaid(db, billId);
                if (!updated) {
                    throw new IllegalStateException("Bill #" + billId + " could not be marked Paid (may already be Paid)");
                }
                db.commit();
                billCache.put(bill.getBillId(), bill);
                return payment;
            } catch (Exception ex) {
                db.rollback();
                bill.setStatus(Bill.STATUS_UNPAID);
                billCache.put(bill.getBillId(), bill);
                if (ex instanceof SQLException) {
                    throw (SQLException) ex;
                }
                if (ex instanceof RuntimeException) {
                    throw (RuntimeException) ex;
                }
                throw new RuntimeException(ex);
            } finally {
                db.setAutoCommit(true);
            }
        }
    }

    public Map<String, Object> getDashboardSummary() throws SQLException {
        ensureInitialized();
        List<Connection> connections = getAllConnections();
        List<Bill> bills = getAllBills("ALL");
        List<Payment> payments = getAllPayments();

        int activeConnections = 0;
        for (Connection c : connections) {
            if (c.isActive()) {
                activeConnections++;
            }
        }

        int unpaidCount = 0;
        int paidCount = 0;
        double unpaidAmount = 0.0;
        for (Bill b : bills) {
            if (b.isPaid()) {
                paidCount++;
            } else {
                unpaidCount++;
                unpaidAmount += b.getAmount();
            }
        }

        double totalRevenue = 0.0;
        for (Payment p : payments) {
            totalRevenue += p.getAmountPaid();
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("demoMode", demoMode);
        summary.put("totalConnections", connections.size());
        summary.put("activeConnections", activeConnections);
        summary.put("totalBills", bills.size());
        summary.put("paidBills", paidCount);
        summary.put("unpaidBills", unpaidCount);
        summary.put("unpaidAmount", roundCurrency(unpaidAmount));
        summary.put("totalRevenue", roundCurrency(totalRevenue));
        summary.put("totalPayments", payments.size());

        Map<String, Object> tariffs = new LinkedHashMap<>();
        tariffs.put("DOMESTIC", new DomesticConnection(0, "Template", "N/A", "ACTIVE").getTariffDescription());
        tariffs.put("COMMERCIAL", new CommercialConnection(0, "Template", "N/A", "ACTIVE").getTariffDescription());
        summary.put("tariffs", tariffs);

        summary.put("caches", getCacheStatsPayload());
        return summary;
    }

    public Map<String, Object> getCacheStatsPayload() {
        ensureInitialized();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("connections", statsToMap(connectionCache.getStats()));
        payload.put("bills", statsToMap(billCache.getStats()));
        return payload;
    }

    public void evictFromCache(String table, int id) {
        ensureInitialized();
        if ("connections".equalsIgnoreCase(table)) {
            connectionCache.remove(id);
        } else if ("bills".equalsIgnoreCase(table)) {
            billCache.remove(id);
        } else {
            throw new IllegalArgumentException("Unknown cache table: " + table);
        }
    }

    private Map<String, Object> statsToMap(HashTable.Stats stats) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", stats.getName());
        map.put("size", stats.getSize());
        map.put("capacity", stats.getCapacity());
        map.put("loadFactor", Math.round(stats.getLoadFactor() * 1000.0) / 1000.0);
        map.put("maxLoadFactor", stats.getMaxLoadFactor());
        map.put("nonEmptyBuckets", stats.getNonEmptyBuckets());
        map.put("collisionCount", stats.getCollisionCount());
        map.put("maxChainLength", stats.getMaxChainLength());
        map.put("resizeCount", stats.getResizeCount());
        map.put("hits", stats.getHits());
        map.put("misses", stats.getMisses());

        long totalLookups = stats.getHits() + stats.getMisses();
        double hitRate = totalLookups == 0 ? 100.0 : (stats.getHits() * 100.0 / totalLookups);
        map.put("hitRatePercent", Math.round(hitRate * 10.0) / 10.0);

        List<Map<String, Object>> bucketList = new ArrayList<>();
        for (HashTable.BucketSnapshot b : stats.getBuckets()) {
            Map<String, Object> bMap = new LinkedHashMap<>();
            bMap.put("bucketIndex", b.getBucketIndex());
            bMap.put("chainLength", b.getChainLength());

            List<Map<String, Object>> entries = new ArrayList<>();
            for (HashTable.EntrySnapshot e : b.getEntries()) {
                Map<String, Object> eMap = new LinkedHashMap<>();
                eMap.put("key", e.getKey());
                eMap.put("hash", e.getHash());
                eMap.put("summary", e.getSummary());
                entries.add(eMap);
            }
            bMap.put("entries", entries);
            bucketList.add(bMap);
        }
        map.put("buckets", bucketList);
        return map;
    }

    private static double roundCurrency(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
