package com.honestfamily.dashboard.watch

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.annotation.RequiresApi
import com.honestfamily.dashboard.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class WatchApk(val file: File, val version: Long, val lowestSystem: Int) {
    companion object {
        private const val FOLDER = "watch"
        private const val FILE = "watch.apk"
        private const val WATCH_ONLY = "android.hardware.type.watch"

        @RequiresApi(31)
        fun fetch(context: Context, progress: (Int) -> Unit): WatchApk {
            val folder = File(context.cacheDir, FOLDER).apply { mkdirs() }
            val part = File(folder, "$FILE.part")
            val file = File(folder, FILE)
            file.delete()
            download(part, progress)
            val apk = check(context, part)
            if (!part.renameTo(file)) throw TroubleException(Trouble.PHONE_NO_ROOM, "rename")
            return WatchApk(file, apk.version, apk.lowestSystem)
        }

        fun clear(context: Context) {
            File(context.cacheDir, FOLDER).listFiles()?.forEach { it.delete() }
        }

        private fun download(part: File, progress: (Int) -> Unit) {
            val connection = URL(BuildConfig.WATCH_APK_URL).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.setRequestProperty("Accept-Encoding", "identity")
                val code = connection.responseCode
                if (code != 200) throw TroubleException(Trouble.NO_INTERNET, "download answered $code")
                val size = connection.contentLengthLong
                if (size > part.parentFile!!.usableSpace) throw TroubleException(Trouble.PHONE_NO_ROOM, "needs $size")
                val got = connection.inputStream.use { input -> save(input, part, size, progress) }
                if (size in 1 until Long.MAX_VALUE && got != size) throw TroubleException(Trouble.NO_INTERNET, "got $got of $size")
            } catch (e: TroubleException) {
                throw e
            } catch (e: IOException) {
                val full = e.message.orEmpty().contains("ENOSPC")
                throw TroubleException(if (full) Trouble.PHONE_NO_ROOM else Trouble.NO_INTERNET, "download: $e", e)
            } finally {
                connection.disconnect()
            }
        }

        private fun save(input: java.io.InputStream, part: File, size: Long, progress: (Int) -> Unit): Long {
            var got = 0L
            part.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    out.write(buffer, 0, count)
                    got += count
                    if (size > 0) progress((got * 100 / size).toInt())
                }
            }
            return got
        }

        @RequiresApi(31)
        fun check(context: Context, file: File): WatchApk {
            val manager = context.packageManager
            val info = manager.getPackageArchiveInfo(file.path, SIGNERS or PackageManager.GET_CONFIGURATIONS)
                ?: throw TroubleException(Trouble.BAD_FILE, "unreadable ${file.length()}")
            if (info.packageName != WatchTalk.PACKAGE) throw TroubleException(Trouble.BAD_FILE, "package ${info.packageName}")
            val ours = signers(manager.getPackageInfo(context.packageName, SIGNERS))
            val theirs = signers(info)
            if (theirs.isEmpty() || theirs != ours) throw TroubleException(Trouble.BAD_FILE, "other signature")
            if (info.reqFeatures.orEmpty().none { it.name == WATCH_ONLY }) throw TroubleException(Trouble.BAD_FILE, "not for watches")
            return WatchApk(file, info.longVersionCode, info.applicationInfo?.minSdkVersion ?: Build.VERSION_CODES.R)
        }

        @Suppress("DEPRECATION")
        private const val SIGNERS = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES

        @Suppress("DEPRECATION")
        @RequiresApi(28)
        private fun signers(info: PackageInfo): Set<Signature> =
            (info.signingInfo?.apkContentsSigners ?: info.signatures).orEmpty().toSet()
    }
}
