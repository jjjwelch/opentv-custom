/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.opentv.core.AppSettings
import app.opentv.core.ServiceLocator
import app.opentv.data.model.Category
import app.opentv.data.model.Channel
import app.opentv.data.model.shownName
import app.opentv.data.model.EpgFeed
import app.opentv.data.model.LiveStreamFormat
import app.opentv.data.model.Episode
import app.opentv.data.model.Movie
import app.opentv.data.model.PlaybackPosition
import app.opentv.data.model.Profile
import app.opentv.data.model.Programme
import app.opentv.data.model.Series
import app.opentv.data.model.Source
import app.opentv.data.model.SourceKind
import app.opentv.data.model.StremioStream
import app.opentv.data.model.StreamKind
import app.opentv.data.model.catchupCovers
import app.opentv.data.parser.displayTitle
import app.opentv.data.parser.ChannelNameNormalizer
import app.opentv.data.repo.CatalogRepository
import app.opentv.data.work.SyncWorker
import app.opentv.data.repo.GenreGroup
import app.opentv.data.repo.MovieVariantGroup
import app.opentv.data.repo.PersonTitle
import app.opentv.data.repo.distinctByQuality
import app.opentv.R
import app.opentv.pairing.ManagerServer
import app.opentv.sync.SyncBundle
import app.opentv.sync.SyncClient
import app.opentv.sync.SyncPosition
import app.opentv.sync.SyncServer
import kotlinx.serialization.json.Json
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import android.util.Log
import app.opentv.core.StatusBus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * View models for the whole app.
 *
 * Grouped in one file on purpose: they are small, they share the same dependency graph, and
 * a contributor tracking down "where does the channel list come from" finds it in one place.
 */

class SourcesViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = ServiceLocator.get(app)

    data class UiState(
        val sources: List<Source> = emptyList(),
        /**
         * False until the saved sources have been read from the database once. Distinguishing
         * "no sources yet loaded" from "loaded, and there are none" is what stops a returning
         * user being sent to the setup screen — and asked for their provider again — during the
         * brief moment before the database responds on a cold launch.
         */
        val loaded: Boolean = false,
        val testing: Boolean = false,
        val testResult: String? = null,
        val testError: String? = null,
        val syncing: Boolean = false,
        val syncMessage: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            graph.sourceRepository.observeAll().collect { sources ->
                _ui.value = _ui.value.copy(sources = sources, loaded = true)
            }
        }
    }

    fun test(draft: Source) {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(testing = true, testResult = null, testError = null)
            val result = graph.sourceRepository.test(draft)
            _ui.value = _ui.value.copy(
                testing = false,
                testResult = result.getOrNull(),
                testError = result.exceptionOrNull()?.message,
            )
        }
    }

    /** Saves, then immediately pulls the catalogue so the user sees channels, not a spinner. */
    fun saveAndSync(draft: Source, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(syncing = true, syncMessage = "Saving source…")
            val id = graph.sourceRepository.save(draft)
            val saved = graph.sourceRepository.byId(id)
            if (saved == null) {
                _ui.value = _ui.value.copy(syncing = false, syncMessage = "Could not save source.")
                onDone(false)
                return@launch
            }

            _ui.value = _ui.value.copy(syncMessage = "Loading channels…")
            val now = System.currentTimeMillis()
            // Load live channels first and get the user watching straight away. Movies, series and
            // the guide are what make a big provider take minutes — they load in the background so
            // "loading channels" is a few seconds, not a twenty-minute blank screen.
            when (val result = graph.catalogRepository.syncLive(saved, now)) {
                is CatalogRepository.SyncResult.Failed -> {
                    _ui.value = _ui.value.copy(syncing = false, syncMessage = result.reason)
                    onDone(false)
                    return@launch
                }
                is CatalogRepository.SyncResult.Success -> {
                    _ui.value = _ui.value.copy(
                        syncing = false,
                        syncMessage = "Loaded ${result.channelCount} channels. The guide is " +
                            "loading in the background; Movies and Shows load when you open them.",
                    )
                    onDone(true)
                }
            }

            // Background: the guide. Movies/series are pulled on demand from their own tabs, so
            // nothing the user hasn't asked for ever blocks the channels they can already watch.
            runCatching {
                val summary = StatusBus.during("Building the TV guide…") {
                    graph.epgRepository.syncAll(now)
                }
                _ui.value = _ui.value.copy(
                    syncMessage = when {
                        summary.channelsMatched > 0 ->
                            "Guide ready — matched ${summary.channelsMatched} of " +
                                "${summary.channelsTotal} channels."
                        else ->
                            "Channels ready. No guide data matched yet — add a free guide " +
                                "under Guide settings."
                    },
                )
            }.onFailure { Log.w("OpenTV", "Background VOD/guide load failed", it) }
        }
    }

    fun delete(source: Source) {
        viewModelScope.launch { graph.catalogRepository.deleteSource(source.id) }
    }

    /**
     * Change an Xtream source's live-stream container. The repository rewrites the source's live
     * channel URLs in place, so the switch takes effect without a re-sync; the observed source list
     * then re-emits with the new [Source.liveFormat]. A no-op for M3U sources and unchanged values.
     */
    /**
     * Switches a provider off or on without losing it. Turning it back on refreshes it, since its
     * catalogue may have gone stale while it was off — what's on disk shows straight away meanwhile.
     */
    fun setEnabled(source: Source, enabled: Boolean) {
        if (source.enabled == enabled) return
        viewModelScope.launch {
            graph.catalogRepository.setSourceEnabled(source.id, enabled)
            if (enabled) SyncWorker.refreshNow(getApplication())
        }
    }

    /** Per-provider channels / movies / series. Anything newly turned on is fetched straight away. */
    fun setContent(source: Source, live: Boolean, movies: Boolean, series: Boolean) {
        viewModelScope.launch {
            graph.catalogRepository.setSourceContent(source.id, live, movies, series)
            val added = (live && !source.syncLive) || (movies && !source.syncMovies) ||
                (series && !source.syncSeries)
            if (added && source.enabled) SyncWorker.refreshNow(getApplication())
        }
    }

    fun setLiveFormat(source: Source, format: LiveStreamFormat) {
        if (source.kind != SourceKind.XTREAM || source.liveFormat == format) return
        viewModelScope.launch { graph.catalogRepository.setLiveFormat(source.id, format) }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(syncing = true, syncMessage = "Refreshing…")
            val now = System.currentTimeMillis()
            var channels = 0
            var problems = 0
            for (source in graph.sourceRepository.enabled()) {
                when (val result = graph.catalogRepository.sync(source, now)) {
                    is CatalogRepository.SyncResult.Success -> channels += result.channelCount
                    is CatalogRepository.SyncResult.Failed -> problems++
                }
            }
            val summary = graph.epgRepository.syncAll(now, force = true)
            problems += summary.feedsFailed
            _ui.value = _ui.value.copy(
                syncing = false,
                syncMessage = if (problems == 0) {
                    "Refreshed $channels channels, guide matched " +
                        "${summary.channelsMatched} of ${summary.channelsTotal}."
                } else {
                    "Refreshed $channels channels, $problems problem(s) — see Guide settings."
                },
            )
        }
    }

    fun blankDraft() = Source(name = "", kind = SourceKind.XTREAM, url = "")
}

class ChannelsViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = ServiceLocator.get(app)
    private val settings = graph.settings

    /** null = All. Exposed so the sidebar can highlight the active entry. */
    val selectedCategory = MutableStateFlow<String?>(null)
    val favouritesOnly = MutableStateFlow(false)
    /** Provider filter for the live guide. null = every source. Only surfaced when there's >1 source. */
    val selectedSource = MutableStateFlow<Long?>(null)
    private val query = MutableStateFlow("")
    private val nowTick = MutableStateFlow(System.currentTimeMillis())

    /**
     * One rail entry = one *logical* category.
     *
     * Providers split categories by codec — 'UK| GENERAL HD/RAW' and 'UK| GENERAL hevc'
     * are the same shelf twice. Fold them by normalised name, show the clean label, and
     * filter across every underlying id at once. This is the on-device version of what
     * Viewella did on a server it had to pay for.
     */
    data class CategoryGroup(
        val key: String,
        val label: String,
        val ids: List<String>,
        /** [AppSettings.categoryKey] of every provider category folded in — what switching off uses. */
        val categoryKeys: List<String> = emptyList(),
    )

    /**
     * The guide's category groups, minus every category the user switched off. Cold, so start-up
     * can tell "categories not read yet" apart from "there are none" (see [pickFirstCategory]).
     */
    private val categoryGroupsFlow =
        combine(
            graph.catalogRepository.observeCategories(StreamKind.LIVE),
            selectedSource,
            settings.playlistMode,
            settings.offCategories,
            settings.liveCategoryOrder,
        ) { raw, sourceId, mode, off, order ->
            // Scope the category rail to the chosen provider, so a second playlist's categories show
            // on their own (cardiodoc's "keep sources separate"); null folds across every provider.
            val scoped = raw.filter {
                (sourceId == null || it.sourceId == sourceId) &&
                    AppSettings.categoryKey(it.sourceId, it.id) !in off
            }
            sortLiveCategories(groupCategories(scoped, mode), order)
        }.flowOn(Dispatchers.Default)

    val categoryGroups: StateFlow<List<CategoryGroup>> =
        categoryGroupsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun groupCategories(raw: List<Category>, mode: AppSettings.PlaylistMode): List<CategoryGroup> =
        if (mode == AppSettings.PlaylistMode.ORIGINAL) {
            raw.map {
                CategoryGroup(it.id, it.name, listOf(it.id), listOf(AppSettings.categoryKey(it.sourceId, it.id)))
            }
        } else {
            foldCategories(raw)
        }

    /**
     * Folds codec-split provider categories into one logical [CategoryGroup] each — 'UK| GENERAL
     * HD/RAW' and 'UK| GENERAL hevc' become a single "General" entry that filters across every
     * underlying id at once. Shared by the guide's [categoryGroups] and the manager's
     * [managerCategoryGroups] so both group the rail identically.
     */
    private fun foldCategories(raw: List<Category>): List<CategoryGroup> {
        class Acc(val label: String) {
            val ids = mutableListOf<String>()
            val keys = mutableListOf<String>()
        }
        val groups = LinkedHashMap<String, Acc>()
        for (category in raw) {
            val n = ChannelNameNormalizer.normalize(category.name)
            val key = n.groupKey.ifEmpty { category.id }
            val entry = groups.getOrPut(key) { Acc(n.baseName) }
            entry.ids += category.id
            entry.keys += AppSettings.categoryKey(category.sourceId, category.id)
        }
        return groups.map { (key, acc) -> CategoryGroup(key, acc.label, acc.ids, acc.keys) }
    }

    /** Channels whose provider category the user switched off — they're never loaded into the guide. */
    private fun List<Channel>.withoutOffCategories(off: Set<String>): List<Channel> =
        if (off.isEmpty()) this else filter { AppSettings.categoryKey(it.sourceId, it.categoryId) !in off }

    /** The switched-off categories, for the channel managers to show and toggle. */
    val offCategories: StateFlow<Set<String>> = settings.offCategories

    /** Switch a whole (logical) category off — its channels vanish from the guide — or back on. */
    fun setCategoryOff(group: CategoryGroup, off: Boolean) {
        if (off && !favouritesOnly.value && selectedCategory.value == group.key) {
            // Don't leave the guide sitting on a category that just disappeared: move to the next one.
            val visible = visibleCategoryGroups.value
            val index = visible.indexOfFirst { it.key == group.key }
            selectedCategory.value = (visible.getOrNull(index + 1) ?: visible.getOrNull(index - 1))?.key
        }
        settings.setCategoriesOff(group.categoryKeys, off)
    }

    /**
     * The category ids to hide from the guide *right now*: the ids behind every group the user
     * marked adult or hidden in category settings — unless the session is unlocked, in which case
     * adult-locked ones appear, but user-hidden categories remain hidden.
     */
    private val hiddenCategoryIds: StateFlow<Set<String>> =
        combine(
            categoryGroups,
            settings.hiddenCategories,
            settings.hiddenUnlocked,
            settings.userHiddenLiveCategories,
        ) { groups, adultHidden, unlocked, userHidden ->
            val adultIds = if (unlocked) emptySet() else groups.filter { it.key in adultHidden }.flatMap { it.ids }.toSet()
            val userIds = groups.filter { it.key in userHidden }.flatMap { it.ids }.toSet()
            adultIds + userIds
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /**
     * The rail's view of categories: PIN-locked ones drop out until the session is unlocked, and
     * ones the viewer hid in Display settings drop out for good.
     */
    private val visibleCategoryGroupsFlow =
        combine(
            categoryGroupsFlow,
            settings.hiddenCategories,
            settings.hiddenUnlocked,
            settings.userHiddenLiveCategories,
        ) { groups, adultHidden, unlocked, userHidden ->
            groups.filter { g -> (unlocked || g.key !in adultHidden) && g.key !in userHidden }
        }

    val visibleCategoryGroups: StateFlow<List<CategoryGroup>> =
        visibleCategoryGroupsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * True while the guide is still deciding what to open on. Nothing is loaded meanwhile — the
     * old behaviour of building "All channels" (every channel against the whole EPG window) at
     * start-up was the slowest thing the app did, and nobody needs all 20k rows to start watching.
     */
    private val startupPending = MutableStateFlow(true)
    private var pickJob: kotlinx.coroutines.Job? = null

    /**
     * Open the guide on All channels. Waits until channels are on disk (a fresh install's first
     * sync), so the start-up build happens once, against the real line-up.
     */
    private fun pickFirstCategory() {
        startupPending.value = true
        pickJob?.cancel()
        pickJob = viewModelScope.launch {
            graph.catalogRepository.observeChannelCount().first { it > 0 }
            if (startupPending.value) {
                selectedCategory.value = null
                favouritesOnly.value = false
                startupPending.value = false
            }
        }
    }

    init { pickFirstCategory() }

    /**
     * One row on screen = one *logical* channel.
     *
     * [primary] is the best-quality variant and what plays on click; [variants] is every
     * quality of the same channel, for the in-player switch. In merged mode `UK| BBC ONE SD/HD/FHD/RAW`
     * is one row, not four; in original playlist mode each channel is kept as its own row.
     */
    @androidx.compose.runtime.Immutable
    data class Row(
        val primary: Channel,
        val variants: List<Channel>,
        val now: Programme?,
        val next: Programme?,
        /** Every programme for this channel inside the guide window, start-ordered. */
        val programmes: List<Programme>,
        val rawName: Boolean = false,
    ) {
        val key: Any get() = if (primary.groupKey.isEmpty() || variants.size <= 1) primary.id else primary.groupKey
        val shownTitle: String get() = primary.shownName(rawName)
        val shownName: String get() = shownTitle
    }

    /**
     * The guide's left edge: the current half-hour, rounded down. Programme block positions
     * are measured from here. Recomputed on each tick so the grid drifts with real time.
     */
    /** Which day the guide is browsing: 0 = today, 1 = tomorrow… so it pages forward like Sky Q. */
    private val _guideDayOffset = MutableStateFlow(0)
    val guideDayOffset: StateFlow<Int> = _guideDayOffset.asStateFlow()

    /**
     * Page the guide a day forward/back — clamped to yesterday…+[GUIDE_MAX_DAYS] — or jump
     * back to now.
     *
     * Yesterday is reachable because that is where the past is: the guide window starts at
     * the current half-hour, so a programme that has already aired is not on today's page.
     */
    fun nudgeGuideDay(delta: Int) {
        _guideDayOffset.value = (_guideDayOffset.value + delta).coerceIn(-1, GUIDE_MAX_DAYS)
    }

    fun guideToNow() { _guideDayOffset.value = 0 }

    val windowStartMillis: StateFlow<Long> =
        combine(nowTick.map { it - it % HALF_HOUR_MILLIS }, _guideDayOffset) { base, day ->
            // Today tracks the current half-hour so live is always on screen; any other day
            // starts at that day's local midnight, so the whole day's schedule is browsable —
            // which is how yesterday's programmes, and the catch-up they offer, are reached.
            if (day == 0) base else startOfLocalDay(base, day)
        }.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000),
            System.currentTimeMillis().let { it - it % HALF_HOUR_MILLIS },
        )

    /**
     * The local midnight of the day [dayOffset] days away from [millis].
     *
     * Calendar arithmetic rather than adding 24-hour chunks: a clock change in the night
     * would otherwise move the start of the day by an hour — which on a guide that is
     * drawn to the minute is a whole programme off.
     */
    private fun startOfLocalDay(millis: Long, dayOffset: Int): Long {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = millis
        if (dayOffset != 0) cal.add(java.util.Calendar.DAY_OF_YEAR, dayOffset)
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private data class RowsKey(
        /** Still choosing the start-up category: load nothing yet. */
        val pending: Boolean,
        /** null = All; empty = a category that no longer exists (shows nothing, never "All"). */
        val categoryIds: List<String>?,
        val favs: Boolean,
        val query: String,
        val hiddenIds: Set<String>,
        val offKeys: Set<String>,
        val playlistMode: AppSettings.PlaylistMode,
        val source: Long?,
    )

    /** Guards the start-up loading bar so it shows once, on the first build, not on every tap. */
    @Volatile
    private var guideBuilt = false

    /**
     * The guide's rows for whatever's selected.
     *
     * Speed comes from only ever reading what's on screen: the selected category's channels, then
     * the guide window for *just those channels' guide ids* (see [EpgRepository.observeWindowFor]).
     * The old pipeline read and grouped the whole catalogue's programme window — hundreds of
     * thousands of rows on a big provider — before anything could show, and again whenever an EPG
     * sync touched the table. A category is a few hundred channels, so a tap is now a small query.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val rows: StateFlow<List<Row>> =
        combine(
            combine(selectedCategory, categoryGroups, startupPending) { category, groups, pending ->
                pending to category?.let { key -> groups.firstOrNull { it.key == key }?.ids ?: emptyList() }
            },
            favouritesOnly,
            query,
            combine(hiddenCategoryIds, settings.offCategories) { hidden, off -> hidden to off },
            combine(settings.playlistMode, selectedSource) { mode, source -> mode to source },
        ) { (pending, ids), favs, q, (hidden, off), (mode, source) ->
            RowsKey(pending, ids, favs, q, hidden, off, mode, source)
        }
            // Category lists re-emit on every sync; only rebuild when the selection really changed.
            .distinctUntilChanged()
            .flatMapLatest { key ->
                if (key.pending) return@flatMapLatest flowOf(emptyList())
                val channelFlow = when {
                    key.query.isNotBlank() -> graph.catalogRepository.searchChannels(key.query)
                    key.favs -> graph.catalogRepository.observeFavouriteChannels()
                    key.categoryIds?.isEmpty() == true -> flowOf(emptyList())
                    key.categoryIds != null -> graph.catalogRepository.observeChannelsIn(key.categoryIds)
                    else -> graph.catalogRepository.observeChannels(key.source)
                }
                channelFlow
                    .map { channels ->
                        // Scope to the chosen provider. The "All" branch already fetched only this
                        // source in SQL, so this is a no-op there; for favourites/search/category
                        // (which don't take a sourceId) it's what keeps a second playlist separate.
                        val scoped = if (key.source == null) channels else channels.filter { it.sourceId == key.source }
                        // Adult/hidden and switched-off categories drop out everywhere they could
                        // otherwise leak — All, search and favourites.
                        val visible =
                            if (key.hiddenIds.isEmpty()) scoped
                            else scoped.filter { it.categoryId !in key.hiddenIds }
                        visible.withoutOffCategories(key.offKeys)
                    }
                    // A favourite toggle elsewhere re-emits the channel table; skip identical lists.
                    .distinctUntilChanged()
                    .flatMapLatest { visible ->
                        val guideIds = HashSet<String>()
                        visible.forEach { guideIds.addAll(it.epgCandidates) }
                        // Not combined with the minute tick: "now" is captured per build, and the
                        // guide's live progress bars advance off the screen's own clock. The window
                        // only moves on the half-hour, which re-reads this category's programmes.
                        windowStartMillis.flatMapLatest { windowStart ->
                            graph.epgRepository.observeWindowFor(
                                guideIds, windowStart, windowStart + GUIDE_LOOKAHEAD_MILLIS,
                            )
                        }.map { programmes ->
                            // Show the size-aware loading bar for the FIRST guide build only.
                            val firstBuild = !guideBuilt
                            if (firstBuild) StatusBus.set(sizeMessage(visible.size), 0f)
                            buildRows(
                                channels = visible,
                                byEpgChannel = programmes.groupBy { it.epgChannelId },
                                now = System.currentTimeMillis(),
                                reportProgress = firstBuild,
                                mergeChannels = (key.playlistMode == AppSettings.PlaylistMode.MERGED),
                                rawNames = (key.playlistMode == AppSettings.PlaylistMode.ORIGINAL),
                            )
                        }
                    }
            }
            // Building rows is list work; keep it off the main thread so the UI never stalls.
            .flowOn(Dispatchers.Default)
            // Once the first guide is on screen, clear the start-up bar — and never show it for a
            // plain category switch again.
            .onEach { if (!guideBuilt && !startupPending.value) { guideBuilt = true; StatusBus.set(null) } }
            // The last rows are kept while the guide is off screen (full-screen TV, a detail page),
            // so coming back shows the guide at once and focus can land on the channel just watched.
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun buildRows(
        channels: List<Channel>,
        byEpgChannel: Map<String, List<Programme>>,
        now: Long,
        reportProgress: Boolean = false,
        mergeChannels: Boolean = true,
        rawNames: Boolean = false,
    ): List<Row> {
        // The programmes arrive already read for just these channels and grouped by guide id (see
        // [rows]); quality-variant folding is pure list work.
        val groups = LinkedHashMap<Any, MutableList<Channel>>()
        for (channel in channels) {
            val key: Any = if (mergeChannels) {
                channel.groupKey.ifEmpty { channel.id }
            } else {
                channel.id
            }
            groups.getOrPut(key) { mutableListOf() } += channel
        }

        val total = groups.size.coerceAtLeast(1)
        var built = 0
        // A snapshot, deliberately: a row is rebuilt when the channel list changes, not every time
        // a test finishes. The player asks again at the moment of tuning, so a stale row still
        // opens the right copy.
        val picks = graph.diagnostics.picks.value
        return groups.values.map { group ->
            val variants = if (mergeChannels) {
                // Best quality first; among equals, the copy that tested strongest.
                group.sortWith(
                    compareByDescending<Channel> { it.qualityRank }
                        .thenByDescending { app.opentv.diagnostics.CopyPicker.sortWeight(picks[it.id]) },
                )
                // Only genuinely different qualities are switchable; identical-quality dupes
                // (same stream in two categories) collapse to one, so no false "2 qualities".
                distinctByQuality(group)
            } else {
                group
            }
            val primary = if (picks.isEmpty() || !mergeChannels) variants.first()
            else app.opentv.diagnostics.DiagnosticsRepository.preferredAmong(variants.first(), variants, picks)

            // Walk every variant's guide-id candidates (override → provider → matched)
            // and use the first that actually has programmes. An id that never lights up
            // must not shadow a sibling variant whose id does.
            val list = variants
                .flatMap { it.epgCandidates }
                .firstNotNullOfOrNull { id -> byEpgChannel[id] }
                ?.sortedBy { it.startUtcMillis }
                .orEmpty()

            // Feed the progress bar as rows come together — this is the slow part on a big
            // provider, so it's what the percentage should actually track.
            if (reportProgress) {
                built++
                if (built % 400 == 0 || built == total) {
                    StatusBus.setProgress(built.toFloat() / total)
                }
            }

            Row(
                primary = primary,
                variants = variants,
                now = list.firstOrNull { it.isLiveAt(now) },
                next = list.firstOrNull { it.startUtcMillis > now },
                programmes = list,
                rawName = rawNames,
            )
        }
    }

    /** A friendly, size-aware line for the load — a small provider gets a quick word, a huge one
     * gets a "bear with me". Used at start-up so the wait always says what it's doing. */
    private fun sizeMessage(count: Int): String = when {
        count <= 0 -> "Building the guide…"
        count < 2000 -> "Loading $count channels — a small one, this'll be quick."
        count < 8000 -> "Loading $count channels — a fair few, give me a moment…"
        else -> "Loading $count channels — a big one, bear with me, I'm on it…"
    }

    /**
     * The programmes this channel has already finished, newest first — the catch-up list.
     *
     * The guide grid starts at the current half-hour, so the past never reaches the screen
     * even though the rows are still in the table. They are exactly what the archive plays
     * back, and they are the difference between a catch-up feature and a dead button.
     *
     * Only what the provider still keeps is offered: a link to a recording it has thrown
     * away is a 404 waiting to happen.
     */
    suspend fun finishedProgrammes(row: Row, nowUtcMillis: Long, limit: Int = 12): List<Programme> =
        finishedProgrammes(row.primary, row.variants, nowUtcMillis, limit)

    /**
     * The same list, for a channel the caller already has: the player knows the channel it
     * is showing and does not have a [Row] to hand.
     */
    suspend fun finishedProgrammes(
        channel: Channel,
        variants: List<Channel>,
        nowUtcMillis: Long,
        limit: Int = 12,
    ): List<Programme> {
        if (!channel.tvArchive) return emptyList()
        val past = graph.epgRepository.finished(
            epgChannelIds = variants.flatMap { it.epgCandidates },
            nowUtcMillis = nowUtcMillis,
            limit = limit,
        )
        return past.filter { channel.catchupCovers(it.startUtcMillis, nowUtcMillis) }
    }

    val favourites: StateFlow<List<Channel>> =
        combine(graph.catalogRepository.observeFavouriteChannels(), settings.offCategories) { favs, off ->
            favs.withoutOffCategories(off)
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Whether the catalogue has any channels yet, as a tri-state that stops the home screen
     * spinning forever when a provider fails to load:
     *  - null  → the count query hasn't returned; still checking, keep showing the loader.
     *  - true  → channels are on disk, so an empty [rows] just means the guide is still building.
     *  - false → confirmed empty; if a provider is configured the last sync failed or returned
     *            nothing, so the screen shows a recoverable error instead of an endless spinner.
     */
    val channelsPresent: StateFlow<Boolean?> =
        graph.catalogRepository.observeChannelCount()
            .map { it > 0 }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun selectCategory(id: String?) {
        startupPending.value = false
        favouritesOnly.value = false
        selectedCategory.value = id
    }

    fun selectFavourites() {
        startupPending.value = false
        favouritesOnly.value = true
        selectedCategory.value = null
    }

    /**
     * Switch the live guide's provider filter. Categories differ per source, so the guide reopens
     * on the new source's first category — never on a full "All" load.
     */
    fun selectSource(sourceId: Long?) {
        selectedSource.value = sourceId
        selectedCategory.value = null
        favouritesOnly.value = false
        pickFirstCategory()
    }

    fun search(text: String) { query.value = text }

    // ---- Dedicated channel search --------------------------------------------------------------
    // Kept separate from the guide's `rows` on purpose: `rows` loads the entire 12-hour EPG
    // window, which is far too heavy to run on every keystroke (that was the ~30s search lag).
    // This path is channel-only — no programme window — debounced, and capped by the DAO's LIMIT.
    private val searchInput = MutableStateFlow("")

    fun setSearchQuery(text: String) { searchInput.value = text }

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val searchResults: StateFlow<List<Row>> =
        combine(
            searchInput.map { it.trim() }.debounce(200).distinctUntilChanged(),
            settings.playlistMode,
            settings.offCategories,
        ) { q, mode, off -> Triple(q, mode, off) }
            .flatMapLatest { (q, mode, off) ->
                if (q.length < 2) flowOf(emptyList())
                else graph.catalogRepository.searchChannels(q)
                    // No EPG here — group channels into rows with no now/next. Finding and
                    // playing the channel is the job; guide detail would cost the slow query.
                    .map { channels ->
                        buildRows(
                            channels.withoutOffCategories(off),
                            emptyMap(),
                            System.currentTimeMillis(),
                            mergeChannels = (mode == AppSettings.PlaylistMode.MERGED),
                            rawNames = (mode == AppSettings.PlaylistMode.ORIGINAL),
                        )
                    }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun tick() { nowTick.value = System.currentTimeMillis() }

    // ---- Channel manager (search, then hide/show or favourite) ---------------------------------
    private val managerInput = MutableStateFlow("")

    fun setManagerQuery(text: String) { managerInput.value = text }

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val managerResults: StateFlow<List<Row>> =
        combine(
            managerInput.map { it.trim() }.debounce(200).distinctUntilChanged(),
            settings.playlistMode,
        ) { q, mode -> q to mode }
            .flatMapLatest { (q, mode) ->
                if (q.length < 2) flowOf(emptyList())
                else graph.catalogRepository.searchChannelsIncludingHidden(q)
                    .map { channels ->
                        buildRows(
                            channels,
                            emptyMap(),
                            System.currentTimeMillis(),
                            mergeChannels = (mode == AppSettings.PlaylistMode.MERGED),
                            rawNames = (mode == AppSettings.PlaylistMode.ORIGINAL),
                        )
                    }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ---- Channel manager: browse by category ---------------------------------------------------
    // Deliberately independent of the guide's `selectedCategory`/`rows`: browsing here never moves
    // what Live TV is showing. Two differences from the guide feed — it can be scoped to a single
    // provider (cardiodoc's "keep sources separate"), and it includes HIDDEN channels so they can
    // be brought back. Always scoped to one category, never the whole catalogue, so the right pane
    // stays a size a remote can scroll (no flat 20k-row list).

    /** Provider filter for the manager. null = every source ("All sources"). */
    val managerSelectedSource = MutableStateFlow<Long?>(null)

    /** The [CategoryGroup.key] whose channels fill the manager's right pane; null = none picked. */
    val managerSelectedCategory = MutableStateFlow<String?>(null)

    /** Providers, so the manager can offer a source filter (shown only when there's more than one). */
    val sources: StateFlow<List<Source>> =
        graph.sourceRepository.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * The manager's category rail: like [categoryGroups] but scoped to [managerSelectedSource], and
     * NOT filtered by the adult/hidden-category setting — the manager shows every category so a
     * hidden one's channels can still be reached and un-hidden.
     */
    val managerCategoryGroups: StateFlow<List<CategoryGroup>> =
        combine(
            graph.catalogRepository.observeCategories(StreamKind.LIVE),
            managerSelectedSource,
            settings.playlistMode,
            settings.liveCategoryOrder,
        ) { raw, sourceId, mode, order ->
            val scoped = if (sourceId == null) raw else raw.filter { it.sourceId == sourceId }
            sortLiveCategories(groupCategories(scoped, mode), order)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Channels in the selected manager category (and source), grouped into [Row]s exactly like the
     * guide — but including hidden channels. Empty until a category is picked. Reuses [buildRows]
     * with no EPG window (the manager needs logo/name/state, not now/next).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val managerRows: StateFlow<List<Row>> =
        combine(managerSelectedSource, managerSelectedCategory, managerCategoryGroups, settings.playlistMode) { source, key, groups, mode ->
            val ids = key?.let { k -> groups.firstOrNull { it.key == k }?.ids }
            Triple(source, ids, mode)
        }
            .distinctUntilChanged()
            .flatMapLatest { (source, ids, mode) ->
                if (ids.isNullOrEmpty()) flowOf(emptyList())
                else graph.catalogRepository.observeChannelsInIncludingHidden(source, ids)
                    .map { channels ->
                        buildRows(
                            channels,
                            emptyMap(),
                            System.currentTimeMillis(),
                            mergeChannels = (mode == AppSettings.PlaylistMode.MERGED),
                            rawNames = (mode == AppSettings.PlaylistMode.ORIGINAL),
                        )
                    }
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Switch the manager's provider filter; the category resets since categories differ per source. */
    fun selectManagerSource(sourceId: Long?) {
        managerSelectedSource.value = sourceId
        managerSelectedCategory.value = null
    }

    fun selectManagerCategory(key: String?) { managerSelectedCategory.value = key }

    /** Hide or show a whole logical channel — every quality variant follows. */
    fun setRowHidden(row: Row, hidden: Boolean) {
        viewModelScope.launch {
            row.variants.forEach { graph.catalogRepository.setChannelHidden(it.id, hidden) }
        }
    }

    fun toggleFavourite(row: Row) {
        viewModelScope.launch {
            // Favouriting the row favourites the logical channel: every variant follows,
            // so the choice survives switching quality.
            val target = !row.primary.favourite
            row.variants.forEach { graph.catalogRepository.setChannelFavourite(it.id, target) }
        }
    }

    fun hide(row: Row) {
        viewModelScope.launch {
            row.variants.forEach { graph.catalogRepository.setChannelHidden(it.id, true) }
        }
    }

    private companion object {
        const val GUIDE_LOOKAHEAD_MILLIS = 24 * 60 * 60 * 1000L  // a full day fits the grid
        const val DAY_MILLIS = 24 * 60 * 60 * 1000L
        const val GUIDE_MAX_DAYS = 6  // browse up to a week out, matching typical XMLTV depth
        const val HALF_HOUR_MILLIS = 30 * 60 * 1000L
    }
}

/** Backs the Guide settings screen: feed list, toggles, custom URLs, match report. */
class EpgViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = ServiceLocator.get(app)

    data class UiState(
        val feeds: List<EpgFeed> = emptyList(),
        val syncing: Boolean = false,
        val statusLine: String? = null,
        /** Built-in feed the app thinks fits this region, offered but never auto-enabled. */
        val suggestion: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch { graph.epgRepository.ensureFeeds() }
        viewModelScope.launch {
            graph.epgRepository.observeFeeds().collect { feeds ->
                _ui.value = _ui.value.copy(feeds = feeds)
            }
        }
        viewModelScope.launch {
            graph.settings.epgSuggestion.collect { name ->
                _ui.value = _ui.value.copy(suggestion = name)
            }
        }
    }

    /**
     * Accepts the offered guide. This is the only place a built-in feed gets enabled from the
     * suggestion, and it is a tap the user made — the download that follows is their choice.
     */
    fun acceptSuggestion() {
        val name = _ui.value.suggestion ?: return
        viewModelScope.launch {
            graph.settings.setEpgSuggestion(null)
            _ui.value.feeds.firstOrNull { it.name == name }?.let { feed ->
                graph.epgRepository.setFeedEnabled(feed.id, true)
                refresh()
            }
        }
    }

    fun dismissSuggestion() {
        viewModelScope.launch { graph.settings.setEpgSuggestion(null) }
    }

    fun setEnabled(feed: EpgFeed, enabled: Boolean) {
        viewModelScope.launch {
            graph.epgRepository.setFeedEnabled(feed.id, enabled)
            if (enabled) refresh() // turning a guide on should visibly do something
        }
    }

    fun addCustom(name: String, url: String) {
        viewModelScope.launch {
            graph.epgRepository.addCustomFeed(name, url)
            refresh()
        }
    }

    fun remove(feed: EpgFeed) {
        viewModelScope.launch { graph.epgRepository.removeFeed(feed) }
    }

    fun refresh() {
        if (_ui.value.syncing) return
        viewModelScope.launch {
            _ui.value = _ui.value.copy(syncing = true, statusLine = "Downloading guides…")
            val summary = graph.epgRepository.syncAll(System.currentTimeMillis(), force = true)
            _ui.value = _ui.value.copy(
                syncing = false,
                statusLine = "Guide matched ${summary.channelsMatched} of " +
                    "${summary.channelsTotal} channels" +
                    if (summary.feedsFailed > 0) " · ${summary.feedsFailed} feed(s) failed" else "",
            )
        }
    }
}

/**
 * Local viewing profiles. No accounts — just names on this device — with the active one stored in
 * [app.opentv.core.AppSettings] so the whole app agrees on whose watch history is in play.
 */
class ProfilesViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = ServiceLocator.get(app)
    private val settings = graph.settings

    val profiles: StateFlow<List<Profile>> =
        graph.profiles.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeProfileId: StateFlow<Long> = settings.activeProfileId

    init {
        // Fresh installs create the table empty (no migration runs), so seed the default profile.
        viewModelScope.launch {
            if (graph.profiles.all().isEmpty()) {
                graph.profiles.insert(Profile(name = "Me", createdAtMillis = 0))
            }
        }
    }

    fun addProfile(name: String) {
        viewModelScope.launch {
            val id = graph.profiles.insert(
                Profile(name = name.trim().ifBlank { "New profile" }, createdAtMillis = 0),
            )
            settings.setActiveProfile(id)
        }
    }

    fun rename(id: Long, name: String) {
        viewModelScope.launch { graph.profiles.rename(id, name.trim().ifBlank { "Profile" }) }
    }

    fun select(id: Long) { settings.setActiveProfile(id) }

    fun remove(id: Long) {
        // The base profile stays — there is always at least one to be.
        if (id == 1L) return
        viewModelScope.launch {
            graph.profiles.deletePositions(id)
            graph.profiles.delete(id)
            if (settings.activeProfileId.value == id) settings.setActiveProfile(1L)
        }
    }
}

/**
 * Local, device-to-device watch-history sync — no servers of ours.
 *
 * One device shares (a short-lived LAN server behind a six-digit code); the other receives by
 * typing that device's address and code. Only resume positions travel, keyed by stream URL and
 * profile name so they land on the right film and the right person on the other device. Merge is
 * newest-wins per item, so syncing both ways leaves the two devices agreeing.
 */
class SyncViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = ServiceLocator.get(app)
    private val server = SyncServer(viewModelScope)
    private val client = SyncClient(graph.httpClient)

    val serverState: StateFlow<SyncServer.State> = server.state

    sealed interface ReceiveState {
        data object Idle : ReceiveState
        data object Connecting : ReceiveState
        data class Done(val merged: Int) : ReceiveState
        data class Failed(val message: String) : ReceiveState
    }

    private val _receiveState = MutableStateFlow<ReceiveState>(ReceiveState.Idle)
    val receiveState: StateFlow<ReceiveState> = _receiveState.asStateFlow()

    fun startSharing() {
        viewModelScope.launch { server.start(buildBundleJson()) }
    }

    fun stopSharing() = server.stop()

    fun receive(address: String, code: String) {
        viewModelScope.launch {
            _receiveState.value = ReceiveState.Connecting
            client.pull(address, code)
                .onSuccess { _receiveState.value = ReceiveState.Done(merge(it)) }
                .onFailure { _receiveState.value = ReceiveState.Failed(it.message ?: "Sync failed.") }
        }
    }

    fun resetReceive() { _receiveState.value = ReceiveState.Idle }

    private suspend fun buildBundleJson(): String {
        val names = graph.profiles.all().associate { it.id to it.name }
        val items = graph.playbackPositions.all().mapNotNull { pos ->
            val profileName = names[pos.profileId] ?: return@mapNotNull null
            val parts = pos.mediaKey.split(":", limit = 2)
            if (parts.size != 2) return@mapNotNull null
            val id = parts[1].toLongOrNull() ?: return@mapNotNull null
            val streamUrl = when (parts[0]) {
                "movie" -> graph.catalogRepository.movie(id)?.streamUrl
                "ep" -> graph.catalogRepository.episode(id)?.streamUrl
                else -> null
            } ?: return@mapNotNull null
            SyncPosition(profileName, streamUrl, parts[0], pos.positionMillis, pos.durationMillis, pos.updatedAtMillis)
        }
        return Json.encodeToString(SyncBundle.serializer(), SyncBundle(positions = items))
    }

    private suspend fun merge(bundle: SyncBundle): Int {
        var merged = 0
        for (item in bundle.positions) {
            val profileId = profileIdFor(item.profile) ?: continue
            val localId = when (item.kind) {
                "movie" -> graph.catalogRepository.movieByStreamUrl(item.streamUrl)?.id
                "ep" -> graph.catalogRepository.episodeByStreamUrl(item.streamUrl)?.id
                else -> null
            } ?: continue
            val mediaKey = "${item.kind}:$localId"
            val existing = graph.playbackPositions.get(profileId, mediaKey)
            if (existing == null || item.updatedAtMillis > existing.updatedAtMillis) {
                graph.playbackPositions.upsert(
                    PlaybackPosition(
                        profileId = profileId,
                        mediaKey = mediaKey,
                        positionMillis = item.positionMillis,
                        durationMillis = item.durationMillis,
                        updatedAtMillis = item.updatedAtMillis,
                    ),
                )
                merged++
            }
        }
        return merged
    }

    private suspend fun profileIdFor(name: String): Long? {
        graph.profiles.byName(name)?.let { return it.id }
        return runCatching { graph.profiles.insert(Profile(name = name, createdAtMillis = 0)) }.getOrNull()
    }

    override fun onCleared() {
        server.stop()
    }
}

/**
 * Owns the "manage channels from your phone or laptop" web server for the manage screen.
 *
 * Same ownership shape as [SyncViewModel]: the server is bound to [viewModelScope] (so its idle
 * watchdog is torn down with the screen) and stopped in [onCleared]. The screen also starts it on
 * open and stops it on leave, mirroring the phone-pairing lifecycle — so no socket is ever left
 * listening on the user's network once they navigate away.
 */
class WebManagerViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = ServiceLocator.get(app)
    private val server = ManagerServer(viewModelScope, graph.catalogRepository, graph.settings, graph.sourceRepository)

    val state: StateFlow<ManagerServer.State> = server.state

    fun start() = server.start()

    fun stop() = server.stop()

    override fun onCleared() {
        server.stop()
    }
}

/**
 * Drives the category management settings screen.
 * Supports viewing, reordering and hiding categories for TV channels, Shows and VOD (Movies).
 */
class CategoriesViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = ServiceLocator.get(app)
    val settings = graph.settings

    val selectedKind = MutableStateFlow(StreamKind.LIVE)
    val selectedSource = MutableStateFlow<Long?>(null)

    val sources: StateFlow<List<Source>> =
        graph.sourceRepository.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    data class CategoryItem(
        val key: String,
        val label: String,
        val isHidden: Boolean,
    )

    private data class Params(
        val kind: StreamKind,
        val sourceId: Long?,
        val hiddenLive: Set<String>,
        val orderLive: List<String>,
        val hiddenMovie: Set<String>,
        val orderMovie: List<String>,
        val hiddenSeries: Set<String>,
        val orderSeries: List<String>,
    )

    private data class CategoryPreferences(
        val hidden: Set<String>,
        val order: List<String>,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val categories: StateFlow<List<CategoryItem>> =
        combine(
            combine(selectedKind, selectedSource) { kind, sourceId -> kind to sourceId },
            combine(settings.userHiddenLiveCategories, settings.liveCategoryOrder, ::CategoryPreferences),
            combine(settings.userHiddenMovieCategories, settings.movieCategoryOrder, ::CategoryPreferences),
            combine(settings.userHiddenSeriesCategories, settings.seriesCategoryOrder, ::CategoryPreferences),
        ) { selection, live, movies, series ->
            Params(
                kind = selection.first,
                sourceId = selection.second,
                hiddenLive = live.hidden,
                orderLive = live.order,
                hiddenMovie = movies.hidden,
                orderMovie = movies.order,
                hiddenSeries = series.hidden,
                orderSeries = series.order,
            )
        }.flatMapLatest { p ->
            graph.catalogRepository.observeCategories(p.kind).map { raw ->
                val scoped = if (p.sourceId == null) raw else raw.filter { it.sourceId == p.sourceId }
                when (p.kind) {
                    StreamKind.LIVE -> {
                        val sorted = sortLiveCategories(foldLiveCategories(scoped), p.orderLive)
                        sorted.map { g ->
                            CategoryItem(
                                key = g.key,
                                label = g.label,
                                isHidden = g.key in p.hiddenLive,
                            )
                        }
                    }
                    StreamKind.MOVIE -> {
                        val sorted = sortVodCategories(scoped, p.orderMovie)
                        sorted.map { cat ->
                            val key = "${cat.sourceId}:${cat.id}"
                            CategoryItem(
                                key = key,
                                label = categoryLabel(cat, p.sourceId),
                                isHidden = isVodCategoryHidden(cat, p.hiddenMovie),
                            )
                        }
                    }
                    StreamKind.SERIES -> {
                        val sorted = sortVodCategories(scoped, p.orderSeries)
                        sorted.map { cat ->
                            val key = "${cat.sourceId}:${cat.id}"
                            CategoryItem(
                                key = key,
                                label = categoryLabel(cat, p.sourceId),
                                isHidden = isVodCategoryHidden(cat, p.hiddenSeries),
                            )
                        }
                    }
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun categoryLabel(category: Category, sourceId: Long?): String {
        if (sourceId != null || sources.value.size < 2) return category.name
        val sourceName = sources.value.firstOrNull { it.id == category.sourceId }?.name ?: return category.name
        return "$sourceName · ${category.name}"
    }

    fun selectKind(kind: StreamKind) {
        selectedKind.value = kind
    }

    fun selectSource(sourceId: Long?) {
        selectedSource.value = sourceId
    }

    fun toggleHidden(key: String) {
        settings.toggleCategoryHidden(selectedKind.value, key)
    }

    fun moveCategory(key: String, delta: Int) {
        val currentKeys = categories.value.map { it.key }
        val savedOrder = when (selectedKind.value) {
            StreamKind.LIVE -> settings.liveCategoryOrder.value
            StreamKind.MOVIE -> settings.movieCategoryOrder.value
            StreamKind.SERIES -> settings.seriesCategoryOrder.value
        }
        val mergedOrder = reorderVisibleCategories(currentKeys, savedOrder, key, delta) ?: return
        when (selectedKind.value) {
            StreamKind.LIVE -> settings.setLiveCategoryOrder(mergedOrder)
            StreamKind.MOVIE -> settings.setMovieCategoryOrder(mergedOrder)
            StreamKind.SERIES -> settings.setSeriesCategoryOrder(mergedOrder)
        }
    }

    fun resetOrder() {
        settings.resetCategoryOrder(selectedKind.value)
    }

    fun showAll() {
        if (selectedSource.value == null) {
            settings.showAllCategories(selectedKind.value)
        } else {
            val visibleKeys = categories.value.map { it.key }.toSet()
            settings.showCategories(selectedKind.value, visibleKeys)
        }
    }

    fun hideAll() {
        val visibleKeys = categories.value.map { it.key }.toSet()
        if (selectedSource.value == null) {
            settings.hideAllCategories(selectedKind.value, visibleKeys)
        } else {
            settings.hideCategories(selectedKind.value, visibleKeys)
        }
    }
}
