package me.clearedSpore.sporeAPI.nametag

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.event.PacketListenerAbstract
import com.github.retrooper.packetevents.event.PacketListenerPriority
import com.github.retrooper.packetevents.event.PacketSendEvent
import com.github.retrooper.packetevents.event.UserDisconnectEvent
import com.github.retrooper.packetevents.netty.buffer.ByteBufHelper
import com.github.retrooper.packetevents.protocol.entity.data.EntityData
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.util.Vector3d
import com.github.retrooper.packetevents.util.Vector3f
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerTeams
import me.clearedSpore.sporeAPI.nametag.model.NametagDisplay
import me.clearedSpore.sporeAPI.nametag.model.NametagDisplayConfig
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import java.util.Optional
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.


internal object NametagPackets {

    private const val TRANSLATION = 11
    private const val SCALE = 12
    private const val BILLBOARD = 15
    private const val BRIGHTNESS = 16
    private const val VIEW_RANGE = 17
    private const val TEXT = 23
    private const val LINE_WIDTH = 24
    private const val BACKGROUND = 25
    private const val OPACITY = 26
    private const val STYLE = 27

    private const val STYLE_SHADOW = 1
    private const val STYLE_SEE_THROUGH = 2
    private const val STYLE_DEFAULT_BACKGROUND = 4

    private const val BILLBOARD_CENTER: Byte = 3
    private const val FULL_BRIGHTNESS = (15 shl 4) or (15 shl 20)
    private const val BLOCKS_PER_VIEW_RANGE = 64f
    private const val SNEAKING_VIEW_DISTANCE = 32

    private val displays = ConcurrentHashMap<Int, NametagDisplay>()

    val teams = NametagTeams()

    val isReady: Boolean get() = PacketEvents.getAPI()?.isInitialized == true

    private val listener = object : PacketListenerAbstract(PacketListenerPriority.HIGHEST) {

        override fun onPacketSend(event: PacketSendEvent) {
            if (event.isCancelled) return

            when (event.packetType) {
                PacketType.Play.Server.SPAWN_ENTITY -> onSpawn(event)
                PacketType.Play.Server.DESTROY_ENTITIES -> onDestroy(event)
                PacketType.Play.Server.SET_PASSENGERS -> onPassengers(event)
                PacketType.Play.Server.TEAMS ->
                    if (teams.handle(event.user, WrapperPlayServerTeams(event))) event.markForReEncode(true)
                PacketType.Play.Server.JOIN_GAME -> forget(event.user)
                PacketType.Play.Server.RESPAWN -> displays.values.find { it.isOwn(event.user) }?.forget(event.user)
            }
        }

        override fun onUserDisconnect(event: UserDisconnectEvent) = forget(event.user)
    }

    private fun onSpawn(event: PacketSendEvent) {
        val display = displays[spawnedId(event)] ?: return
        val at = WrapperPlayServerSpawnEntity(event).position
        val user = event.user

        display.arrive(user)
        event.tasksAfterSend += Runnable { display.spawned(user, at) }
    }

    private fun spawnedId(event: PacketSendEvent): Int {
        (event.lastUsedWrapper as? WrapperPlayServerSpawnEntity)?.let { return it.entityId }

        val buffer = event.byteBuf
        val start = ByteBufHelper.readerIndex(buffer)
        val id = ByteBufHelper.readVarInt(buffer)
        ByteBufHelper.readerIndex(buffer, start)
        return id
    }

    private fun onDestroy(event: PacketSendEvent) {
        val packet = WrapperPlayServerDestroyEntities(event)
        val ids = withDisplays(event.user, packet.entityIds) ?: return
        packet.entityIds = ids
        event.markForReEncode(true)
    }

    fun withDisplays(user: User, entityIds: IntArray): IntArray? {
        val gone = entityIds.toList().mapNotNull(displays::get).filter { it.forget(user) }
        return if (gone.isEmpty()) null else entityIds + gone.map { it.id }
    }

    private fun onPassengers(event: PacketSendEvent) {
        val packet = WrapperPlayServerSetPassengers(event)
        val display = displays[packet.entityId]?.takeIf { it.isVisible } ?: return
        packet.passengers += display.id
        event.markForReEncode(true)
    }

    private fun forget(user: User) {
        teams.forget(user)
        displays.values.forEach { it.forget(user) }
    }

    fun start() {
        PacketEvents.getAPI().eventManager.registerListener(listener)
    }

    fun stop() {
        PacketEvents.getAPI().eventManager.unregisterListener(listener)
        teams.restore()
        displays.clear()
    }

    fun register(display: NametagDisplay) {
        displays[display.targetId] = display
    }

    fun unregister(display: NametagDisplay) {
        displays.remove(display.targetId, display)
    }

    fun userOf(player: Player): User? = PacketEvents.getAPI().playerManager.getUser(player)

    fun spawn(
        user: User, at: Vector3d, targetId: Int, passengers: List<Int>, displayId: Int, uuid: UUID,
        text: Component, sneaking: Boolean, config: NametagDisplayConfig
    ) {
        val scale = config.scale.toFloat()
        val metadata = look(sneaking, config) + textData(text) + listOf(
            EntityData(TRANSLATION, EntityDataTypes.VECTOR3F, Vector3f(0f, config.height.toFloat(), 0f)),
            EntityData(SCALE, EntityDataTypes.VECTOR3F, Vector3f(scale, scale, scale)),
            EntityData(BILLBOARD, EntityDataTypes.BYTE, BILLBOARD_CENTER),
            EntityData(BRIGHTNESS, EntityDataTypes.INT, FULL_BRIGHTNESS),
            EntityData(LINE_WIDTH, EntityDataTypes.INT, Short.MAX_VALUE.toInt())
        )

        user.sendPacketSilently(
            WrapperPlayServerSpawnEntity(
                displayId, Optional.of(uuid), EntityTypes.TEXT_DISPLAY, at, 0f, 0f, 0f, 0, Optional.empty()
            )
        )
        user.sendPacketSilently(WrapperPlayServerEntityMetadata(displayId, metadata))
        user.sendPacketSilently(WrapperPlayServerSetPassengers(targetId, passengers.toIntArray()))
    }

    fun updateText(user: User, displayId: Int, text: Component) =
        user.sendPacketSilently(WrapperPlayServerEntityMetadata(displayId, listOf(textData(text))))

    fun updateLook(user: User, displayId: Int, sneaking: Boolean, config: NametagDisplayConfig) =
        user.sendPacketSilently(WrapperPlayServerEntityMetadata(displayId, look(sneaking, config)))

    fun destroy(user: User, displayId: Int) =
        user.sendPacketSilently(WrapperPlayServerDestroyEntities(displayId))

    private fun textData(text: Component): EntityData<*> = EntityData(TEXT, EntityDataTypes.ADV_COMPONENT, text)

    private fun look(sneaking: Boolean, config: NametagDisplayConfig): List<EntityData<*>> {
        val distance = if (sneaking) minOf(config.viewDistance, SNEAKING_VIEW_DISTANCE) else config.viewDistance

        var style = 0
        if (config.textShadow) style = style or STYLE_SHADOW
        if (config.seeThrough && !sneaking) style = style or STYLE_SEE_THROUGH
        if (config.background) style = style or STYLE_DEFAULT_BACKGROUND

        return listOf(
            EntityData(VIEW_RANGE, EntityDataTypes.FLOAT, distance / BLOCKS_PER_VIEW_RANGE),
            EntityData(BACKGROUND, EntityDataTypes.INT, 0),
            EntityData(OPACITY, EntityDataTypes.BYTE, (if (sneaking) 128 else 255).toByte()),
            EntityData(STYLE, EntityDataTypes.BYTE, style.toByte())
        )
    }
}
