package com.aktvhome.launcher.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class ThemeId(val label: String) { KINGDOM("Kingdom"), TIDE("Tide") }

enum class DayMode(val label: String) { AUTO("Auto (6 AM / 6 PM)"), DAY("Always day"), NIGHT("Always night") }

enum class AppsLayout(val label: String) {
    CATEGORIES("Categories"), CLASSIC("Classic"), SMART_LIBRARY("Smart Library"), SIDEBAR("Sidebar"),
}

enum class AppsSort(val label: String) {
    RECENT("Recently used"), MOST_USED("Most used"), AZ("A–Z"), ZA("Z–A"),
}

enum class Motion(val label: String) { FULL("Full"), REDUCED("Reduced"), OFF("Off") }

/** App card size. [width] is Kingdom's 16:9 card width in dp; [scale] sizes Tide's dock icons. */
/** [columns]: how many Kingdom app cards fit on one line before wrapping to the next. */
enum class CardSize(val label: String, val width: Int, val scale: Float, val columns: Int) {
    SMALL("Small", 136, 0.8f, 6),
    MEDIUM("Medium", 156, 0.9f, 5),
    LARGE("Large", 176, 1f, 4),
}

/** What sits behind a theme's layout: its own animated scene, or a rotating photo. */
enum class Background(val label: String) { SCENE("Scene"), PHOTO("Photo") }

/** Source shared by Kingdom and Tide whenever either theme uses a photo background. */
enum class WallpaperMode(val label: String) {
    ROTATING("Rotating photos"),
    MY_PHOTO("My photo"),
}

enum class WallpaperFit(val label: String) { FILL("Fill"), FIT("Fit") }

enum class WallSource(val label: String, val note: String) {
    BING("Bing", "Bing's photo of the day and the past week"),
    EARTH("Earth View", "1,500 satellite photos from Google"),
    WIKI("Wikimedia", "Picture of the Day, landscape ones only"),
    UNSPLASH("Unsplash", "Your topics, needs your free key"),
}

enum class WallInterval(val label: String, val millis: Long) {
    HOUR("Every hour", 3_600_000L),
    SIX("Every 6 hours", 6 * 3_600_000L),
    TWELVE("Every 12 hours", 12 * 3_600_000L),
    DAY("Daily", 24 * 3_600_000L),
}

/** Seconds each NBA matchup remains visible, after the featured game's longer hold. */
enum class NbaRotationInterval(val label: String, val millis: Long) {
    EIGHT("8 seconds", 8_000L),
    TEN("10 seconds", 10_000L),
    FIFTEEN("15 seconds", 15_000L),
    TWENTY("20 seconds", 20_000L),
}

/** Watch Now sections, id to label, in their default order. */
val WATCH_SECTIONS = listOf("nba" to "NBA", "live" to "Live channels", "continue" to "Continue watching")

/** Unsplash topics: label shown, search sent. */
val WALL_TOPICS = listOf(
    "Nature" to "nature landscape",
    "Animals" to "wild animals",
    "Places" to "travel landmark",
    "Cities" to "city skyline",
    "Architecture" to "architecture",
    "Sports" to "sports",
    "Space" to "space galaxy",
    "Ocean" to "ocean",
    "Mountains" to "mountains",
    "Forests" to "forest",
)

data class Settings(
    val theme: ThemeId = ThemeId.KINGDOM,
    val dayMode: DayMode = DayMode.AUTO,
    val motion: Motion = Motion.FULL,
    val clock24: Boolean = false,
    /** Name used in the greeting. Empty means "Good evening" with no name. */
    val name: String = "",
    val showGreeting: Boolean = true,
    /** Shared Kingdom/Tide headline: dynamic context or the fixed default. */
    val headlineChanging: Boolean = true,
    /** Visibility of the full Watch Now Home strip (not its data, alerts or drawer). */
    val showWatchNowCards: Boolean = true,
    val cardSize: CardSize = CardSize.MEDIUM,
    val appsLayout: AppsLayout = AppsLayout.CATEGORIES,
    val appsSort: AppsSort = AppsSort.RECENT,
    /** App to use for YouTube search handoffs, with fallback if it is unavailable. */
    val youtubeSearchPreference: YouTubeSearchPreference = YouTubeSearchPreference.AUTO,
    /** The Private DNS the user picked (what "Keep enforced" restores). */
    val dnsChoice: DnsChoice = DnsChoice.AUTO,
    /** The last filtering provider picked; what the Quick settings switch turns on. */
    val dnsProvider: DnsChoice = DnsChoice.ADGUARD,
    val dnsCustom: String = "",
    val dnsEnforce: Boolean = false,
    val bgKingdom: Background = Background.SCENE,
    val bgTide: Background = Background.SCENE,
    val wallSources: Set<WallSource> = setOf(WallSource.BING, WallSource.EARTH),
    /** Labels from [WALL_TOPICS]. */
    val wallTopics: Set<String> = setOf("Nature", "Animals", "Places"),
    val wallInterval: WallInterval = WallInterval.SIX,
    val wallCredit: Boolean = true,
    /** Preserve the current photo and suspend all wallpaper rotation until unpinned. */
    val wallpaperPinned: Boolean = false,
    val wallpaperMode: WallpaperMode = WallpaperMode.ROTATING,
    val wallpaperFit: WallpaperFit = WallpaperFit.FILL,
    /** Changes on every successful import, even when all other preferences stay unchanged. */
    val customWallpaperRevision: Long = 0L,
    val unsplashKey: String = "",
    /** Watch Now sections. NBA is a personal module and starts off for everyone. */
    /** Global league switch: off preserves all previously selected options. */
    val nbaLeagueEnabled: Boolean = false,
    /** Only controls the NBA card on Home, not background alerts. */
    val watchNba: Boolean = false,
    val rotateNba: Boolean = true,
    val nbaRotationInterval: NbaRotationInterval = NbaRotationInterval.TEN,
    val watchContinue: Boolean = true,
    /** Show Android media sessions in place of the Home Continue card when available. */
    val showNowPlaying: Boolean = true,
    /** Scroll titles too long to fit the Now Playing card. Disabled uses a static ellipsis. */
    val scrollNowPlayingTitles: Boolean = true,
    /** 0 = no pause; otherwise 3-10 seconds between marquee repeats. */
    val nowPlayingTitlePauseSeconds: Int = 3,
    val watchLive: Boolean = true,
    /** ESPN team abbreviation of the favorite team ("" = none), e.g. "GS". */
    val favoriteTeam: String = "",
    /** Local station for each broadcast network, e.g. "ABC" to "WFAA 8", as the live TV app names it. */
    val localStations: Map<String, String> = emptyMap(),
    /** Order of the Watch Now cards and drawer sections: ids from [WATCH_SECTIONS]. */
    val watchOrder: List<String> = WATCH_SECTIONS.map { it.first },
    /** NBA alerts for your teams' games, and for other games (the two switches in NBA alerts). */
    val alertsMine: Boolean = true,
    val alertsOthers: Boolean = true,
    /**
     * Teams whose games get the "Your team" alerts (ESPN abbreviations). Starts as just
     * [favoriteTeam]; [favoriteTeam] stays the main team on Home either way.
     */
    val followedTeams: Set<String> = emptySet(),
    val alertsFavorite: Set<AlertEvent> = AlertEvent.entries.toSet(),
    val alertsOther: Set<AlertEvent> = OTHER_EVENTS,
    /** Banners leave out scores and results. */
    val hideScores: Boolean = false,
    /** Minutes between two other-team alerts. */
    val alertCooldown: Int = 10,
    /** Seconds a banner stays up without a key press. */
    val bannerSeconds: Int = 5,
    /** The morning "Last night" toast on Haven's Home. */
    val lastNightRecap: Boolean = true,
    /** The game details tab last chosen in the NBA panel (Summary, Box score, …), by name. */
    val nbaTab: String = "SUMMARY",
    /**
     * Single games with "Set alert" on: ESPN event id to tip-off (epoch ms). They get the "Your
     * team" alerts, and drop off a day after the game.
     */
    val alertGames: Map<String, Long> = emptyMap(),
) {
    /** Shared visibility rule used by Home, the drawer and score refresh. */
    fun nbaCardEnabled(): Boolean = nbaLeagueEnabled && watchNba

    fun alertPrefs() = AlertPrefs(
        on = nbaLeagueEnabled && (alertsMine || alertsOthers),
        followed = followedTeams,
        alertGames = alertGames.keys,
        favoriteEvents = if (alertsMine) alertsFavorite else emptySet(),
        otherEvents = if (alertsOthers) alertsOther else emptySet(),
        cooldownMs = alertCooldown * 60_000L,
    )

    fun backgroundFor(theme: ThemeId) = when (theme) {
        ThemeId.KINGDOM -> bgKingdom
        ThemeId.TIDE -> bgTide
    }
}

class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var settings by mutableStateOf(load())
        private set

    /** Re-reads everything from storage (after a restore or reset). */
    fun reload() {
        settings = load()
    }

    fun update(change: (Settings) -> Settings) {
        val next = change(settings)
        settings = next
        prefs.edit()
            .putString("theme", next.theme.name)
            .putString("dayMode", next.dayMode.name)
            .putString("motion", next.motion.name)
            .putBoolean("clock24", next.clock24)
            .putString("name", next.name)
            .putBoolean("showGreeting", next.showGreeting)
            .putBoolean("headlineChanging", next.headlineChanging)
            .putBoolean("showWatchNowCards", next.showWatchNowCards)
            .putString("cardSize", next.cardSize.name)
            .putString("appsLayout", next.appsLayout.name)
            .putString("appsSort", next.appsSort.name)
            .putString("youtubeSearchPreference", next.youtubeSearchPreference.name)
            .putString("dnsChoice", next.dnsChoice.name)
            .putString("dnsProvider", next.dnsProvider.name)
            .putString("dnsCustom", next.dnsCustom)
            .putBoolean("dnsEnforce", next.dnsEnforce)
            .putString("bgKingdom", next.bgKingdom.name)
            .putString("bgTide", next.bgTide.name)
            .putString("wallSources", next.wallSources.joinToString(",") { it.name })
            .putString("wallTopics", next.wallTopics.joinToString(","))
            .putString("wallInterval", next.wallInterval.name)
            .putBoolean("wallCredit", next.wallCredit)
            .putBoolean("wallpaperPinned", next.wallpaperPinned)
            .putString("wallpaperMode", next.wallpaperMode.name)
            .putString("wallpaperFit", next.wallpaperFit.name)
            .putLong("customWallpaperRevision", next.customWallpaperRevision)
            .putString("unsplashKey", next.unsplashKey)
            .putBoolean("nbaLeagueEnabled", next.nbaLeagueEnabled)
            .putBoolean("watchNba", next.watchNba)
            .putBoolean("rotateNba", next.rotateNba)
            .putString("nbaRotationInterval", next.nbaRotationInterval.name)
            .putBoolean("watchContinue", next.watchContinue)
            .putBoolean("showNowPlaying", next.showNowPlaying)
            .putBoolean("scrollNowPlayingTitles", next.scrollNowPlayingTitles)
            .putInt("nowPlayingTitlePauseSeconds", next.nowPlayingTitlePauseSeconds)
            .putBoolean("watchLive", next.watchLive)
            .putString("favoriteTeam", next.favoriteTeam)
            .putString("localStations", next.localStations.entries.joinToString("\n") { "${it.key}=${it.value}" })
            .putString("watchOrder", next.watchOrder.joinToString(","))
            .putBoolean("alertsMine", next.alertsMine)
            .putBoolean("alertsOthers", next.alertsOthers)
            .putString("followedTeams", next.followedTeams.joinToString(","))
            .putString("alertsFavorite", next.alertsFavorite.joinToString(",") { it.name })
            .putString("alertsOther", next.alertsOther.joinToString(",") { it.name })
            .putBoolean("hideScores", next.hideScores)
            .putInt("alertCooldown", next.alertCooldown)
            .putInt("bannerSeconds", next.bannerSeconds)
            .putBoolean("lastNightRecap", next.lastNightRecap)
            .putString("nbaTab", next.nbaTab)
            .putString("alertGames", next.alertGames.entries.joinToString("\n") { "${it.key}=${it.value}" })
            .apply()
    }

    companion object {
        /** DNS settings straight from storage, for code that runs without the UI (boot). */
        fun readDns(context: Context): DnsPrefs {
            val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            return DnsPrefs(
                choice = p.getString("dnsChoice", null)?.let { n -> DnsChoice.entries.firstOrNull { it.name == n } } ?: DnsChoice.AUTO,
                custom = p.getString("dnsCustom", null) ?: "",
                enforce = p.getBoolean("dnsEnforce", false),
            )
        }
    }

    private fun load() = Settings(
        theme = enumOr(prefs.getString("theme", null), ThemeId.KINGDOM),
        dayMode = enumOr(prefs.getString("dayMode", null), DayMode.AUTO),
        motion = enumOr(prefs.getString("motion", null), Motion.FULL),
        clock24 = prefs.getBoolean("clock24", false),
        name = prefs.getString("name", null) ?: "",
        showGreeting = prefs.getBoolean("showGreeting", true),
        headlineChanging = prefs.getBoolean("headlineChanging", true),
        showWatchNowCards = prefs.getBoolean("showWatchNowCards", true),
        cardSize = enumOr(prefs.getString("cardSize", null), CardSize.MEDIUM),
        appsLayout = enumOr(prefs.getString("appsLayout", null), AppsLayout.CATEGORIES),
        appsSort = enumOr(prefs.getString("appsSort", null), AppsSort.RECENT),
        youtubeSearchPreference = enumOr(prefs.getString("youtubeSearchPreference", null), YouTubeSearchPreference.AUTO),
        dnsChoice = enumOr(prefs.getString("dnsChoice", null), DnsChoice.AUTO),
        dnsProvider = enumOr(prefs.getString("dnsProvider", null), DnsChoice.ADGUARD),
        dnsCustom = prefs.getString("dnsCustom", null) ?: "",
        dnsEnforce = prefs.getBoolean("dnsEnforce", false),
        bgKingdom = enumOr(prefs.getString("bgKingdom", null), Background.SCENE),
        bgTide = enumOr(prefs.getString("bgTide", null), Background.SCENE),
        wallSources = prefs.getString("wallSources", null)
            ?.split(",")?.mapNotNull { n -> WallSource.entries.firstOrNull { it.name == n } }?.toSet()
            ?: setOf(WallSource.BING, WallSource.EARTH),
        wallTopics = prefs.getString("wallTopics", null)?.split(",")?.filter { it.isNotBlank() }?.toSet()
            ?: setOf("Nature", "Animals", "Places"),
        wallInterval = enumOr(prefs.getString("wallInterval", null), WallInterval.SIX),
        wallCredit = prefs.getBoolean("wallCredit", true),
        wallpaperPinned = prefs.getBoolean("wallpaperPinned", false),
        wallpaperMode = enumOr(prefs.getString("wallpaperMode", null), WallpaperMode.ROTATING),
        wallpaperFit = enumOr(prefs.getString("wallpaperFit", null), WallpaperFit.FILL),
        customWallpaperRevision = prefs.getLong("customWallpaperRevision", 0L),
        unsplashKey = prefs.getString("unsplashKey", null) ?: "",
        // Upgraded installations keep their previous NBA card/alert behavior.
        // Fresh installs have no legacy NBA keys, so the optional league starts disabled.
        nbaLeagueEnabled = prefs.getBoolean("nbaLeagueEnabled",
            (prefs.contains("watchNba") && prefs.getBoolean("watchNba", false)) ||
            (prefs.contains("alertsMine") && prefs.getBoolean("alertsMine", true)) ||
            (prefs.contains("alertsOthers") && prefs.getBoolean("alertsOthers", true)),
        ),
        watchNba = prefs.getBoolean("watchNba", false),
        rotateNba = prefs.getBoolean("rotateNba", true),
        nbaRotationInterval = enumOr(prefs.getString("nbaRotationInterval", null), NbaRotationInterval.TEN),
        watchContinue = prefs.getBoolean("watchContinue", true),
        showNowPlaying = prefs.getBoolean("showNowPlaying", true),
        scrollNowPlayingTitles = prefs.getBoolean("scrollNowPlayingTitles", true),
        nowPlayingTitlePauseSeconds = prefs.getInt("nowPlayingTitlePauseSeconds", 3)
            .takeIf { it == 0 || it in 3..10 } ?: 3,
        watchLive = prefs.getBoolean("watchLive", true),
        favoriteTeam = prefs.getString("favoriteTeam", null) ?: "",
        localStations = (prefs.getString("localStations", null) ?: "").lines().mapNotNull { line ->
            line.split('=', limit = 2).takeIf { it.size == 2 && it[1].isNotBlank() }?.let { it[0] to it[1] }
        }.toMap(),
        // Keep any saved order, and add sections that didn't exist when it was saved.
        watchOrder = (prefs.getString("watchOrder", null)?.split(",").orEmpty().filter { id -> WATCH_SECTIONS.any { it.first == id } } +
            WATCH_SECTIONS.map { it.first }).distinct(),
        alertsMine = prefs.getBoolean("alertsMine", true),
        alertsOthers = prefs.getBoolean("alertsOthers", true),
        followedTeams = prefs.getString("followedTeams", null)?.split(",")?.filter { it.isNotBlank() }?.toSet()
            ?: setOfNotNull(prefs.getString("favoriteTeam", null)?.ifBlank { null }),
        alertsFavorite = events(prefs.getString("alertsFavorite", null)) ?: AlertEvent.entries.toSet(),
        alertsOther = events(prefs.getString("alertsOther", null)) ?: OTHER_EVENTS,
        hideScores = prefs.getBoolean("hideScores", false),
        alertCooldown = prefs.getInt("alertCooldown", 10),
        bannerSeconds = prefs.getInt("bannerSeconds", 5),
        lastNightRecap = prefs.getBoolean("lastNightRecap", true),
        nbaTab = prefs.getString("nbaTab", null) ?: "SUMMARY",
        // A game's alert ends a day after it (30 h after tip-off covers any late finish).
        alertGames = (prefs.getString("alertGames", null) ?: "").lines().mapNotNull { line ->
            line.split('=', limit = 2).takeIf { it.size == 2 }?.let { (id, at) -> at.toLongOrNull()?.let { id to it } }
        }.filter { System.currentTimeMillis() - it.second < 30 * 3_600_000L }.toMap(),
    )

    private fun events(saved: String?): Set<AlertEvent>? =
        saved?.split(",")?.mapNotNull { n -> AlertEvent.entries.firstOrNull { it.name == n } }?.toSet()

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: fallback
}
