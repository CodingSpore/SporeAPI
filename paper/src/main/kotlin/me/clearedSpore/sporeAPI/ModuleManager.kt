package me.clearedSpore.sporeAPI

import org.bukkit.event.Listener

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.


internal class ModuleManager(
    private val registerCommand: (SporeModule, Any) -> Unit,
    private val registerListener: (Listener) -> Unit,
    private val registerScanned: (SporeModule, listed: Set<Class<*>>) -> Unit,
    private val log: (String) -> Unit,
    private val report: (operation: String, module: SporeModule, error: Throwable) -> Unit,
) {

    private enum class State { REGISTERED, LOADED, ENABLED, FAILED, OFF }

    private class Entry(val module: SporeModule, var state: State)

    private val entries = mutableListOf<Entry>()
    private var loaded = false
    private var sealed = false

    fun add(module: SporeModule, enabled: Boolean) {
        check(!sealed) { "Register ${module.name} in onPluginLoad, not after the plugin has started enabling" }
        require(entries.none { it.module.packageName == module.packageName }) {
            "Module ${module.name} needs its own package, ${module.packageName} is already taken"
        }

        val entry = Entry(module, if (enabled) State.REGISTERED else State.OFF)
        entries += entry
        if (loaded) load(entry)
    }

    fun owns(clazz: Class<*>): Boolean = entries.any { belongsTo(clazz, it.module) }

    fun belongsTo(clazz: Class<*>, module: SporeModule): Boolean =
        clazz.packageName == module.packageName || clazz.packageName.startsWith("${module.packageName}.")

    fun loadAll() {
        var index = 0
        while (index < entries.size) load(entries[index++])
        loaded = true
    }

    fun enableAll() {
        sealed = true
        entries.forEach { enable(it) }
    }

    fun disableAll() {
        entries.asReversed().filter { it.state == State.ENABLED }.forEach { entry ->
            guard("module.disable", entry.module) {
                entry.module.onDisable()
                log("Module ${entry.module.name} disabled.")
            }
            entry.state = State.LOADED
        }
    }

    private fun load(entry: Entry) {
        if (entry.state != State.REGISTERED) return

        entry.state = State.LOADED
        if (!guard("module.load", entry.module) { entry.module.onLoad() }) entry.state = State.FAILED
    }

    private fun enable(entry: Entry) {
        val module = entry.module
        if (entry.state == State.OFF) log("Module ${module.name} is off.")
        if (entry.state != State.LOADED) return

        log("Enabling module ${module.name}...")
        if (!guard("module.enable", module) { module.onEnable() }) {
            entry.state = State.FAILED
            return
        }
        entry.state = State.ENABLED

        val listed = mutableSetOf<Class<*>>()

        guard("module.commands", module) {
            (module.getCommands() + module.getCloudCommands()).forEach {
                listed += it.javaClass
                registerCommand(module, it)
            }
        }

        guard("module.listeners", module) {
            module.getListeners().forEach { listener ->
                listed += listener.javaClass
                guard("module.listener", module) { registerListener(listener) }
            }
        }

        guard("module.scan", module) { registerScanned(module, listed) }

        log("Module ${module.name} enabled.")
    }

    private inline fun guard(operation: String, module: SporeModule, action: () -> Unit): Boolean =
        try {
            action()
            true
        } catch (error: VirtualMachineError) {
            throw error
        } catch (error: Throwable) {
            report(operation, module, error)
            false
        }
}
