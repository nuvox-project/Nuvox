package com.marco.nuvox.player

import com.marco.nuvox.data.FavoriteSong
import com.marco.nuvox.data.FavoritesStore
import com.marco.nuvox.data.RecentSong
import com.marco.nuvox.data.RecentsStore
import com.marco.nuvox.data.SearchResult
import com.marco.nuvox.data.YTMusicApi
import com.marco.nuvox.data.toSearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Locale

/** Ordena el mismo conjunto de relacionados con señales locales y límites por artista. */
object SimilarSongsEngine {
    fun smartMixSeed(vararg sources: List<SearchResult>): SearchResult? =
        sources.firstNotNullOfOrNull { songs -> songs.firstOrNull { it.videoId.isNotBlank() } }

    fun smartMixQueue(
        seed: SearchResult,
        related: List<SearchResult>,
        fallback: List<SearchResult> = emptyList()
    ): List<SearchResult> {
        if (seed.videoId.isBlank()) return emptyList()
        return sequenceOf(listOf(seed), related, fallback).flatten()
            .filter { it.videoId.isNotBlank() }
            .distinctBy { it.videoId }
            .distinctBy(::trackKey)
            .take(23).toList().takeIf { it.size > 1 }.orEmpty()
    }

    suspend fun generateMixRelatedSongs(
        context: Any,
        seed: SearchResult,
        useHistory: Boolean = true
    ): List<SearchResult> {
        // No completar un mix corto con una búsqueda genérica de "éxitos" del artista:
        // puede devolver resultados ajenos al contenido semilla y degradar la playlist.
        return generate(context, seed, limit = 22, useHistory = useHistory)
    }

    suspend fun generate(
        context: Any,
        seed: SearchResult,
        limit: Int = 30,
        useHistory: Boolean = true,
        exclude: List<SearchResult> = emptyList(),
    ): List<SearchResult> = withContext(Dispatchers.IO) {
        val upstream = YTMusicApi.getRelatedSongs(seed.videoId, maxPerArtist = 5)
        val favorites = readLibrary { FavoritesStore.getFavorites(context).first() }
        val recent = if (useHistory) readLibrary { RecentsStore.getRecents(context).first() } else emptyList()
        val candidates = upstream.ifEmpty {
            val artist = artistKey(seed.artist)
            (favorites.map { it.toSearchResult() } + recent.map { it.toSearchResult() })
                .filter { artist.isNotEmpty() && artistKey(it.artist) == artist }
        }
        rank(seed, candidates, favorites, recent, exclude, limit)
    }

    internal fun rank(
        seed: SearchResult,
        candidates: List<SearchResult>,
        favorites: List<FavoriteSong>,
        recent: List<RecentSong>,
        exclude: List<SearchResult> = emptyList(),
        limit: Int = 30,
    ): List<SearchResult> {
        val recentDistinct = recent.distinctBy { it.videoId }.take(20)
        val recentArtists = recentDistinct.groupingBy { artistKey(it.artist) }.eachCount()
        val favoriteArtists = favorites.distinctBy { it.videoId }.groupingBy { artistKey(it.artist) }.eachCount()
        val favoriteIds = favorites.mapTo(HashSet()) { it.videoId }
        val justPlayed = recentDistinct.take(3).mapTo(HashSet()) { it.videoId }
        val excludedIds = (exclude + seed).mapTo(HashSet()) { it.videoId }
        val seenTracks = (exclude + seed).mapTo(HashSet(), ::trackKey)
        val artistCounts = HashMap<String, Int>()
        return candidates.asSequence()
            .filter { it.videoId.isNotBlank() && it.videoId !in excludedIds }
            .distinctBy { it.videoId }
            .mapIndexed { index, song ->
                val artist = artistKey(song.artist)
                val bonus = if (artist.isEmpty()) 0 else {
                    (recentArtists[artist] ?: 0).coerceAtMost(2) + (favoriteArtists[artist] ?: 0).coerceAtMost(2)
                }
                val score = bonus - index + (if (song.videoId in favoriteIds) 2 else 0) -
                    (if (song.videoId in justPlayed) 3 else 0)
                song to score
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .filter { song ->
                val artist = artistKey(song.artist)
                val count = artistCounts[artist] ?: 0
                if (artist.isNotEmpty() && count >= 3 || !seenTracks.add(trackKey(song))) {
                    false
                } else {
                    artistCounts[artist] = count + 1
                    true
                }
            }
            .take(limit.coerceAtLeast(0))
            .toList()
    }

    private fun artistKey(artist: String) = artist.trim().lowercase(Locale.ROOT)

    private fun trackKey(song: SearchResult) = song.title.trim().lowercase(Locale.ROOT) to artistKey(song.artist)

    private suspend fun <T> readLibrary(read: suspend () -> List<T>): List<T> = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
}
