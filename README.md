# Julogic-Studio
Ambiente de desenvolvimento web 

## Módulos

- `:app` — aplicação (editor, pré-visualização, definições).
- `:core:model`, `:lang:*` — modelo de projeto, realce, Emmet e sugestões (Kotlin puro).
- `:terminal` — terminal real (PTY + emulador do Termux), com banner `julogic404`.
  Usado no ecrã inicial (cartão **Terminal**) e como separador **TERMINAL** do painel
  inferior do editor (ao lado da **CONSOLA**, que continua a ser o registo de logs e o
  REPL de JavaScript da pré-visualização). Depende de `com.termux.termux-app:terminal-view`
  (JitPack, ver `settings.gradle.kts`).
