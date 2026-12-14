package com.marco.nuvox.data

import kotlinx.serialization.json.Json

// Una lista ilegible no equivale a una biblioteca vacía. La escritura se
// cancela dentro de DataStore.edit para conservar el JSON original.
internal inline fun <reified T> Json.libraryListOrNull(raw: String): List<T>? =
    try {
        decodeFromString<List<T>>(raw)
    } catch (_: IllegalArgumentException) {
        null
    }
