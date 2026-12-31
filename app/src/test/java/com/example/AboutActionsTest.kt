package com.example

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.util.AboutActions
import com.example.util.AboutConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AboutActionsTest {

    @Test
    fun developerIdentityConstantsMatchRequestedValues() {
        assertEquals("Docify", AboutConfig.APP_NAME)
        assertEquals("Smart Document Scanner", AboutConfig.APP_TAGLINE)
        assertEquals("Anisur Rahaman", AboutConfig.DEVELOPER_NAME)
        assertEquals("Independent App Developer", AboutConfig.DEVELOPER_ROLE)
        assertEquals("@x_anisur_1.18", AboutConfig.INSTAGRAM_USERNAME)
        assertEquals("https://www.instagram.com/x_anisur_1.18/", AboutConfig.INSTAGRAM_URL)
        assertEquals("© 2026 Anisur Rahaman", AboutConfig.COPYRIGHT_TEXT)
        assertEquals(
            "A small idea, built into something useful. Thank you for being part of my journey.",
            AboutConfig.DEVELOPER_NOTE
        )
        assertEquals("Made with passion by Anisur Rahaman", AboutConfig.FOOTER_TEXT)
    }

    @Test
    fun instagramIntentsTargetExactProfileAndAppPackage() {
        val appIntent = AboutActions.buildInstagramAppIntent()
        assertEquals(Intent.ACTION_VIEW, appIntent.action)
        assertEquals("com.instagram.android", appIntent.`package`)
        assertTrue(appIntent.dataString.orEmpty().contains("x_anisur_1.18"))

        val webIntent = AboutActions.buildInstagramWebIntent()
        assertEquals(Intent.ACTION_VIEW, webIntent.action)
        assertEquals("https://www.instagram.com/x_anisur_1.18/", webIntent.dataString)
        assertNull(webIntent.`package`)
    }

    @Test
    fun appVersionInfoReturnsDynamicNonBlankValues() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val info = AboutActions.getAppVersionInfo(context)
        assertTrue(info.versionName.isNotBlank())
        assertTrue(info.versionCode >= 1L)
        assertTrue(info.displayLabel.contains(info.versionName))
        assertTrue(info.displayLabel.contains(info.versionCode.toString()))
    }

    @Test
    fun shareIntentUsesPlainTextAndOmitsUnconfiguredDownloadUrl() {
        val intentWithoutUrl = AboutActions.buildShareIntent(downloadUrl = "")
        assertEquals(Intent.ACTION_SEND, intentWithoutUrl.action)
        assertEquals("text/plain", intentWithoutUrl.type)
        val bodyWithoutUrl = intentWithoutUrl.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        assertTrue(bodyWithoutUrl.contains("Docify"))
        assertFalse(bodyWithoutUrl.contains("http"))

        val intentWithUrl = AboutActions.buildShareIntent(downloadUrl = "https://example.com/docify")
        val bodyWithUrl = intentWithUrl.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        assertTrue(bodyWithUrl.contains("https://example.com/docify"))
    }

    @Test
    fun playStoreIntentsUseInstalledPackageName() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val pkg = context.packageName

        val marketIntent = AboutActions.buildPlayStoreMarketIntent(pkg)
        assertEquals("market://details?id=$pkg", marketIntent.dataString)

        val webIntent = AboutActions.buildPlayStoreWebIntent(pkg)
        assertEquals("https://play.google.com/store/apps/details?id=$pkg", webIntent.dataString)
    }

    @Test
    fun emailAndPrivacyUrlGracefullyHandleUnconfiguredValues() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertNull(AboutActions.buildEmailFeedbackIntent(email = ""))
        assertFalse(AboutActions.openEmailFeedback(context, email = ""))

        val configuredEmailIntent = AboutActions.buildEmailFeedbackIntent(email = "dev@example.com")
        assertNotNull(configuredEmailIntent)
        assertEquals(Intent.ACTION_SENDTO, configuredEmailIntent?.action)
        assertEquals(
            "Docify App Feedback",
            configuredEmailIntent?.getStringExtra(Intent.EXTRA_SUBJECT)
        )
        assertTrue(configuredEmailIntent?.dataString.orEmpty().startsWith("mailto:dev@example.com"))

        assertFalse(AboutActions.isValidHttpUrl(""))
        assertFalse(AboutActions.isValidHttpUrl("javascript:alert(1)"))
        assertTrue(AboutActions.isValidHttpUrl("https://www.instagram.com/x_anisur_1.18/"))
    }
}
