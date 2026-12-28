# Copyright 2026 JuLogic 404
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

# ==============================================================
# JuLogic Studio — ProGuard / R8 rules (release)
# ==============================================================

# Preserva linhas para stack traces úteis; renomeia apenas o
# nome do ficheiro original para não vazar a estrutura de packages.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Assinaturas genéricas e anotações usadas por reflexão.
-keepattributes Signature,*Annotation*,EnclosingMethod,InnerClasses

# ------------------------------------------------------------
# Assinatura das APKs geradas (apksig).
# ------------------------------------------------------------
-keep class com.android.apksig.** { *; }
-dontwarn com.android.apksig.**

# ------------------------------------------------------------
# Kotlin / AndroidX básicos
# ------------------------------------------------------------
-dontwarn kotlin.**
-dontwarn kotlinx.**
-dontwarn org.jetbrains.annotations.**

# ------------------------------------------------------------
# Peso: juntar as classes ofuscadas num só pacote e remover os
# registos de depuração (Log.v / Log.d) da versão final.
# ------------------------------------------------------------
-repackageclasses ''
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

# ------------------------------------------------------------
# Lidos no ecrã de atualização.
# ------------------------------------------------------------
-keep class ao.julogic.codestudio.update.AppUpdateInfo { *; }
-keep class ao.julogic.codestudio.update.TemplatesUpdateInfo { *; }

# ------------------------------------------------------------
# Fragmentos / Activities instanciados por nome pelo framework.
# ------------------------------------------------------------
-keep public class * extends androidx.fragment.app.Fragment
-keep public class * extends android.app.Activity

# ------------------------------------------------------------
# androidx.security.crypto (Tink usa reflection interna).
# ------------------------------------------------------------
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**
-keep class androidx.security.crypto.** { *; }

# ------------------------------------------------------------
# Segurança: NÃO ofuscar os checks — se um atacante os remove,
# preferimos ver o crash claro no logcat de dispositivo de teste.
# ------------------------------------------------------------
-keep class ao.julogic.codestudio.security.** { *; }

# ------------------------------------------------------------
# WebView usada pelo PreviewActivity (JS habilitado).
# ------------------------------------------------------------
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
