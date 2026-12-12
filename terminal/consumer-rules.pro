# Termux: emulador e vista usam JNI e reflexão interna; não ofuscar.
-keep class com.termux.terminal.** { *; }
-keep class com.termux.view.** { *; }
