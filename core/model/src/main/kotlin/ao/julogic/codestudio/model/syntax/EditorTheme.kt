/*
 * Copyright 2026 JuLogic 404
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ao.julogic.codestudio.model.syntax

/**
 * Tema do editor: cores da superfície (fundo, texto, gutter, linha actual, selecção) e uma cor
 * por [TokenType]. Todas as cores são ARGB (Int), por isso este tipo é Kotlin puro.
 */
class EditorTheme(
    val id: String,
    val name: String,
    val dark: Boolean,
    val background: Int,
    val foreground: Int,
    val gutterBackground: Int,
    val gutterForeground: Int,
    val gutterDivider: Int,
    val currentLine: Int,
    val selection: Int,
    tokenColors: Map<TokenType, Int>
) {
    private val colors = IntArray(TokenType.values().size) { foreground }

    init {
        for ((type, color) in tokenColors) colors[type.ordinal] = color
        colors[TokenType.PLAIN.ordinal] = foreground
    }

    fun colorFor(type: TokenType): Int = colors[type.ordinal]
}

object EditorThemes {
    private fun rgb(hex: Long): Int = (0xFF000000L or hex).toInt()
    private fun argb(alpha: Int, hex: Long): Int = ((alpha.toLong() shl 24) or hex).toInt()

    private fun palette(
        comment: Long, string: Long, number: Long, keyword: Long, constant: Long, builtin: Long,
        function: Long, variable: Long, operator: Long, punctuation: Long, tag: Long, attrName: Long,
        attrValue: Long, entity: Long, doctype: Long, selector: Long, property: Long, value: Long,
        unit: Long, color: Long, atRule: Long, regex: Long, key: Long
    ): Map<TokenType, Int> = mapOf(
        TokenType.COMMENT to rgb(comment), TokenType.STRING to rgb(string), TokenType.NUMBER to rgb(number),
        TokenType.KEYWORD to rgb(keyword), TokenType.CONSTANT to rgb(constant), TokenType.BUILTIN to rgb(builtin),
        TokenType.FUNCTION to rgb(function), TokenType.VARIABLE to rgb(variable), TokenType.OPERATOR to rgb(operator),
        TokenType.PUNCTUATION to rgb(punctuation), TokenType.TAG to rgb(tag), TokenType.ATTR_NAME to rgb(attrName),
        TokenType.ATTR_VALUE to rgb(attrValue), TokenType.ENTITY to rgb(entity), TokenType.DOCTYPE to rgb(doctype),
        TokenType.SELECTOR to rgb(selector), TokenType.PROPERTY to rgb(property), TokenType.VALUE to rgb(value),
        TokenType.UNIT to rgb(unit), TokenType.COLOR to rgb(color), TokenType.AT_RULE to rgb(atRule),
        TokenType.REGEX to rgb(regex), TokenType.KEY to rgb(key)
    )

    /** Tema original da app (inspirado no GitHub Dark). */
    val JULOGIC_DARK = EditorTheme(
        id = "julogic-dark", name = "JuLogic Escuro", dark = true,
        background = rgb(0x0D1117), foreground = rgb(0xE6EDF3),
        gutterBackground = rgb(0x0D1117), gutterForeground = rgb(0x6A737D), gutterDivider = rgb(0x30363D),
        currentLine = argb(0x40, 0x161B22), selection = argb(0x55, 0x388BFD),
        tokenColors = palette(
            comment = 0x6A737D, string = 0xA5D6FF, number = 0xFFA657, keyword = 0xFF7B72, constant = 0xFFA657,
            builtin = 0x79C0FF, function = 0xD2A8FF, variable = 0x79C0FF, operator = 0xFF7B72,
            punctuation = 0x8B949E, tag = 0xFF7B72, attrName = 0x79C0FF, attrValue = 0xA5D6FF,
            entity = 0xD2A8FF, doctype = 0xFF7B72, selector = 0x7EE787, property = 0x79C0FF, value = 0xA5D6FF,
            unit = 0xFFA657, color = 0xD2A8FF, atRule = 0xFF7B72, regex = 0x7EE787, key = 0x79C0FF
        )
    )

    val JULOGIC_LIGHT = EditorTheme(
        id = "julogic-light", name = "JuLogic Claro", dark = false,
        background = rgb(0xFFFFFF), foreground = rgb(0x24292F),
        gutterBackground = rgb(0xF6F8FA), gutterForeground = rgb(0x6E7781), gutterDivider = rgb(0xD0D7DE),
        currentLine = argb(0x70, 0xEAEEF2), selection = argb(0x55, 0x54AEFF),
        tokenColors = palette(
            comment = 0x6E7781, string = 0x0A3069, number = 0x0550AE, keyword = 0xCF222E, constant = 0x0550AE,
            builtin = 0x0550AE, function = 0x8250DF, variable = 0x953800, operator = 0xCF222E,
            punctuation = 0x57606A, tag = 0x116329, attrName = 0x0550AE, attrValue = 0x0A3069,
            entity = 0x8250DF, doctype = 0x6E7781, selector = 0x116329, property = 0x0550AE, value = 0x0A3069,
            unit = 0x953800, color = 0x8250DF, atRule = 0xCF222E, regex = 0x116329, key = 0x0550AE
        )
    )

    val MONOKAI = EditorTheme(
        id = "monokai", name = "Monokai", dark = true,
        background = rgb(0x272822), foreground = rgb(0xF8F8F2),
        gutterBackground = rgb(0x1F201B), gutterForeground = rgb(0x90908A), gutterDivider = rgb(0x3E3D32),
        currentLine = argb(0x80, 0x3E3D32), selection = argb(0x80, 0x49483E),
        tokenColors = palette(
            comment = 0x75715E, string = 0xE6DB74, number = 0xAE81FF, keyword = 0xF92672, constant = 0xAE81FF,
            builtin = 0x66D9EF, function = 0xA6E22E, variable = 0xFD971F, operator = 0xF92672,
            punctuation = 0xF8F8F2, tag = 0xF92672, attrName = 0xA6E22E, attrValue = 0xE6DB74,
            entity = 0xAE81FF, doctype = 0x75715E, selector = 0xA6E22E, property = 0x66D9EF, value = 0xE6DB74,
            unit = 0xAE81FF, color = 0xAE81FF, atRule = 0xF92672, regex = 0xE6DB74, key = 0x66D9EF
        )
    )

    val DRACULA = EditorTheme(
        id = "dracula", name = "Dracula", dark = true,
        background = rgb(0x282A36), foreground = rgb(0xF8F8F2),
        gutterBackground = rgb(0x21222C), gutterForeground = rgb(0x6272A4), gutterDivider = rgb(0x44475A),
        currentLine = argb(0x80, 0x44475A), selection = argb(0x80, 0x44475A),
        tokenColors = palette(
            comment = 0x6272A4, string = 0xF1FA8C, number = 0xBD93F9, keyword = 0xFF79C6, constant = 0xBD93F9,
            builtin = 0x8BE9FD, function = 0x50FA7B, variable = 0xFFB86C, operator = 0xFF79C6,
            punctuation = 0xF8F8F2, tag = 0xFF79C6, attrName = 0x50FA7B, attrValue = 0xF1FA8C,
            entity = 0xBD93F9, doctype = 0x6272A4, selector = 0x50FA7B, property = 0x8BE9FD, value = 0xF1FA8C,
            unit = 0xFFB86C, color = 0xBD93F9, atRule = 0xFF79C6, regex = 0xFF5555, key = 0x8BE9FD
        )
    )

    val SOLARIZED_DARK = EditorTheme(
        id = "solarized-dark", name = "Solarized Escuro", dark = true,
        background = rgb(0x002B36), foreground = rgb(0x93A1A1),
        gutterBackground = rgb(0x00252E), gutterForeground = rgb(0x586E75), gutterDivider = rgb(0x073642),
        currentLine = argb(0x90, 0x073642), selection = argb(0x80, 0x0B4A5A),
        tokenColors = palette(
            comment = 0x586E75, string = 0x2AA198, number = 0xD33682, keyword = 0x859900, constant = 0xCB4B16,
            builtin = 0xB58900, function = 0x268BD2, variable = 0xCB4B16, operator = 0x859900,
            punctuation = 0x839496, tag = 0x268BD2, attrName = 0x93A1A1, attrValue = 0x2AA198,
            entity = 0xD33682, doctype = 0x586E75, selector = 0xB58900, property = 0x268BD2, value = 0x2AA198,
            unit = 0xCB4B16, color = 0xD33682, atRule = 0x859900, regex = 0xDC322F, key = 0x268BD2
        )
    )

    val ALL: List<EditorTheme> = listOf(JULOGIC_DARK, JULOGIC_LIGHT, MONOKAI, DRACULA, SOLARIZED_DARK)
    val DEFAULT: EditorTheme = JULOGIC_DARK

    fun byId(id: String?): EditorTheme = ALL.firstOrNull { it.id == id } ?: DEFAULT
}
