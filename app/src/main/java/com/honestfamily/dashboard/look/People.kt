package com.honestfamily.dashboard.look

import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.honestfamily.dashboard.PhoneNumbers

class Person(
    val id: Long,
    val name: String,
    val company: String?,
    val phones: List<String>,
    val score: Double,
    val by: String,
) {
    var last: Long? = null
}

class People(private val read: Reader, private val allowed: Boolean) {
    private class Rough(val id: Long, val name: String, val score: Double, val by: String)

    private val names = HashMap<String, String?>()

    fun count(): Int = read.count(ContactsContract.Contacts.CONTENT_URI, ContactsContract.Contacts._ID, Where())?.first ?: 0

    fun find(who: Who): List<Person> {
        if (!allowed) return emptyList()
        val found = LinkedHashMap<Long, Rough>()
        fun offer(id: Long, name: String, score: Double, by: String) {
            if (score >= NameMatch.LEAST && score > (found[id]?.score ?: 0.0)) found[id] = Rough(id, name, score, by)
        }
        who.phones.forEach { phone -> owners(phone).forEach { (id, name) -> offer(id, name, 1.0, "phone") } }
        val said = who.names.map { Called.of(it) }.filter { it.whole.isNotEmpty() }
        if (said.isNotEmpty()) {
            read.rows(ContactsContract.Contacts.CONTENT_URI, listOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)) { row ->
                val name = row.getString(1).orEmpty()
                if (name.isNotBlank()) {
                    val saved = Called.of(name)
                    offer(row.getLong(0), name, said.maxOf { NameMatch.score(it, saved, null, null) }, "name")
                }
                true
            }
            read.rows(
                ContactsContract.Data.CONTENT_URI,
                listOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DISPLAY_NAME_PRIMARY),
                Where().and("${ContactsContract.Data.MIMETYPE} IN (?, ?)", Nickname.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE),
            ) { row ->
                val more = row.getString(2)
                if (!more.isNullOrBlank()) {
                    val name = row.getString(3).orEmpty()
                    val other = Called.of(more)
                    val company = row.getString(1) == Organization.CONTENT_ITEM_TYPE
                    val saved = if (company && name.isNotBlank()) Called.of(name) else null
                    val score = said.maxOf { if (company) NameMatch.score(it, saved, null, other) else NameMatch.score(it, null, other, null) }
                    offer(row.getLong(0), name.ifBlank { more }, score, "name")
                }
                true
            }
        }
        return people(found.values.sortedByDescending { it.score }.take(CLOSE))
    }

    fun name(phone: String): String? {
        if (!allowed || phone.isEmpty() || phone.any { it.isLetter() }) return null
        return names.getOrPut(phone) { owners(phone).firstOrNull()?.second }
    }

    fun phones(name: String): List<String> {
        if (!allowed || name.isBlank()) return emptyList()
        val found = LinkedHashMap<Long, MutableSet<String>>()
        read.rows(Phone.CONTENT_URI, listOf(Phone.CONTACT_ID, Phone.NUMBER), Where().and("${Phone.DISPLAY_NAME_PRIMARY} = ?", name)) { row ->
            found.getOrPut(row.getLong(0)) { LinkedHashSet() }.add(PhoneNumbers.normalize(row.getString(1)))
            true
        }
        return found.values.singleOrNull()?.toList().orEmpty()
    }

    private fun owners(phone: String): List<Pair<Long, String>> {
        val number = PhoneNumbers.normalize(phone).ifEmpty { return emptyList() }
        val found = ArrayList<Pair<Long, String>>()
        read.rows(
            Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
            listOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.NUMBER),
        ) { row ->
            val name = row.getString(1)
            if (!name.isNullOrBlank() && PhoneNumbers.normalize(row.getString(2)) == number) found.add(row.getLong(0) to name)
            true
        }
        return found.distinctBy { it.first }
    }

    private fun people(rough: List<Rough>): List<Person> {
        if (rough.isEmpty()) return emptyList()
        val ids = rough.map { it.id }
        val phones = HashMap<Long, LinkedHashSet<String>>()
        read.rows(Phone.CONTENT_URI, listOf(Phone.CONTACT_ID, Phone.NUMBER), Where().among(Phone.CONTACT_ID, ids), "${Phone.IS_SUPER_PRIMARY} DESC, ${Phone._ID} ASC") { row ->
            PhoneNumbers.normalize(row.getString(1)).takeIf { it.isNotEmpty() }?.let { phones.getOrPut(row.getLong(0)) { LinkedHashSet() }.add(it) }
            true
        }
        val companies = HashMap<Long, String>()
        read.rows(
            ContactsContract.Data.CONTENT_URI,
            listOf(ContactsContract.Data.CONTACT_ID, Organization.COMPANY, Organization.TITLE),
            Where().and("${ContactsContract.Data.MIMETYPE} = ?", Organization.CONTENT_ITEM_TYPE).among(ContactsContract.Data.CONTACT_ID, ids),
        ) { row ->
            val company = listOfNotNull(row.getString(1), row.getString(2)).filter { it.isNotBlank() }.joinToString(" ")
            if (company.isNotEmpty()) companies.putIfAbsent(row.getLong(0), company)
            true
        }
        val kept = ArrayList<Person>()
        for (one in rough) {
            val person = Person(one.id, one.name, companies[one.id], phones[one.id].orEmpty().toList(), one.score, one.by)
            val twin = kept.any { Called.of(it.name).whole == Called.of(person.name).whole && (person.phones.isEmpty() || it.phones.any { phone -> phone in person.phones }) }
            if (!twin) kept.add(person)
        }
        return kept
    }

    companion object {
        const val MOST = 6
        private const val CLOSE = 12
    }
}
