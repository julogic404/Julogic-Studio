# Julogic-Studio
Ambiente de desenvolvimento web 

## Módulos

- `:app` — aplicação (editor, pré-visualização, definições).
- `:core:model`, `:lang:*` — modelo de projeto, realce, Emmet e sugestões (Kotlin puro).
- `:terminal` — terminal real reutilizável (`ao.julogic.terminal`, ver `terminal/README.md`), com banner `julogic404`.
  Usado no ecrã inicial (cartão **Terminal**) e como separador **TERMINAL** do painel
  inferior do editor (ao lado da **CONSOLA**, que continua a ser o registo de logs e o
  REPL de JavaScript da pré-visualização). Depende de `com.termux.termux-app:terminal-view`
  (JitPack, ver `settings.gradle.kts`).

### Projetos Vite / TypeScript

O preview transforma `.ts`, `.tsx`, `.jsx` (e `.js` de projetos Vite) ao serem pedidos, como o servidor
de desenvolvimento do Vite: remove tipos, resolve imports sem extensão e aliases do `tsconfig`, importa
CSS/JSON/ficheiros a partir de JS, serve `public/` na raiz e traduz `import.meta.env`. O compilador do
TypeScript corre num WebView escondido (`app/src/main/assets/ts/`, ver `TsEngine`). Não verifica tipos.
Pacotes do `package.json` são carregados de `esm.sh` (precisa de internet).
