# Templates remotos em ZIP

1. Crie `templates-src/<id>/` com `template.json`, os ficheiros do projeto e (opcional) `thumbnail.png`.
2. GitHub > Actions > **Templates** > Run workflow. Indique uma versão **maior** que a publicada.
3. Descarregue o artefacto e copie `templates.json` e a pasta `templates/` para o endereço base da app
   (`UPDATE_BASE_URL`, em `app/build.gradle.kts`).

Exemplo de `template.json`:

```json
{ "name": "Página simples", "description": "Base HTML e CSS", "icon": "📄" }
```

Entradas antigas do catálogo, com `files` dentro do JSON, continuam a funcionar.
