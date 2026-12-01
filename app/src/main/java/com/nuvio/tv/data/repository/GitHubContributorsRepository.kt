package com.nuvio.tv.data.repository

import com.nuvio.tv.data.remote.api.UniqueContributionsApi
import com.nuvio.tv.data.remote.dto.UniqueContributorDto
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

data class GitHubContributor(
    val id: String,
    val name: String,
    val githubLogin: String?,
    val avatarUrl: String?,
    val profileUrl: String?,
    val totalContributions: Int,
    val tvContributions: Int,
    val mobileContributions: Int,
    val webContributions: Int
)

@Singleton
class GitHubContributorsRepository @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val contributionsApi: UniqueContributionsApi,
    @param:Named("uniqueContributionsBaseUrl") private val contributionsBaseUrl: String
) {

    suspend fun getContributors(): Result<List<GitHubContributor>> = runCatching {
        val porter = porterContributor()
        if (contributionsBaseUrl.isBlank()) {
            // 未配置贡献者 API 时，仅展示移植版维护者信息，避免显示错误状态。
            return@runCatching listOf(porter)
        }

        val response = contributionsApi.getUniqueContributions()
        if (!response.isSuccessful) {
            error(appContext.getString(com.nuvio.tv.R.string.contributors_error_api_http, response.code()))
        }

        val apiContributors = response.body()
            ?.contributors
            .orEmpty()
            .mapIndexedNotNull { index, contributor -> contributor.toContributor(index) }
            .sortedWith(
                compareByDescending<GitHubContributor> { it.totalContributions }
                    .thenByDescending { it.tvContributions }
                    .thenByDescending { it.mobileContributions }
                    .thenByDescending { it.webContributions }
                    .thenBy { it.name.lowercase() }
            )

        listOf(porter) + apiContributors
    }

    private fun porterContributor(): GitHubContributor = GitHubContributor(
        id = "wangqifei.eu.org",
        name = appContext.getString(com.nuvio.tv.R.string.contributors_port_edition_name),
        githubLogin = null,
        avatarUrl = null,
        profileUrl = "https://wangqifei.eu.org",
        totalContributions = 0,
        tvContributions = 0,
        mobileContributions = 0,
        webContributions = 0
    )

    private fun UniqueContributorDto.toContributor(index: Int): GitHubContributor? {
        val normalizedName = name?.trim().orEmpty()
        val normalizedTotal = total ?: 0
        if (normalizedName.isBlank() || normalizedTotal <= 0) return null

        val normalizedProfile = profile?.takeIf { it.isNotBlank() }

        return GitHubContributor(
            id = normalizedProfile ?: "$normalizedName|$index",
            name = normalizedName,
            githubLogin = normalizedProfile?.substringAfterLast('/')?.takeIf { it.isNotBlank() },
            avatarUrl = avatar?.takeIf { it.isNotBlank() },
            profileUrl = normalizedProfile,
            totalContributions = normalizedTotal,
            tvContributions = tv ?: 0,
            mobileContributions = mobile ?: 0,
            webContributions = web ?: 0
        )
    }
}
