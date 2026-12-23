package com.skd.dictionary.utils

import android.app.Activity
import android.content.Context
import android.os.CancellationSignal
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

/**
 * The grown-up's Gmail sign-in, and the copy of the child's coins kept with that account.
 *
 * It needs the app's Firebase file (app/google-services.json). Without it the app still works:
 * [isSetUp] is false, nobody can sign in, and the coins stay on the phone.
 */
object Account {

    private const val TAG = "Account"

    /** What happened when the grown-up tried to sign in. */
    enum class Result { SIGNED_IN, CANCELLED, NOT_SET_UP, NO_ACCOUNT, FAILED }

    private var remote: ListenerRegistration? = null
    private var coinsListener: ((Int) -> Unit)? = null
    private var listenedCoins: Coins? = null
    private var applyingRemote = false
    /** True from the start of a sync until it is listening, so two at once can't add the coins twice. */
    private var starting = false

    /**
     * Gmail sign-in and coins on the account stay off for now, even once the Firebase file is in
     * the app (Firebase is used only to fetch the daily questions). Turn on here when wanted.
     */
    const val SIGN_IN_ON = false

    /** True when the Firebase file is in the app, so Gmail sign-in can work. */
    fun isSetUp(context: Context): Boolean =
        SIGN_IN_ON && FirebaseApp.getApps(context).isNotEmpty() && webClientId(context) != null

    fun isSignedIn(context: Context): Boolean =
        isSetUp(context) && FirebaseAuth.getInstance().currentUser != null

    /** The signed-in Gmail address, if any. */
    fun email(context: Context): String? =
        if (isSetUp(context)) FirebaseAuth.getInstance().currentUser?.email else null

    fun name(context: Context): String? =
        if (isSetUp(context)) FirebaseAuth.getInstance().currentUser?.displayName?.takeIf { it.isNotBlank() } else null

    fun photoUrl(context: Context): String? =
        if (isSetUp(context)) FirebaseAuth.getInstance().currentUser?.photoUrl?.toString() else null

    /** Made from google-services.json by the Google services plugin; absent without that file. */
    private fun webClientId(context: Context): String? {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id == 0) null else context.getString(id).takeIf { it.isNotBlank() }
    }

    /** Shows Google's own account picker, then signs in to Firebase with the chosen account. */
    fun signIn(activity: Activity, done: (Result) -> Unit) {
        val clientId = webClientId(activity)
        if (!isSetUp(activity) || clientId == null) {
            done(Result.NOT_SET_UP)
            return
        }
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
            .build()
        CredentialManager.create(activity).getCredentialAsync(
            activity, request, CancellationSignal(), ContextCompat.getMainExecutor(activity),
            object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
                override fun onResult(result: GetCredentialResponse) {
                    val credential = result.credential
                    if (credential !is CustomCredential ||
                        credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                    ) {
                        done(Result.FAILED)
                        return
                    }
                    val token = try {
                        GoogleIdTokenCredential.createFrom(credential.data).idToken
                    } catch (e: Exception) {
                        Log.w(TAG, "Could not read the Google sign-in", e)
                        done(Result.FAILED)
                        return
                    }
                    FirebaseAuth.getInstance()
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .addOnCompleteListener { task ->
                            val user = FirebaseAuth.getInstance().currentUser
                            if (task.isSuccessful && user != null) {
                                saveProfile(user)
                                startSync(activity.applicationContext)
                                done(Result.SIGNED_IN)
                            } else {
                                Log.w(TAG, "Firebase sign-in failed", task.exception)
                                done(Result.FAILED)
                            }
                        }
                }

                override fun onError(e: GetCredentialException) {
                    Log.w(TAG, "Google sign-in did not finish", e)
                    done(
                        when (e) {
                            // A sign-in Firebase is not set up for also arrives as a "cancel", with a reason
                            is GetCredentialCancellationException ->
                                if (e.errorMessage?.contains("reauth", ignoreCase = true) == true) Result.FAILED
                                else Result.CANCELLED
                            is NoCredentialException -> Result.NO_ACCOUNT
                            else -> Result.FAILED
                        }
                    )
                }
            }
        )
    }

    /**
     * Adds the grown-up to the app's own list of users, beside the sign-in Firebase keeps: just the
     * Gmail address, when the account was made and when it last signed in, the same address the
     * sign-in screen says is kept for the coins.
     */
    private fun saveProfile(user: FirebaseUser) {
        val profile = mutableMapOf<String, Any>("lastLoginAt" to FieldValue.serverTimestamp())
        user.email?.let { profile["email"] = it }
        user.metadata?.creationTimestamp?.takeIf { it > 0 }?.let {
            profile["createdAt"] = Timestamp(java.util.Date(it))
        }
        FirebaseFirestore.getInstance().collection("users").document(user.uid)
            .set(profile, SetOptions.merge())
            .addOnFailureListener { Log.w(TAG, "Could not save the account's details", it) }
    }

    /**
     * Signs out. The coins stay safe with the account, so this phone starts again from none;
     * coins earned after this are added to the account at the next sign-in.
     */
    fun signOut(context: Context) {
        if (!isSetUp(context)) return
        stopSync()
        FirebaseAuth.getInstance().signOut()
        context.getSharedPreferences("account", Context.MODE_PRIVATE).edit().remove("merged_uid").apply()
        Coins.get(context).reset()
        Profile.clear(context)
    }

    /** Called when the app opens: keeps the coins of a signed-in grown-up in step with the account. */
    fun resume(context: Context) {
        if (isSignedIn(context) && remote == null && !starting) startSync(context.applicationContext)
    }

    /**
     * Copies the coins to the account and back. The first time on this phone, the coins earned
     * here before signing in are added to the account's, so none are lost.
     */
    private fun startSync(context: Context) {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        if (starting) return
        starting = true
        val coins = Coins.get(context)
        val prefs = context.getSharedPreferences("account", Context.MODE_PRIVATE)
        val doc = FirebaseFirestore.getInstance().collection("users").document(user.uid)
        val merged = prefs.getString("merged_uid", null) == user.uid
        stopSync()
        doc.get().addOnSuccessListener { snap ->
            starting = false
            // Signed out, or signed in as someone else, while this was loading.
            if (FirebaseAuth.getInstance().currentUser?.uid != user.uid) return@addOnSuccessListener
            val remoteCoins = (snap.getLong("coins") ?: 0L).toInt()
            @Suppress("UNCHECKED_CAST")
            val remoteUnlocked = (snap.get("unlocked") as? List<String>).orEmpty().toSet()
            @Suppress("UNCHECKED_CAST")
            val remoteTraces = (snap.get("traces") as? Map<String, Number>).orEmpty()
                .mapValues { it.value.toInt() }
            val balance = if (merged) remoteCoins else remoteCoins + coins.balance
            val unlocked = remoteUnlocked + coins.unlocked
            val traces = (coins.allTraces().keys + remoteTraces.keys)
                .associateWith { maxOf(coins.allTraces()[it] ?: 0, remoteTraces[it] ?: 0) }
            applyingRemote = true
            coins.replaceWith(balance, unlocked, traces)
            applyingRemote = false
            prefs.edit().putString("merged_uid", user.uid).apply()
            push(doc, coins)
            listen(doc, coins)
        }.addOnFailureListener {
            starting = false
            Log.w(TAG, "Could not read the account's coins", it)
        }
    }

    private fun listen(doc: com.google.firebase.firestore.DocumentReference, coins: Coins) {
        val onChange: (Int) -> Unit = { if (!applyingRemote) push(doc, coins) }
        coinsListener = onChange
        listenedCoins = coins
        coins.addListener(onChange)
        remote = doc.addSnapshotListener { snap, error ->
            if (error != null || snap == null || !snap.exists() || snap.metadata.hasPendingWrites()) return@addSnapshotListener
            val remoteCoins = (snap.getLong("coins") ?: return@addSnapshotListener).toInt()
            @Suppress("UNCHECKED_CAST")
            val remoteUnlocked = (snap.get("unlocked") as? List<String>).orEmpty().toSet()
            if (remoteCoins == coins.balance && remoteUnlocked == coins.unlocked) return@addSnapshotListener
            applyingRemote = true
            coins.replaceWith(remoteCoins, coins.unlocked + remoteUnlocked, emptyMap())
            applyingRemote = false
        }
    }

    private fun push(doc: com.google.firebase.firestore.DocumentReference, coins: Coins) {
        doc.set(
            mapOf("coins" to coins.balance, "unlocked" to coins.unlocked.toList(), "traces" to coins.allTraces()),
            SetOptions.merge()
        ).addOnFailureListener { Log.w(TAG, "Could not save the coins to the account", it) }
    }

    private fun stopSync() {
        remote?.remove()
        remote = null
        coinsListener?.let { listenedCoins?.removeListener(it) }
        coinsListener = null
        listenedCoins = null
    }
}
