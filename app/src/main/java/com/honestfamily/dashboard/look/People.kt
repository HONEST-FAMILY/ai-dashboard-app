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

    private val known = HashMap<String, Pair<Long, String>?>()
    private val firms = HashMap<Long, String?>()

    fun count(): Int = read.count(ContactsContract.Contacts.CONTENT_URI, ContactsContract.Contacts._ID, Where())?.first ?: 0

    fun find(who: Who): List<Person> {
        if (!allowed) return emptyList()
        val found = LinkedHashMap<Long, Rough>()
        val family = ArrayList<Rough>()
        fun offer(id: Long, name: String, score: Double, by: String) {
            if (score >= NameMatch.LEAST && score > (found[id]?.score ?: 0.0)) found[id] = Rough(id, name, score, by)
        }
        who.phones.forEach { phone -> owners(phone).forEach { (id, name) -> offer(id, name, 1.0, "phone") } }
        val said = who.names.map { Called.of(it) }.filter { it.whole.isNotEmpty() }
        if (said.isNotEmpty()) {
            val nicknames = HashMap<Long, Called>()
            val companies = HashMap<Long, Called>()
            read.rows(
                ContactsContract.Data.CONTENT_URI,
                listOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DATA4),
                Where().and("${ContactsContract.Data.MIMETYPE} IN (?, ?)", Nickname.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE),
            ) { row ->
                val company = row.getString(1) == Organization.CONTENT_ITEM_TYPE
                val more = listOfNotNull(row.getString(2), if (company) row.getString(3) else null).joinToString(" ")
                if (more.isNotBlank()) (if (company) companies else nicknames).merge(row.getLong(0), Called.of(more), Called::plus)
                true
            }
            read.rows(ContactsContract.Contacts.CONTENT_URI, listOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)) { row ->
                val id = row.getLong(0)
                val name = row.getString(1).orEmpty()
                if (name.isNotBlank()) {
                    val saved = Called.of(name)
                    offer(id, name, said.maxOf { NameMatch.score(it, saved, nicknames[id], companies[id]) }, "name")
                    said.maxOf { NameMatch.family(it, saved, companies[id]) }.takeIf { it > 0 }?.let { family.add(Rough(id, name, it, "name")) }
                }
                true
            }
        }
        if (found.values.none { it.score >= NameMatch.STRONG }) {
            family.forEach { offer(it.id, it.name, it.score, it.by) }
        } else if (said.isNotEmpty() && said.all { it.rank != null }) {
            found.values.removeAll { it.score < NameMatch.SHORTENED }
        }
        val close = found.values.sortedByDescending { it.score }
        val least = close.getOrNull(CLOSE - 1)?.score ?: 0.0
        return people(close.filter { it.score >= least })
    }

    fun named(said: Needles): Set<String> {
        if (!allowed || said.empty) return emptySet()
        val ids = HashSet<Long>()
        read.rows(
            ContactsContract.Contacts.CONTENT_URI,
            listOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
            Where().like(listOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY), said.likes()),
        ) { row ->
            if (said.inside(row.getString(1))) ids.add(row.getLong(0))
            ids.size < MANY
        }
        read.rows(
            ContactsContract.Data.CONTENT_URI,
            listOf(ContactsContract.Data.CONTACT_ID, Organization.COMPANY),
            Where().and("${ContactsContract.Data.MIMETYPE} = ?", Organization.CONTENT_ITEM_TYPE).like(listOf(Organization.COMPANY), said.likes()),
        ) { row ->
            if (said.inside(row.getString(1))) ids.add(row.getLong(0))
            ids.size < MANY
        }
        val phones = HashSet<String>()
        if (ids.isNotEmpty()) {
            read.rows(Phone.CONTENT_URI, listOf(Phone.NUMBER), Where().among(Phone.CONTACT_ID, ids)) { row -> phones.add(PhoneNumbers.normalize(row.getString(0))) || true }
        }
        return phones - ""
    }

    fun name(phone: String): String? = owner(phone)?.second

    fun company(phone: String): String? {
        val id = owner(phone)?.first ?: return null
        if (id !in firms) firms[id] = companies(listOf(id))[id]
        return firms[id]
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

    private fun owner(phone: String): Pair<Long, String>? {
        if (!allowed || phone.isEmpty() || phone.any { it.isLetter() }) return null
        if (phone !in known) known[phone] = owners(phone).firstOrNull()
        return known[phone]
    }

    private fun owners(phone: String): List<Pair<Long, String>> {
        val number = PhoneNumbers.normalize(phone).ifEmpty { return emptyList() }
        return owners(number, number).ifEmpty { if (number.startsWith("0")) owners(KOREA + number.drop(1), number) else emptyList() }
    }

    private fun owners(written: String, number: String): List<Pair<Long, String>> {
        val found = ArrayList<Pair<Long, String>>()
        read.rows(
            Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(written)),
            listOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.NUMBER),
        ) { row ->
            val name = row.getString(1)
            if (!name.isNullOrBlank() && PhoneNumbers.normalize(row.getString(2)) == number) found.add(row.getLong(0) to name)
            true
        }
        return found.distinctBy { it.first }
    }

    private fun companies(ids: List<Long>): Map<Long, String> {
        val found = HashMap<Long, String>()
        read.rows(
            ContactsContract.Data.CONTENT_URI,
            listOf(ContactsContract.Data.CONTACT_ID, Organization.COMPANY, Organization.TITLE),
            Where().and("${ContactsContract.Data.MIMETYPE} = ?", Organization.CONTENT_ITEM_TYPE).among(ContactsContract.Data.CONTACT_ID, ids),
        ) { row ->
            val company = listOfNotNull(row.getString(1), row.getString(2)).filter { it.isNotBlank() }.joinToString(" ")
            if (company.isNotEmpty()) found.putIfAbsent(row.getLong(0), company)
            true
        }
        return found
    }

    private fun people(rough: List<Rough>): List<Person> {
        if (rough.isEmpty()) return emptyList()
        val ids = rough.map { it.id }
        val phones = HashMap<Long, LinkedHashSet<String>>()
        read.rows(Phone.CONTENT_URI, listOf(Phone.CONTACT_ID, Phone.NUMBER), Where().among(Phone.CONTACT_ID, ids), "${Phone.IS_SUPER_PRIMARY} DESC, ${Phone._ID} ASC") { row ->
            PhoneNumbers.normalize(row.getString(1)).takeIf { it.isNotEmpty() }?.let { phones.getOrPut(row.getLong(0)) { LinkedHashSet() }.add(it) }
            true
        }
        val companies = companies(ids)
        val kept = LinkedHashMap<String, MutableList<Person>>()
        for (one in rough) {
            val person = Person(one.id, one.name, companies[one.id], phones[one.id].orEmpty().toList(), one.score, one.by)
            val same = kept.getOrPut(Called.of(person.name).whole) { ArrayList() }
            val twin = same.isNotEmpty() && (person.phones.isEmpty() || same.any { it.phones.any { phone -> phone in person.phones } })
            if (!twin) same.add(person)
        }
        return kept.values.flatten()
    }

    companion object {
        const val MOST = 6
        const val FEW = 24
        private const val KOREA = "+82"
        private const val CLOSE = 12
        private const val MANY = 60
    }
}
