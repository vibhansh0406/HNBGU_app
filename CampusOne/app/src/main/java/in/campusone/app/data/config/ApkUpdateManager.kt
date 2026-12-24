package `in`.campusone.app.data.config

import android.app.DownloadManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import `in`.campusone.app.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import `in`.campusone.app.R

enum class ApkUpdatePhase { IDLE, DOWNLOADING, READY, NEEDS_PERMISSION, INSTALLING, ERROR }

data class ApkUpdateState(
    val phase: ApkUpdatePhase = ApkUpdatePhase.IDLE,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val message: String = ""
) {
    val progress: Float?
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else null
}

/**
 * Downloads the official APK with Android DownloadManager, verifies its package,
 * version and permanent signing certificate, then hands installation to Android's
 * PackageInstaller. Android still requires the user to confirm installation.
 */
class ApkUpdateManager(context: Context) {
    private val appContext = context.applicationContext
    private val downloadManager = appContext.getSystemService(DownloadManager::class.java)
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(ApkUpdateState())
    val state: StateFlow<ApkUpdateState> = _state.asStateFlow()

    private var downloadId: Long
        get() = prefs.getLong(KEY_DOWNLOAD_ID, -1L)
        set(value) { prefs.edit().putLong(KEY_DOWNLOAD_ID, value).apply() }

    private var expectedVersion: Long
        get() = prefs.getLong(KEY_EXPECTED_VERSION, 0L)
        set(value) { prefs.edit().putLong(KEY_EXPECTED_VERSION, value).apply() }

    private val apkFile: File
        get() = File(appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), APK_NAME)

    fun resume() {
        if (downloadId > 0L) refreshProgress()
    }

    fun startDownload(url: String, versionCode: Int) {
        if (!UpdatePolicy.isSafeUpdateUrl(url) || !url.endsWith(".apk") || versionCode <= 0) {
            _state.value = ApkUpdateState(
                phase = ApkUpdatePhase.ERROR,
                message = appContext.getString(R.string.update_error_invalid_url)
            )
            return
        }
        if (downloadId > 0L) runCatching { downloadManager.remove(downloadId) }
        runCatching { apkFile.delete() }
        expectedVersion = versionCode.toLong()
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("CampusOne update")
            .setDescription("Downloading version $versionCode")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, APK_NAME)
        downloadId = downloadManager.enqueue(request)
        _state.value = ApkUpdateState(phase = ApkUpdatePhase.DOWNLOADING)
        refreshProgress()
    }

    fun refreshProgress() {
        val id = downloadId
        if (id <= 0L) return
        val cursor = downloadManager.query(DownloadManager.Query().setFilterById(id)) ?: return
        cursor.use {
            if (!it.moveToFirst()) {
                _state.value = ApkUpdateState(
                    phase = ApkUpdatePhase.ERROR,
                    message = appContext.getString(R.string.update_error_record_missing)
                )
                return
            }
            val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val downloaded = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            when (status) {
                DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED -> {
                    _state.value = ApkUpdateState(ApkUpdatePhase.DOWNLOADING, downloaded, total)
                }
                DownloadManager.STATUS_SUCCESSFUL -> verifyDownloadedApk(downloaded, total)
                DownloadManager.STATUS_FAILED -> {
                    val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    _state.value = ApkUpdateState(
                        ApkUpdatePhase.ERROR,
                        downloaded,
                        total,
                        appContext.getString(R.string.update_download_failed, reason)
                    )
                }
            }
        }
    }

    private fun verifyDownloadedApk(downloaded: Long, total: Long) {
        try {
            if (!apkFile.isFile || apkFile.length() <= 0L) {
                throw IllegalStateException("Downloaded APK is missing or empty.")
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
            val info = appContext.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
                ?: throw IllegalStateException("Downloaded file is not a valid Android APK.")
            if (info.packageName != appContext.packageName) {
                throw SecurityException("Package identity does not match CampusOne.")
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            if (code != expectedVersion) throw SecurityException("APK version does not match the announced release.")
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                info.signatures
            } ?: throw SecurityException("APK signing certificate is missing.")
            val fingerprints = signatures.map { signature ->
                MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                    .joinToString("") { "%02X".format(it) }
            }
            if (EXPECTED_SIGNING_CERT_SHA256 !in fingerprints) {
                throw SecurityException("APK was not signed with the official CampusOne release key.")
            }
            _state.value = ApkUpdateState(
                ApkUpdatePhase.READY,
                downloaded,
                total,
                appContext.getString(R.string.update_verified)
            )
        } catch (error: Exception) {
            _state.value = ApkUpdateState(
                ApkUpdatePhase.ERROR,
                downloaded,
                total,
                error.message ?: appContext.getString(R.string.update_verify_failed)
            )
        }
    }

    fun install() {
        if (_state.value.phase != ApkUpdatePhase.READY && _state.value.phase != ApkUpdatePhase.NEEDS_PERMISSION) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appContext.packageManager.canRequestPackageInstalls()) {
            _state.value = _state.value.copy(
                phase = ApkUpdatePhase.NEEDS_PERMISSION,
                message = appContext.getString(R.string.update_needs_permission)
            )
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${appContext.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            return
        }
        try {
            val installer = appContext.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                FileInputStream(apkFile).use { input ->
                    session.openWrite("campusone-update.apk", 0, apkFile.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }
                val callback = Intent(appContext, MainActivity::class.java)
                    .setAction(ACTION_INSTALL_STATUS)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val pending = PendingIntent.getActivity(
                    appContext,
                    sessionId,
                    callback,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                session.commit(pending.intentSender)
            }
            _state.value = _state.value.copy(
                phase = ApkUpdatePhase.INSTALLING,
                message = appContext.getString(R.string.update_opening_installer_status)
            )
        } catch (error: Exception) {
            _state.value = _state.value.copy(
                phase = ApkUpdatePhase.ERROR,
                message = error.message ?: appContext.getString(R.string.update_install_start_failed)
            )
        }
    }

    fun handleInstallStatus(status: Int, statusMessage: String = "") {
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> Unit
            PackageInstaller.STATUS_SUCCESS -> _state.value = ApkUpdateState()
            else -> _state.value = _state.value.copy(
                phase = ApkUpdatePhase.ERROR,
                message = statusMessage.ifBlank {
                    appContext.getString(R.string.update_install_failed, status)
                }
            )
        }
    }

    fun cancelDownload() {
        if (downloadId > 0L) runCatching { downloadManager.remove(downloadId) }
        downloadId = -1L
        expectedVersion = 0L
        _state.value = ApkUpdateState()
    }

    private companion object {
        const val PREFS = "campusone_apk_update"
        const val KEY_DOWNLOAD_ID = "download_id"
        const val KEY_EXPECTED_VERSION = "expected_version"
        const val APK_NAME = "campusone-update.apk"
        const val ACTION_INSTALL_STATUS = "in.campusone.app.UPDATE_INSTALL_STATUS"
        const val EXPECTED_SIGNING_CERT_SHA256 = "E28B7893A26DF63884498AEF018575D3875ACEF2C0DC0DB9A06D4EFFA543F273"
    }
}
