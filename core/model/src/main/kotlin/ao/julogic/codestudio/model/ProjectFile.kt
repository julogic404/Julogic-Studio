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

package ao.julogic.codestudio.model

import java.io.File
import java.util.UUID

/**
 * Ficheiro de texto editável de um projeto.
 *
 * [name] é o caminho relativo à raiz do projeto, sempre com '/' (ex.: "css/main.css").
 * O [id] é estável (sobrevive a copy()/renomear) e identifica separadores abertos.
 *
 * O conteúdo pode ser adiado (ver [lazy]): só é lido do disco quando alguém o pede.
 */
class ProjectFile private constructor(
    val id: String,
    val name: String,
    val type: FileType,
    @Volatile private var text: TextContent
) {
    constructor(
        id: String = UUID.randomUUID().toString(),
        name: String,
        type: FileType,
        content: String
    ) : this(id, name, type, TextContent.memory(content))

    /** Último segmento do caminho (ex.: "main.css"). */
    val baseName: String get() = name.substringAfterLast('/')

    /** Pasta que contém o ficheiro ("" na raiz). */
    val folder: String get() = if (name.contains('/')) name.substringBeforeLast('/') else ""

    /** Rótulo para a barra de estado (ex.: "PHP", "JSON", "HTML"). */
    val languageLabel: String get() = FileKinds.languageLabel(name, type)

    var content: String
        get() = text.value
        set(value) {
            // Valor igual ao já lido: mantém a ligação ao ficheiro em disco
            if (text.loadedValue != value) text = TextContent.memory(value)
        }

    /** Ficheiro em disco de onde veio o conteúdo, ou null se só existe em memória. */
    val source: File? get() = text.source

    val isLoaded: Boolean get() = text.loadedValue != null

    /** true se a última leitura falhou (ficheiro desapareceu ou não é texto UTF-8). */
    val loadFailed: Boolean get() = text.failed

    /** A cópia partilha a leitura adiada (lê-se uma só vez); alterar uma não altera a outra. */
    fun copy(id: String = this.id, name: String = this.name, type: FileType = this.type): ProjectFile =
        ProjectFile(id, name, type, text)

    /** O conteúdo passou a estar gravado em [file]. */
    fun bindTo(file: File) {
        val value = text.loadedValue ?: return
        text = TextContent.disk(file, value)
    }

    /** Lê o que faltar e deixa de depender do disco (antes de mover ou apagar a pasta). */
    fun detach() {
        val value = content
        if (!loadFailed) text = TextContent.memory(value)
    }

    companion object {
        fun lazy(name: String, type: FileType, source: File): ProjectFile =
            ProjectFile(UUID.randomUUID().toString(), name, type, TextContent.disk(source, null))
    }
}

/** Conteúdo de um ficheiro: em memória ou lido do disco na primeira utilização. */
private class TextContent(val source: File?, initial: String?) {
    @Volatile
    var loadedValue: String? = initial
        private set

    @Volatile
    var failed = false
        private set

    val value: String get() = loadedValue ?: load()

    @Synchronized
    private fun load(): String {
        loadedValue?.let { return it }
        val read = source?.let { TextCache.read(it) }
        failed = read == null
        if (read != null) loadedValue = read
        return read ?: ""
    }

    companion object {
        fun memory(value: String) = TextContent(null, value)
        fun disk(file: File, value: String?) = TextContent(file, value)
    }
}

enum class FileType(val extension: String, val mimeLabel: String) {
    HTML("html", "HTML"),
    CSS("css", "CSS"),
    JS("js", "JavaScript"),

    /** Qualquer outro ficheiro de texto (PHP, JSON, Markdown, ...): editável, sem realce por agora. */
    TEXT("txt", "Texto");

    companion object {
        fun fromExtension(ext: String): FileType = when (ext.lowercase()) {
            "html", "htm" -> HTML
            "css" -> CSS
            "js", "mjs" -> JS
            else -> TEXT
        }
    }
}

object FileKinds {
    private val textExtensions = setOf(
        "html", "htm", "css", "js", "mjs", "json", "txt", "md", "markdown", "php", "xml", "svg",
        "ts", "tsx", "mts", "cts", "jsx", "scss", "sass", "less", "yml", "yaml", "csv", "ini", "toml", "sql",
        "py", "vue", "webmanifest", "gitignore", "htaccess", "editorconfig"
    )

    private val textNames = setOf("license", "readme", "makefile", "dockerfile")

    private val labels = mapOf(
        "php" to "PHP", "json" to "JSON", "md" to "Markdown", "markdown" to "Markdown",
        "xml" to "XML", "svg" to "SVG", "ts" to "TypeScript", "tsx" to "TSX", "jsx" to "JSX",
        "scss" to "SCSS", "sass" to "Sass", "less" to "Less", "yml" to "YAML", "yaml" to "YAML",
        "csv" to "CSV", "sql" to "SQL", "py" to "Python", "vue" to "Vue", "txt" to "Texto"
    )

    /** true se o nome indica um ficheiro de texto que a app sabe abrir. */
    fun isTextName(fileName: String): Boolean {
        val lower = fileName.lowercase()
        val ext = lower.substringAfterLast('.', "")
        return ext in textExtensions || lower in textNames
    }

    fun languageLabel(path: String, type: FileType): String {
        if (type != FileType.TEXT) return type.mimeLabel
        val ext = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        return labels[ext] ?: "Texto"
    }
}
