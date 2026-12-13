package dev.patrickgold.florisboard.ime.input

import android.content.res.AssetManager
import android.media.SoundPool
import dev.patrickgold.florisboard.ime.text.key.KeyCode

enum class KeypressSoundPack(val title: String = "", val hasRelease: Boolean = false) {
    CUSTOM, SYSTEM,
    ALUMINUM("Aluminum"), CHERRY("Cherry"), CUSHIONED("Cushioned"), FAST("Fast"),
    LOWPROFILE("Low profile"), MAC("Mac"), MAGNETIC("Magnetic"), MECH("Mechanical", true),
    MEDIUM("Medium"), PEBBLE("Pebble"), SILENT("Silent", true), SNIP("Snip"),
    SPRING("Spring"), THOCK("Thock", true);

    val bundled get() = this != CUSTOM && this != SYSTEM
}

internal fun soundGroup(code: Int): String = when (code) {
    KeyCode.ENTER -> "enter"
    KeyCode.SPACE -> "space"
    KeyCode.DELETE -> "back"
    KeyCode.UNSPECIFIED -> "letter"
    else -> if (code < 0 || code == KeyCode.TAB) "mod" else "letter"
}

/** Load only the selected pack. Decoding runs asynchronously in SoundPool. */
internal class KeypressPackPlayer(private val pool: SoundPool, private val assets: AssetManager) {
    private val samples = mutableMapOf<Int, String>()
    private val ready = mutableMapOf<String, MutableList<Int>>()
    private var selected: KeypressSoundPack? = null
    private var disposed = false

    @Synchronized
    fun select(pack: KeypressSoundPack) {
        if (disposed || pack == selected) return
        samples.keys.forEach { pool.unload(it) }
        samples.clear()
        ready.clear()
        selected = pack
        if (!pack.bundled) return
        val path = "keypress/${pack.name.lowercase()}"
        for (file in runCatching { assets.list(path) }.getOrNull().orEmpty()) {
            val id = runCatching {
                assets.openFd("$path/$file").use { pool.load(it, 1) }
            }.getOrNull() ?: continue
            if (id > 0) samples[id] = file.substringBeforeLast('_')
        }
    }

    @Synchronized
    fun loaded(id: Int) {
        val group = samples[id] ?: return
        ready.getOrPut(group) { mutableListOf() }.add(id)
    }

    @Synchronized
    fun sample(pack: KeypressSoundPack, code: Int, release: Boolean): Int? {
        if (disposed || pack != selected) return null
        val action = if (release) "up" else "down"
        return ready["${soundGroup(code)}_$action"]?.randomOrNull()
    }

    @Synchronized
    fun dispose() {
        disposed = true
        samples.clear()
        ready.clear()
    }
}
