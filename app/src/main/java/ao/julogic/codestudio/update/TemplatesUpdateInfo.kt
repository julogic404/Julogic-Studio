package ao.julogic.codestudio.update

import ao.julogic.codestudio.model.Template

/**
 * Representa a resposta do endpoint `templates.json`.
 * Schema completo: EmptyActivity/docs/update-schemas/templates.md
 */
data class TemplatesUpdateInfo(
    val version: Int,
    val updatedAt: String?,
    val templates: List<Template>
)
