# JuLogic Studio

**Desenvolva. Compile. Inove.** Um ambiente de desenvolvimento web no telemóvel Android.

## O que consegue fazer
- **Editor** de HTML, CSS, JavaScript, TypeScript, JSON e PHP com realce de sintaxe, dobragem de código, sugestões, Emmet e pesquisa e substituição.
- **Pré-visualização** dentro da app, com execução automática, consola de erros e logs, REPL de JavaScript e ecrã inteiro com gestos.
- **Projectos Vite / TypeScript**: transpila `.ts`, `.tsx` e `.jsx` no dispositivo. Não verifica tipos.
- **Terminal** Linux integrado (Android 7.0 ou superior).
- **Compilar APK** a partir do seu projecto web, assinada no próprio telemóvel, com opção de exportar e importar a chave.
- **Projectos e templates**, incluindo templates descarregados do servidor.
- **Actualizações** da app e dos recursos.

## Requisitos
Android 5.0 ou superior. Os pacotes `package.json` vêm de `esm.sh` e precisam de internet.

## Módulos
| Módulo | Função |
|---|---|
| `:app` | editor, preview e definições |
| `:core:model` | modelo de projecto e realce de sintaxe |
| `:lang:*` | Emmet, realce no editor e sugestões |
| `:terminal` | terminal reutilizável ([README](terminal/README.md)) |
| `:webshell` | modelo das APKs geradas |

## Compilar
Precisa de JDK 17 e do Android SDK 36:

```bash
./gradlew :app:assembleDebug
./gradlew test
```

Para release, defina `JULOGIC_STORE_FILE`, `JULOGIC_STORE_PASSWORD`, `JULOGIC_KEY_ALIAS` e `JULOGIC_KEY_PASSWORD` fora do repositório.

**Forks:** a release confirma o nome do pacote e a assinatura oficial. Altere `EXPECTED_SIGNATURE_SHA256`, `EXPECTED_PACKAGE_NAME`, `applicationId` e `UPDATE_BASE_URL` em `app/build.gradle.kts`, senão a app fecha ao abrir.

## Documentos
[Contribuir](CONTRIBUTING.md) · [Código de Conduta](CODE_OF_CONDUCT.md) · [Privacidade](PRIVACY.md) · [Segurança](SECURITY.md) · [Terceiros](THIRD_PARTY_NOTICES.md)

## Licença
Copyright 2026 JuLogic 404. [Apache License 2.0](LICENSE). A licença não concede direitos sobre o nome ou o logótipo JuLogic.
