package me.clearedSpore.sporeAPI.nametag

import kotlinx.coroutines.CancellationException
import me.clearedSpore.sporeAPI.SporeApi
import me.clearedSpore.sporeAPI.coroutine.SporeCoroutines.launchAsync
import me.clearedSpore.sporeAPI.debug.IncidentReporter
import me.clearedSpore.sporeAPI.debug.model.Severity
import me.clearedSpore.sporeAPI.event.EventSubscription
import me.clearedSpore.sporeAPI.event.subscribe
import me.clearedSpore.sporeAPI.nametag.model.NametagConfig
import me.clearedSpore.sporeAPI.nametag.model.NametagDisplay
import me.clearedSpore.sporeAPI.nametag.model.NametagFormat
import me.clearedSpore.sporeAPI.nametag.model.NametagSettings
import me.clearedSpore.sporeAPI.nametag.model.NametagTemplate
import me.clearedSpore.sporeAPI.task.SporeScheduledTask
import me.clearedSpore.sporeAPI.task.Tasks
import me.clearedSpore.sporeAPI.util.CC.component
import me.clearedSpore.sporeAPI.util.Logger
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.


/**
 * Replaces the names above players with lines of text, set up in the plugin's nametags.yml.
 *
 * ```
 * NametagManager.use {
 *     lines = listOf("%rank% &f%player%", "&c%health% ❤ &a$%money%")
 *
 *     placeholder("rank", 100) { ranks.prefixOf(it) }
 *     asyncPlaceholder("money", 600) { economy.balance(it.uniqueId) }
 * }
 * ```
 *
 * PlaceholderAPI's relational placeholders (`%rel_...%`) are filled in for each viewer separately, with the viewer
 * as the first player and the wearer as the second, so one player's tag can look different to everyone.
 *
 * This needs the PacketEvents plugin, which also has to be a depend or softdepend of yours. Only one plugin per
 * server can manage nametags. Works on Folia, where each player is updated on their own region's thread.
 */
object NametagManager {

    private const val FILE_NAME = "nametags.yml"
    private const val SHARED_OWNER_KEY = "sporeapi-nametag-owner"

    private class Setup(val settings: NametagSettings, val format: NametagFormat)

    private val sessions = ConcurrentHashMap<UUID, Session>()
    private val subscriptions = mutableListOf<EventSubscription>()
    private val nextSlot = AtomicLong()

    @Volatile
    private var setup: Setup? = null

    val isActive: Boolean get() = setup != null

    @Synchronized
    fun use(configure: NametagSettings.() -> Unit): Boolean {
        if (!packetsReady()) {
            Logger.warn("Nametags need PacketEvents. Install it and add 'packetevents' to your plugin's dependencies")
            return false
        }

        val settings = NametagSettings().apply(configure)

        val plugin = SporeApi.plugin.name
        val owner = System.getProperties().putIfAbsent(SHARED_OWNER_KEY, plugin)
        if (owner != null && owner != plugin) {
            Logger.warn("Not managing nametags, because $owner already does")
            return false
        }

        val format = load(settings) ?: NametagFormat(NametagConfig.defaults(settings))
        if (!isActive) start()
        apply(Setup(settings, format))
        return true
    }

    @Synchronized
    fun reload(): Boolean {
        val settings = setup?.settings ?: return false
        apply(Setup(settings, load(settings) ?: return false))
        return true
    }

    fun refresh(player: Player, placeholder: String? = null) {
        sessions[player.uniqueId]?.refresh(placeholder?.trim('%'))
    }

    @Synchronized
    fun shutdown() {
        if (!isActive) return

        setup = null
        subscriptions.forEach { it.unregister() }
        subscriptions.clear()
        sessions.values.forEach { it.close() }
        sessions.clear()
        NametagPackets.stop()
        System.getProperties().remove(SHARED_OWNER_KEY, SporeApi.plugin.name)
    }

    private fun packetsReady(): Boolean = try {
        NametagPackets.isReady
    } catch (_: LinkageError) {
        false
    }

    private fun load(settings: NametagSettings): NametagFormat? = try {
        NametagFormat(NametagConfig.load(File(SporeApi.plugin.dataFolder, FILE_NAME).toPath(), settings))
    } catch (exception: Exception) {
        Logger.warn("Could not load $FILE_NAME, the file was left as it is: ${exception.message}")
        null
    }

    private fun start() {
        NametagPackets.start()
        subscriptions += subscribe<PlayerJoinEvent> { attach(it.player) }
        subscriptions += subscribe<PlayerQuitEvent> { detach(it.player) }
    }

    private fun apply(setup: Setup) {
        this.setup = setup
        Bukkit.getOnlinePlayers().forEach { player -> Tasks.runEntity(player, { attach(player) }) }
    }

    private fun attach(player: Player) {
        val setup = setup ?: return
        if (!player.isOnline) return

        val session = Session(player, setup, nextSlot.getAndIncrement())
        sessions.put(player.uniqueId, session)?.close()
        NametagPackets.teams.hide(session.name)
        session.start()
    }

    private fun detach(player: Player) {
        val session = sessions.remove(player.uniqueId) ?: return
        session.close()
        NametagPackets.teams.unhide(session.name)
    }

    private class Session(private val player: Player, setup: Setup, private val slot: Long) {

        val name: String = player.name

        private val settings = setup.settings
        private val format = setup.format
        private val display = NametagDisplay(player, format.display)

        private var task: SporeScheduledTask? = null
        private var currentTick = 0L
        private var text: Component? = null

        private val lines = format.lines.map(::Line)
        private val relational = format.placeholders.filter(NametagTemplate::isRelational)
        private val values = format.placeholders.filterNot { it in relational }.associateWith { Value(it) }
        private val audience = HashMap<UUID, Audience>()

        private var rendered = false

        fun start() {
            task = Tasks.runEntityTimer(player, 1L, 1L, { tick() })
        }

        fun close() {
            task?.cancel()
            display.remove()
        }

        private fun tick() {
            if (player.name != name) {
                detach(player)
                attach(player)
                return
            }

            currentTick++
            val changed = display.isWatched && update()
            display.tick(text)
            if (relational.isNotEmpty()) personalise(changed)
        }

        fun refresh(placeholder: String?) {
            values.values.forEach { if (placeholder == null || it.key.equals(placeholder, true)) it.nextAt = 0L }

            if (placeholder == null || NametagTemplate.isRelational(placeholder)) {
                Tasks.runEntity(player, { audience.values.forEach { it.nextAt = 0L } })
            }
        }

        private fun update(): Boolean {
            var changed = !rendered
            for (value in values.values) if (value.poll()) changed = true
            if (!changed) return false

            rendered = true
            text = join(lines.mapNotNull { it.render() })
                ?: Component.empty().takeIf { relational.isNotEmpty() }
            return true
        }

        private fun join(parts: List<Component>): Component? =
            parts.takeIf { it.isNotEmpty() }?.let { Component.join(JoinConfiguration.newlines(), it) }

        private fun personalise(changed: Boolean) {
            val present = HashSet<UUID>()

            for (user in display.watchers) {
                val viewer = Bukkit.getPlayer(user.uuid ?: continue) ?: continue
                present += viewer.uniqueId

                val seen = audience.getOrPut(viewer.uniqueId) { Audience() }
                val shown = display.hasPersonalText(user)
                if (shown && !changed && currentTick < seen.nextAt) continue

                seen.nextAt = currentTick + relational.minOf(format::interval)

                val own = relational.associateWith { resolve(viewer, it) }
                val raw = format.lines.map { line -> line.render { own[it] ?: valueOf(it) } }
                if (shown && raw == seen.raw) continue

                seen.raw = raw
                val parts = raw.filterNot(String::isBlank).map { it.component() }
                display.personalise(user, join(parts) ?: Component.empty())
            }

            audience.keys.retainAll(present)
        }

        private fun resolve(viewer: Player, key: String): String = try {
            val placeholder = "%$key%"
            PlaceholderApiHook.resolveRelational(viewer, player, placeholder).takeIf { it != placeholder }.orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            IncidentReporter.report(
                "nametag.placeholder", exception, Severity.WARNING,
                mapOf("player" to name, "placeholder" to key)
            )
            ""
        }

        private fun valueOf(key: String): String =
            values[key]?.text ?: if (key in relational) "" else name

        private class Audience {
            var nextAt = 0L
            var raw: List<String> = emptyList()
        }

        private inner class Line(private val template: NametagTemplate) {

            private var raw = ""
            private var component: Component? = null

            fun render(): Component? {
                val current = template.render(::valueOf)
                if (current != raw) {
                    raw = current
                    component = if (current.isBlank()) null else current.component()
                }
                return component
            }
        }

        private inner class Value(val key: String) {

            private val source = settings.placeholders[NametagTemplate.normalize(key)]
            private val interval = format.interval(key)
            private val fetching = AtomicBoolean(false)
            private var started = false

            var text: String = ""
                private set

            @Volatile
            var nextAt: Long = 0L

            @Volatile
            private var arrived: String? = null

            fun poll(): Boolean {
                val before = text

                arrived?.let {
                    arrived = null
                    text = it
                }

                if (currentTick >= nextAt && !fetching.get()) {
                    nextAt = currentTick + if (started) interval else slot % interval + 1
                    started = true

                    if (source?.async == true) fetch() else evaluate()?.let { text = it }
                }

                return text != before
            }

            private fun fetch() {
                fetching.set(true)
                launchAsync {
                    try {
                        evaluate()?.let { arrived = it }
                    } finally {
                        fetching.set(false)
                    }
                }
            }

            private fun evaluate(): String? = try {
                if (source != null) source.value(player)?.toString().orEmpty()
                else PlaceholderApiHook.resolve(player, "%$key%")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                IncidentReporter.report(
                    "nametag.placeholder", exception, Severity.WARNING,
                    mapOf("player" to name, "placeholder" to key)
                )
                null
            }
        }
    }
}
