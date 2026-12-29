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

package ao.julogic.codestudio.util

import ao.julogic.codestudio.util.tr
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * Pede, na primeira abertura, todas as permissões que o app precisa para
 * funcionar plenamente:
 *   - POST_NOTIFICATIONS (API 33+)  -> progresso do download
 *   - READ_EXTERNAL_STORAGE (<= API 32) -> abrir ficheiros
 *   - MANAGE_EXTERNAL_STORAGE (API 30+) -> gravar projectos em /Downloads
 *   - REQUEST_INSTALL_PACKAGES -> instalar APK baixado (auto-update)
 *
 * Chame [request] no onCreate da Activity principal. Só corre uma vez;
 * o estado fica gravado em SharedPreferences.
 */
object PermissionsBootstrap {

    private const val PREFS = "codestudio_bootstrap"
    private const val KEY_ASKED = "permissions_asked_v1"

    fun request(activity: AppCompatActivity) {
        val prefs = activity.getSharedPreferences(PREFS, 0)
        if (prefs.getBoolean(KEY_ASKED, false)) return

        AppDialog.builder(activity)
            .setTitle(tr("Permissões necessárias", "Permissions needed"))
            .setMessage(
                tr("Para funcionar plenamente o JuLogic Studio precisa de:\n\n", "To work fully, JuLogic Studio needs:\n\n") +
                        tr("• Notificações — mostrar progresso das actualizações\n", "• Notifications — show update progress\n") +
                        tr("• Armazenamento — guardar/abrir os seus projectos\n", "• Storage — save and open your projects\n") +
                        tr("• Instalar apps — aplicar actualizações automáticas\n\n", "• Install apps — apply automatic updates\n\n") +
                        tr("Estas permissões só serão pedidas nesta primeira abertura.", "These permissions are only requested on this first launch.")
            )
            .setCancelable(false)
            .setPositiveButton(tr("Continuar", "Continue")) { _, _ ->
                prefs.edit().putBoolean(KEY_ASKED, true).apply()
                requestRuntimePermissions(activity)
            }
            .show()
    }

    private fun requestRuntimePermissions(activity: AppCompatActivity) {
        val perms = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    activity, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) perms += Manifest.permission.POST_NOTIFICATIONS
        }

        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            if (ContextCompat.checkSelfPermission(
                    activity, Manifest.permission.READ_EXTERNAL_STORAGE
                ) != PackageManager.PERMISSION_GRANTED
            ) perms += Manifest.permission.READ_EXTERNAL_STORAGE
        }

        val launcher = activity.activityResultRegistry.register(
            "bootstrap_perms",
            ActivityResultContracts.RequestMultiplePermissions()
        ) { _ ->
            requestSpecialPermissions(activity)
        }

        if (perms.isNotEmpty()) {
            launcher.launch(perms.toTypedArray())
        } else {
            requestSpecialPermissions(activity)
        }
    }

    private fun requestSpecialPermissions(activity: AppCompatActivity) {
        // MANAGE_EXTERNAL_STORAGE (API 30+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !Environment.isExternalStorageManager()
        ) {
            AppDialog.builder(activity)
                .setTitle(tr("Acesso a todos os ficheiros", "All files access"))
                .setMessage(tr("Permita o acesso completo ao armazenamento para guardar/abrir os seus projectos em Downloads.", "Allow full storage access to save and open your projects in Downloads."))
                .setPositiveButton(tr("Abrir definições", "Open settings")) { _, _ ->
                    try {
                        activity.startActivity(
                            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                                .setData(Uri.parse("package:${activity.packageName}"))
                        )
                    } catch (_: Exception) {
                        activity.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                    askInstallPermission(activity)
                }
                .setNegativeButton(tr("Agora não", "Not now")) { _, _ -> askInstallPermission(activity) }
                .show()
        } else {
            askInstallPermission(activity)
        }
    }

    private fun askInstallPermission(activity: AppCompatActivity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !activity.packageManager.canRequestPackageInstalls()
        ) {
            AppDialog.builder(activity)
                .setTitle(tr("Instalar actualizações", "Install updates"))
                .setMessage(tr("Autorize a instalação de apps desta origem para aplicar actualizações automáticas.", "Allow installing apps from this source to apply automatic updates."))
                .setPositiveButton(tr("Autorizar", "Allow")) { _, _ ->
                    try {
                        activity.startActivity(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                                .setData(Uri.parse("package:${activity.packageName}"))
                        )
                    } catch (_: Exception) { /* dispositivo sem esse ecrã */ }
                }
                .setNegativeButton(tr("Agora não", "Not now"), null)
                .show()
        }
    }
}