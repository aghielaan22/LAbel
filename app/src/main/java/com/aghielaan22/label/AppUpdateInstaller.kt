package com.aghielaan22.label

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

internal class AppUpdateException(message: String) : IOException(message)

internal object AppUpdateInstaller {
    private const val MAX_BYTES = 200L * 1024L * 1024L
    private const val APK_TYPE = "application/vnd.android.package-archive"
    private val client = OkHttpClient.Builder().followSslRedirects(false).build()

    /** Returns false after opening Android's per-app install permission settings. */
    suspend fun install(context: Context, url: String, version: String): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }

        val file = download(context, url, version)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.sharecards", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.clipData = ClipData.newRawUri("LAbel update", uri)
        context.startActivity(intent)
        return true
    }

    private suspend fun download(context: Context, url: String, version: String): File =
        withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, "app-updates")
            if (!directory.isDirectory && !directory.mkdirs()) {
                throw AppUpdateException("Couldn't create a folder for the update.")
            }
            val expiredBefore = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
            directory.listFiles()?.filter { it.lastModified() < expiredBefore }?.forEach { it.delete() }
            val temporary = File.createTempFile("label-", ".download.apk", directory)
            try {
                val request = Request.Builder().url(url).header("User-Agent", "LAbel-update").build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw AppUpdateException("GitHub couldn't provide the APK. Try again in a moment.")
                    }
                    val body = response.body ?: throw AppUpdateException("GitHub returned an empty download.")
                    val length = body.contentLength()
                    if (length > MAX_BYTES) throw AppUpdateException("The update file is too large.")
                    body.byteStream().use { input ->
                        temporary.outputStream().buffered().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var received = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                received += count
                                if (received > MAX_BYTES) throw AppUpdateException("The update file is too large.")
                                output.write(buffer, 0, count)
                            }
                            if (received == 0L || (length >= 0 && received != length)) {
                                throw AppUpdateException("The APK download was incomplete. Try again.")
                            }
                        }
                    }
                }
                validateApk(context, temporary, version)
                val file = File(directory, temporary.nameWithoutExtension.removeSuffix(".download") + ".apk")
                if (!temporary.renameTo(file)) throw AppUpdateException("Couldn't save the update APK.")
                file
            } finally {
                temporary.delete()
            }
        }

    @Suppress("DEPRECATION")
    private fun validateApk(context: Context, file: File, version: String) {
        val packageManager = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else PackageManager.GET_SIGNATURES
        val installed = packageManager.getPackageInfo(context.packageName, flags)
        val incoming = packageManager.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw AppUpdateException("The downloaded file isn't a valid Android APK.")
        if (incoming.packageName != installed.packageName || incoming.versionName != version ||
            PackageInfoCompat.getLongVersionCode(incoming) <= PackageInfoCompat.getLongVersionCode(installed)
        ) {
            throw AppUpdateException("The APK version or app ID doesn't match this update.")
        }
        val incomingSigners = signers(incoming)
        if (incomingSigners.isEmpty() || incomingSigners != signers(installed)) {
            throw AppUpdateException("The APK was signed with a different key. Your installed app is unchanged.")
        }
    }

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.signingInfo?.apkContentsSigners.orEmpty().toSet()
    } else {
        info.signatures.orEmpty().toSet()
    }
}
