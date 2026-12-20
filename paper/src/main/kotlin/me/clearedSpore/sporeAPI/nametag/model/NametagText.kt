package me.clearedSpore.sporeAPI.nametag.model

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.


internal class NametagTemplate(raw: String) {

    val placeholders: List<String>

    private val literals: List<String>

    init {
        val matches = PLACEHOLDER.findAll(raw).toList()
        placeholders = matches.map { it.groupValues[1] }

        var end = 0
        literals = matches.map { match ->
            raw.substring(end, match.range.first).also { end = match.range.last + 1 }
        } + raw.substring(end)
    }

    fun render(value: (String) -> String): String = buildString {
        placeholders.forEachIndexed { index, key -> append(literals[index]).append(value(key)) }
        append(literals.last())
    }

    companion object {
        const val PLAYER = "player"
        private const val RELATIONAL = "rel_"
        private val PLACEHOLDER = Regex("%([^%\\s]+)%")

        fun normalize(placeholder: String): String = placeholder.trim('%').lowercase()

        fun isRelational(placeholder: String): Boolean = normalize(placeholder).startsWith(RELATIONAL)
    }
}

internal class NametagFormat(config: NametagConfig) {

    val lines: List<NametagTemplate> = config.lines.map(::NametagTemplate)

    val placeholders: Set<String> =
        lines.flatMap { it.placeholders }.filterNot { NametagTemplate.normalize(it) == NametagTemplate.PLAYER }.toSet()

    val display: NametagDisplayConfig = config.display

    private val intervals = config.placeholders.mapKeys { NametagTemplate.normalize(it.key) }

    fun interval(placeholder: String): Long =
        (intervals[NametagTemplate.normalize(placeholder)] ?: NametagSettings.DEFAULT_INTERVAL).coerceAtLeast(1L)
}
