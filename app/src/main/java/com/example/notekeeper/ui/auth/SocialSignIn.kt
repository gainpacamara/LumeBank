package com.example.notekeeper.ui.auth

import android.content.Context
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.notekeeper.BuildConfig
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FacebookAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class SocialProvider(val label: String) { GOOGLE("Google"), APPLE("Apple"), FACEBOOK("Facebook") }

/** What a provider sign-in produced: the identity Lume Bank needs to find or create the local account. */
data class SocialIdentity(val email: String, val name: String, val emailVerified: Boolean)

/** A sign-in that stopped on purpose (user closed the sheet) or can't run (keys missing). */
class SocialSignInException(message: String, val cancelled: Boolean = false) : Exception(message)

/**
 * Google, Apple and Facebook sign-in through Firebase Auth. Each provider gives Firebase a credential;
 * Firebase checks it with the provider and returns a verified user.
 *
 * Setup, done once by the developer:
 * - Firebase: add app/google-services.json and enable each provider under Authentication > Sign-in method.
 * - Google: add the app's SHA-1 fingerprint to the Firebase Android app.
 * - Facebook: put facebook.appId and facebook.clientToken in local.properties.
 * - Apple: needs a paid Apple Developer account (Services ID, key) entered in the Firebase Apple provider.
 */
class SocialSignIn(private val activity: AppCompatActivity) {

    private val callbackManager: CallbackManager = CallbackManager.Factory.create()

    suspend fun signIn(provider: SocialProvider): SocialIdentity {
        val auth = firebaseAuth(activity)
            ?: throw SocialSignInException("Social sign-in isn't set up yet: google-services.json is missing.")
        val user = try {
            when (provider) {
                SocialProvider.GOOGLE -> auth.signInWithCredential(googleCredential()).await().user
                SocialProvider.FACEBOOK -> auth.signInWithCredential(facebookCredential()).await().user
                SocialProvider.APPLE -> appleSignIn(auth)
            }
        } catch (e: FirebaseAuthException) {
            Log.w(TAG, "${provider.label} sign-in rejected by Firebase", e)
            throw SocialSignInException(firebaseMessage(provider, e))
        } ?: throw SocialSignInException("${provider.label} didn't return an account. Try again.")
        return identityOf(user, provider)
    }

    // region Google

    private suspend fun googleCredential(): AuthCredential {
        val webClientId = webClientId(activity)
            ?: throw SocialSignInException("Google sign-in isn't set up yet: enable Google in Firebase, then download google-services.json again.")
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
            .build()
        val credential = try {
            CredentialManager.create(activity).getCredential(activity, request).credential
        } catch (e: GetCredentialCancellationException) {
            throw SocialSignInException("Google sign-in cancelled.", cancelled = true)
        } catch (e: NoCredentialException) {
            throw SocialSignInException("No Google account on this device. Add one in Settings, then try again.")
        }
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw SocialSignInException("Google returned an unexpected sign-in type. Try again.")
        }
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        return GoogleAuthProvider.getCredential(idToken, null)
    }

    // endregion

    // region Facebook

    private suspend fun facebookCredential(): AuthCredential {
        if (!isFacebookConfigured()) {
            throw SocialSignInException("Facebook sign-in isn't set up yet: add facebook.appId and facebook.clientToken to local.properties.")
        }
        val login = LoginManager.getInstance()
        val token = suspendCancellableCoroutine { cont: CancellableContinuation<String> ->
            login.registerCallback(callbackManager, object : FacebookCallback<LoginResult> {
                override fun onSuccess(result: LoginResult) {
                    if (cont.isActive) cont.resume(result.accessToken.token)
                }

                override fun onCancel() {
                    if (cont.isActive) cont.resumeWithException(SocialSignInException("Facebook sign-in cancelled.", cancelled = true))
                }

                override fun onError(error: FacebookException) {
                    Log.w(TAG, "Facebook login failed", error)
                    if (cont.isActive) cont.resumeWithException(SocialSignInException("Facebook sign-in failed. Check your connection and try again."))
                }
            })
            cont.invokeOnCancellation { login.unregisterCallback(callbackManager) }
            login.logIn(activity, callbackManager, listOf("email", "public_profile"))
        }
        login.unregisterCallback(callbackManager)
        return FacebookAuthProvider.getCredential(token)
    }

    // endregion

    // region Apple

    /** Apple has no Android SDK: Firebase opens Apple's sign-in page in a Custom Tab and returns the result. */
    private suspend fun appleSignIn(auth: FirebaseAuth): FirebaseUser? {
        auth.pendingAuthResult?.let { return it.await().user } // finish a flow interrupted by process death
        val provider = OAuthProvider.newBuilder("apple.com")
            .setScopes(listOf("email", "name"))
            .build()
        return auth.startActivityForSignInWithProvider(activity, provider).await().user
    }

    // endregion

    private fun identityOf(user: FirebaseUser, provider: SocialProvider): SocialIdentity {
        val email = user.email ?: user.providerData.firstNotNullOfOrNull { it.email }
            ?: throw SocialSignInException("${provider.label} didn't share an email address. Allow email access and try again.")
        val name = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.providerData.firstNotNullOfOrNull { it.displayName?.takeIf(String::isNotBlank) }
            ?: AuthRules.nameFromEmail(email)
        // Google and Apple only issue verified emails; Facebook emails are not guaranteed to be verified.
        val verified = user.isEmailVerified || provider != SocialProvider.FACEBOOK
        return SocialIdentity(email, name, verified)
    }

    private fun firebaseMessage(provider: SocialProvider, e: FirebaseAuthException): String = when (e.errorCode) {
        "ERROR_OPERATION_NOT_ALLOWED" -> "${provider.label} sign-in is turned off. Enable it in Firebase under Authentication > Sign-in method."
        "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> "This email already uses a different sign-in method. Use that method instead."
        "ERROR_WEB_CONTEXT_CANCELED" -> "${provider.label} sign-in cancelled."
        "ERROR_INVALID_CREDENTIAL" -> "${provider.label} sign-in expired. Try again."
        else -> "${provider.label} sign-in failed. Check your connection and try again."
    }

    companion object {
        private const val TAG = "SocialSignIn"

        /** Set to true once the Apple provider is set up in Firebase (needs a paid Apple Developer account). */
        const val APPLE_ENABLED = false

        /** FirebaseApp only exists when the build included google-services.json. */
        fun firebaseAuth(context: Context): FirebaseAuth? =
            if (FirebaseApp.getApps(context).isNotEmpty()) FirebaseAuth.getInstance() else null

        /** Generated from google-services.json once the Google provider is enabled in Firebase. */
        fun webClientId(context: Context): String? {
            val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            return if (id == 0) null else context.getString(id).takeIf { it.isNotBlank() }
        }

        fun isFacebookConfigured(): Boolean = BuildConfig.FACEBOOK_APP_ID.isNotBlank()

        /** Signs out of Firebase and Facebook so the next social sign-in asks again. */
        fun signOut(context: Context) {
            firebaseAuth(context)?.signOut()
            if (isFacebookConfigured()) runCatching { LoginManager.getInstance().logOut() }
        }
    }
}
