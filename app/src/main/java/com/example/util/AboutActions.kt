package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.example.BuildConfig

/**
 * Centralized identity copy and configurable external links for Docify's About & Developer screen.
 *
 * Leave optional URL/email fields blank until real published destinations exist so the app
 * never ships placeholder or invented contact details.
 */
object AboutConfig {
    const val APP_NAME = "Docify"
    const val APP_TAGLINE = "Smart Document Scanner"
    const val APP_INTRO =
        "A fast, private, and completely free document scanner and PDF toolkit designed to keep your paperwork sharp, organized, and under your control."

    const val DEVELOPER_NAME = "Anisur Rahaman"
    const val DEVELOPER_ROLE = "Independent App Developer"
    const val CREDIT_HEADING = "Created & Developed by"
    const val INSTAGRAM_HANDLE = "x_anisur_1.18"
    const val INSTAGRAM_USERNAME = "@x_anisur_1.18"
    const val INSTAGRAM_URL = "https://www.instagram.com/x_anisur_1.18/"
    const val INSTAGRAM_APP_URI = "https://www.instagram.com/_u/x_anisur_1.18/"
    const val INSTAGRAM_PACKAGE = "com.instagram.android"
    const val INSTAGRAM_HINT = "Connect with the Developer on Instagram"

    const val COPYRIGHT_TEXT = "© 2026 Anisur Rahaman"
    const val DEVELOPER_CREDIT_MESSAGE =
        "I built Docify with the vision of making document scanning simple, smart, and accessible for everyone. Thank you for using my app and supporting my journey."
    const val DEVELOPER_NOTE =
        "A small idea, built into something useful. Thank you for being part of my journey."
    const val FOOTER_TEXT = "Made with passion by Anisur Rahaman"

    /** Optional developer feedback email. Leave empty until configured. */
    const val DEVELOPER_EMAIL = ""
    const val FEEDBACK_EMAIL_SUBJECT = "Docify App Feedback"

    /** Optional hosted Privacy Policy URL. Leave empty to display the in-app policy dialog. */
    const val PRIVACY_POLICY_URL = ""

    /** Optional published download link appended when sharing Docify. Leave empty if unpublished. */
    const val APP_DOWNLOAD_URL = ""

    const val PLAY_STORE_MARKET_BASE = "market://details?id="
    const val PLAY_STORE_WEB_BASE = "https://play.google.com/store/apps/details?id="
}

data class AppVersionInfo(
    val versionName: String,
    val versionCode: Long
) {
    val displayLabel: String
        get() = "Version $versionName (Build $versionCode)"
}

/**
 * Dynamic metadata helpers and safe Android Intent launchers for the About & Developer screen.
 */
object AboutActions {

    fun getAppVersionInfo(context: Context): AppVersionInfo {
        return try {
            val pm = context.packageManager
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            val versionName = pkgInfo.versionName?.takeIf { it.isNotBlank() }
                ?: BuildConfig.VERSION_NAME
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }
            AppVersionInfo(versionName = versionName, versionCode = versionCode)
        } catch (_: Exception) {
            AppVersionInfo(
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE.toLong()
            )
        }
    }

    fun buildInstagramAppIntent(): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(AboutConfig.INSTAGRAM_APP_URI)).apply {
            setPackage(AboutConfig.INSTAGRAM_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildInstagramWebIntent(): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(AboutConfig.INSTAGRAM_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Opens the developer's Instagram profile in the native Instagram app if available,
     * falling back cleanly to the default web browser.
     */
    fun openInstagramProfile(context: Context): Boolean {
        val launchedApp = tryStartActivity(context, buildInstagramAppIntent())
        if (launchedApp) return true
        return tryStartActivity(context, buildInstagramWebIntent())
    }

    fun buildShareText(downloadUrl: String = AboutConfig.APP_DOWNLOAD_URL): String {
        val base = buildString {
            append("${AboutConfig.APP_NAME} — ${AboutConfig.APP_TAGLINE}\n")
            append("Scan documents, clean up pages, combine two-sided ID cards, run on-device OCR, and export crisp PDFs.")
            if (downloadUrl.isNotBlank()) {
                append("\n\nGet it here: ${downloadUrl.trim()}")
            }
        }
        return base
    }

    fun buildShareIntent(downloadUrl: String = AboutConfig.APP_DOWNLOAD_URL): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${AboutConfig.APP_NAME} — ${AboutConfig.APP_TAGLINE}")
            putExtra(Intent.EXTRA_TEXT, buildShareText(downloadUrl))
        }
    }

    fun shareDocifyApp(context: Context): Boolean {
        return try {
            val chooser = Intent.createChooser(buildShareIntent(), "Share ${AboutConfig.APP_NAME}")
                .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun buildPlayStoreMarketIntent(packageName: String): Intent {
        return Intent(
            Intent.ACTION_VIEW,
            Uri.parse("${AboutConfig.PLAY_STORE_MARKET_BASE}$packageName")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildPlayStoreWebIntent(packageName: String): Intent {
        return Intent(
            Intent.ACTION_VIEW,
            Uri.parse("${AboutConfig.PLAY_STORE_WEB_BASE}$packageName")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Attempts to open the app's Play Store listing using the installed package name,
     * falling back to the Play Store web URL if the Store app isn't available.
     */
    fun openPlayStoreListing(context: Context): Boolean {
        val pkg = context.packageName
        if (pkg.isBlank()) return false
        val openedMarket = tryStartActivity(context, buildPlayStoreMarketIntent(pkg))
        if (openedMarket) return true
        return tryStartActivity(context, buildPlayStoreWebIntent(pkg))
    }

    fun isValidHttpUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        return (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
    }

    fun openExternalUrl(context: Context, url: String): Boolean {
        if (!isValidHttpUrl(url)) return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStartActivity(context, intent)
    }

    fun buildEmailFeedbackIntent(
        email: String = AboutConfig.DEVELOPER_EMAIL,
        subject: String = AboutConfig.FEEDBACK_EMAIL_SUBJECT
    ): Intent? {
        val trimmed = email.trim()
        if (trimmed.isEmpty()) return null
        val mailtoUri = Uri.parse(
            "mailto:${Uri.encode(trimmed, "@.+-_")}?subject=${Uri.encode(subject)}"
        )
        return Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(trimmed))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Launches the user's email app when a developer email is configured.
     * Returns false when unconfigured or if no email handler is available.
     */
    fun openEmailFeedback(
        context: Context,
        email: String = AboutConfig.DEVELOPER_EMAIL
    ): Boolean {
        val intent = buildEmailFeedbackIntent(email = email) ?: return false
        return tryStartActivity(context, intent)
    }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }
}
