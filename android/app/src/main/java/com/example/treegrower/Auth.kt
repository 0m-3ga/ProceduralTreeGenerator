package com.example.treegrower

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Signing in and out with Firebase: Google, or an email address and a password. */
object Auth {

    /** Thrown when google-services.json has no web client, which Google sign-in needs. */
    private const val MISSING_WEB_CLIENT = "MISSING_WEB_CLIENT_ID"

    suspend fun signInWithEmail(email: String, password: String) {
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password).awaitTask()
    }

    suspend fun createAccount(email: String, password: String) {
        FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password).awaitTask()
    }

    suspend fun sendPasswordReset(email: String) {
        FirebaseAuth.getInstance().sendPasswordResetEmail(email).awaitTask()
    }

    /**
     * Shows the phone's own Google account chooser, then signs in to Firebase with the result.
     * [context] has to be the Activity, because the chooser is drawn on top of it.
     */
    suspend fun signInWithGoogle(context: Context) {

        val clientId = webClientId(context) ?: throw IllegalStateException(MISSING_WEB_CLIENT)

        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()

        val result = CredentialManager.create(context).getCredential(context, request)
        val credential = result.credential

        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val google = GoogleIdTokenCredential.createFrom(credential.data)
            val firebase = GoogleAuthProvider.getCredential(google.idToken, null)

            FirebaseAuth.getInstance().signInWithCredential(firebase).awaitTask()
        } else {
            throw IllegalStateException("Unexpected sign-in response")
        }
    }

    suspend fun signOut(context: Context) {

        FirebaseAuth.getInstance().signOut()

        // Also forgets the Google choice, so the next sign-in offers every account again
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (error: Exception) {
            // Not important: the Firebase sign-out above is what counts
        }
    }

    /**
     * The web client ID is created from google-services.json when it holds the Google
     * sign-in details. It is looked up by name, so the app still builds if it is missing.
     */
    private fun webClientId(context: Context): String? {

        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)

        return if (id == 0) null else context.getString(id)
    }

    /** A message a person can act on, instead of an exception's technical text. */
    fun describe(error: Throwable): String = when {

        error is FirebaseAuthException -> when (error.errorCode) {
            "ERROR_INVALID_EMAIL" -> "That email address does not look right."
            "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" ->
                "The email or password is wrong."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "An account with that email already exists. Try signing in."
            "ERROR_WEAK_PASSWORD" -> "Use a password with at least 6 characters."
            "ERROR_TOO_MANY_REQUESTS" -> "Too many tries. Wait a little and try again."
            "ERROR_USER_DISABLED" -> "This account has been disabled."
            else -> error.message ?: "Sign-in failed."
        }

        error is FirebaseNetworkException -> "No internet connection."

        error is GetCredentialCancellationException -> "Sign-in was cancelled."

        error is NoCredentialException ->
            "No Google account was found on this phone. Add one in Settings, then try again."

        error is GetCredentialException ->
            "Google sign-in did not work. Check that your SHA-1 is added in Firebase and that " +
                "google-services.json is the new one. (" + error.type + ")"

        error is IllegalStateException && error.message == MISSING_WEB_CLIENT ->
            "Google sign-in is not set up yet. Add your SHA-1 in Firebase, then download " +
                "google-services.json again."

        else -> error.localizedMessage ?: "Something went wrong."
    }
}

/** Waits for a Firebase task without blocking, so it can be used inside a coroutine. */
private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->

    addOnSuccessListener { value -> continuation.resume(value) }
    addOnFailureListener { error -> continuation.resumeWithException(error) }
}
