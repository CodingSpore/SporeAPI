package me.clearedSpore.sporeAPI.nametag.model

import com.github.retrooper.packetevents.netty.channel.ChannelHelper
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.util.Vector3d
import me.clearedSpore.sporeAPI.nametag.NametagPackets
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Chunk
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.


@Suppress("DEPRECATION")
internal class NametagDisplay(private val player: Player, private val config: NametagDisplayConfig) {

    private data class State(
        val text: Component? = null,
        val sneaking: Boolean = false,
        val visible: Boolean = false,
        val passengers: List<Int> = emptyList()
    )

    val targetId: Int = player.entityId
    val id: Int = Bukkit.getUnsafe().nextEntityId(player.world)

    private val uuid = UUID.randomUUID()
    private val viewers = ConcurrentHashMap.newKeySet<User>()
    private val arriving = ConcurrentHashMap.newKeySet<User>()
    private val personal = ConcurrentHashMap<User, Component>()

    @Volatile
    private var state = State()

    @Volatile
    private var self: User? = null
    private var chunkX = 0
    private var chunkZ = 0

    val isWatched: Boolean get() = viewers.isNotEmpty()

    val watchers: Collection<User> get() = viewers

    fun hasPersonalText(user: User): Boolean = personal.containsKey(user)

    fun personalise(user: User, text: Component) {
        val old = personal.put(user, text) ?: state.text
        if (old != text && state.visible && user in viewers) NametagPackets.updateText(user, id, text)
    }

    val isVisible: Boolean get() = state.visible

    init {
        NametagPackets.register(this)
        player.trackedBy.forEach { viewer -> NametagPackets.userOf(viewer)?.let(viewers::add) }
    }

    fun arrive(user: User) {
        arriving += user
    }

    fun spawned(user: User, at: Vector3d) {
        if (!arriving.remove(user)) return
        viewers += user
        spawn(user, at)
    }

    fun forget(user: User): Boolean {
        arriving.remove(user)
        personal.remove(user)
        return viewers.remove(user)
    }

    fun isOwn(user: User): Boolean = self === user

    fun tick(text: Component?) {
        update(text)
        if (config.showOwn) showOwn()
    }

    private fun update(text: Component?) {
        val old = state
        val new = State(
            text = text,
            sneaking = player.isSneaking,
            visible = text != null && !player.isInvisible && !player.isDead,
            passengers = player.passengers.map(Entity::getEntityId)
        )
        if (new == old) return
        state = new

        if (new.visible != old.visible) {
            if (new.visible) show() else hide()
        } else if (new.visible && text != null) {
            if (text != old.text) viewers.forEach { NametagPackets.updateText(it, id, personal[it] ?: text) }
            if (new.sneaking != old.sneaking) viewers.forEach { NametagPackets.updateLook(it, id, new.sneaking, config) }
        }
    }

    fun remove() {
        NametagPackets.unregister(this)
        val wasVisible = state.visible
        state = State()
        if (wasVisible) hide()
        viewers.clear()
        arriving.clear()
        personal.clear()
    }

    private fun showOwn() {
        val user = self ?: NametagPackets.userOf(player)?.also { self = it } ?: return
        val location = player.location
        val x = location.blockX shr 4
        val z = location.blockZ shr 4
        val teleported = abs(x - chunkX) > 1 || abs(z - chunkZ) > 1
        chunkX = x
        chunkZ = z

        if (teleported && forget(user) && state.visible) NametagPackets.destroy(user, id)
        if (user in viewers || !player.isChunkSent(Chunk.getChunkKey(x, z))) return

        viewers += user
        if (state.visible) show(user, Vector3d(location.x, location.y, location.z))
    }

    private fun show() {
        val at = player.location.let { Vector3d(it.x, it.y, it.z) }
        viewers.forEach { show(it, at) }
    }

    private fun show(user: User, at: Vector3d) =
        ChannelHelper.runInEventLoop(user.channel) { if (user in viewers) spawn(user, at) }

    private fun hide() = viewers.forEach { NametagPackets.destroy(it, id) }

    private fun spawn(user: User, at: Vector3d) {
        val state = state
        if (!state.visible) return
        NametagPackets.spawn(
            user, at, targetId, state.passengers + id, id, uuid, personal[user] ?: state.text ?: return,
            state.sneaking, config
        )
    }
}
