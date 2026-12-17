package ao.julogic.codestudio.model

import java.util.UUID

/**
 * Ficheiro de texto editável de um projeto.
 *
 * [name] é o caminho relativo à raiz do projeto, sempre com '/' (ex.: "css/main.css").
 * O [id] é estável (sobrevive a copy()/renomear) e identifica separadores abertos.
 */
data class ProjectFile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: FileType,
    var content: String
) {
    /** Último segmento do caminho (ex.: "main.css"). */
    val baseName: String get() = name.substringAfterLast('/')

    /** Pasta que contém o ficheiro ("" na raiz). */
    val folder: String get() = if (name.contains('/')) name.substringBeforeLast('/') else ""

    /** Rótulo para a barra de estado (ex.: "PHP", "JSON", "HTML"). */
    val languageLabel: String get() = FileKinds.languageLabel(name, type)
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
