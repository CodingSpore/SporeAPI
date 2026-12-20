package me.clearedSpore.sporeAPI.nametag

import org.bukkit.Bukkit
import org.bukkit.OfflinePlayer
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.lang.reflect.Method

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.


internal object PlaceholderApiHook {

    private class Api(val plugin: Plugin, val setPlaceholders: Method, val setRelational: Method)

    @Volatile
    private var api: Api? = null

    fun resolve(player: Player, text: String): String {
        val api = api() ?: return text

        return api.setPlaceholders.invoke(null, player, text) as? String ?: text
    }

    fun resolveRelational(viewer: Player, player: Player, text: String): String {
        val api = api() ?: return text

        return api.setRelational.invoke(null, viewer, player, text) as? String ?: text
    }

    private fun api(): Api? {
        val current = Bukkit.getPluginManager().getPlugin("PlaceholderAPI")?.takeIf { it.isEnabled } ?: return null

        api?.takeIf { it.plugin === current }?.let { return it }

        val type = current.javaClass.classLoader.loadClass("me.clip.placeholderapi.PlaceholderAPI")

        return Api(
            current,
            type.getMethod("setPlaceholders", OfflinePlayer::class.java, String::class.java),
            type.getMethod("setRelationalPlaceholders", Player::class.java, Player::class.java, String::class.java)
        ).also { api = it }
    }
}
