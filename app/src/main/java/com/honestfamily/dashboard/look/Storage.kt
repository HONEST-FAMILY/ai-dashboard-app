package com.honestfamily.dashboard.look

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.Locale

class Photo(val id: Long, val at: Long, val name: String, val folder: String, val album: String, val wide: Int, val high: Int, val size: Long)

class Paper(val id: Long, val at: Long, val name: String, val folder: String, val size: Long, val mime: String)

class Storage(private val read: Reader) {
    fun photos(ask: Ask): Pair<List<Photo>, Pair<Int, Long?>> {
        val words = Needles(ask.words.map { Folders.real(it) })
        val found = ArrayList<Photo>()
        var count = 0
        var newest: Long? = null
        val where = Where()
        val taken = MediaStore.Images.ImageColumns.DATE_TAKEN
        val added = MediaStore.MediaColumns.DATE_ADDED
        val until = if (ask.to == Long.MAX_VALUE) ask.to else ask.to / 1000
        where.and("(($taken >= ? AND $taken <= ?) OR ($added >= ? AND $added <= ?))", ask.from, ask.to, ask.from / 1000, until)
        read.rows(IMAGES, PHOTO_COLUMNS, where, "$added DESC") { row ->
            val path = path(row.getString(7))
            val album = Folders.album(path)
            val at = Folders.moment(album, row.getLong(1), row.getLong(2) * 1000)
            if (at in ask.period && (ask.album == Ask.ANY || ask.album == album)) {
                count++
                newest = maxOf(newest ?: 0L, at)
                val name = row.getString(3).orEmpty()
                if (words.inside("$path/$name")) {
                    found.add(Photo(row.getLong(0), at, name, path.substringAfterLast('/'), album, row.getInt(4), row.getInt(5), row.getLong(6)))
                }
            }
            true
        }
        return found.sortedByDescending { it.at }.take(ask.limit) to (count to newest)
    }

    fun papers(ask: Ask): Pair<List<Paper>, Pair<Int, Long?>> {
        val words = Needles(ask.words.map { Folders.real(it) })
        val found = ArrayList<Paper>()
        var count = 0
        var newest: Long? = null
        val added = MediaStore.MediaColumns.DATE_ADDED
        val where = Where().span(added, ask.from / 1000, if (ask.to == Long.MAX_VALUE) ask.to else ask.to / 1000)
        read.rows(FILES, PAPER_COLUMNS, where, "$added DESC") { row ->
            val path = path(row.getString(5))
            val name = row.getString(2).orEmpty()
            val mime = row.getString(4).orEmpty()
            val at = row.getLong(1) * 1000
            if (at in ask.period && Folders.received(path, name, mime) && (ask.ext.isEmpty() || name.substringAfterLast('.', "").lowercase(Locale.ROOT) in ask.ext)) {
                count++
                newest = maxOf(newest ?: 0L, at)
                if (found.size < ask.limit && words.inside("$path/$name")) found.add(Paper(row.getLong(0), at, name, path, row.getLong(3), mime))
            }
            true
        }
        return found to (count to newest)
    }

    private fun path(raw: String?): String {
        val text = raw.orEmpty().trimEnd('/')
        return if (Build.VERSION.SDK_INT >= 29) text else text.substringBeforeLast('/').substringAfter("/storage/emulated/0/")
    }

    companion object {
        private val IMAGES: Uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val FILES: Uri = MediaStore.Files.getContentUri("external")
        private val PLACE = if (Build.VERSION.SDK_INT >= 29) MediaStore.MediaColumns.RELATIVE_PATH else MediaStore.MediaColumns.DATA
        private val PHOTO_COLUMNS = listOf(
            MediaStore.MediaColumns._ID, MediaStore.Images.ImageColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT, MediaStore.MediaColumns.SIZE, PLACE,
        )
        private val PAPER_COLUMNS = listOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.MIME_TYPE, PLACE,
        )
    }
}

object Folders {
    const val CAMERA = "camera"
    const val SCREENSHOT = "screenshot"
    const val OTHER = "other"
    private val MEDIA = listOf("DCIM", "Pictures", "Movies", "Music", "Recordings", "Ringtones", "Alarms", "Notifications", "Podcasts", "Audiobooks", "Call")
    private val CAMERAS = listOf("DCIM/Camera", "DCIM/1", "DCIM/Expert")
    private val HALF = setOf("crdownload", "tmp", "part", "partial", "download")
    private val NICKNAMES = mapOf(
        "카카오톡" to "KakaoTalk", "카톡" to "KakaoTalk", "카카오" to "Kakao", "다운로드" to "Download", "내려받기" to "Download",
        "스크린샷" to "Screenshots", "캡처" to "Screenshots", "캡쳐" to "Screenshots", "카메라" to "Camera", "인스타그램" to "Instagram", "인스타" to "Instagram",
    )

    fun real(word: String): String = NICKNAMES[Needles.pack(word)] ?: word

    fun album(path: String): String = when {
        path.contains("screenshot", ignoreCase = true) || path.contains("스크린샷") -> SCREENSHOT
        path.equals("DCIM", ignoreCase = true) || CAMERAS.any { path.startsWith(it, ignoreCase = true) } -> CAMERA
        else -> OTHER
    }

    fun moment(album: String, taken: Long, added: Long): Long = if (album != OTHER && taken > 0 || added <= 0) taken else added

    fun received(path: String, name: String, mime: String): Boolean {
        val top = path.substringBefore('/')
        if (name.isEmpty() || name.startsWith(".") || mime.isEmpty() || top == "Android" || path.split('/').any { it.startsWith(".") }) return false
        if (name.substringAfterLast('.', "").lowercase(Locale.ROOT) in HALF) return false
        if (top == "Download" || top == "Documents") return true
        return !mime.startsWith("image/") && !mime.startsWith("audio/") && !mime.startsWith("video/") && (top !in MEDIA || mime.startsWith("application/pdf"))
    }
}

object Opening {
    const val PHOTO_SIDE = 1_600
    const val MOST = 10L * 1024 * 1024
    private const val QUALITY = 85

    class About(val uri: Uri, val name: String, val mime: String, val size: Long)

    fun kind(ref: String): String? = when (ref.substringBefore(':')) {
        "rec" -> "recordings"
        "img" -> "photos"
        "file" -> "files"
        "part", "ft" -> "messages"
        else -> null
    }

    fun about(context: Context, ref: String): About? {
        val id = ref.substringAfter(':').toLongOrNull() ?: return null
        return when (ref.substringBefore(':')) {
            "rec" -> media(context, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), "audio/mp4")
            "img" -> media(context, ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id), "image/jpeg")
            "file" -> media(context, ContentUris.withAppendedId(Storage.FILES, id), "application/octet-stream")
            "part" -> part(context, id)
            "ft" -> chat(context, id)
            else -> null
        }
    }

    fun source(context: Context, ref: String): LookFile? {
        val about = about(context, ref) ?: return null
        return LookFile(ref, about.name, about.mime, about.size) { stream(context, about.uri) }
    }

    fun stream(context: Context, uri: Uri): InputStream =
        if (uri.scheme == "file") File(uri.path!!).inputStream() else context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException(uri.toString())

    fun photo(context: Context, ref: String, about: About): LookFile? {
        val bitmap = decode(context, about.uri)?.let { onWhite(it) } ?: return null
        val bytes = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, bytes)
        bitmap.recycle()
        val made = bytes.toByteArray()
        return LookFile(ref, about.name.substringBeforeLast('.') + ".jpg", "image/jpeg", made.size.toLong()) { ByteArrayInputStream(made) }
    }

    fun fit(wide: Int, high: Int): Pair<Int, Int> {
        val long = maxOf(wide, high)
        if (long <= PHOTO_SIDE) return wide to high
        return maxOf(1, (wide.toLong() * PHOTO_SIDE / long).toInt()) to maxOf(1, (high.toLong() * PHOTO_SIDE / long).toInt())
    }

    private fun onWhite(bitmap: Bitmap): Bitmap {
        if (!bitmap.hasAlpha()) return bitmap
        val flat = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply {
            drawColor(Color.WHITE)
            drawBitmap(bitmap, 0f, 0f, null)
        }
        bitmap.recycle()
        return flat
    }

    private fun decode(context: Context, uri: Uri): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = if (uri.scheme == "file") ImageDecoder.createSource(File(uri.path!!)) else ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val (wide, high) = fit(info.size.width, info.size.height)
                decoder.setTargetSize(wide, high)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setOnPartialImageListener { true }
            }
        } else {
            stream(context, uri).use { BitmapFactory.decodeStream(it) }?.let { whole ->
                val (wide, high) = fit(whole.width, whole.height)
                if (wide == whole.width && high == whole.height) whole else Bitmap.createScaledBitmap(whole, wide, high, true)
            }
        }
    } catch (e: Exception) {
        null
    }

    private fun media(context: Context, uri: Uri, usual: String): About? =
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.SIZE), null, null, null)?.use { row ->
            if (!row.moveToFirst()) return@use null
            About(uri, row.getString(0) ?: uri.lastPathSegment.orEmpty(), row.getString(1) ?: usual, length(context, uri) ?: row.getLong(2))
        }

    private fun part(context: Context, id: Long): About? {
        val uri = Messages.part(id)
        return context.contentResolver.query(Messages.PARTS, arrayOf("ct", "cl", "name", "fn"), "_id = ?", arrayOf(id.toString()), null)?.use { row ->
            if (!row.moveToFirst()) return@use null
            val mime = row.getString(0)?.lowercase(Locale.ROOT) ?: "image/jpeg"
            val name = (1..3).mapNotNull { row.getString(it) }.firstOrNull { it.isNotBlank() && it.contains('.') } ?: "message_$id.${mime.substringAfter('/').replace("jpeg", "jpg")}"
            About(uri, name, mime, length(context, uri) ?: 0L)
        }
    }

    private fun chat(context: Context, id: Long): About? {
        val table = ContentUris.withAppendedId(Messages.CHAT_FILES, id)
        return context.contentResolver.query(Messages.CHAT_FILES, null, "_id = ?", arrayOf(id.toString()), null)?.use { row ->
            if (!row.moveToFirst()) return@use null
            fun text(name: String) = row.getColumnIndex(name).takeIf { it >= 0 }?.let { row.getString(it) }?.takeIf { it.isNotBlank() }
            val path = text("file_path")
            val uri = when {
                path == null -> table
                path.startsWith("content:") -> Uri.parse(path)
                else -> Uri.fromFile(File(path))
            }
            About(uri, text("file_name") ?: "chat_$id.jpg", text("content_type") ?: "image/jpeg", length(context, uri) ?: text("file_size")?.toLongOrNull() ?: 0L)
        }
    }

    private fun length(context: Context, uri: Uri): Long? = try {
        if (uri.scheme == "file") {
            File(uri.path!!).length().takeIf { it > 0 }
        } else {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { file ->
                file.length.takeIf { it >= 0 } ?: file.parcelFileDescriptor.statSize.takeIf { it >= 0 }
            }
        }
    } catch (e: Exception) {
        null
    }
}
