package me.clearedSpore.sporeAPI.util

import me.clearedSpore.sporeAPI.event.EventSubscription
import me.clearedSpore.sporeAPI.event.subscribe
import me.clearedSpore.sporeAPI.task.SporeScheduledTask
import me.clearedSpore.sporeAPI.task.Tasks
import me.clearedSpore.sporeAPI.util.CC.translate
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerQuitEvent
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.


object ActionBar {

    private const val SHARED_MAP_KEY = "sporeapi-actionbar-entries"
    private const val SHARED_OWNER_KEY = "sporeapi-actionbar-owner"

    private const val TEXT = 0
    private const val EXPIRES_AT = 1

    private const val RAW = 2

    private const val SEPARATOR = " §7| "
    private const val DEFAULT_DURATION = 2000L

    private const val RESEND_NANOS = 1_000_000_000L

    private val id = Any()

    @Suppress("UNCHECKED_CAST")
    private val map: ConcurrentHashMap<UUID, ConcurrentHashMap<String, Array<Any>>> =
        synchronized(System.getProperties()) {
            System.getProperties().getOrPut(SHARED_MAP_KEY) {
                ConcurrentHashMap<UUID, ConcurrentHashMap<String, Array<Any>>>()
            } as ConcurrentHashMap<UUID, ConcurrentHashMap<String, Array<Any>>>
        }

    @Suppress("UNCHECKED_CAST")
    private val owner: AtomicReference<Any?> =
        synchronized(System.getProperties()) {
            System.getProperties().getOrPut(SHARED_OWNER_KEY) { AtomicReference<Any?>(null) } as AtomicReference<Any?>
        }

    private class Sent(val text: String, val at: Long)

    private val lastSent = ConcurrentHashMap<UUID, Sent>()

    private var task: SporeScheduledTask? = null
    private var quitListener: EventSubscription? = null

    fun start() {
        if (task != null) return

        task = Tasks.runTimer(0, 1) {
            tick()
        }
        quitListener = subscribe<PlayerQuitEvent> { forget(it.player.uniqueId) }
    }

    fun stop() {
        task?.cancel()
        task = null
        quitListener?.unregister()
        quitListener = null
        lastSent.clear()
        owner.compareAndSet(id, null)
    }

    fun put(player: Player, key: String, text: String, durationMillis: Long = DEFAULT_DURATION) {
        val uuid = player.uniqueId
        val previous = map[uuid]?.get(key)
        val colored = if (previous != null && previous.size > RAW && previous[RAW] == text) previous[TEXT]
        else text.translate()
        val expire = if (durationMillis == 0L) Long.MAX_VALUE else System.currentTimeMillis() + durationMillis
        val entry = arrayOf<Any>(colored, expire, text)

        map.compute(uuid) { _, entries -> (entries ?: ConcurrentHashMap()).also { it[key] = entry } }
    }

    fun Player.actionBar(key: String, text: String, durationMillis: Long = DEFAULT_DURATION) {
        put(this, key, text, durationMillis)
    }

    fun remove(player: Player, key: String) {
        map[player.uniqueId]?.remove(key)
        dropIfEmpty(player.uniqueId)
    }

    fun send(player: Player) {
        val text = render(player.uniqueId) ?: return
        lastSent[player.uniqueId] = Sent(text, System.nanoTime())
        player.sendActionBar(text)
    }

    fun tick() {
        if (owner.get() != id && !owner.compareAndSet(null, id)) return

        for (uuid in map.keys) {
            val player = Bukkit.getPlayer(uuid)
            if (player == null) {
                forget(uuid)
                continue
            }

            if (!needsSend(uuid)) continue
            if (FoliaUtil.isFolia) Tasks.runEntity(player, { send(player) }) else send(player)
        }
    }

    private fun needsSend(uuid: UUID): Boolean {
        val text = render(uuid) ?: return false
        val sent = lastSent[uuid] ?: return true
        return sent.text != text || System.nanoTime() - sent.at >= RESEND_NANOS
    }

    private fun render(uuid: UUID): String? {
        val entries = map[uuid] ?: return null
        val now = System.currentTimeMillis()

        entries.entries.removeIf { (it.value[EXPIRES_AT] as Long) <= now }

        if (entries.isEmpty()) {
            dropIfEmpty(uuid)
            return null
        }

        return entries.values.joinToString(SEPARATOR) { it[TEXT] as String }
    }

    private fun forget(uuid: UUID) {
        map.remove(uuid)
        lastSent.remove(uuid)
    }

    private fun dropIfEmpty(uuid: UUID) {
        map.computeIfPresent(uuid) { _, entries -> if (entries.isEmpty()) null else entries }
    }
}
