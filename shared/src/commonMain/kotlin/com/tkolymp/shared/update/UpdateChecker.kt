package com.tkolymp.shared.update

import com.tkolymp.shared.ServiceLocator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile

/**
 * On a network error, checks the newest release against the installed version and exposes
 * [updateAvailable] so the UI can offer a (dismissible) update dialog that opens [storeUrl].
 * Android compares against GitHub releases (tags look like `v2.2.1`) and links the Play Store;
 * iOS calls [useAppStore] and compares against the App Store listing instead.
 * Checked at most once per session.
 */
object UpdateChecker {
    const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.tkolymp.tkolympapp"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _updateAvailable = MutableStateFlow(false)
    val updateAvailable: StateFlow<Boolean> = _updateAvailable.asStateFlow()

    @Volatile private var currentVersion: String? = null
    @Volatile private var checked = false

    /** Where the update dialog sends the user. */
    @Volatile var storeUrl: String = PLAY_STORE_URL
        private set

    /** True once [useAppStore] was called (iOS), so the dialog names the App Store, not Google Play. */
    @Volatile var usesAppStore: Boolean = false
        private set

    /** Newest released version, or null when there is none to compare (e.g. app not listed). */
    @Volatile private var latestVersion: suspend () -> String? = ::latestGitHubVersion

    private suspend fun latestGitHubVersion(): String? =
        ServiceLocator.changelogService.fetchReleases()
            .filter { !it.isPrerelease }
            .mapNotNull { r -> parseVersion(r.tagName)?.let { r.tagName to it } }
            .maxWithOrNull { a, b -> compareVersions(a.second, b.second) }
            ?.first

    /**
     * Compare against the App Store listing instead of GitHub. [lookup] returns the listing
     * (null when not listed); the dialog then opens that listing's page.
     */
    fun useAppStore(lookup: suspend () -> AppStoreRelease?) {
        usesAppStore = true
        latestVersion = {
            lookup()?.let { release ->
                storeUrl = release.storeUrl
                release.version
            }
        }
    }

    /** Call at startup with the installed version name (e.g. "2.2.1"). */
    fun setCurrentVersion(versionName: String?) {
        currentVersion = versionName
    }

    fun dismiss() {
        _updateAvailable.value = false
    }

    /** Safe to call from anywhere on every network error; does the version lookup once per session. */
    fun onNetworkError() {
        val current = currentVersion ?: return
        if (checked) return
        checked = true
        scope.launch {
            try {
                // Nothing to compare (offline, no releases, not listed): try again on a later error.
                val latest = latestVersion()?.let(::parseVersion) ?: run { checked = false; return@launch }
                val installed = parseVersion(current) ?: return@launch
                if (compareVersions(latest, installed) > 0) _updateAvailable.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                checked = false
            }
        }
    }

    /** "v2.2.1" / "2.2.1" -> [2,2,1]; null when no numeric parts. */
    internal fun parseVersion(raw: String): List<Int>? {
        val parts = raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')
            .split('.').map { it.toIntOrNull() ?: return null }
        return parts.ifEmpty { null }
    }

    internal fun compareVersions(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val c = (a.getOrElse(i) { 0 }).compareTo(b.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }
}
