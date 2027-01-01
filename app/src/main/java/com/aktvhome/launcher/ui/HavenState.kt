package com.aktvhome.launcher.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.app.SearchManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aktvhome.launcher.data.AppCollection
import com.aktvhome.launcher.data.AppEntry
import com.aktvhome.launcher.data.AppRepository
import com.aktvhome.launcher.data.AppUsage
import com.aktvhome.launcher.data.AppsSort
import com.aktvhome.launcher.data.AppLibrary
import com.aktvhome.launcher.data.Defaults
import com.aktvhome.launcher.data.DnsChoice
import com.aktvhome.launcher.data.PrivateDns
import com.aktvhome.launcher.data.InputRepository
import com.aktvhome.launcher.data.LayoutStore
import com.aktvhome.launcher.data.SettingsStore
import com.aktvhome.launcher.data.TvInput
import com.aktvhome.launcher.data.Backup
import com.aktvhome.launcher.data.Wallpapers
import com.aktvhome.launcher.data.WatchNow
import com.aktvhome.launcher.data.NbaCompanionStore
import com.aktvhome.launcher.data.NowPlayingRepository
import com.aktvhome.launcher.data.PlayingMedia
import com.aktvhome.launcher.data.YouTubeSearchProvider
import com.aktvhome.launcher.data.chooseYouTubeSearchProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalTime

/** What floats over the home screen. The home itself always stays drawn behind. */
/** WATCH is the full Watch Now drawer; NBA, LIVE and CONTINUE are the single-card panels. */
enum class Overlay { NONE, QUICK, SEARCH, PERSONALIZE, WATCH, NBA, LIVE, CONTINUE, SETUP }

/** The All settings page requested by search. Names intentionally mirror Personalize's pages. */
enum class SettingsDestination {
    STYLE, WALLPAPER, DISPLAY, COLLECTIONS, HIDDEN, SEARCH, NBA_ALERTS, NBA_LEAGUE, WATCH_NOW,
    HOME_BUTTON, DNS, TV_CONTROLS, CLEANUP, ACCESSIBILITY, THIS_TV, BACKUP, ABOUT,
}

data class SettingsRequest(
    val destination: SettingsDestination,
    val settingId: String? = null,
)

/** A collection as shown on screen: only installed, non-hidden apps, in the user's order. */
data class ShownCollection(val collection: AppCollection, val apps: List<AppEntry>) {
    val isInputs get() = collection.isInputs
}

/** App-wide UI state shared by every theme. */
class HavenState(private val context: Context, private val scope: CoroutineScope) {

    private val appRepo = AppRepository(context)
    val nowPlaying = NowPlayingRepository(context)
    private val inputRepo = InputRepository(context)
    val layoutStore = LayoutStore(context)
    val settingsStore = SettingsStore(context)
    // Created before anything saves, so it can tell a fresh start from an existing setup.
    val backup = Backup(context) {
        settingsStore.reload()
        layoutStore.reload()
        cleanup.reload()
        wallpapers.reload()
        refresh()
    }
    val wallpapers = Wallpapers(context, scope, settingsStore)
    /** Power off / restart through the TV's own control API. */
    val sony = com.aktvhome.launcher.data.SonyControl(context)
    /** What this TV lets Haven do; the UI shows, offers to set up or hides each feature from it. */
    val device = com.aktvhome.launcher.data.DeviceCapabilities(context, sony)
    val setup = com.aktvhome.launcher.data.SetupRunner(context, device, scope)
    /** Every installed package, sorted for Cleanup; scanned when the Cleanup tab opens. */
    val packages = com.aktvhome.launcher.data.PackageScan(context)
    /** Cleanup's Disable and Restore, and the record of what it switched off. */
    val cleanup = com.aktvhome.launcher.data.CleanupRunner(context, packages, scope)
    val nbaCompanion = NbaCompanionStore(context)
    val watchNow = WatchNow(
        context, scope, settingsStore,
        liveApps = { layoutStore.layout.collections.firstOrNull { it.id == "livetv" }?.apps?.toSet().orEmpty() },
        labelOf = { pkg -> apps[pkg]?.label ?: pkg.substringAfterLast('.') },
    )

    var apps by mutableStateOf<Map<String, AppEntry>>(emptyMap())
        private set
    var inputs by mutableStateOf<List<TvInput>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set

    var overlay by mutableStateOf(Overlay.NONE)
    var settingsDestination by mutableStateOf<SettingsRequest?>(null)

    fun openSettings(destination: SettingsDestination, settingId: String? = null) {
        settingsDestination = SettingsRequest(destination, settingId)
        overlay = Overlay.PERSONALIZE
    }
    /** A game for the NBA panel to open on (its ESPN id and day), set by [openGame]; the panel clears it. */
    var nbaGame by mutableStateOf<Pair<String, java.time.LocalDate>?>(null)

    /** A game the NBA panel shows on Summary whatever tab was last chosen (the Last night recap's). */
    var nbaSummaryFor by mutableStateOf<String?>(null)

    /**
     * Opens the NBA panel on [game]'s day with it selected (from the Home card, the drawer, Live TV,
     * the schedule, the Last night recap). [onSummary] shows its Summary without changing the saved tab.
     */
    fun openGame(game: com.aktvhome.launcher.data.Game, onSummary: Boolean = false) {
        if (settingsStore.settings.nbaLeagueEnabled) {
            nbaCompanion.opened(game, settingsStore.settings.favoriteTeam)
        }
        nbaSummaryFor = if (onSummary) game.espnId else null
        nbaGame = game.espnId to game.start.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        overlay = Overlay.NBA
    }

    /** A team whose schedule the NBA panel should open on (its Schedules tab), set by [openSchedule]. */
    var nbaSchedule by mutableStateOf<String?>(null)

    /** Opens the NBA panel's Schedules tab on [abbr] (the "Full schedule" links). */
    fun openSchedule(abbr: String) {
        nbaSchedule = abbr
        overlay = Overlay.NBA
    }
    /** Bumped each time the home screen comes back into view; themes key their welcome on it. */
    var arrivals by mutableStateOf(0)
    /** True while a toast on Home (the Last night recap, an accessibility reminder) holds focus, so the themes don't move it to their rows. */
    var popupShowing by mutableStateOf(false)
    /** Bumped when Home is pressed while Haven is showing; themes move focus back to the first row. */
    var homePresses by mutableStateOf(0)
    /** True when Android opened Haven as the home screen (Back then has nowhere to go). */
    var isHome by mutableStateOf(false)
    /** Wallpaper view: Back on Home hides the layout and the photo's tint; any key brings them back. */
    var wallpaperView by mutableStateOf(false)
    /** Collection id to the package last opened from it; Down from that collection lands there. */
    private val lastOpened = mutableMapOf<String, String>()

    /** Where Down from [sc] should land: the app last opened from it, else the first. */
    fun entryIndex(sc: ShownCollection): Int =
        lastOpened[sc.collection.id]?.let { pkg -> sc.apps.indexOfFirst { it.pkg == pkg } }?.takeIf { it >= 0 } ?: 0
    var selectedCollection by mutableStateOf<String?>(null)
    var focusedApp by mutableStateOf<AppEntry?>(null)
    var menuFor by mutableStateOf<AppEntry?>(null)
    /** Package currently being moved with left/right, if any. */
    var moving by mutableStateOf<String?>(null)
    var now by mutableStateOf(LocalTime.now())

    private var uninstallCandidates: List<String>? = null
    var uninstallFocusPending by mutableStateOf(false)
        private set
    var uninstallFocusPkg by mutableStateOf<String?>(null)
        private set
    var uninstallLauncher: ((Intent) -> Unit)? = null

    fun consumeUninstallFocus() { uninstallFocusPending = false; uninstallFocusPkg = null }

    fun canUninstall(app: AppEntry): Boolean = runCatching {
        val info = context.packageManager.getApplicationInfo(app.pkg, 0)
        val restrictions = context.getSystemService(android.os.UserManager::class.java)
        app.pkg != context.packageName &&
            info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0 &&
            info.flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP == 0 &&
            restrictions?.hasUserRestriction(android.os.UserManager.DISALLOW_UNINSTALL_APPS) != true &&
            restrictions?.hasUserRestriction(android.os.UserManager.DISALLOW_APPS_CONTROL) != true
    }.getOrDefault(false)

    fun requestUninstall(app: AppEntry) {
        if (!canUninstall(app)) return
        val visible = if (settingsStore.settings.appsLayout == com.aktvhome.launcher.data.AppsLayout.CATEGORIES)
            currentCollection(shownCollections())?.apps.orEmpty() else libraryApps()
        val index = visible.indexOfFirst { it.pkg == app.pkg }
        uninstallCandidates = listOf(app.pkg) + visible.withIndex()
            .sortedBy { kotlin.math.abs(it.index - index) }.map { it.value.pkg }.filter { it != app.pkg }
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}"))
            .putExtra(Intent.EXTRA_RETURN_RESULT, true)
        runCatching { requireNotNull(uninstallLauncher).invoke(intent) }.onFailure {
            toast("Can't uninstall ${app.label}")
            finishUninstall()
        }
    }

    fun finishUninstall() {
        val candidates = uninstallCandidates ?: return
        uninstallCandidates = null
        refresh(candidates)
    }

    fun refresh(focusCandidates: List<String>? = null) {
        scope.launch {
            val list = appRepo.loadApps()
            apps = list.associateBy { it.pkg }
            layoutStore.reconcile(list.map { it.pkg })
            inputs = inputRepo.loadInputs()
            loaded = true
            if (focusCandidates != null) {
                uninstallFocusPkg = focusCandidates.firstOrNull { it in apps }
                focusedApp = uninstallFocusPkg?.let { apps[it] }
                uninstallFocusPending = true
            }
        }
    }

    fun shownCollections(): List<ShownCollection> {
        val layout = layoutStore.layout
        return layout.collections
            .filter { !it.hidden }
            .map { c -> ShownCollection(c, c.apps.filter { it !in layout.hidden }.mapNotNull { apps[it] }) }
            // An empty Other is noise; empty collections the user made stay so they can fill them.
            .filter { it.apps.isNotEmpty() || it.collection.id != Defaults.OTHER_ID }
            .filter { !it.isInputs || inputs.isNotEmpty() }
    }

    /**
     * Picks a Private DNS and applies it to the TV. Returns false (and says why) when Haven
     * doesn't have the one-time ADB permission yet.
     */
    fun selectDns(choice: DnsChoice, custom: String = settingsStore.settings.dnsCustom): Boolean {
        settingsStore.update {
            it.copy(
                dnsChoice = choice,
                dnsCustom = custom,
                dnsProvider = if (choice.host != null || choice == DnsChoice.CUSTOM) choice else it.dnsProvider,
            )
        }
        val ok = PrivateDns.apply(context, choice, custom)
        if (!ok) toast("Private DNS needs the one-time setup: About & data › This TV › Set up")
        return ok
    }

    /** Quick settings switch: on = the last filtering provider (AdGuard by default), off = Auto. */
    fun toggleDns() {
        val s = settingsStore.settings
        if (PrivateDns.current(context).first == "hostname") selectDns(DnsChoice.AUTO) else selectDns(s.dnsProvider)
    }

    fun dnsStatus() = PrivateDns.status(context)
    fun dnsMode() = PrivateDns.current(context)
    fun canSetDns() = PrivateDns.canWrite(context)

    fun dayness(): Float = com.aktvhome.launcher.ui.theme.dayness(settingsStore.settings.dayMode, now)

    /** "Good evening, Sam" (or just "Good evening" with no name), or null when the greeting is off. */
    fun greetingLine(): String? {
        val s = settingsStore.settings
        if (!s.showGreeting) return null
        val base = com.aktvhome.launcher.ui.theme.greeting(now)
        return if (s.name.isBlank()) base else "$base, ${s.name.trim()}"
    }

    fun currentCollection(shown: List<ShownCollection>): ShownCollection? =
        shown.firstOrNull { it.collection.id == selectedCollection } ?: shown.firstOrNull()

    fun libraryApps(sort: AppsSort = settingsStore.settings.appsSort): List<AppEntry> =
        AppLibrary.sorted(apps.values.filter { it.pkg !in layoutStore.layout.hidden }, sort,
            AppUsage.snapshot(context))

    fun recentlyUsedApps(limit: Int = 6): List<AppEntry> {
        val usage = AppUsage.snapshot(context)
        return AppLibrary.sorted(apps.values.filter {
            it.pkg !in layoutStore.layout.hidden && (usage[it.pkg]?.lastUsed ?: 0L) > 0L
        }, AppsSort.RECENT, usage).take(limit)
    }

    fun hiddenApps(): List<AppEntry> =
        layoutStore.layout.hidden.mapNotNull { apps[it] }.sortedBy { it.label.lowercase() }

    fun launch(app: AppEntry) {
        layoutStore.collectionOf(app.pkg)?.let { lastOpened[it.id] = app.pkg }
        val intent = appRepo.launchIntent(app.pkg)
        if (intent == null) toast("Can't open ${app.label}") else runCatching { context.startActivity(intent) }
            .onFailure { toast("Can't open ${app.label}") }
    }

    fun openAppSettings(app: AppEntry) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { toast("Can't open settings for ${app.label}") }
    }

    fun openPlayingMedia(media: PlayingMedia) {
        if (!nowPlaying.open(media)) toast("Can\'t return to ${apps[media.pkg]?.label ?: media.pkg}")
    }

    fun switchTo(input: TvInput) {
        runCatching { context.startActivity(inputRepo.switchIntent(input)) }
            .onFailure { toast("Can't switch to ${input.label}") }
    }

    fun availableYouTubeSearchProviders(): Set<YouTubeSearchProvider> =
        YouTubeSearchProvider.entries.filterTo(mutableSetOf()) { provider ->
            provider.packageName in apps && appRepo.isEnabled(provider.packageName)
        }

    fun selectedYouTubeSearchProvider(): YouTubeSearchProvider? =
        chooseYouTubeSearchProvider(
            settingsStore.settings.youtubeSearchPreference,
            availableYouTubeSearchProviders(),
        )

    /** Hand off to the selected enabled app; never redirect a query into a disabled package. */
    fun searchYouTube(query: String, requested: YouTubeSearchProvider) {
        val available = availableYouTubeSearchProviders()
        val provider = requested.takeIf { it in available }
            ?: chooseYouTubeSearchProvider(settingsStore.settings.youtubeSearchPreference, available)
        if (provider == null) {
            toast("Enable SmartTube or YouTube to search")
            return
        }
        val term = query.trim()
        if (term.isBlank()) return
        val uri = Uri.Builder()
            .scheme("https")
            .authority("www.youtube.com")
            .appendPath("results")
            .appendQueryParameter("search_query", term)
            .build()
        // SmartTube already supports the results URL. The official YouTube TV app may accept
        // search intents on some versions and links on others; fall back to opening the app.
        val intents = if (provider == YouTubeSearchProvider.SMARTTUBE) {
            listOf(Intent(Intent.ACTION_VIEW, uri))
        } else {
            listOf(
                Intent("com.google.android.gms.actions.SEARCH_ACTION").putExtra("query", term),
                Intent(Intent.ACTION_SEARCH).putExtra(SearchManager.QUERY, term),
                Intent(Intent.ACTION_VIEW, uri),
            )
        }
        for (intent in intents) {
            intent.setPackage(provider.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
        val fallback = appRepo.launchIntent(provider.packageName)
        if (fallback == null || runCatching { context.startActivity(fallback) }.isFailure) {
            toast("Can't open ${provider.label}")
        }
    }

    private fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
}
