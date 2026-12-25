package com.myhuanxing.app.manager.ui.about

import androidx.compose.runtime.Immutable
import androidx.annotation.DrawableRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import com.myhuanxing.app.R
import com.myhuanxing.app.manager.ui.about.AboutViewModel.Companion.CACHE_TTL_MILLIS
import com.myhuanxing.app.manager.ui.about.AboutViewModel.Companion.DEVELOPER
import com.myhuanxing.app.manager.ui.about.AboutViewModel.Companion.cache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * A single GitHub contributor, mapped from the GitHub API response and ready for display.
 *
 * @property name The contributor's GitHub login (username).
 * @property githubUrl The full URL to the contributor's GitHub profile.
 * @property avatarUrl The URL of the contributor's GitHub avatar image.
 * @property contributions The total number of commits the contributor has made to the repository.
 */
@Immutable
data class Contributor(
    val name: String,
    val githubUrl: String,
    val avatarUrl: String,
    val contributions: Int,
    @DrawableRes val avatarRes: Int? = null
)

/**
 * Represents the loading lifecycle of the contributors list.
 *
 * - [Loading] — the initial state while a network request is in flight.
 * - [Success] — the request completed; [Success.developer] is the repo owner (may be `null` if not
 *   found in the response) and [Success.contributors] is everyone else, sorted by contribution count.
 * - [Error] — the request failed; [Error.message] carries the underlying exception message, if any.
 */
@Immutable
sealed interface ContributorsUiState {
    data object Loading : ContributorsUiState
    data class Success(
        val developer: Contributor?,
        val contributors: List<Contributor>
    ) : ContributorsUiState
    data class Error(val message: String? = null) : ContributorsUiState
}

/**
 * An upstream project My幻行 is derived from, together with its GitHub contributors.
 *
 * @property name Display name of the upstream repository.
 * @property repoUrl Link to the repository, opened when the header is tapped.
 * @property contributors Contributors returned by the GitHub API (may be empty when offline).
 */
@Immutable
data class UpstreamCredit(
    val name: String,
    val repoUrl: String,
    val contributors: List<Contributor>,
)

/**
 * ViewModel for the About screen.
 *
 * Fetches this repository's contributors (split into developer + others) and the contributors of
 * the two MIT upstream projects, exposing each as a separate state so the UI can show them in
 * distinct groups.
 *
 * A process-level [cache] is used so that navigating away from and back to the About screen reuses
 * a recent fetch (within [CACHE_TTL_MILLIS]) instead of hitting the API on every ViewModel
 * creation.
 */
class AboutViewModel : ViewModel() {

    private val gson = Gson()

    private val _contributorsState = MutableStateFlow<ContributorsUiState>(ContributorsUiState.Loading)

    /** The current state of the contributors fetch, observed by the About screen. */
    val contributorsState: StateFlow<ContributorsUiState> = _contributorsState.asStateFlow()

    private val _upstreamCredits = MutableStateFlow<List<UpstreamCredit>>(emptyList())

    /** Contributors of the upstream projects, one entry per repository, shown in the About screen. */
    val upstreamCredits: StateFlow<List<UpstreamCredit>> = _upstreamCredits.asStateFlow()

    /**
     * A pre-built [Contributor] for the developer that is displayed immediately while the live
     * data is loading, or as a permanent fallback when the API request fails and the developer's
     * entry cannot be extracted from the response.
     *
     * The original creator keeps the GitHub login and avatar; the real-name entry below is
     * display-only and never replaces the creator row.
     */
    val developerFallback = Contributor(
        name = DEVELOPER,
        githubUrl = "https://github.com/$DEVELOPER",
        avatarUrl = "https://github.com/$DEVELOPER.png",
        contributions = 0,
    )

    /**
     * Display-only entry for the real-name creator shown under the original creator row.
     * Bundles the creator's headshot ([R.drawable.creator_avatar]); it is not clickable and
     * does not affect contributor data loaded from the GitHub API.
     */
    val creatorDisplay = Contributor(
        name = CREATOR_DISPLAY_NAME,
        githubUrl = "https://github.com/$DEVELOPER",
        avatarUrl = "https://github.com/$DEVELOPER.png",
        contributions = 0,
        avatarRes = R.drawable.creator_avatar
    )

    init {
        loadContributors()
        loadUpstreamCredits()
    }

    /**
     * Fetches the contributors of the two upstream projects so they can be credited in separate
     * groups. Failures are non-fatal: an upstream that cannot be reached still shows its name and
     * repository link with an empty contributor list.
     */
    private fun loadUpstreamCredits() {
        viewModelScope.launch {
            val credits = UPSTREAM_REPOS.map { (name, repoUrl) ->
                val api = "https://api.github.com/repos/$repoUrl/contributors?per_page=100"
                val contributors = runCatching { fetchContributors(api) }
                    .getOrDefault(emptyList())
                UpstreamCredit(name = name, repoUrl = "https://github.com/$repoUrl", contributors = contributors)
            }
            _upstreamCredits.value = credits
        }
    }

    /**
     * Loads the contributor list, optionally bypassing the in-memory cache.
     *
     * If [forceRefresh] is `false` and a fresh cached result exists (within [CACHE_TTL_MILLIS]),
     * the cache is used and no network request is made. Otherwise the state is reset to
     * [ContributorsUiState.Loading] and [fetchContributors] is called on [Dispatchers.IO].
     *
     * A [CancellationException] from a cancelled coroutine is always re-thrown so that structured
     * concurrency is not silently broken.
     *
     * @param forceRefresh When `true`, skips the cache and always performs a network request.
     */
    fun loadContributors(forceRefresh: Boolean = false) {
        val cached = cachedContributors()
        if (!forceRefresh && cached != null) {
            _contributorsState.value = splitContributors(cached)
            return
        }

        _contributorsState.value = ContributorsUiState.Loading
        viewModelScope.launch {
            _contributorsState.value = runCatching { fetchContributors(CONTRIBUTORS_URL) }
                .fold(
                    onSuccess = {
                        cache = CachedResult(it, System.currentTimeMillis())
                        splitContributors(it)
                    },
                    onFailure = {
                        if (it is CancellationException) throw it
                        // Still show the owner as a contributor when offline, so the list is
                        // never empty; the Retry button remains available for live data.
                        ContributorsUiState.Success(
                            developer = developerFallback,
                            contributors = listOf(developerFallback)
                        )
                    }
                )
        }
    }

    /**
     * Separates [all] contributors into the repo owner and everyone else.
     *
     * The developer is identified by a case-insensitive match against [DEVELOPER]. The remaining
     * contributors preserve the sort order from [fetchContributors] (descending by contribution
     * count).
     *
     * @param all The full, sorted list of contributors returned by the GitHub API.
     * @return A [ContributorsUiState.Success] with the split result.
     */
    private fun splitContributors(all: List<Contributor>): ContributorsUiState.Success {
        val developerInApi = all.firstOrNull { it.name.equals(DEVELOPER, ignoreCase = true) }
        // Always present the owner as the developer, preferring the live API entry. The API
        // login is kept as-is — the real-name row in the UI is a separate display-only entry.
        val developer = developerInApi ?: developerFallback
        // The owner counts as a contributor too (this repo's commits are attributed to the
        // owner, so the API contributor list is often empty). Others come from the API.
        val others = all.filterNot { it.name.equals(DEVELOPER, ignoreCase = true) }
        val contributors = listOf(developer) + others
        return ContributorsUiState.Success(developer = developer, contributors = contributors)
    }

    /**
     * Returns the cached contributor list if one exists and is still within [CACHE_TTL_MILLIS],
     * or `null` otherwise.
     */
    private fun cachedContributors(): List<Contributor>? {
        val snapshot = cache ?: return null
        val isFresh = System.currentTimeMillis() - snapshot.timestampMillis < CACHE_TTL_MILLIS
        return if (isFresh) snapshot.contributors else null
    }

    /**
     * Performs the GitHub API request and maps the JSON response to a list of [Contributor]s.
     *
     * Bots and entries with a blank login are excluded. Results are sorted by descending
     * contribution count. The connection is always disconnected in a `finally` block.
     *
     * Must be called from a coroutine; switches to [Dispatchers.IO] internally.
     *
     * @param apiUrl The GitHub contributors API endpoint to fetch from.
     * @throws IllegalStateException if the GitHub API returns a non-2xx HTTP status code.
     */
    private suspend fun fetchContributors(apiUrl: String): List<Contributor> = withContext(Dispatchers.IO) {
        val connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MILLIS
            readTimeout = TIMEOUT_MILLIS
            // GitHub rejects requests without a User-Agent header.
            setRequestProperty("User-Agent", "MyHuanXing-App")
            setRequestProperty("Accept", "application/vnd.github+json")
        }

        try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("GitHub API responded with HTTP $responseCode")
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val type = object : TypeToken<List<GithubContributor>>() {}.type
            gson.fromJson<List<GithubContributor>>(body, type)
                .orEmpty()
                .filter { it.type != "Bot" && !it.login.isNullOrBlank() }
                .sortedByDescending { it.contributions }
                .map {
                    Contributor(
                        name = it.login.orEmpty(),
                        githubUrl = it.htmlUrl ?: "https://github.com/${it.login}",
                        avatarUrl = it.avatarUrl ?: "https://github.com/${it.login}.png",
                        contributions = it.contributions
                    )
                }
        } finally {
            connection.disconnect()
        }
    }

    /** Raw contributor object as returned by the GitHub contributors API. */
    private data class GithubContributor(
        @SerializedName("login") val login: String?,
        @SerializedName("avatar_url") val avatarUrl: String?,
        @SerializedName("html_url") val htmlUrl: String?,
        @SerializedName("type") val type: String?,
        @SerializedName("contributions") val contributions: Int = 0
    )

    /** An in-memory snapshot of a successful API response together with the time it was fetched. */
    private data class CachedResult(
        val contributors: List<Contributor>,
        val timestampMillis: Long
    )

    private companion object {
        // Credits this project's owner; upstream MIT attribution lives in the description.
        const val CONTRIBUTORS_URL =
            "https://api.github.com/repos/yizhidahaozi/MyHuanXing/contributors?per_page=100"
        const val DEVELOPER = "yizhidahaozi"

        /** Real-name label shown as a display-only entry under the original creator row. */
        const val CREATOR_DISPLAY_NAME = "刘梓涵"

        /** Display name to GitHub "owner/repo" mapping for the MIT upstream projects. */
        val UPSTREAM_REPOS = listOf(
            "XposedFakeLocation" to "noobexon1/XposedFakeLocation",
            "HideMockLocation" to "auag0/HideMockLocation",
        )
        const val TIMEOUT_MILLIS = 10_000
        const val CACHE_TTL_MILLIS = 5 * 60 * 1000L

        // Process-level cache so re-opening the About screen (which recreates the
        // ViewModel) reuses a recent result instead of hitting the API again.
        @Volatile
        var cache: CachedResult? = null
    }
}
