package com.cdg.freelance.integration;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Cache mémoire à durée de vie courte pour limiter les appels REST répétés entre services. */
final class TtlCache<K, V> {

    private record Entry<V>(V value, long expiresAt) {}

    private final Map<K, Entry<V>> entries = new ConcurrentHashMap<>();
    private final long ttlMillis;

    TtlCache(long ttlMillis) {
        this.ttlMillis = ttlMillis;
    }

    Optional<V> get(K key) {
        Entry<V> entry = entries.get(key);
        if (entry == null || entry.expiresAt() < System.currentTimeMillis()) {
            entries.remove(key);
            return Optional.empty();
        }
        return Optional.of(entry.value());
    }

    void put(K key, V value) {
        entries.put(key, new Entry<>(value, System.currentTimeMillis() + ttlMillis));
    }

    void evict(K key) {
        entries.remove(key);
    }
}
