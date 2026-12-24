package com.honestfamily.dashboard.look

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentProvider
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.res.Resources
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.MediaStore
import android.provider.Telephony
import android.util.Base64
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

class LookProbe : ContentProvider() {
    private val app: Context get() = context!!

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val input = File(app.filesDir, "probe-in")
        val said = if (arg == "in") JSONObject(input.readText()) else JSONObject()
        val id = Binder.clearCallingIdentity()
        val made = try {
            when (method) {
                "fill" -> fill(said)
                "crowd" -> crowd(said)
                "wipe" -> wipe()
                "look" -> look(said)
                "source" -> source(said)
                "field" -> JSONObject().put("field", PhoneLook.field(app)).put("on", JSONArray(LookPermissions.ALL.filter { LookPermissions.granted(app, it) }))
                "threads" -> threads()
                "veil" -> veil(said)
                "store" -> JSONObject().also { LookNotes.store(app) }
                "chat" -> JSONObject().also { FakeChat.mode = said.getString("mode") }
                else -> JSONObject().put("error", method)
            }
        } catch (e: Throwable) {
            JSONObject().put("error", Log.getStackTraceString(e))
        } finally {
            Binder.restoreCallingIdentity(id)
        }
        File(app.filesDir, "probe-out").writeText(made.toString())
        return Bundle().apply { putString("done", method) }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(File(app.filesDir, uri.lastPathSegment!!), ParcelFileDescriptor.parseMode(mode))

    private fun later(one: JSONObject) = thread {
        SystemClock.sleep(one.getLong("ms"))
        val made = app.contentResolver.insert(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, one.getString("file"))
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Recordings/Call")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            },
        )!!
        app.contentResolver.openOutputStream(made)!!.use { it.write(Base64.decode(one.getString("bytes"), Base64.DEFAULT)) }
        app.contentResolver.update(made, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    }

    private fun look(said: JSONObject): JSONObject {
        said.optJSONObject("later")?.let { later(it) }
        val answer = PhoneLook.answer(app, said.getJSONObject("look"), said.optBoolean("locked"))
        answer.files.forEach { (key, file) -> File(app.filesDir, key).outputStream().use { out -> file.open().use { it.copyTo(out) } } }
        return JSONObject()
            .put("data", answer.data)
            .put("log", JSONObject(answer.log))
            .put("files", JSONObject(answer.files.mapValues { (_, file) -> JSONObject().put("ref", file.ref).put("name", file.name).put("mime", file.mime).put("size", file.size) }))
    }

    private fun source(said: JSONObject): JSONObject {
        val file = PhoneLook.source(app, said.getString("ref")) ?: return JSONObject().put("missing", true)
        val made = File(app.filesDir, "source")
        made.outputStream().use { out -> file.open().use { it.copyTo(out) } }
        return JSONObject().put("name", file.name).put("mime", file.mime).put("size", file.size).put("real", made.length())
    }

    private fun veil(said: JSONObject): JSONObject {
        val packages = Notices::class.java.getDeclaredField("MESSENGERS").apply { isAccessible = true }.get(null) as MutableSet<String>
        val manager = app.getSystemService(NotificationManager::class.java)
        if (!said.getBoolean("on")) {
            manager.cancel(2919)
            packages.remove(app.packageName)
            return JSONObject()
        }
        packages.add(app.packageName)
        val system = Resources.getSystem()
        val text = system.getString(system.getIdentifier("redacted_notification_message", "string", "android"))
        manager.createNotificationChannel(NotificationChannel("probe", "probe", NotificationManager.IMPORTANCE_DEFAULT))
        manager.notify(2919, Notification.Builder(app, "probe").setSmallIcon(android.R.drawable.ic_dialog_email).setContentTitle("메시지").setContentText(text).build())
        return JSONObject().put("text", text)
    }

    private fun threads(): JSONObject {
        val made = JSONObject()
        for (uri in listOf("content://mms-sms/conversations?simple=true", "content://mms-sms/canonical-addresses", "content://sms", "content://mms", "content://mms/part")) {
            made.put(uri, try {
                app.contentResolver.query(Uri.parse(uri), null, null, null, null)?.use { "${it.count} ${it.columnNames.toList()}" } ?: "nothing"
            } catch (e: Exception) {
                e.toString()
            })
        }
        return made
    }

    private fun wipe(): JSONObject {
        val made = JSONObject()
        for (uri in listOf(Uri.parse("content://sms"), Uri.parse("content://mms"), CallLog.Calls.CONTENT_URI, ContactsContract.RawContacts.CONTENT_URI)) {
            made.put(uri.toString(), app.contentResolver.delete(uri, null, null))
        }
        FakeChat.db.delete("chat", null, null)
        FakeChat.db.delete("ft", null, null)
        return made
    }

    private fun fill(said: JSONObject): JSONObject {
        val began = SystemClock.elapsedRealtime()
        contacts(list(said, "contacts"))
        app.contentResolver.bulkInsert(Uri.parse("content://sms"), list(said, "sms").map { sms(it.getString("phone"), it.getString("text"), it.getLong("at"), it.getInt("type")) }.toTypedArray())
        list(said, "mms").forEach { mms(it) }
        app.contentResolver.bulkInsert(CallLog.Calls.CONTENT_URI, list(said, "calls").map { call(it) }.toTypedArray())
        list(said, "chat").forEach { chat(it) }
        list(said, "ft").forEach { ft(it) }
        return JSONObject().put("ms", SystemClock.elapsedRealtime() - began)
    }

    private fun list(said: JSONObject, name: String): List<JSONObject> {
        val rows = said.optJSONArray(name) ?: return emptyList()
        return (0 until rows.length()).map { rows.getJSONObject(it) }
    }

    private fun texts(rows: JSONArray?): List<String> = if (rows == null) emptyList() else (0 until rows.length()).map { rows.getString(it) }

    private fun sms(phone: String, text: String, at: Long, type: Int) = ContentValues().apply {
        put("address", phone)
        put("body", text)
        put("date", at)
        put("type", type)
        put("read", 1)
        open(this)
    }

    private fun open(values: ContentValues) {
        if (Build.VERSION.SDK_INT >= 37) values.put("restricted", false)
    }

    private fun call(one: JSONObject) = ContentValues().apply {
        put(CallLog.Calls.NUMBER, one.getString("phone"))
        put(CallLog.Calls.NUMBER_PRESENTATION, CallLog.Calls.PRESENTATION_ALLOWED)
        put(CallLog.Calls.DATE, one.getLong("at"))
        put(CallLog.Calls.DURATION, one.getLong("sec"))
        put(CallLog.Calls.TYPE, one.getInt("type"))
        put(CallLog.Calls.NEW, 0)
        one.optString("name").takeIf { it.isNotEmpty() }?.let { put(CallLog.Calls.CACHED_NAME, it) }
    }

    private fun chat(one: JSONObject) {
        FakeChat.db.insertOrThrow("chat", null, ContentValues().apply {
            put("address", one.getString("phone"))
            put("remote_uri", "tel:" + one.getString("phone"))
            put("body", one.getString("text"))
            put("date", one.getLong("at"))
            put("type", one.getInt("type"))
            put("content_type", "text/plain")
        })
    }

    private fun ft(one: JSONObject) {
        FakeChat.db.insertOrThrow("ft", null, ContentValues().apply {
            put("address", one.getString("phone"))
            put("date", one.getLong("at"))
            put("type", one.getInt("type"))
            put("file_path", one.getString("path"))
            put("file_name", one.getString("name"))
            put("file_size", one.getLong("size"))
            put("content_type", "image/jpeg")
        })
    }

    private fun mms(one: JSONObject) {
        val to = texts(one.optJSONArray("to"))
        val out = one.optBoolean("out")
        val from = one.optString("from")
        val party = (if (out) to else listOf(from) + to.filter { it != "01000000000" }).toSet()
        val resolver = app.contentResolver
        val uri = resolver.insert(Uri.parse("content://mms"), ContentValues().apply {
            put("thread_id", Telephony.Threads.getOrCreateThreadId(app, party))
            put("date", one.getLong("at") / 1000)
            put("msg_box", if (out) 2 else 1)
            put("m_type", one.optInt("kind", if (out) 128 else 132))
            put("read", 1)
            put("ct_t", "application/vnd.wap.multipart.related")
            open(this)
            one.optString("sub").takeIf { it.isNotEmpty() }?.let {
                put("sub", String(it.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1))
                put("sub_cs", 106)
            }
            one.optString("tr").takeIf { it.isNotEmpty() }?.let { put("tr_id", it) }
        })!!
        val id = ContentUris.parseId(uri)
        fun address(phone: String, type: Int) = resolver.insert(Uri.parse("content://mms/$id/addr"), ContentValues().apply {
            put("address", phone)
            put("type", type)
            put("charset", 106)
        })
        address(if (out) "insert-address-token" else from, 137)
        to.forEach { address(it, 151) }
        list(one, "parts").forEachIndexed { at, part ->
            val made = resolver.insert(Uri.parse("content://mms/$id/part"), ContentValues().apply {
                put("ct", part.getString("ct"))
                put("seq", at)
                put("cl", part.optString("name", "part$at"))
                part.optString("text").takeIf { it.isNotEmpty() }?.let {
                    put("text", it)
                    put("chset", 106)
                }
            })!!
            part.optString("bytes").takeIf { it.isNotEmpty() }?.let { bytes ->
                resolver.openOutputStream(made)!!.use { it.write(Base64.decode(bytes, Base64.DEFAULT)) }
            }
        }
    }

    private fun contacts(people: List<JSONObject>, quick: Boolean = false) {
        people.chunked(40).forEach { some ->
            val work = ArrayList<ContentProviderOperation>()
            some.forEach { one ->
                val at = work.size
                fun add(mime: String, vararg values: Pair<String, Any?>) {
                    val made = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, at)
                        .withValue(ContactsContract.Data.MIMETYPE, mime)
                    values.forEach { made.withValue(it.first, it.second) }
                    work.add(made.build())
                }
                work.add(
                    ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                        .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                        .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                        .withValue(ContactsContract.RawContacts.AGGREGATION_MODE, if (quick) ContactsContract.RawContacts.AGGREGATION_MODE_DISABLED else ContactsContract.RawContacts.AGGREGATION_MODE_DEFAULT)
                        .withYieldAllowed(true).build()
                )
                one.optString("name").takeIf { it.isNotEmpty() }?.let { add(StructuredName.CONTENT_ITEM_TYPE, StructuredName.DISPLAY_NAME to it, StructuredName.GIVEN_NAME to it) }
                texts(one.optJSONArray("phones")).forEach { add(Phone.CONTENT_ITEM_TYPE, Phone.NUMBER to it, Phone.TYPE to Phone.TYPE_MOBILE) }
                one.optString("nickname").takeIf { it.isNotEmpty() }?.let { add(Nickname.CONTENT_ITEM_TYPE, Nickname.NAME to it) }
                one.optString("org").takeIf { it.isNotEmpty() }?.let { add(Organization.CONTENT_ITEM_TYPE, Organization.COMPANY to it, Organization.TITLE to one.optString("title").ifEmpty { null }) }
            }
            app.contentResolver.applyBatch(ContactsContract.AUTHORITY, work)
        }
    }

    private fun crowd(said: JSONObject): JSONObject {
        val began = SystemClock.elapsedRealtime()
        val people = said.getInt("people")
        val letters = said.getInt("letters")
        val now = said.getLong("now")
        val family = "김이박최정강조윤장임한오서신권황안송류홍"
        val first = "민서지하도예준소수현유가은태윤재승우나라채원"
        val second = "준서연우진현아율호빈영희석훈린경미선주은"
        fun name(at: Int) = "${family[at % family.length]}${first[at / 7 % first.length]}${second[at / 3 % second.length]}"
        fun phone(at: Int) = "0107%07d".format(at * 7919L % 10_000_000)
        contacts((0 until people).map { JSONObject().put("name", name(it) + if (it % 9 == 0) " 과장" else "").put("phones", JSONArray(listOf(phone(it)))) }, true)
        val contactsMs = SystemClock.elapsedRealtime() - began
        val words = listOf("내일 회의 몇 시인가요", "자료 보내 드렸어요", "네 알겠습니다", "[Web발신]\n[한빛카드] 승인 12,300원", "택배가 도착했어요", "확인 부탁드려요")
        (0 until letters).chunked(1_000).forEach { some ->
            app.contentResolver.bulkInsert(
                Uri.parse("content://sms"),
                some.map { sms(phone(it % (people * 2)), "${words[it % words.size]} $it", now - it * 600_000L - 86_400_000L, if (it % 3 == 0) 2 else 1) }.toTypedArray(),
            )
        }
        val lettersMs = SystemClock.elapsedRealtime() - began
        (0 until said.optInt("photos")).forEach { at ->
            mms(
                JSONObject().put("from", phone(people * 2 + at % 400)).put("to", JSONArray(listOf("01000000000"))).put("at", now - at * 3_000_000L - 86_400_000L)
                    .put("parts", JSONArray(listOf(JSONObject().put("ct", "text/plain").put("text", "긴 문자 $at 번 " + "가나다라 ".repeat(60)))))
            )
        }
        FakeChat.db.beginTransaction()
        (0 until said.optInt("chats")).forEach { at ->
            FakeChat.db.insertOrThrow("chat", null, ContentValues().apply {
                put("thread_id", at % 300)
                put("address", phone(at % 300))
                put("body", "채팅으로 온 글 $at 번이에요. ${words[at % words.size]}")
                put("date", now - at * 1_700_000L - 90_000_000L)
                put("type", if (at % 3 == 0) 2 else 1)
            })
        }
        FakeChat.db.setTransactionSuccessful()
        FakeChat.db.endTransaction()
        return JSONObject().put("contacts_ms", contactsMs).put("letters_ms", lettersMs).put("ms", SystemClock.elapsedRealtime() - began)
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = 0
}
