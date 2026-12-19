package me.clearedSpore.sporeAPI.nametag.model

import org.bukkit.entity.Player
import kotlin.math.ceil

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.


class NametagSettings internal constructor() {

    var lines: List<String> = listOf("%player%", "&c%health% ❤")

    internal val placeholders = LinkedHashMap<String, NametagPlaceholder>()

    init {
        placeholder("health") { ceil(it.health).toInt() }
        placeholder("ping", 100) { it.ping }
    }

    fun placeholder(name: String, intervalTicks: Long = DEFAULT_INTERVAL, value: (Player) -> Any?) =
        register(name, NametagPlaceholder(intervalTicks, false, value))

    fun asyncPlaceholder(name: String, intervalTicks: Long = DEFAULT_INTERVAL, value: (Player) -> Any?) =
        register(name, NametagPlaceholder(intervalTicks, true, value))

    private fun register(name: String, placeholder: NametagPlaceholder) {
        val key = NametagTemplate.normalize(name)
        require(key.isNotEmpty() && key.none { it == '%' || it.isWhitespace() }) { "Invalid placeholder name '$name'" }
        require(key != NametagTemplate.PLAYER) { "%player% is built in and cannot be replaced" }
        placeholders[key] = placeholder
    }

    companion object {
        const val DEFAULT_INTERVAL = 20L
    }
}

internal class NametagPlaceholder(val intervalTicks: Long, val async: Boolean, val value: (Player) -> Any?)
