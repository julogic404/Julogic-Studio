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

object MimeTypes {
    private val byExtension = mapOf(
        "html" to "text/html", "htm" to "text/html",
        "css" to "text/css",
        "js" to "text/javascript", "mjs" to "text/javascript",
        // TypeScript/JSX: o preview serve o resultado já transformado, por isso é JavaScript para o browser
        "ts" to "text/javascript", "tsx" to "text/javascript", "mts" to "text/javascript",
        "cts" to "text/javascript", "jsx" to "text/javascript",
        "json" to "application/json", "map" to "application/json",
        "webmanifest" to "application/manifest+json",
        "xml" to "application/xml", "svg" to "image/svg+xml",
        "txt" to "text/plain", "md" to "text/plain", "php" to "text/plain", "csv" to "text/csv",
        "png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "gif" to "image/gif",
        "webp" to "image/webp", "avif" to "image/avif", "ico" to "image/x-icon", "bmp" to "image/bmp",
        "woff" to "font/woff", "woff2" to "font/woff2", "ttf" to "font/ttf", "otf" to "font/otf",
        "mp3" to "audio/mpeg", "wav" to "audio/wav", "ogg" to "audio/ogg", "m4a" to "audio/mp4",
        "mp4" to "video/mp4", "webm" to "video/webm",
        "wasm" to "application/wasm", "pdf" to "application/pdf"
    )

    fun forPath(path: String): String =
        byExtension[ProjectPaths.extension(path).lowercase()] ?: "application/octet-stream"

    /** true se o conteúdo deve ser servido com charset utf-8. */
    fun isTextual(mime: String): Boolean =
        mime.startsWith("text/") || mime == "application/json" || mime == "application/xml" ||
            mime == "image/svg+xml" || mime == "application/manifest+json"
}
