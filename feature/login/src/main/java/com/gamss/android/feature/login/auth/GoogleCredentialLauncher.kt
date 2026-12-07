package com.gamss.android.feature.login.auth

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

internal class GoogleCredentialLauncher(
    private val context: Context,
    private val credentialManager: CredentialManager,
    private val credentialRequest: GetCredentialRequest,
) {
    @Suppress("SwallowedException")
    suspend fun launch(): GoogleCredentialResult {
        return try {
            val credential = credentialManager.getCredential(
                context = context,
                request = credentialRequest,
            ).credential

            if (
                credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                GoogleCredentialResult.Success(googleCredential.idToken)
            } else {
                GoogleCredentialResult.Failure
            }
        } catch (e: GetCredentialCancellationException) {
            GoogleCredentialResult.Cancelled
        } catch (e: GetCredentialException) {
            Log.w(TAG, "getCredential failed", e)
            GoogleCredentialResult.Failure
        } catch (e: GoogleIdTokenParsingException) {
            Log.w(TAG, "Google ID token 파싱 실패", e)
            GoogleCredentialResult.Failure
        }
    }

    private companion object {
        const val TAG = "GoogleCredentialLauncher"
    }
}

internal sealed interface GoogleCredentialResult {
    data class Success(val idToken: String) : GoogleCredentialResult
    data object Cancelled : GoogleCredentialResult
    data object Failure : GoogleCredentialResult
}

@Composable
internal fun rememberGoogleCredentialLauncher(
    googleWebClientId: String,
): GoogleCredentialLauncher {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val credentialRequest = remember(googleWebClientId) {
        // API 37 기기의 Play 양자내성 서명 빌드에서 GetGoogleIdOption 은 시스템 선택 화면을 표시하지 못해 버튼 흐름 옵션을 쓴다.
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(googleWebClientId).build()

        GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()
    }

    return remember(context, credentialManager, credentialRequest) {
        GoogleCredentialLauncher(
            context = context,
            credentialManager = credentialManager,
            credentialRequest = credentialRequest,
        )
    }
}
