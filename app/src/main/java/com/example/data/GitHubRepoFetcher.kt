package com.example.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GitHubRepoFetcher(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    private val repoUrlRegex = Regex(
        pattern = """(?:https?://)?(?:www\.)?github\.com/([A-Za-z0-9_.\-]+)/([A-Za-z0-9_.\-]+?)(?:\.git)?(?:/.*)?$""",
        option = RegexOption.IGNORE_CASE,
    )
    private val shorthandRegex = Regex("""^([A-Za-z0-9_.\-]+)/([A-Za-z0-9_.\-]+)$""")

    fun parseOwnerRepo(rawInput: String): Pair<String, String>? {
        val trimmed = rawInput.trim()
        val urlMatch = repoUrlRegex.find(trimmed)
        if (urlMatch != null) {
            return urlMatch.groupValues[1] to urlMatch.groupValues[2]
        }
        val shortMatch = shorthandRegex.find(trimmed)
        if (shortMatch != null) {
            return shortMatch.groupValues[1] to shortMatch.groupValues[2]
        }
        return null
    }

    suspend fun fetchRepo(rawUrl: String): Result<GitHubRepoSummary> = withContext(Dispatchers.IO) {
        val pair = parseOwnerRepo(rawUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid GitHub URL like https://github.com/owner/repo")
            )
        val (owner, repo) = pair
        try {
            val metaRequest = Request.Builder()
                .url("https://api.github.com/repos/$owner/$repo")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "TubeAgent-Android")
                .build()

            val metaJson = client.newCall(metaRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("GitHub API returned HTTP ${response.code} for $owner/$repo")
                    )
                }
                JSONObject(response.body?.string().orEmpty())
            }

            val fullName = metaJson.optString("full_name", "$owner/$repo")
            val description = metaJson.optString("description", "")
            val stars = metaJson.optInt("stargazers_count", 0)
            val language = metaJson.optString("language", "")
            val htmlUrl = metaJson.optString("html_url", "https://github.com/$owner/$repo")
            val topicsArr = metaJson.optJSONArray("topics")
            val topics = buildList {
                if (topicsArr != null) {
                    for (i in 0 until topicsArr.length()) {
                        val t = topicsArr.optString(i)
                        if (t.isNotBlank()) add(t)
                    }
                }
            }

            val readmeExcerpt = fetchReadmeExcerpt(owner, repo)
            Result.success(
                GitHubRepoSummary(
                    fullName = fullName,
                    description = description,
                    stars = stars,
                    language = language,
                    topics = topics.take(8),
                    readmeExcerpt = readmeExcerpt,
                    url = htmlUrl,
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetchReadmeExcerpt(owner: String, repo: String): String {
        return try {
            val readmeReq = Request.Builder()
                .url("https://api.github.com/repos/$owner/$repo/readme")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "TubeAgent-Android")
                .build()
            client.newCall(readmeReq).execute().use { response ->
                if (!response.isSuccessful) return ""
                val json = JSONObject(response.body?.string().orEmpty())
                val encoded = json.optString("content", "").replace("\n", "").trim()
                if (encoded.isBlank()) return ""
                val decoded = String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8)
                decoded
                    .replace(Regex("```[\\s\\S]*?```"), " ")
                    .replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), " ")
                    .replace(Regex("<[^>]+>"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(1400)
            }
        } catch (_: Exception) {
            ""
        }
    }
}
