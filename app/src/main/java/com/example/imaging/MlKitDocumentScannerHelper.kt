package com.example.imaging

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.util.Log
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult

/**
 * Integrates Google ML Kit Document Scanner (Play Services) for accurate ML-based
 * document boundary detection, automatic capture, perspective correction, and cleanup.
 *
 * Gracefully reports errors so callers can seamlessly fall back to Docify's upgraded
 * CameraX pipeline on devices without Google Play Services or before first-time model download.
 */
object MlKitDocumentScannerHelper {

    fun requestScannerIntent(
        activity: Activity,
        pageLimit: Int,
        galleryImportAllowed: Boolean = true,
        onReady: (IntentSender) -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        try {
            val options = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(galleryImportAllowed)
                .setPageLimit(pageLimit.coerceIn(1, 30))
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()

            val scanner = GmsDocumentScanning.getClient(options)
            scanner.getStartScanIntent(activity)
                .addOnSuccessListener { intentSender ->
                    onReady(intentSender)
                }
                .addOnFailureListener { error ->
                    Log.w("DocifyScanner", "ML Kit Document Scanner unavailable, using CameraX fallback", error)
                    onUnavailable(error.localizedMessage ?: "Smart scanner unavailable")
                }
        } catch (t: Throwable) {
            Log.w("DocifyScanner", "ML Kit Document Scanner init failed, using CameraX fallback", t)
            onUnavailable(t.localizedMessage ?: "Smart scanner unavailable")
        }
    }

    fun extractScannedImageUris(resultData: Intent?): List<Uri> {
        if (resultData == null) return emptyList()
        val result = runCatching {
            GmsDocumentScanningResult.fromActivityResultIntent(resultData)
        }.getOrNull() ?: return emptyList()
        return result.pages?.mapNotNull { it.imageUri }.orEmpty()
    }
}
