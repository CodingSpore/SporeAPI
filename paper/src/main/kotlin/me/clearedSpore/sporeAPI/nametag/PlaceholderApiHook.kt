package me.clearedSpore.sporeAPI.nametag

import org.bukkit.Bukkit
import org.bukkit.OfflinePlayer
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import java.lang.reflect.Method

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.


/** Calls PlaceholderAPI through its own class loader, so plugins need neither a dependency nor a softdepend. */
internal object PlaceholderApiHook {

    private class Api(val plugin: Plugin, val setPlaceholders: Method)

    @Volatile
    private var api: Api? = null

    fun resolve(player: Player, text: String): String {
        val current = Bukkit.getPluginManager().getPlugin("PlaceholderAPI")?.takeIf { it.isEnabled } ?: return text

        val api = api?.takeIf { it.plugin === current } ?: Api(
            current,
            current.javaClass.classLoader
                .loadClass("me.clip.placeholderapi.PlaceholderAPI")
                .getMethod("setPlaceholders", OfflinePlayer::class.java, String::class.java)
        ).also { api = it }

        return api.setPlaceholders.invoke(null, player, text) as? String ?: text
    }
}
