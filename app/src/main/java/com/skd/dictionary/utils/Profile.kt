package com.skd.dictionary.utils

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import com.skd.dictionary.R
import com.skd.dictionary.view.LetterBadge
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.min

/**
 * The name and picture shown for whoever uses the app. A signed-in grown-up starts with a name made
 * from their mail address and their Google picture; either can be changed. Changes stay on this phone
 * and are never uploaded.
 */
object Profile {

    private const val TAG = "Profile"
    private const val KEY_NAME = "name"
    private const val OWN_PHOTO = "profile_photo.jpg"
    private const val GOOGLE_PHOTO = "google_photo.jpg"
    private const val SIDE = 256
    private const val TIMEOUT_MS = 10_000

    private fun prefs(context: Context) = context.getSharedPreferences("profile", Context.MODE_PRIVATE)

    /** The chosen name, else the one the account starts with. Null while nobody is signed in. */
    fun name(context: Context): String? =
        if (!Account.isSignedIn(context)) null
        else prefs(context).getString(KEY_NAME, null) ?: defaultName(context)

    /** A blank name goes back to the one the account starts with. */
    fun setName(context: Context, name: String) {
        val trimmed = name.trim()
        prefs(context).edit().apply {
            if (trimmed.isEmpty() || trimmed == defaultName(context)) remove(KEY_NAME) else putString(KEY_NAME, trimmed)
        }.apply()
    }

    /** From the mail address; the Google account's name if the address is only numbers. */
    private fun defaultName(context: Context): String? =
        Account.email(context)?.let(::nameFromEmail) ?: Account.name(context)

    /** "priya.sharma92@gmail.com" reads as "Priya Sharma". Null when only numbers and dots are there. */
    fun nameFromEmail(email: String): String? =
        email.substringBefore('@').substringBefore('+')
            .split('.', '_', '-')
            .map { part -> part.trim { it.isDigit() } }
            .filter { it.isNotEmpty() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercaseChar() } }
            .take(30)
            .ifEmpty { null }

    /**
     * The picture to show in a circle of [size] pixels: the photo, else an initial, else a person.
     * With nobody signed in it is always the person.
     */
    fun avatar(context: Context, size: Int): Drawable {
        val person = ContextCompat.getDrawable(context, R.drawable.ic_profile)!!
        if (!Account.isSignedIn(context)) return person
        val file = listOf(OWN_PHOTO, GOOGLE_PHOTO).map { File(context.filesDir, it) }.firstOrNull { it.exists() }
        val photo = file?.let { BitmapFactory.decodeFile(it.path) }
        if (photo != null) {
            return RoundedBitmapDrawableFactory.create(context.resources, photo).apply { isCircular = true }
        }
        val initial = name(context)?.let { String(Character.toChars(it.codePointAt(0))).uppercase() }
        if (initial != null) {
            return LetterBadge(
                initial, size,
                ColorStateList.valueOf(ContextCompat.getColor(context, R.color.primary)),
                ColorStateList.valueOf(ContextCompat.getColor(context, R.color.white))
            )
        }
        return person
    }

    /** Saves a picture picked from the gallery, cut square. Call off the main thread. */
    fun setPhoto(context: Context, uri: Uri): Boolean = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        // Read a large photo at a smaller size, so it fits in memory
        var sample = 1
        while (min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return false
        // Cameras often store a photo on its side, with a note saying which way up it goes
        val turn = resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val side = min(bitmap.width, bitmap.height)
        val matrix = Matrix().apply {
            postScale(SIDE.toFloat() / side, SIDE.toFloat() / side)
            postRotate(turn)
        }
        val square = Bitmap.createBitmap(
            bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side, matrix, true
        )
        File(context.filesDir, OWN_PHOTO).outputStream().use { square.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }.onFailure { Log.w(TAG, "Could not use that picture", it) }.getOrDefault(false)

    /** Fetches the Google account's picture once; [done] runs on the main thread when it has arrived. */
    fun fetchGooglePhoto(context: Context, done: () -> Unit) {
        val app = context.applicationContext
        val file = File(app.filesDir, GOOGLE_PHOTO)
        if (file.exists() || File(app.filesDir, OWN_PHOTO).exists()) return
        val address = Account.photoUrl(app)?.takeIf { it.startsWith("https://") } ?: return
        thread {
            runCatching {
                // Google's address ends in the size wanted; ask for one that stays sharp
                val connection = URL(address.replace("=s96-c", "=s$SIDE-c")).openConnection() as HttpURLConnection
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                val bytes = connection.inputStream.use { it.readBytes() }
                // Signed out while it was loading: don't keep it
                if (Account.isSignedIn(app) && BitmapFactory.decodeByteArray(bytes, 0, bytes.size) != null) {
                    file.writeBytes(bytes)
                    Handler(Looper.getMainLooper()).post(done)
                }
            }.onFailure { Log.w(TAG, "Could not fetch the account's picture", it) }
        }
    }

    /** Forgets the name and pictures, so the next account on this phone does not inherit them. */
    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
        File(context.filesDir, OWN_PHOTO).delete()
        File(context.filesDir, GOOGLE_PHOTO).delete()
    }
}
