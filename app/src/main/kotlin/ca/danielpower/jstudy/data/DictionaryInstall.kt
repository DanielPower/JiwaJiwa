package ca.danielpower.jstudy.data

import android.content.SharedPreferences
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

/**
 * The bundled dictionary, installed to [target], and the one installed before it while an app update
 * unpacks a new one (#535), so Home never waits for that.
 *
 * Only Home's build reads the old one ([serving]): it looks up the words you've started, which the
 * old dictionary has, for their spelling. Everything else ([current]) waits for the new one, since
 * the stories' sense pins, word lists and level catch-up are built against it.
 *
 * The new one unpacks beside the old, to [next] (by way of its .tmp), and only then replaces it:
 * the old is closed once no read of it is running, the new renamed into place and opened, and only
 * then is its identity recorded. Process death at any point leaves the old dictionary working, or
 * the new one in place under the old identity, which unpacks it again: never a half-written file.
 */
internal class DictionaryInstall<D : Any>(
    private val target: File,
    private val prefs: SharedPreferences,
    private val identity: () -> String,
    /** Writes the bundled database to the file given, by way of a .tmp beside it ([Dictionary.unpack]). */
    private val copy: (File) -> Unit,
    private val open: (File, String) -> D,
    private val close: (D) -> Unit,
) {
    @Volatile private var ready: D? = null
    @Volatile private var old: D? = null
    private val swap = ReentrantReadWriteLock()
    private val prepareLock = Any()
    // Counted down once [prepare] knows whether an old dictionary will serve Home meanwhile.
    private val decided = CountDownLatch(1)
    @Volatile private var started = false

    val next = File(target.path + ".next")

    /** The bundled dictionary, installing it first if it isn't; waits for an install another thread is running. */
    fun current(): D {
        ready?.let { return it }
        synchronized(prepareLock) {
            ready?.let { return it }
            prepare()
            return ready!!
        }
    }

    /**
     * Says a thread is about to call [current], before it starts: from then on [serving] and
     * [updating] wait the moment it takes to know whether the old dictionary serves meanwhile,
     * rather than waiting for the whole install.
     */
    fun starting() {
        started = true
    }

    /** Whether a new dictionary is unpacking while the old one serves Home. */
    fun updating(): Boolean {
        if (started) decided.await()
        return ready == null && old != null
    }

    /**
     * [block] with the bundled dictionary, or while it's unpacking, the one installed before it. A
     * read of the old one that fails (its schema is too old for the query) waits for the new one.
     */
    fun <T> serving(block: (D) -> T): T {
        ready?.let { return block(it) }
        if (started) decided.await()
        swap.read {
            old?.let { dictionary -> runCatching { block(dictionary) }.onSuccess { return it } }
        }
        return block(current())
    }

    private fun prepare() {
        val bundled: String
        val recorded = prefs.getString(COPIED, null)
        var previous: D? = null
        try {
            bundled = identity()
            File(next.path + ".tmp").delete()
            next.delete()
            if (target.exists() && recorded == bundled) {
                ready = open(target, bundled)
                return
            }
            // Before #317 there was no identity to say which dictionary it is, so it's no use meanwhile.
            // After a failed copy the old one is still open, serving Home, and the copy starts again.
            if (target.exists() && recorded != null) previous = old ?: runCatching { open(target, recorded) }.getOrNull()
            old = previous
        } finally {
            decided.countDown()
        }
        if (previous == null) {
            copy(target)
            val opened = open(target, bundled)
            record(bundled)
            ready = opened
            return
        }
        copy(next)
        swap.write {
            old = null
            close(previous)
            if (!next.renameTo(target)) {
                target.delete()
                check(next.renameTo(target)) { "could not install the dictionary" }
            }
        }
        val opened = open(target, bundled)
        record(bundled)
        ready = opened
    }

    private fun record(identity: String) {
        prefs.edit().putString(COPIED, identity).remove("copied_for").commit()
    }

    companion object {
        const val COPIED = "copied_version"
    }
}
