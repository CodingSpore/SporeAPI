package me.clearedSpore.sporeAPI

import org.bukkit.event.Listener
import java.io.File

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.


/**
 * A feature of a plugin that can be switched on or off.
 *
 * Register every module in onPluginLoad, including the ones that are off:
 * `registerModule(ShopModule(), enabled = config.shop)`
 *
 * Each module needs a package of its own. The plugin's auto-scan skips that package, and the
 * @RegisterCommand, @RegisterListener and @SubscribeEvents classes in it are registered only after
 * the module's [onEnable] succeeds.
 */
abstract class SporeModule {

    lateinit var plugin: SporePlugin
        private set

    internal fun attach(plugin: SporePlugin) {
        this.plugin = plugin
    }

    open val name: String
        get() = javaClass.simpleName.removeSuffix("Module")

    open val packageName: String
        get() = javaClass.packageName

    open val folderName: String
        get() = name

    val dataFolder: File
        get() = plugin.dataFolder.resolveSibling(folderName)

    open fun getCommands(): List<Any> = emptyList()
    open fun getCloudCommands(): List<Any> = emptyList()
    open fun getListeners(): List<Listener> = emptyList()

    open fun onLoad() {}
    open fun onEnable() {}
    open fun onDisable() {}
}
