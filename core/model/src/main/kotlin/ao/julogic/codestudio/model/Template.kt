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

import org.json.JSONObject

data class Template(
    val id: String,
    val name: String,
    val description: String,
    val icon: String,
    val files: List<ProjectFile>,
    val remote: Boolean = false,
    /** Endereço do ZIP (absoluto ou relativo ao catálogo); null = ficheiros dentro do próprio JSON. */
    val zip: String? = null,
    val sha256: String? = null
) {
    companion object {
        /**
         * Constrói um Template a partir de um JSONObject com o schema definido
         * em docs/update-schemas/templates.md.
         */
        fun fromJson(obj: JSONObject, remote: Boolean = true): Template {
            val filesArr = obj.optJSONArray("files")
            val files = mutableListOf<ProjectFile>()
            if (filesArr != null) {
                for (i in 0 until filesArr.length()) {
                    val f = filesArr.getJSONObject(i)
                    val typeStr = f.optString("type", "HTML").uppercase()
                    val type = runCatching { FileType.valueOf(typeStr) }.getOrDefault(FileType.HTML)
                    files += ProjectFile(
                        name = f.optString("name", "index.html"),
                        type = type,
                        content = f.optString("content", "")
                    )
                }
            }
            return Template(
                id = obj.optString("id", "remote-${System.currentTimeMillis()}"),
                name = obj.optString("name", "Template"),
                description = obj.optString("description", ""),
                icon = obj.optString("icon", "📦"),
                files = files,
                remote = remote,
                zip = obj.optString("zip").ifBlank { null },
                sha256 = obj.optString("sha256").ifBlank { null }?.lowercase()?.removePrefix("sha256:")?.trim()
            )
        }
    }
}
