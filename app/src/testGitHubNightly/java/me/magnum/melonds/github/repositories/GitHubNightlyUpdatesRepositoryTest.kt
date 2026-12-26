package me.magnum.melonds.github.repositories

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import me.magnum.melonds.github.APK_CONTENT_TYPE
import me.magnum.melonds.github.GitHubApi
import me.magnum.melonds.github.PREF_KEY_GITHUB_CHECK_FOR_UPDATES
import me.magnum.melonds.github.dtos.AssetDto
import me.magnum.melonds.github.dtos.ReleaseDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class GitHubNightlyUpdatesRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("nightly-channel", Context.MODE_PRIVATE)
    private val pkg = "me.magnum.melonds.nightly"
    private val ud = "832a0223e29802245c0e9f8ca24c8358e7d21cfe0dbea347845fda751f950d86"
    private val official = "0493bb8749289f0304cc868489dd68b930c19ccc4dce2da876bfe6b9bdbabebc"
    private val file = "app-gitHub-nightly-release.apk"
    private val base = "https://github.com/Umberto-DEV/melonDS-android/releases/download/"
    private val version = "2.2.1-UD GH (NIGHTLY)"

    private fun release(tag: String, url: String = "$base$tag/$file") = ReleaseDto(
        tag, "Nightly", "Notes", "2026-12-26T00:00:00Z",
        listOf(AssetDto(1, url, file, 100, APK_CONTENT_TYPE))
    )

    private inner class Api(val latest: ReleaseDto) : GitHubApi {
        val calls = mutableListOf<String>()
        override suspend fun getLatestRelease(): ReleaseDto = error("Wrong channel")
        override suspend fun getLatestNightlyRelease(): ReleaseDto {
            calls.add("official")
            return latest
        }
        override suspend fun getLatestUdRelease(): ReleaseDto {
            calls.add("UD")
            return latest
        }
    }

    private fun check(api: Api, packageName: String = pkg, signer: String = ud, installed: String = version) =
        runBlocking {
            val channel = NightlyChannel.select(packageName, signer, installed)
            GitHubNightlyUpdatesRepository(api, prefs, channel).checkNewUpdate().getOrThrow()
        }

    @Test
    fun newerUdReleaseUsesItsOwnApkEvenWithAnOldOfficialTimestamp() {
        prefs.edit().putLong("github_updates_nightly_last_release_date", Long.MAX_VALUE).commit()
        val api = Api(release("ud-nightly-2.2.10"))
        val update = requireNotNull(check(api))
        assertEquals(listOf("UD"), api.calls)
        assertEquals("2.2.10", update.newVersion.toString())
        assertEquals("${base}ud-nightly-2.2.10/$file", update.downloadUri.toString())
    }

    @Test
    fun officialSignerKeepsTheOriginalFeed() {
        val api = Api(release("nightly-release"))
        assertNull(check(api, signer = official, installed = "2.0.1 (909647b) GH (NIGHTLY)"))
        assertEquals(listOf("official"), api.calls)
    }

    @Test
    fun neverOfferAnOlderReleaseOrAnUnrelatedAsset() {
        for (tag in listOf("ud-nightly-2.2", "ud-nightly-2.2.1", "nightly-release", "ud-nightly-2.3-beta")) {
            prefs.edit().clear().commit()
            assertNull(check(Api(release(tag))))
        }
        prefs.edit().clear().commit()
        assertNull(check(Api(release("ud-nightly-2.3", "https://example.com/$file"))))
    }

    @Test
    fun otherBuildsAndDisabledChecksDoNotContactGitHub() {
        val api = Api(release("ud-nightly-2.3"))
        assertNull(check(api, packageName = "$pkg.dev"))
        assertNull(check(api, packageName = "$pkg.perf"))
        assertNull(check(api, signer = "unknown"))
        assertNull(check(api, installed = "unrecognized"))
        prefs.edit().putBoolean(PREF_KEY_GITHUB_CHECK_FOR_UPDATES, false).commit()
        assertNull(check(api))
        assertEquals(emptyList<String>(), api.calls)
    }
}
