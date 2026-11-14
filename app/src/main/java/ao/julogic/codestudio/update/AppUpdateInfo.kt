package ao.julogic.codestudio.update

/**
 * Representa a resposta do endpoint `app-versao.json`.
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
