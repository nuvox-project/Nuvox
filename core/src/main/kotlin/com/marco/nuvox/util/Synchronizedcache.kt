package com.marco.nuvox.util

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Caché thread-safe acotada (LRU) para funciones suspend con semántica
 * "single-flight": si varias corrutinas llaman a getOrPut() con la misma
 * key al mismo tiempo, solo una ejecuta el bloque productor; el resto espera
 * suspendida y recibe el mismo resultado.
 *
 * Libera automáticamente el Mutex de cada key en cuanto no quedan corrutinas
 * activas ni en espera sobre ella, evitando acumular bloqueos en sesiones largas.
 */
class SynchronizedCache<K, V>(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) {
    companion object {
        const val DEFAULT_MAX_ENTRIES = 512
    }

    init {
        require(maxEntries > 0) { "maxEntries debe ser mayor a 0" }
    }

    private class KeyLock(
        val mutex: Mutex = Mutex(),
        var waiters: Int = 0
    )

    private val registryLock = Any()
    private val values = LinkedHashMap<K, V>(16, 0.75f, true)
    private val keyLocks = HashMap<K, KeyLock>()

    internal val size: Int
        get() = synchronized(registryLock) { values.size }

    internal val activeLockCount: Int
        get() = synchronized(registryLock) { keyLocks.size }

    /**
     * Devuelve el valor cacheado para [key] si sigue válido; si no, ejecuta
     * [producer] exactamente una vez por key incluso bajo llamados
     * concurrentes (single-flight), cachea el resultado si no es null, y lo
     * devuelve. Un resultado null de [producer] NO se cachea.
     */
    suspend fun getOrPut(
        key: K,
        isValid: (V) -> Boolean = { true },
        producer: suspend () -> V?
    ): V? {
        val keyLock: KeyLock = synchronized(registryLock) {
            val cached = values[key]
            if (cached != null && isValid(cached)) {
                return cached
            }
            keyLocks.getOrPut(key) { KeyLock() }.also { it.waiters++ }
        }

        return try {
            keyLock.mutex.withLock {
                synchronized(registryLock) {
                    val cached = values[key]
                    if (cached != null) {
                        if (isValid(cached)) return@withLock cached
                        values.remove(key)
                    }
                }

                val result = producer()?.takeIf(isValid)
                if (result != null) {
                    synchronized(registryLock) {
                        values[key] = result
                        trimToCapacityLocked()
                    }
                }
                result
            }
        } finally {
            synchronized(registryLock) {
                keyLock.waiters--
                if (keyLock.waiters <= 0 && keyLocks[key] === keyLock) {
                    keyLocks.remove(key)
                }
            }
        }
    }

    fun invalidate(key: K) {
        synchronized(registryLock) {
            values.remove(key)
        }
    }

    fun clear() {
        synchronized(registryLock) {
            values.clear()
        }
    }

    private fun trimToCapacityLocked() {
        while (values.size > maxEntries) {
            val iterator = values.entries.iterator()
            if (!iterator.hasNext()) break
            iterator.next()
            iterator.remove()
        }
    }
}
