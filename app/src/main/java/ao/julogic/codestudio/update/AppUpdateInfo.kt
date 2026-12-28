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

package ao.julogic.codestudio.update

/**
 * Representa a resposta do endpoint `jcs.json`.
 * Schema completo: EmptyActivity/docs/update-schemas/app-versao.md
 *
 * O campo [force] é lido de `force` (novo) ou `mandatory` (legado).
 * Quando true, o app fica bloqueado até o utilizador actualizar.
 */
data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val releaseDate: String?,
    val size: String?,
    val downloadUrl: String?,
    val changelog: List<String>,
    val force: Boolean
) {
    /** Alias legado — mantido por compatibilidade com código antigo. */
    val mandatory: Boolean get() = force
}
