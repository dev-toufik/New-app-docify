package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.cloud.AuthManager
import com.example.imaging.PdfExporter
import com.example.model.ExportFormat
import com.example.model.ExportOptions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `authManager initializes safely without crashing`() {
    assertNull(AuthManager.state.value.user)
    AuthManager.refreshUser()
    assertFalse(AuthManager.state.value.isSigningIn)
  }

  @Test
  fun `pdfExporter returns false for empty pages on image export`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val jpgOk = PdfExporter.exportToUri(
      context = context,
      pages = emptyList(),
      targetUri = Uri.parse("content://example.docify/empty.jpg"),
      options = ExportOptions(format = ExportFormat.JPG)
    )
    assertFalse(jpgOk)

    val pngOk = PdfExporter.exportToUri(
      context = context,
      pages = emptyList(),
      targetUri = Uri.parse("content://example.docify/empty.png"),
      options = ExportOptions(format = ExportFormat.PNG)
    )
    assertFalse(pngOk)
  }
}
