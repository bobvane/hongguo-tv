package com.bobvane.hongguotv.data

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 本机追更的「新季/新集」更新比对：无服务端推送，打开 App 或「我的 → 追更」时
 * 绕过 24h 缓存联网拉一次合集信息，与上次快照比对后写回红点状态。
 */
object FollowUpdates {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var running = false
    var checking by mutableStateOf(false)
        private set

    private fun claim(): Boolean = synchronized(this) {
        if (running) false else { running = true; true }
    }

    suspend fun check(minIntervalMs: Long = 6 * 3600_000L): List<Follow> {
        if (!claim()) return Prefs.follows().filter { it.hasUpdate }
        checking = true
        try {
            val follows = Prefs.follows()
            if (follows.isEmpty()) return emptyList()
            val now = System.currentTimeMillis()
            if (Prefs.lastFollowUpdateCheck > 0L && now - Prefs.lastFollowUpdateCheck < minIntervalMs) {
                return follows.filter { it.hasUpdate }
            }
            val changed = follows.toMutableList()
            var success = 0
            for (i in changed.indices) {
                val f = changed[i]
                val checkId = f.checkSeriesId.ifBlank { f.seasonSeriesId }.ifBlank { f.rootId }
                if (checkId.isBlank()) continue
                val album = runCatching { Repo.seasonsFresh(checkId) }
                    .getOrElse { runCatching { Repo.seasons(checkId) }.getOrNull() }
                if (album == null || album.seasons.isEmpty()) {
                    Log.d("ohg", "follow update check skipped: ${f.title} ($checkId)")
                    continue
                }
                success++
                val latest = album.seasons.maxByOrNull { it.index } ?: album.seasons.last()
                val seasonCount = maxOf(album.seasonCount, album.seasons.size)
                val latestIndex = latest.index
                val epCount = latest.episodeCount
                val rootId = album.id.ifBlank { f.rootId.ifBlank { checkId } }
                val base = f.copy(rootId = rootId, checkSeriesId = checkId, legacy = false,
                    knownSeasonCount = seasonCount, knownSeasonIndex = latestIndex, knownEpisodeCount = epCount)
                val firstSnapshot = f.knownSeasonCount == 0 && !f.hasUpdate
                val newSeason = seasonCount > f.knownSeasonCount || latestIndex > f.knownSeasonIndex
                val newEpisodes = epCount > f.knownEpisodeCount
                changed[i] = if (!firstSnapshot && (newSeason || newEpisodes)) {
                    val label = if (newSeason) "上线第 $latestIndex 季 · 共 $seasonCount 季"
                    else "第 $latestIndex 季更新至第 $epCount 集"
                    Log.d("ohg", "follow update found: ${f.title} -> $label")
                    base.copy(hasUpdate = true, updateLabel = label)
                } else base
            }
            if (success > 0) {
                Prefs.saveFollows(changed)
                Prefs.lastFollowUpdateCheck = System.currentTimeMillis()
            }
            Log.d("ohg", "follow update check ok success=$success/${follows.size} minInterval=$minIntervalMs")
            return changed.filter { it.hasUpdate }
        } finally {
            running = false
            checking = false
        }
    }

    fun checkAsync(minIntervalMs: Long = 6 * 3600_000L, onDone: (List<Follow>) -> Unit = {}) {
        scope.launch {
            val updates = check(minIntervalMs)
            withContext(Dispatchers.Main) { onDone(updates) }
        }
    }
}
