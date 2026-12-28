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

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Descrição de um projeto que precisa de transformação de módulos no preview (como o servidor de
 * desenvolvimento do Vite): TypeScript/JSX, imports sem extensão, CSS/JSON/assets importados a
 * partir de JS e pacotes do package.json.
 *
 * [key] muda quando mudam os caminhos, o package.json ou o tsconfig (não com o texto dos ficheiros),
 * por isso o motor só precisa de receber o projeto outra vez quando a estrutura muda.
 */
class ModuleProject(
    val key: String,
    val paths: List<String>,
    val deps: Map<String, String>,
    val tsconfig: String?
) {
    /** Formato que o runner.js espera em `project`. */
    fun toJson(): JSONObject = JSONObject()
        .put("paths", JSONArray(paths))
        .put("deps", JSONObject(deps))
        .put("tsconfig", tsconfig ?: "")

    companion object {
        private val SOURCE_EXT = setOf("ts", "tsx", "mts", "cts", "jsx")
        private val PLAIN_JS_EXT = setOf("js", "mjs")

        /** JS acima disto (bibliotecas empacotadas) não vale a pena reescrever. */
        private const val MAX_PLAIN_JS_CHARS = 400_000

        /**
         * null se o projeto não precisa de transformação (HTML/CSS/JS simples).
         * Precisa quando há ficheiros TypeScript/JSX ou quando o package.json usa o Vite.
         * [assetPaths] são os ficheiros que não são texto (imagens, fontes...): contam para resolver imports.
         */
        fun detect(files: List<PreviewFile>, assetPaths: Collection<String> = emptyList()): ModuleProject? {
            val hasSources = files.any { ProjectPaths.extension(it.path).lowercase() in SOURCE_EXT }
            val pkg = files.firstOrNull { it.path == "package.json" }?.content
            val deps = parseDeps(pkg)
            val usesVite = deps.containsKey("vite") || files.any { it.path.startsWith("vite.config.") }
            if (!hasSources && !usesVite) return null

            val tsconfig = files.firstOrNull { it.path == "tsconfig.json" }?.content
            val paths = (files.map { it.path } + assetPaths).distinct().sorted()

            val digest = MessageDigest.getInstance("SHA-1")
            digest.update(paths.joinToString("\n").toByteArray(Charsets.UTF_8))
            digest.update((pkg ?: "").toByteArray(Charsets.UTF_8))
            digest.update((tsconfig ?: "").toByteArray(Charsets.UTF_8))
            val key = digest.digest().joinToString("") { "%02x".format(it) }
            return ModuleProject(key, paths, deps, tsconfig)
        }

        /** Este ficheiro passa pelo transformador antes de ser servido? */
        fun needsTransform(path: String, contentLength: Int): Boolean {
            val ext = ProjectPaths.extension(path).lowercase()
            if (ext in SOURCE_EXT) return true
            if (ext in PLAIN_JS_EXT) {
                return !path.lowercase().contains(".min.") && contentLength <= MAX_PLAIN_JS_CHARS
            }
            return false
        }

        private fun parseDeps(packageJson: String?): Map<String, String> {
            if (packageJson.isNullOrBlank()) return emptyMap()
            return try {
                val root = JSONObject(packageJson)
                val out = LinkedHashMap<String, String>()
                // dependencies tem prioridade sobre devDependencies
                for (section in listOf("devDependencies", "dependencies")) {
                    val obj = root.optJSONObject(section) ?: continue
                    for (name in obj.keys()) out[name] = obj.optString(name, "")
                }
                out
            } catch (_: Exception) {
                emptyMap()
            }
        }
    }
}
