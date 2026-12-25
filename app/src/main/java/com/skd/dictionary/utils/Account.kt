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
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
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
    /** The account whose coins are being kept in step, or null. */
    private var syncedUid: String? = null
    /** Accounts whose coins are on their way to the cloud, so they can't be added there twice. */
    private val uploading = mutableSetOf<String>()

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
     * Signs out. What the account bought stays saved on this phone under that account, and comes
     * back at its next sign-in, with or without a network. Until then the phone has its own coins.
     */
    fun signOut(context: Context) {
        if (!isSetUp(context)) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        stopSync()
        FirebaseAuth.getInstance().signOut()
        val phone = PrefsCoinStore(context)
        if (uid != null) {
            val account = accountStore(context, uid)
            // The day's limit stays, so signing out can't earn a second day's coins
            phone.saveEarned(phone.balance, account.earnedDay, account.earnedThatDay)
        }
        Coins.get(context).use(phone)
        Profile.clear(context)
    }

    /** Called when the app opens: keeps the coins of a signed-in grown-up in step with the account. */
    fun resume(context: Context) {
        if (isSignedIn(context)) startSync(context.applicationContext)
    }

    private fun accountStore(context: Context, uid: String) =
        PrefsCoinStore(context, "${PrefsCoinStore.GUEST}_$uid")

    /**
     * Opens the account's coins kept on this phone at once, then keeps them and the cloud in step
     * whenever there is a network. Coins earned here before signing in move to the account.
     */
    private fun startSync(context: Context) {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        if (syncedUid == user.uid && remote != null) return
        stopSync()
        syncedUid = user.uid

        val coins = Coins.get(context)
        val account = accountStore(context, user.uid)
        val prefs = context.getSharedPreferences("account", Context.MODE_PRIVATE)
        // Earlier versions kept a signed-in account's coins in the phone's own store, and marked it
        val wasTheAccounts = prefs.getString("merged_uid", null) == user.uid
        coins.use(account)
        coins.adopt(PrefsCoinStore(context), isNew = !wasTheAccounts)
        prefs.edit().remove("merged_uid").apply()

        val doc = FirebaseFirestore.getInstance().collection("users").document(user.uid)
        val onChange: (Int) -> Unit = { if (!applyingRemote) upload(doc, coins, account) }
        coinsListener = onChange
        listenedCoins = coins
        coins.addListener(onChange)
        // Told of metadata changes too, so coming back online is heard even when nothing changed
        remote = doc.addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error != null) {
                Log.w(TAG, "Could not read the account's coins", error)
                // Tried again when the app is next opened
                stopSync()
                return@addSnapshotListener
            }
            // Only the server's own answer counts: an empty copy from the cache would hide purchases
            if (snap == null || snap.metadata.isFromCache || snap.metadata.hasPendingWrites()) return@addSnapshotListener
            // The answer to this phone's own upload: that upload takes it from here
            if (doc.id in uploading) return@addSnapshotListener
            val cloud = cloudCoins(snap)
            if (cloud != null) {
                applyingRemote = true
                coins.takeCloud(account, cloud)
                applyingRemote = false
            }
            val local = localCoins(account)
            if (cloud == null || mergeForCloud(local, account.unsynced, cloud) != cloud) upload(doc, coins, account)
        }
    }

    private fun localCoins(store: CoinStore) = CloudCoins(store.balance, store.unlocked, store.allTraces())

    /** The account's coins in [snap], or null when none were ever saved there. */
    private fun cloudCoins(snap: DocumentSnapshot): CloudCoins? {
        val balance = snap.getLong("coins") ?: return null
        @Suppress("UNCHECKED_CAST")
        val unlocked = (snap.get("unlocked") as? List<String>).orEmpty().toSet()
        @Suppress("UNCHECKED_CAST")
        val traces = (snap.get("traces") as? Map<String, Number>).orEmpty().mapValues { it.value.toInt() }
        return CloudCoins(balance.toInt(), unlocked, traces)
    }

    /**
     * Adds this phone's changes to the cloud copy. It needs a network: without one nothing is lost,
     * the changes stay counted on the phone and go up later.
     */
    private fun upload(doc: DocumentReference, coins: Coins, account: CoinStore) {
        if (!uploading.add(doc.id)) return
        val local = localCoins(account)
        val sent = account.unsynced
        doc.firestore.runTransaction { transaction ->
            val written = mergeForCloud(local, sent, cloudCoins(transaction.get(doc)))
            transaction.set(
                doc,
                mapOf("coins" to written.balance, "unlocked" to written.unlocked.toList(), "traces" to written.traces),
                SetOptions.merge()
            )
            written
        }.addOnSuccessListener { written ->
            uploading.remove(doc.id)
            applyingRemote = true
            coins.uploaded(account, written, sent)
            applyingRemote = false
            // Coins spent or earned while this was on its way go up next
            val behind = account.unsynced != 0 || !written.unlocked.containsAll(account.unlocked) ||
                account.allTraces() != written.traces
            if (behind && syncedUid == doc.id) upload(doc, coins, account)
        }.addOnFailureListener {
            uploading.remove(doc.id)
            Log.w(TAG, "Could not save the coins to the account yet", it)
        }
    }

    private fun stopSync() {
        syncedUid = null
        remote?.remove()
        remote = null
        coinsListener?.let { listenedCoins?.removeListener(it) }
        coinsListener = null
        listenedCoins = null
    }
}
