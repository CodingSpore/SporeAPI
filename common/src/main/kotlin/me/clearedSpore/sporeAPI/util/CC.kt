package me.clearedSpore.sporeAPI.util


import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.Modifying
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import java.util.regex.Pattern

// Copyright (c) 2025-2026 ClearedSpore
// Licensed under the MIT License. See LICENSE file in the project root for details.

object CC {


    private val smallCapsMap = mapOf(
        'a' to 'ᴀ', 'b' to 'ʙ', 'c' to 'ᴄ', 'd' to 'ᴅ', 'e' to 'ᴇ', 'f' to 'ꜰ', 'g' to 'ɢ',
        'h' to 'ʜ', 'i' to 'ɪ', 'j' to 'ᴊ', 'k' to 'ᴋ', 'l' to 'ʟ', 'm' to 'ᴍ', 'n' to 'ɴ',
        'o' to 'ᴏ', 'p' to 'ᴘ', 'q' to 'ǫ', 'r' to 'ʀ', 's' to 'ꜱ', 't' to 'ᴛ', 'u' to 'ᴜ',
        'v' to 'ᴠ', 'w' to 'ᴡ', 'x' to 'x', 'y' to 'ʏ', 'z' to 'ᴢ'
    )

    private val smallCapsRegex = Regex(
        "<s_small_caps>(.*?)</s_small_caps>",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val LEGACY_CHAR: Char = LegacyComponentSerializer.SECTION_CHAR
    private val HEX_PATTERN: Pattern = Pattern.compile("(?<!\\\\)(?:\\\\\\\\)*&#[a-fA-F0-9]{6}")
    private val miniMessage = MiniMessage.builder()
        .tags(
            TagResolver.builder()
                .resolver(StandardTags.defaults())
                .tag("s_blue", Tag.styling(TextColor.fromHexString("#1D91FF")!!))
                .tag("s_red", Tag.styling(TextColor.fromHexString("#F50000")!!))
                .tag("s_green", Tag.styling(TextColor.fromHexString("#4BFF2F")!!))


                .tag("s_arrow", Tag.inserting(Component.text("»")))
                .tag("s_arrow_left", Tag.inserting(Component.text("«")))
                .tag("s_dot", Tag.inserting(Component.text("•")))
                .tag("s_line", Tag.inserting(Component.text("━━━━━━━━━━━━━━━━━━━━")))
                .tag("s_pipe", Tag.inserting(Component.text("┃")))
                .tag("s_check", Tag.inserting(Component.text("✔", TextColor.fromHexString("#1D91FF")!!)))
                .tag("s_cross", Tag.inserting(Component.text("✘", TextColor.fromHexString("#F50000")!!)))
                .tag("s_warn", Tag.inserting(Component.text("⚠", TextColor.fromHexString("#E7FF00")!!)))
                .tag("s_info", Tag.inserting(Component.text("Ⓘ")))
                .build()
        )
        .build()

    private val legacySerializer = LegacyComponentSerializer.builder()
        .character(LegacyComponentSerializer.SECTION_CHAR)
        .hexColors()
        .useUnusualXRepeatedCharacterHexFormat()
        .build()

    private val ampersandSerializer = LegacyComponentSerializer.builder()
        .character('&')
        .hexColors()
        .build()


    private val LEGACY_TAGS: Map<Char, String> = mapOf(
        '0' to "black", '1' to "dark_blue", '2' to "dark_green", '3' to "dark_aqua",
        '4' to "dark_red", '5' to "dark_purple", '6' to "gold", '7' to "gray",
        '8' to "dark_gray", '9' to "blue", 'a' to "green", 'b' to "aqua",
        'c' to "red", 'd' to "light_purple", 'e' to "yellow", 'f' to "white",
        'k' to "obfuscated", 'l' to "bold", 'm' to "strikethrough", 'n' to "underlined", 'o' to "italic", 'r' to "reset"
    )

    fun String.mm(): Component =
        miniMessage.deserialize(this.applySmallCaps())
            .decoration(TextDecoration.ITALIC, false)

    fun String.mm(vararg resolvers: TagResolver): Component {
        return miniMessage.deserialize(this, *resolvers)
            .decoration(TextDecoration.ITALIC, false)
    }

    fun String.applySmallCaps(): String =
        smallCapsRegex.replace(this) { smallCapsOutsideTags(it.groupValues[1]) }


    private fun smallCapsOutsideTags(input: String): String {
        val out = StringBuilder()
        var inTag = false

        for (c in input) {
            when {
                c == '<' -> { inTag = true; out.append(c) }
                c == '>' && inTag -> { inTag = false; out.append(c) }
                inTag -> out.append(c)
                else -> out.append(smallCapsMap[c.lowercaseChar()] ?: c)
            }
        }

        return out.toString()
    }


    fun String.legacyToMiniMessage(): String {
        val component = ampersandSerializer.deserialize(this)
        return MiniMessage.miniMessage().serialize(component)
    }

    fun String.translate(): String {
        val message = toMiniMessage()

        return try {
            legacySerializer.serialize(miniMessage.deserialize(message))
        } catch (ex: Exception) {
            message
        }
    }

    fun String.component(): Component {
        val message = toMiniMessage().applySmallCaps()

        return try {
            miniMessage.deserialize(message)
        } catch (ex: Exception) {
            Component.text(this)
        }
    }

    private fun String.toMiniMessage(): String {
        var message = this

        message = message.replace("&cb", "&#1D91FF")
        message = message.replace("&cr", "&#F50000")

        val matcher = HEX_PATTERN.matcher(message)
        while (matcher.find()) {
            val hex = matcher.group().takeLast(6)
            message = message.replace(matcher.group(), "<#$hex>")
        }

        return translateLegacyCodes(message)
    }

    private fun translateLegacyCodes(input: String): String {
        val builder = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if ((c == '&' || c == LEGACY_CHAR) && i + 1 < input.length) {
                val next = input[i + 1]

                if (next.lowercaseChar() == 'x') {
                    val hexEnd = matchExplodedHex(input, i + 2)
                    if (hexEnd != null) {
                        val hex = buildString {
                            var j = i + 2
                            repeat(6) {
                                append(input[j + 1])
                                j += 2
                            }
                        }
                        builder.append("<#").append(hex).append('>')
                        i = hexEnd
                        continue
                    }
                }

                val tag = LEGACY_TAGS[next.lowercaseChar()]
                if (tag != null) {
                    builder.append('<').append(tag).append('>')
                    i += 2
                    continue
                }
            }
            builder.append(c)
            i++
        }
        return builder.toString()
    }

    private fun matchExplodedHex(input: String, start: Int): Int? {
        var j = start
        repeat(6) {
            if (j + 1 >= input.length) return null
            if (input[j] != '&' && input[j] != LEGACY_CHAR) return null
            if (!input[j + 1].isHexDigit()) return null
            j += 2
        }
        return j
    }

    private fun Char.isHexDigit() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'


    // General Colors
    fun String.white() = "&#E2E2E2$this".translate()
    fun String.blue() = "&#1D91FF$this".translate()
    fun String.orange() = "&#FF5733$this".translate()
    fun String.purple() = "&#9966CC$this".translate()
    fun String.yellow() = "&#E7FF00$this".translate()
    fun String.gray() = "&#AAAAAA$this".translate()
    fun String.gold() = "&#FFD700$this".translate()
    fun String.red() = "&#F50000$this".translate()
    fun String.green() = "&#4BFF2F$this".translate()
    fun String.aqua() = "&#46FC2A$this".translate()
    fun String.pink() = "&#F100FF$this".translate()
    fun String.darkGray() = "&#2B2B2B$this".translate()
    fun String.darkGreen() = "&#003508$this".translate()
    fun String.darkRed() = "&#640000$this".translate()
    fun String.darkBlue() = "&#000B64$this".translate()
    fun String.darkAqua() = "&#004840$this".translate()
    fun String.darkPurple() = "&#33007A$this".translate()

    // Command Colors
    fun String.accent() = "&#4DA3FF$this".translate()
    fun String.accentDark() = "&#2B6EDB$this".translate()
    fun String.warning() = "&#FFB84D$this".translate()
    fun String.error() = "&#FF5C5C$this".translate()
    fun String.success() = "&#4DFF88$this".translate()

    fun String.bold() = "&l".translate()
}
