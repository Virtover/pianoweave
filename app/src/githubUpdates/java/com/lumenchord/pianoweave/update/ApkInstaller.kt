package com.lumenchord.pianoweave.update

import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.security.MessageDigest

/** Checks a downloaded APK against the installed app and hands it to Android's package installer. */
internal object ApkInstaller {

    /** Why [apk] must not be installed over this app, or null when it may ([refuseArchive]). */
    fun refusal(context: Context, apk: File, expectedVersion: Long): String? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
            else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val installed = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull()
            ?: return str(R.string.update_refusal_own_details)
        val archive = runCatching { pm.getPackageArchiveInfo(apk.path, flags) }.getOrNull()
        return refuseArchive(
            packageName = context.packageName,
            installedVersion = installed.version(),
            installedCertificates = installed.certificateDigests(),
            expectedVersion = expectedVersion,
            archivePackage = archive?.packageName,
            archiveVersion = archive?.version() ?: 0,
            archiveCertificates = archive?.certificateDigests().orEmpty()
        )
    }

    /** Copies [apk] into an installer session and commits it; Android then asks the user ([InstallStatusReceiver]). */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("update.apk", 0, apk.length()).use { output ->
                        input.copyTo(output, 64 * 1024)
                        session.fsync(output)
                    }
                }
                val intent = Intent(context, InstallStatusReceiver::class.java).setPackage(context.packageName)
                // Mutable: the installer adds the status and, for the user's confirmation, its own intent
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val status = PendingIntent.getBroadcast(context, sessionId, intent, flags)
                session.commit(status.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(sessionId) }
            throw e
        }
    }

    private fun PackageInfo.version(): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) longVersionCode else @Suppress("DEPRECATION") versionCode.toLong()

    /** SHA-256 digests of the signing certificates the package is signed with now (no rotation history). */
    private fun PackageInfo.certificateDigests(): Set<String> {
        val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION") signatures
        }
        return signatures.orEmpty().map { sha256(it.toByteArray()) }.toSet()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02X".format(it) }
}

/** The installer's answer: its confirmation screen to show, or how the install ended. */
class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm != null) AppUpdates.onInstallerNeedsUser(confirm) else AppUpdates.onInstallFinished(false, null)
            }
            PackageInstaller.STATUS_SUCCESS -> AppUpdates.onInstallFinished(true, null)
            else -> AppUpdates.onInstallFinished(
                false,
                if (status == PackageInstaller.STATUS_FAILURE_ABORTED) null
                else intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            )
        }
    }
}
