package com.waterbill.ds;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Custom generic HashTable implemented from scratch using separate chaining
 * (singly-linked list buckets), a custom bit-mixing hash function, and
 * prime-based dynamic resizing when the load factor threshold is exceeded.
 *
 * <p>All public operations are thread-safe via synchronization so the table
 * can safely serve concurrent HTTP requests as an O(1) average-time cache.
 *
 * @param <K> key type
 * @param <V> value type
 */
public class HashTable<K, V> {

    private static final int DEFAULT_INITIAL_CAPACITY = 11;
    private static final double DEFAULT_LOAD_FACTOR = 0.75;

    /**
     * Singly-linked list node for separate chaining within each bucket.
     */
    private static final class Node<K, V> {
        final K key;
        V value;
        final int hash;
        Node<K, V> next;

        Node(K key, V value, int hash, Node<K, V> next) {
            this.key = key;
            this.value = value;
            this.hash = hash;
            this.next = next;
        }
    }

    /**
     * Snapshot of a single entry inside a bucket for diagnostics/UI inspection.
     */
    public static final class EntrySnapshot {
        private final String key;
        private final int hash;
        private final String summary;

        public EntrySnapshot(String key, int hash, String summary) {
            this.key = key;
            this.hash = hash;
            this.summary = summary;
        }

        public String getKey() { return key; }
        public int getHash() { return hash; }
        public String getSummary() { return summary; }
    }

    /**
     * Snapshot of a single bucket and its chained nodes.
     */
    public static final class BucketSnapshot {
        private final int bucketIndex;
        private final int chainLength;
        private final List<EntrySnapshot> entries;

        public BucketSnapshot(int bucketIndex, int chainLength, List<EntrySnapshot> entries) {
            this.bucketIndex = bucketIndex;
            this.chainLength = chainLength;
            this.entries = entries;
        }

        public int getBucketIndex() { return bucketIndex; }
        public int getChainLength() { return chainLength; }
        public List<EntrySnapshot> getEntries() { return entries; }
    }

    /**
     * Diagnostic statistics for the HashTable Inspector.
     */
    public static final class Stats {
        private final String name;
        private final int size;
        private final int capacity;
        private final double loadFactor;
        private final double maxLoadFactor;
        private final int nonEmptyBuckets;
        private final int collisionCount;
        private final int maxChainLength;
        private final int resizeCount;
        private final long hits;
        private final long misses;
        private final List<BucketSnapshot> buckets;

        public Stats(
                String name,
                int size,
                int capacity,
                double loadFactor,
                double maxLoadFactor,
                int nonEmptyBuckets,
                int collisionCount,
                int maxChainLength,
                int resizeCount,
                long hits,
                long misses,
                List<BucketSnapshot> buckets) {
            this.name = name;
            this.size = size;
            this.capacity = capacity;
            this.loadFactor = loadFactor;
            this.maxLoadFactor = maxLoadFactor;
            this.nonEmptyBuckets = nonEmptyBuckets;
            this.collisionCount = collisionCount;
            this.maxChainLength = maxChainLength;
            this.resizeCount = resizeCount;
            this.hits = hits;
            this.misses = misses;
            this.buckets = buckets;
        }

        public String getName() { return name; }
        public int getSize() { return size; }
        public int getCapacity() { return capacity; }
        public double getLoadFactor() { return loadFactor; }
        public double getMaxLoadFactor() { return maxLoadFactor; }
        public int getNonEmptyBuckets() { return nonEmptyBuckets; }
        public int getCollisionCount() { return collisionCount; }
        public int getMaxChainLength() { return maxChainLength; }
        public int getResizeCount() { return resizeCount; }
        public long getHits() { return hits; }
        public long getMisses() { return misses; }
        public List<BucketSnapshot> getBuckets() { return buckets; }
    }

    private final String name;
    private final double maxLoadFactor;
    private Node<K, V>[] buckets;
    private int size;
    private int resizeCount;
    private long hits;
    private long misses;

    public HashTable() {
        this("HashTable", DEFAULT_INITIAL_CAPACITY, DEFAULT_LOAD_FACTOR);
    }

    public HashTable(String name) {
        this(name, DEFAULT_INITIAL_CAPACITY, DEFAULT_LOAD_FACTOR);
    }

    @SuppressWarnings("unchecked")
    public HashTable(String name, int initialCapacity, double maxLoadFactor) {
        if (initialCapacity < 3) {
            throw new IllegalArgumentException("initialCapacity must be >= 3");
        }
        if (maxLoadFactor <= 0.0 || maxLoadFactor >= 2.0) {
            throw new IllegalArgumentException("maxLoadFactor must be in (0.0, 2.0)");
        }
        this.name = (name == null || name.isBlank()) ? "HashTable" : name;
        this.maxLoadFactor = maxLoadFactor;
        int primeCap = nextPrime(initialCapacity);
        this.buckets = (Node<K, V>[]) new Node[primeCap];
        this.size = 0;
        this.resizeCount = 0;
        this.hits = 0;
        this.misses = 0;
    }

    /**
     * Custom hash function using Murmur-style avalanche bit mixing so even
     * sequential integer IDs (e.g., 101, 102, 103) distribute cleanly across buckets.
     */
    private int computeHash(K key) {
        if (key == null) {
            throw new IllegalArgumentException("Null keys are not permitted in HashTable");
        }
        int h = key.hashCode();
        h ^= (h >>> 16);
        h *= 0x85ebca6b;
        h ^= (h >>> 13);
        h *= 0xc2b2ae35;
        h ^= (h >>> 16);
        return h & 0x7fffffff;
    }

    private int bucketIndex(int hash, int capacity) {
        return hash % capacity;
    }

    /**
     * Inserts or updates a key-value pair in O(1) average time.
     * Triggers dynamic resizing if load factor exceeds maxLoadFactor.
     *
     * @return previous value associated with key, or null if none existed
     */
    public synchronized V put(K key, V value) {
        int hash = computeHash(key);
        int idx = bucketIndex(hash, buckets.length);

        Node<K, V> current = buckets[idx];
        while (current != null) {
            if (current.hash == hash && Objects.equals(current.key, key)) {
                V oldValue = current.value;
                current.value = value;
                return oldValue;
            }
            current = current.next;
        }

        // Insert new node at head of bucket chain
        buckets[idx] = new Node<>(key, value, hash, buckets[idx]);
        size++;

        if ((double) size / buckets.length > maxLoadFactor) {
            resize();
        }
        return null;
    }

    /**
     * Retrieves the value for the given key in O(1) average time.
     * Tracks cache hits and misses for performance inspection.
     */
    public synchronized V get(K key) {
        int hash = computeHash(key);
        int idx = bucketIndex(hash, buckets.length);

        Node<K, V> current = buckets[idx];
        while (current != null) {
            if (current.hash == hash && Objects.equals(current.key, key)) {
                hits++;
                return current.value;
            }
            current = current.next;
        }
        misses++;
        return null;
    }

    /**
     * Checks membership without mutating hit/miss telemetry.
     */
    public synchronized boolean containsKey(K key) {
        int hash = computeHash(key);
        int idx = bucketIndex(hash, buckets.length);
        Node<K, V> current = buckets[idx];
        while (current != null) {
            if (current.hash == hash && Objects.equals(current.key, key)) {
                return true;
            }
            current = current.next;
        }
        return false;
    }

    /**
     * Removes the entry for the given key from its bucket chain.
     *
     * @return removed value, or null if key was not present
     */
    public synchronized V remove(K key) {
        int hash = computeHash(key);
        int idx = bucketIndex(hash, buckets.length);

        Node<K, V> current = buckets[idx];
        Node<K, V> prev = null;
        while (current != null) {
            if (current.hash == hash && Objects.equals(current.key, key)) {
                if (prev == null) {
                    buckets[idx] = current.next;
                } else {
                    prev.next = current.next;
                }
                size--;
                return current.value;
            }
            prev = current;
            current = current.next;
        }
        return null;
    }

    public synchronized void clear() {
        for (int i = 0; i < buckets.length; i++) {
            buckets[i] = null;
        }
        size = 0;
    }

    public synchronized int size() {
        return size;
    }

    public synchronized int capacity() {
        return buckets.length;
    }

    public synchronized double loadFactor() {
        return (double) size / buckets.length;
    }

    public synchronized boolean isEmpty() {
        return size == 0;
    }

    public synchronized List<K> keys() {
        List<K> result = new ArrayList<>(size);
        for (Node<K, V> head : buckets) {
            Node<K, V> cur = head;
            while (cur != null) {
                result.add(cur.key);
                cur = cur.next;
            }
        }
        return result;
    }

    public synchronized List<V> values() {
        List<V> result = new ArrayList<>(size);
        for (Node<K, V> head : buckets) {
            Node<K, V> cur = head;
            while (cur != null) {
                result.add(cur.value);
                cur = cur.next;
            }
        }
        return result;
    }

    public synchronized int getBucketIndexForKey(K key) {
        return bucketIndex(computeHash(key), buckets.length);
    }

    /**
     * Builds a diagnostic snapshot of bucket chains, collisions, and hit/miss metrics.
     */
    public synchronized Stats getStats() {
        int nonEmpty = 0;
        int collisions = 0;
        int maxChain = 0;
        List<BucketSnapshot> bucketSnapshots = new ArrayList<>(buckets.length);

        for (int i = 0; i < buckets.length; i++) {
            List<EntrySnapshot> entries = new ArrayList<>();
            Node<K, V> cur = buckets[i];
            while (cur != null) {
                String summary = cur.value != null ? cur.value.toString() : "null";
                entries.add(new EntrySnapshot(String.valueOf(cur.key), cur.hash, summary));
                cur = cur.next;
            }
            int chainLen = entries.size();
            if (chainLen > 0) {
                nonEmpty++;
                if (chainLen > 1) {
                    collisions += (chainLen - 1);
                }
                if (chainLen > maxChain) {
                    maxChain = chainLen;
                }
            }
            bucketSnapshots.add(new BucketSnapshot(i, chainLen, entries));
        }

        return new Stats(
            name,
            size,
            buckets.length,
            loadFactor(),
            maxLoadFactor,
            nonEmpty,
            collisions,
            maxChain,
            resizeCount,
            hits,
            misses,
            bucketSnapshots
        );
    }

    @SuppressWarnings("unchecked")
    private void resize() {
        int newCapacity = nextPrime(buckets.length * 2);
        Node<K, V>[] newBuckets = (Node<K, V>[]) new Node[newCapacity];

        for (Node<K, V> head : buckets) {
            Node<K, V> cur = head;
            while (cur != null) {
                Node<K, V> next = cur.next;
                int newIdx = bucketIndex(cur.hash, newCapacity);
                cur.next = newBuckets[newIdx];
                newBuckets[newIdx] = cur;
                cur = next;
            }
        }

        this.buckets = newBuckets;
        this.resizeCount++;
    }

    private static int nextPrime(int n) {
        int candidate = (n % 2 == 0) ? n + 1 : n;
        while (!isPrime(candidate)) {
            candidate += 2;
        }
        return candidate;
    }

    private static boolean isPrime(int n) {
        if (n < 2) return false;
        if (n == 2 || n == 3) return true;
        if (n % 2 == 0 || n % 3 == 0) return false;
        for (int i = 5; i * i <= n; i += 6) {
            if (n % i == 0 || n % (i + 2) == 0) {
                return false;
            }
        }
        return true;
    }
}
