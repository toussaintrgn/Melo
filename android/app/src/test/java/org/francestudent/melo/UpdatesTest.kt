package org.francestudent.melo

import org.francestudent.melo.data.AppRelease
import org.francestudent.melo.data.DecodingException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class UpdatesTest {
    private fun release(tag: String, apk: String = "Melo.apk", isDraft: Boolean = false) = """
    {"tag_name":"$tag","draft":$isDraft,"prerelease":true,"assets":[{"name":"$apk","size":12,
        "digest":"sha256:abc","browser_download_url":"https://github.com/toussaintrgn/Melo/$tag/$apk"}]}"""

    private val releases = listOf(
        release("v9.0.0", "Melo.ipa"),
        release("android-v0.9.0"),
        release("android-v0.10.0"),
        release("android-v0.11.0", "notes.txt"),
        release("android-v0.12.0", isDraft = true),
        release("android-vnext"),
    ).joinToString(",", "[", "]")

    @Test fun newestAndroidReleaseIsChosen() {
        val found = AppRelease.newest(releases, "0.2.0")!!
        assertEquals("0.10.0", found.version)
        assertEquals("abc", found.sha256)
    }

    @Test fun nothingToInstallWhenUpToDate() {
        assertNull(AppRelease.newest(releases, "0.10.0"))
        assertNull(AppRelease.newest(releases, "1.0.0"))
        assertNull(AppRelease.newest("[]", "0.1.0"))
    }

    @Test fun otherServersAreRefused() =
        assertNull(AppRelease.newest(releases.replace("https://github.com/", "https://example.com/"), "0.2.0"))

    @Test fun brokenAnswerIsAnError() {
        assertThrows(DecodingException::class.java) { AppRelease.newest("{", "0.1.0") }
    }
}
