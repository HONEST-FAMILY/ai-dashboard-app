package com.honestfamily.dashboard.watch

import android.app.Application
import android.net.ssl.SSLSockets
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

class WatchInstallModel(app: Application) : AndroidViewModel(app) {
    enum class Page { HOME, SAME_WIFI, OPTIONS, SWITCHES, WIRELESS, NEW_DEVICE, CODE, PORT, WORKING, DONE, TROUBLE }
    enum class Stage(val from: Int, val to: Int) { LINK(0, 8), DOWNLOAD(8, 38), SEND(38, 88), FINISH(88, 96), OPEN(96, 100) }
    class Outcome(val fresh: Boolean, val opened: Boolean, val switchedOff: Boolean, val first: Boolean)

    private data class Place(val address: InetAddress, val port: Int, val typed: Boolean = false)
    private class Cancelled : RuntimeException()

    var listener: (() -> Unit)? = null
    var page = Page.HOME
        private set
    var known: KnownWatch? = null
        private set
    var updating = false
        private set
    var code = ""
        private set
    var codeWrong = false
        private set
    var byHand = false
        private set
    var waiting = false
        private set
    var seesWireless = false
        private set
    var stage = Stage.LINK
        private set
    var trouble: Trouble? = null
        private set
    var outcome: Outcome? = null
        private set

    val phoneReady: Boolean get() = network.ready
    val prefix: String get() = network.prefix
    val likelyAddress: String get() = known?.address?.takeIf { WatchSpot.address(it)?.let(network::near) == true } ?: network.prefix
    val seesPairing: Boolean get() = pairing() != null
    val progress: Int get() = stage.from + (stage.to - stage.from) * percent / 100

    private val app: Application get() = getApplication()
    private val handler = Handler(Looper.getMainLooper())
    private val network = WatchNetwork(app, ::note)
    private val finder = WatchFinder(app, ::note) { onSeen() }
    private val worker = Executors.newCachedThreadPool()
    private val turn = AtomicInteger()
    private val visit = AtomicInteger()
    private val notes = ArrayDeque<String>()
    private val gone: MutableSet<Place> = ConcurrentHashMap.newKeySet()
    private var visible = false
    private var paired = false
    private var percent = 0
    private var loading: Future<WatchApk>? = null
    private var loadedAt = 0L

    @Volatile
    private var blind = false

    @Volatile
    private var loaded = 0

    @Volatile
    private var line: Closeable? = null

    @Volatile
    private var aim: InetAddress? = null

    @Volatile
    private var leftOn: Place? = null

    @Volatile
    private var pairedAt = -KEY_SETTLES

    private val giveUpLooking = Runnable {
        if (page == Page.CODE && !seesPairing) {
            blind = true
            byHand = true
            waiting = false
            tell()
        }
    }

    init {
        note("phone ${Build.MODEL} android ${Build.VERSION.SDK_INT}")
        if (Build.VERSION.SDK_INT < 31) {
            trouble = Trouble.PHONE_TOO_OLD
            page = Page.TROUBLE
        } else {
            known = KnownWatch.read(app)
            leftOn = owed.getAndSet(null)
            WatchApk.clear(app)
        }
    }

    fun begin() {
        updating = false
        paired = false
        load()
        go(Page.SAME_WIFI)
    }

    fun update() {
        val watch = known ?: return begin()
        updating = true
        load()
        work {
            if (!network.ready) throw TroubleException(Trouble.NO_WIFI, "before looking")
            val place = glance(watch, 4_000)
            if (place != null) return@work install(watch, place)
            if (vpnBlocks()) throw TroubleException(Trouble.VPN_ON, "looking for ${watch.address}")
            settle { go(Page.WIRELESS) }
        }
    }

    fun comeBack(to: Page, wasUpdating: Boolean) {
        if (page != Page.HOME || to !in STEPS) return
        if (wasUpdating) return update()
        if (known?.at == 0L) return
        load()
        go(if (to == Page.CODE) Page.NEW_DEVICE else to)
    }

    fun next() {
        when (page) {
            Page.SAME_WIFI -> go(Page.OPTIONS)
            Page.OPTIONS -> go(Page.SWITCHES)
            Page.SWITCHES -> go(Page.WIRELESS)
            Page.WIRELESS -> if (updating) resume() else go(Page.NEW_DEVICE)
            Page.NEW_DEVICE -> go(Page.CODE)
            else -> Unit
        }
    }

    fun back(): Boolean {
        when (page) {
            Page.HOME, Page.DONE -> return false
            Page.SAME_WIFI -> go(Page.HOME)
            Page.OPTIONS -> go(Page.SAME_WIFI)
            Page.SWITCHES -> go(Page.OPTIONS)
            Page.WIRELESS -> go(if (updating) Page.HOME else Page.SWITCHES)
            Page.NEW_DEVICE, Page.PORT -> go(Page.WIRELESS)
            Page.CODE -> go(Page.NEW_DEVICE)
            Page.WORKING -> {
                cancel()
                go(Page.HOME)
            }
            Page.TROUBLE -> if (trouble == Trouble.PHONE_TOO_OLD) return false else go(Page.HOME)
        }
        return true
    }

    fun retry() {
        val linked = updating || paired
        when (trouble) {
            Trouble.WRONG_CODE, Trouble.CODE_CLOSED, Trouble.FORGOTTEN, Trouble.NOT_A_WATCH -> {
                updating = false
                paired = false
                load()
                go(Page.NEW_DEVICE)
            }
            Trouble.WRONG_ADDRESS, Trouble.NO_PORT -> go(if (linked) Page.PORT else Page.CODE)
            Trouble.SWITCHED_OFF -> {
                updating = known != null
                go(Page.WIRELESS)
            }
            Trouble.OTHER_MAKER -> known?.let { watch ->
                work {
                    val place = locate(watch)
                    session(place) { it.remove() }
                    install(watch, place)
                }
            }
            Trouble.NO_WIFI, Trouble.VPN_ON -> if (updating) update() else if (paired) resume() else go(Page.NEW_DEVICE)
            else -> if (linked) resume() else go(Page.NEW_DEVICE)
        }
    }

    fun typeCode(text: String) {
        if (text == code) return
        code = text
        codeWrong = false
        waiting = false
        if (code.length == CODE_SIZE && (!byHand || seesPairing)) pair("", "") else tell()
    }

    fun pair(address: String, port: String): Boolean {
        if (page != Page.CODE || code.length != CODE_SIZE) return false
        val place = pairing() ?: place(address, port)?.copy(typed = true)
        if (place == null) {
            waiting = !byHand
            tell()
            return false
        }
        val typed = code
        updating = false
        paired = false
        work {
            val service = introduce(place, typed)
            pairedAt = SystemClock.elapsedRealtime()
            note("paired with $service")
            val watch = KnownWatch(service, "", place.address.hostAddress.orEmpty(), 0)
            remember(watch)
            settle { paired = true }
            install(watch, locate(watch, true))
        }
        return true
    }

    private fun introduce(place: Place, code: String): String = try {
        open(place, Trouble.CODE_CLOSED).use { AdbPairing(key(), owner(), ::channelSecret).pair(it, code) }
    } catch (e: TroubleException) {
        if (place.typed || (e.trouble != Trouble.CODE_CLOSED && e.trouble != Trouble.WRONG_ADDRESS)) throw e
        gone.add(place)
        throw TroubleException(Trouble.CODE_CLOSED, e.message, e)
    }

    fun connect(address: String, port: String): Boolean {
        val watch = known ?: return false
        val place = place(address, port)?.copy(typed = true) ?: return false
        work { install(watch, place) }
        return true
    }

    fun report(): String = synchronized(notes) { notes.joinToString("\n") }

    fun shown() {
        visible = true
        look()
    }

    fun hidden() {
        visible = false
        look()
    }

    override fun onCleared() {
        cancel()
        handler.removeCallbacksAndMessages(null)
        finder.stop()
        worker.shutdownNow()
        WatchApk.clear(app)
        leftOn?.let {
            owed.set(it)
            thread { switchOff(it) }
        }
    }

    private fun switchOff(place: Place) {
        try {
            AdbConnection.open(network.open(place.address, place.port, Trouble.SWITCHED_OFF), key()).use {
                if (owed.compareAndSet(place, null)) {
                    WatchTalk(it, ::note).switchOff()
                    note("switched off on leaving")
                }
            }
        } catch (e: Exception) {
            note("left on: ${e.message}")
        }
    }

    private fun resume() {
        val watch = known ?: return go(Page.NEW_DEVICE)
        work { install(watch, locate(watch)) }
    }

    private fun go(to: Page) {
        val again = page == Page.WORKING || page == Page.TROUBLE
        page = to
        waiting = false
        codeWrong = false
        seesWireless = false
        handler.removeCallbacks(giveUpLooking)
        look()
        if (to == Page.CODE) {
            code = ""
            if (!again) byHand = false
            if (!byHand) handler.postDelayed(giveUpLooking, if (blind) LOOK_AGAIN_FOR else LOOK_FOR)
        }
        tell()
    }

    private fun look() {
        val here = visit.incrementAndGet()
        if (page == Page.WORKING || (visible && page in LOOKING)) finder.start() else finder.stop()
        if (visible && page == Page.WIRELESS) awaitWireless(here)
    }

    private fun tell() {
        listener?.invoke()
    }

    private fun onSeen() {
        if (seesPairing) blind = false
        when {
            page == Page.NEW_DEVICE && seesPairing -> go(Page.CODE)
            page == Page.CODE && seesPairing && code.length == CODE_SIZE -> pair("", "")
            else -> tell()
        }
    }

    private fun awaitWireless(here: Int) {
        val watch = known.takeIf { updating }
        worker.execute {
            attempt.set(turn.get())
            val door = Door()
            val last = watch?.let { place(it.address, it.port.toString()) }
            try {
                while (here == visit.get()) {
                    val place = door.first(seen(watch) + listOfNotNull(last))
                    if (place != null) {
                        handler.post { if (here == visit.get()) onWireless(watch, place) }
                        break
                    }
                    Thread.sleep(300)
                }
            } catch (e: Cancelled) {
            } catch (e: InterruptedException) {
            } catch (e: Exception) {
                note("waiting: $e")
            }
        }
    }

    private fun onWireless(watch: KnownWatch?, place: Place) {
        seesWireless = true
        if (watch == null) tell() else work { install(watch, place) }
    }

    private fun pairing(): Place? =
        WatchSpot.pick(finder.pairing.filter { Place(it.address, it.port) !in gone }, network.addresses)?.let { Place(it.address, it.port) }

    private fun seen(watch: KnownWatch?): List<Place> {
        val spots = if (watch == null) WatchSpot.others(finder.connect, network.addresses) else WatchSpot.named(finder.connect, watch.service)
        return spots.map { Place(it.address, it.port) }
    }

    private fun place(address: String, port: String): Place? {
        return Place(WatchSpot.address(address) ?: return null, WatchSpot.port(port) ?: return null)
    }

    private fun work(job: () -> Unit) {
        val mine = turn.incrementAndGet()
        stage = Stage.LINK
        percent = 0
        trouble = null
        go(Page.WORKING)
        worker.execute {
            attempt.set(mine)
            try {
                job()
            } catch (e: Cancelled) {
            } catch (e: InterruptedException) {
            } catch (e: TroubleException) {
                fail(e.trouble, e)
            } catch (e: SocketTimeoutException) {
                fail(Trouble.NO_ANSWER, e)
            } catch (e: IOException) {
                fail(Trouble.CUT_OFF, e)
            } catch (e: Exception) {
                fail(Trouble.UNKNOWN, e)
            }
        }
    }

    private fun cancel() {
        turn.incrementAndGet()
        val open = line ?: return
        worker.execute {
            try {
                open.close()
            } catch (e: IOException) {
            }
        }
    }

    private fun settle(then: () -> Unit) {
        val mine = attempt.get()
        handler.post { if (mine == turn.get()) then() }
    }

    private fun fail(what: Trouble, e: Exception) {
        val why = when {
            what !in ON_THE_WAY -> what
            !network.ready || (what == Trouble.CUT_OFF && wifiIsLeaving()) -> Trouble.NO_WIFI
            vpnBlocks() -> Trouble.VPN_ON
            else -> what
        }
        note("$why: ${e.message}")
        settle {
            trouble = why
            when (why) {
                Trouble.WRONG_CODE -> {
                    go(Page.CODE)
                    codeWrong = true
                    tell()
                }
                Trouble.NO_PORT -> go(Page.PORT)
                else -> go(Page.TROUBLE)
            }
        }
    }

    private fun wifiIsLeaving(): Boolean = (1..5).any {
        SystemClock.sleep(150)
        !network.ready
    }

    private fun vpnBlocks(): Boolean = leftOn == null && aim?.let(network::throughVpn) == true

    private fun live() {
        if (attempt.get() != turn.get()) throw Cancelled()
    }

    private fun show(to: Stage, part: Int = 0) {
        live()
        settle {
            if (page == Page.WORKING && (stage != to || percent != part)) {
                stage = to
                percent = part
                tell()
            }
        }
    }

    private fun glance(watch: KnownWatch, patience: Long): Place? {
        val start = SystemClock.elapsedRealtime()
        val last = place(watch.address, watch.port.toString())
        val door = Door()
        while (true) {
            live()
            val waited = SystemClock.elapsedRealtime() - start
            if (waited >= patience) return null
            door.first(seen(watch) + listOfNotNull(last.takeIf { waited > 1_000 }))?.let { return it }
            Thread.sleep(150)
        }
    }

    private fun locate(watch: KnownWatch, surelyOn: Boolean = false): Place {
        glance(watch, if (blind) 1_500 else 7_000)?.let { return it }
        if (!network.ready) throw TroubleException(Trouble.NO_WIFI, "looking for ${watch.address}")
        if (vpnBlocks()) throw TroubleException(Trouble.VPN_ON, "looking for ${watch.address}")
        val address = WatchSpot.address(watch.address)?.takeIf(network::near) ?: throw TroubleException(Trouble.NO_PORT, "old address ${watch.address}")
        note("looking for the port on ${watch.address}")
        val mine = attempt.get()
        val search = PortFinder(address, network::bind) { mine != turn.get() }
        search.find { port -> Place(address, port).takeIf { answers(it) } }?.let {
            note("port ${it.port}")
            return it
        }
        live()
        val off = !surelyOn && search.whole && search.refused > 0
        throw TroubleException(if (off) Trouble.SWITCHED_OFF else Trouble.NO_PORT, "no port, refused ${search.refused}, whole ${search.whole}")
    }

    private inner class Door {
        private val closed = HashMap<Place, Long>()

        fun first(places: List<Place>): Place? {
            for (place in places.distinct()) {
                val since = closed[place]
                if (since != null && SystemClock.elapsedRealtime() - since < KNOCK_AGAIN) continue
                live()
                if (answers(place)) return place
                if (since == null) note("closed ${place.address.hostAddress}:${place.port}")
                closed[place] = SystemClock.elapsedRealtime()
            }
            return null
        }
    }

    private fun answers(place: Place): Boolean = try {
        aim = place.address
        AdbConnection.answers(network.open(place.address, place.port, Trouble.SWITCHED_OFF, 2_500))
    } catch (e: IOException) {
        false
    }

    private fun install(watch: KnownWatch, place: Place) {
        show(Stage.LINK, 60)
        var found = watch.copy(address = place.address.hostAddress.orEmpty(), port = place.port)
        var before: Long? = null
        var system = 0
        session(place) { talk ->
            if (!talk.isWatch) {
                forget()
                leftOn = null
                throw TroubleException(Trouble.NOT_A_WATCH, "not a watch")
            }
            found = found.copy(name = talk.name())
            before = talk.installedVersion()
            system = talk.system()
        }
        remember(found)
        val file = download()
        note("ours ${file.version}, on the watch ${before ?: "none"}")
        if (system in 1 until file.lowestSystem) throw TroubleException(Trouble.WATCH_TOO_OLD, "system $system")
        val fresh = (before ?: 0) < file.version
        var opened = false
        val off = session(place.copy(typed = false)) { talk ->
            if (fresh) send(talk, file)
            show(Stage.OPEN)
            opened = talk.openApp()
            talk.switchOff()
        }
        remember(found.copy(version = maxOf(before ?: 0, file.version), at = System.currentTimeMillis()))
        val closed = off ?: !answers(place)
        if (closed) leftOn = null
        note("done, opened $opened, switched off $closed")
        settle {
            outcome = Outcome(fresh, opened, closed, watch.at == 0L)
            go(Page.DONE)
        }
    }

    private fun send(talk: WatchTalk, apk: WatchApk) {
        show(Stage.SEND)
        talk.wake()
        val size = apk.file.length()
        val start = SystemClock.elapsedRealtime()
        note("send $size")
        val trouble = apk.file.inputStream().use { content ->
            talk.install(size, content) { sent ->
                if (sent < size) {
                    show(Stage.SEND, (sent * 100 / size).toInt())
                } else {
                    show(Stage.FINISH)
                    note("sent in ${SystemClock.elapsedRealtime() - start} ms")
                }
            }
        }
        if (trouble != null) throw TroubleException(trouble, "install")
    }

    private fun <T> session(place: Place, work: (WatchTalk) -> T): T {
        val adb = try {
            AdbConnection.open(key(), pairedAt + KEY_SETTLES - SystemClock.elapsedRealtime()) {
                open(place, if (place.typed) Trouble.WRONG_ADDRESS else Trouble.SWITCHED_OFF)
            }
        } catch (e: TroubleException) {
            throw if (!place.typed && e.trouble == Trouble.WRONG_ADDRESS) TroubleException(Trouble.CUT_OFF, e.message, e) else e
        }
        line = adb
        leftOn = place
        return adb.use { work(WatchTalk(it, ::note)) }
    }

    private fun open(place: Place, whenRefused: Trouble): Socket {
        live()
        aim = place.address
        note("open ${place.address.hostAddress}:${place.port}")
        return network.open(place.address, place.port, whenRefused).also { line = it }
    }

    @Synchronized
    private fun load(): Future<WatchApk> {
        val now = loading
        val fresh = SystemClock.elapsedRealtime() - loadedAt < FRESH_FOR
        if (now != null && (!now.isDone || (fresh && worked(now)))) return now
        loaded = 0
        loadedAt = SystemClock.elapsedRealtime()
        return worker.submit<WatchApk> { fetch() }.also { loading = it }
    }

    private fun fetch(): WatchApk {
        if (Build.VERSION.SDK_INT < 31) throw TroubleException(Trouble.PHONE_TOO_OLD)
        return WatchApk.fetch(app) { loaded = it }
    }

    private fun worked(job: Future<WatchApk>): Boolean = try {
        job.get().file.isFile
    } catch (e: ExecutionException) {
        false
    }

    private fun download(): WatchApk {
        val job = load()
        while (!job.isDone) {
            show(Stage.DOWNLOAD, loaded)
            Thread.sleep(150)
        }
        try {
            return job.get()
        } catch (e: ExecutionException) {
            throw e.cause as? TroubleException ?: TroubleException(Trouble.NO_INTERNET, "${e.cause}", e)
        }
    }

    private fun remember(watch: KnownWatch) {
        KnownWatch.save(app, watch)
        settle { known = watch }
    }

    private fun forget() {
        KnownWatch.clear(app)
        settle { known = null }
    }

    private fun key(): AdbKey = AdbKey.load(KnownWatch.folder(app))

    private fun owner(): String = "AI-Dashboard@${Build.MODEL}"

    private fun channelSecret(socket: SSLSocket): ByteArray? =
        if (Build.VERSION.SDK_INT >= 31) SSLSockets.exportKeyingMaterial(socket, "adb-label\u0000", null, 64) else null

    private fun note(text: String) {
        Log.i("WatchInstall", text)
        val time = SimpleDateFormat("HH:mm:ss", Locale.KOREA).format(Date())
        synchronized(notes) {
            notes.add("$time $text")
            while (notes.size > 300) notes.removeFirst()
        }
    }

    companion object {
        const val CODE_SIZE = 6
        private const val LOOK_FOR = 15_000L
        private const val LOOK_AGAIN_FOR = 4_000L
        private const val FRESH_FOR = 600_000L
        private const val KNOCK_AGAIN = 2_000L
        private const val KEY_SETTLES = 15_000L
        private val LOOKING = setOf(Page.WIRELESS, Page.NEW_DEVICE, Page.CODE)
        private val STEPS = setOf(Page.SAME_WIFI, Page.OPTIONS, Page.SWITCHES, Page.WIRELESS, Page.NEW_DEVICE, Page.CODE)
        private val ON_THE_WAY = setOf(Trouble.CODE_CLOSED, Trouble.WRONG_ADDRESS, Trouble.NO_ANSWER, Trouble.NO_PORT, Trouble.SWITCHED_OFF, Trouble.CUT_OFF)
        private val attempt = ThreadLocal<Int>()
        private val owed = AtomicReference<Place?>()
    }
}
