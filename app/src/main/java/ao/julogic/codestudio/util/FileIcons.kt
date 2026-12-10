package ao.julogic.codestudio.util

import androidx.annotation.DrawableRes
import ao.julogic.codestudio.R

/**
 * Ícone de cada tipo de ficheiro (explorador e separadores).
 * Escolhe-se pela extensão; o que não for reconhecido usa o ícone genérico.
 */
object FileIcons {
    @DrawableRes
    fun forName(fileName: String): Int {
        val ext = fileName.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        return when (ext) {
            "html", "htm" -> R.drawable.ic_file_html
            "css" -> R.drawable.ic_file_css
            "js", "mjs", "jsx" -> R.drawable.ic_file_javascript
            "ts", "tsx" -> R.drawable.ic_file_typescript
            "json", "webmanifest" -> R.drawable.ic_file_json
            "md", "markdown" -> R.drawable.ic_file_markdown
            "py" -> R.drawable.ic_file_python
            "xml", "svg" -> R.drawable.ic_file_xml
            "sh", "bash", "zsh" -> R.drawable.ic_file_shell
            "kt", "kts" -> R.drawable.ic_file_kotlin
            "java" -> R.drawable.ic_file_java
            else -> R.drawable.ic_file_unknown
        }
    }
}
