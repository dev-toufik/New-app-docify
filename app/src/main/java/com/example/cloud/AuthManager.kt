
package com.example.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

data class AuthState(
    val user: FirebaseUser? = null,
    val isSigningIn: Boolean = false,
    val errorMessage: String? = null
)

object AuthManager {

    private fun safeCurrentUser(): FirebaseUser? =
        runCatching { Firebase.auth.currentUser }.getOrNull()

    private val _state = MutableStateFlow(
        AuthState(user = safeCurrentUser())
    )

    val state: StateFlow<AuthState> = _state.asStateFlow()
    private val signInInFlight = AtomicBoolean(false)

    fun refreshUser() {
        _state.value = _state.value.copy(
            user = safeCurrentUser()
        )
    }

    fun clearError() {
        _state.value = _state.value.copy(
            errorMessage = null
        )
    }

    private fun getGoogleClientId(context: Context): String? {
        return runCatching {
            val resourceId = context.resources.getIdentifier(
                "default_web_client_id",
                "string",
                context.packageName
            )

            if (resourceId != 0) {
                context.getString(resourceId)
            } else {
                null
            }
        }.getOrNull()
    }

    /**
     * Silent Google sign-in check during startup.
     */
    suspend fun attemptAutoSignIn(context: Context): FirebaseUser? {

        val existingUser = safeCurrentUser()

        if (existingUser != null) {
            _state.value = AuthState(user = existingUser)
            return existingUser
        }

        val activity = context.findActivity() ?: return null

        val clientId = getGoogleClientId(context)

        if (clientId.isNullOrBlank()) {
            Log.w("Auth", "Google Client ID missing")
            return null
        }

        val credentialManager = CredentialManager.create(activity)

        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(clientId)
            .setFilterByAuthorizedAccounts(true)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val response = credentialManager.getCredential(
                activity,
                request
            )

            val credential = response.credential

            if (
                credential is CustomCredential &&
                credential.type ==
                GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdCredential =
                    GoogleIdTokenCredential.createFrom(
                        credential.data
                    )

                val firebaseCredential =
                    GoogleAuthProvider.getCredential(
                        googleIdCredential.idToken,
                        null
                    )

                val user = Firebase.auth
                    .signInWithCredential(firebaseCredential)
                    .await()
                    .user

                _state.value = AuthState(user = user)

                user
            } else {
                null
            }

        } catch (e: CancellationException) {
            throw e

        } catch (_: NoCredentialException) {
            null

        } catch (e: Exception) {
            Log.w(
                "Auth",
                "Auto sign-in skipped: ${e.message}"
            )
            null
        }
    }

    /**
     * Interactive Google sign-in.
     */
    suspend fun signInWithGoogle(
        context: Context
    ): Result<FirebaseUser> {

        val activity = context.findActivity()
            ?: return Result.failure(
                IllegalStateException(
                    "Activity unavailable for sign-in"
                )
            )

        if (!signInInFlight.compareAndSet(false, true)) {
            return Result.failure(
                IllegalStateException("Google Sign-In is already in progress")
            )
        }

        val clientId = getGoogleClientId(context)

        if (clientId.isNullOrBlank()) {
            signInInFlight.set(false)
            val message =
                "Google Sign-In configuration missing in google-services.json"

            _state.value = _state.value.copy(
                isSigningIn = false,
                errorMessage = message
            )

            return Result.failure(
                IllegalStateException(message)
            )
        }

        _state.value = _state.value.copy(
            isSigningIn = true,
            errorMessage = null
        )

        val credentialManager =
            CredentialManager.create(activity)

        val googleSignInOption =
            GetSignInWithGoogleOption.Builder(
                serverClientId = clientId
            ).build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleSignInOption)
            .build()

        return try {

            val response = credentialManager.getCredential(
                activity,
                request
            )

            val credential = response.credential

            if (
                credential is CustomCredential &&
                credential.type ==
                GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {

                val googleIdCredential =
                    GoogleIdTokenCredential.createFrom(
                        credential.data
                    )

                val firebaseCredential =
                    GoogleAuthProvider.getCredential(
                        googleIdCredential.idToken,
                        null
                    )

                val user = Firebase.auth
                    .signInWithCredential(firebaseCredential)
                    .await()
                    .user
                    ?: error(
                        "Sign-in succeeded without user profile"
                    )

                _state.value = AuthState(
                    user = user,
                    isSigningIn = false,
                    errorMessage = null
                )

                Result.success(user)

            } else {

                val message =
                    "Unsupported credential returned"

                _state.value = _state.value.copy(
                    isSigningIn = false,
                    errorMessage = message
                )

                Result.failure(
                    IllegalStateException(message)
                )
            }

        } catch (e: CancellationException) {

            _state.value = _state.value.copy(
                isSigningIn = false
            )

            throw e

        } catch (e: GetCredentialCancellationException) {

            Log.w(
                "Auth",
                "Google sign-in cancelled by user"
            )

            _state.value = _state.value.copy(
                isSigningIn = false,
                errorMessage = null
            )

            Result.failure(e)

        } catch (e: GoogleIdTokenParsingException) {

            val message =
                "Could not verify Google account token"

            _state.value = _state.value.copy(
                isSigningIn = false,
                errorMessage = message
            )

            Result.failure(e)

        } catch (e: Exception) {

            val message =
                e.localizedMessage ?: "Google Sign-In failed"

            Log.e("Auth", "Google sign-in failed", e)

            _state.value = _state.value.copy(
                isSigningIn = false,
                errorMessage = message
            )

            Result.failure(e)
        } finally {
            signInInFlight.set(false)
        }
    }

    /**
     * Firebase and Google credential sign-out.
     */
    suspend fun signOut(context: Context) {

        withContext(NonCancellable) {

            runCatching {
                CredentialManager.create(context)
                    .clearCredentialState(
                        ClearCredentialStateRequest()
                    )
            }

            Firebase.auth.signOut()

            _state.value = AuthState(
                user = null,
                isSigningIn = false,
                errorMessage = null
            )
        }
    }
}

@Composable
fun GoogleSignInButton(
    isLoading: Boolean,
    label: String = "Continue with Google",
    modifier: Modifier = Modifier,
    onResult: (Result<FirebaseUser>) -> Unit
) {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val safeLabel = remember(label) {
        label
    }

    OutlinedButton(
        onClick = {
            if (!isLoading) {
                scope.launch {
                    val result =
                        AuthManager.signInWithGoogle(context)

                    onResult(result)
                }
            }
        },
        enabled = !isLoading,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag("google_sign_in_button")
    ) {

        Row(
            horizontalArrangement =
                Arrangement.spacedBy(10.dp),
            verticalAlignment =
                Alignment.CenterVertically
        ) {

            if (isLoading) {

                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )

            } else {

                Icon(
                    imageVector = Icons.Outlined.CloudDone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = if (isLoading) {
                    "Signing in..."
                } else {
                    safeLabel
                },
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
