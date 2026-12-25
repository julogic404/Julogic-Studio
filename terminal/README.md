# Terminal julogic404

Módulo Android reutilizável: várias sessões com PTY real, separadores e gaveta, teclas extra,
menu e notificação em segundo plano. Usa o emulador `terminal-view` do Termux (Apache 2.0).

## Juntar a outro projeto

1. Copiar a pasta `terminal/` e, em `settings.gradle.kts`, acrescentar `include(":terminal")`
   e o repositório JitPack:

   ```kotlin
   maven("https://jitpack.io") {
       content {
           includeGroupByRegex("com\\.termux(\\..*)?")
           includeGroupByRegex("com\\.github\\.termux(\\..*)?")
       }
   }
   ```

2. Em `gradle/libs.versions.toml`: `termux = "0.118.0"`,
   `termux-terminal-view = { group = "com.termux.termux-app", name = "terminal-view", version.ref = "termux" }`,
   os plugins `android-library` e `kotlin-android`, e `androidx-core-ktx`, `androidx-appcompat` e `androidx-drawerlayout` (versão `1.2.0`).
3. No `app/build.gradle.kts`: `implementation(project(":terminal"))`.
4. Se a app suportar menos que Android 7, no manifesto da app:
   `<uses-sdk tools:overrideLibrary="com.termux.view,com.termux.terminal" />`.

A atividade tem de ser `AppCompatActivity` (tema AppCompat ou Material) e usar
`android:windowSoftInputMode="adjustResize"`.

## Usar

```kotlin
// Opcional, no início de onCreate
TerminalJulogic.config = ConfigTerminal(
    nome = "julogic404",
    comandos = listOf(ComandoApp("publicar", "publica o projeto")),
)

if (TerminalJulogic.disponivel) {
    // Ecrã inteiro, com gaveta de sessões
    FragmentTerminalEcra.criar(grupo = "global", pasta = filesDir)
    // Ou embutido num painel, com separadores
    FragmentTerminal.criar(grupo = "projeto:x", pasta = pastaDoProjeto)
}
```

O anfitrião implementa `AnfitriaoTerminal` para saber quando a última sessão fecha e para
receber os comandos declarados em `ConfigTerminal`.

## Limites

Corre o `sh` do Android. Não traz `pkg`/`apt`, Node nem Python.
