package com.zr.zr_gallery.data

import android.app.Activity
import android.content.IntentSender
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.CompletableDeferred

/**
 * Lets app code wait for things only an activity can show: Android's
 * "allow zrGallery to change these files" dialogs, the file picker for
 * backups and the fingerprint prompt.
 */
object ActivityBridge {
    private var activity: FragmentActivity? = null
    private var sender: ActivityResultLauncher<IntentSenderRequest>? = null
    private var create: ActivityResultLauncher<String>? = null
    private var open: ActivityResultLauncher<Array<String>>? = null
    private var senderResult: CompletableDeferred<Boolean>? = null
    private var docResult: CompletableDeferred<Uri?>? = null
    private var permission: ActivityResultLauncher<String>? = null
    private var permissionResult: CompletableDeferred<Boolean>? = null
    private var forResult: ActivityResultLauncher<android.content.Intent>? = null
    private var forResultDone: CompletableDeferred<androidx.activity.result.ActivityResult?>? = null

    /** Call from onCreate, before the activity starts. */
    fun attach(a: FragmentActivity) {
        activity = a
        sender = a.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            senderResult?.complete(it.resultCode == Activity.RESULT_OK)
        }
        create = a.registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
            docResult?.complete(it)
        }
        open = a.registerForActivityResult(ActivityResultContracts.OpenDocument()) {
            docResult?.complete(it)
        }
        permission = a.registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            permissionResult?.complete(it)
        }
        forResult = a.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            forResultDone?.complete(it)
        }
    }

    /** Opens another app's screen and waits for its answer. Null if it couldn't open. */
    suspend fun startForResult(intent: android.content.Intent): androidx.activity.result.ActivityResult? {
        val launcher = forResult ?: return null
        val d = CompletableDeferred<androidx.activity.result.ActivityResult?>()
        forResultDone = d
        return try {
            launcher.launch(intent)
            d.await()
        } catch (_: android.content.ActivityNotFoundException) {
            null
        }
    }

    fun detach(a: FragmentActivity) {
        if (activity === a) {
            activity = null
            senderResult?.complete(false)
            docResult?.complete(null)
            permissionResult?.complete(false)
            forResultDone?.complete(null)
        }
    }

    /** True when [name] is already granted, or the user grants it now. */
    suspend fun requestPermission(name: String): Boolean {
        val a = activity ?: return false
        if (ContextCompat.checkSelfPermission(a, name) == android.content.pm.PackageManager.PERMISSION_GRANTED) return true
        val launcher = permission ?: return false
        val d = CompletableDeferred<Boolean>()
        permissionResult = d
        launcher.launch(name)
        return d.await()
    }

    /** Shows a system dialog; true when the user allowed it. */
    suspend fun ask(intent: IntentSender): Boolean {
        val launcher = sender ?: return false
        val d = CompletableDeferred<Boolean>()
        senderResult = d
        launcher.launch(IntentSenderRequest.Builder(intent).build())
        return d.await()
    }

    suspend fun createDocument(name: String): Uri? {
        val launcher = create ?: return null
        val d = CompletableDeferred<Uri?>()
        docResult = d
        launcher.launch(name)
        return d.await()
    }

    suspend fun openDocument(): Uri? {
        val launcher = open ?: return null
        val d = CompletableDeferred<Uri?>()
        docResult = d
        launcher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
        return d.await()
    }

    private const val AUTH =
        BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    /** True when the phone has a fingerprint, face or screen lock to ask for. */
    fun canUnlock(): Boolean {
        val a = activity ?: return false
        return BiometricManager.from(a).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS
    }

    /** Asks for a fingerprint, face or the screen lock. True when it passed. */
    suspend fun unlock(title: String): Boolean {
        val a = activity ?: return false
        if (!canUnlock()) return true
        val d = CompletableDeferred<Boolean>()
        val prompt = BiometricPrompt(
            a, ContextCompat.getMainExecutor(a),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    d.complete(true)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    d.complete(false)
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setAllowedAuthenticators(AUTH)
                .build(),
        )
        return d.await()
    }
}
