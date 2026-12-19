package me.clearedSpore.sporeAPI.nametag.model

import de.exlll.configlib.Comment
import de.exlll.configlib.Configuration
import de.exlll.configlib.NameFormatters
import de.exlll.configlib.YamlConfigurationProperties
import de.exlll.configlib.YamlConfigurations
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.


@Configuration
internal class NametagConfig {

    @Comment(
        "The lines above a player's head, from top to bottom. %player% is the player's name.",
        "Supports & codes, &#RRGGBB, MiniMessage and PlaceholderAPI. Lines that end up empty are left out."
    )
    var lines: List<String> = listOf("%player%")

    @Comment(
        "How often each placeholder updates, in ticks. 20 ticks is 1 second, 600 is 30 seconds.",
        "Placeholders used above that are missing here are added when the file is loaded."
    )
    var placeholders: MutableMap<String, Long> = linkedMapOf()

    var display = NametagDisplayConfig()

    private fun addMissingPlaceholders(settings: NametagSettings): Boolean {
        val known = placeholders.keys.mapTo(HashSet()) { NametagTemplate.normalize(it) }
        val used = lines.flatMap { NametagTemplate(it).placeholders }
        var changed = false

        for (key in settings.placeholders.keys + used) {
            val name = NametagTemplate.normalize(key)
            if (name == NametagTemplate.PLAYER || !known.add(name)) continue
            placeholders[key] = settings.placeholders[name]?.intervalTicks ?: NametagSettings.DEFAULT_INTERVAL
            changed = true
        }

        return changed
    }

    companion object {
        private val PROPERTIES: YamlConfigurationProperties =
            YamlConfigurationProperties.newBuilder()
                .setNameFormatter(NameFormatters.LOWER_KEBAB_CASE)
                .charset(StandardCharsets.UTF_8)
                .build()

        fun load(path: Path, settings: NametagSettings): NametagConfig {
            if (!Files.exists(path)) return defaults(settings).also { save(path, it) }

            val config = YamlConfigurations.update(path, NametagConfig::class.java, PROPERTIES)
            if (config.addMissingPlaceholders(settings)) save(path, config)
            return config
        }

        fun defaults(settings: NametagSettings) = NametagConfig().apply {
            lines = settings.lines
            addMissingPlaceholders(settings)
        }

        private fun save(path: Path, config: NametagConfig) =
            YamlConfigurations.save(path, NametagConfig::class.java, config, PROPERTIES)
    }
}

@Configuration
internal class NametagDisplayConfig {

    @Comment("How many blocks above the head the text floats.")
    var height = 0.3

    @Comment("How big the text is. 1.0 is the normal size, 2.0 is twice as big.")
    var scale = 1.0

    @Comment("From how many blocks away the text can be seen.")
    var viewDistance = 64

    @Comment("Show the text through walls, like normal nametags. Sneaking always turns this off.")
    var seeThrough = true

    @Comment("Let players see their own nametag in third person (F5).")
    var showOwn = false

    var background = true

    var textShadow = false
}
