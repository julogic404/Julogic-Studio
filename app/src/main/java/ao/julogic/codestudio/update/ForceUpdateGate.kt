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

package ao.julogic.codestudio.update

import android.app.Activity
import android.content.Intent
import android.net.Uri
import ao.julogic.codestudio.R
import ao.julogic.codestudio.util.AppDialog

/**
 * Bloqueio de actualização obrigatória (`force:true`).
 *
 * Estratégia:
 *  1. Ao arrancar a Activity principal, consultamos o cache local
 *     ([UpdateService.getBlockingUpdate]). Se já sabemos que a versão
 *     instalada está desactualizada e o servidor marcou como obrigatória,
 *     bloqueamos imediatamente — mesmo sem internet.
 *  2. Em paralelo, disparamos um [UpdateService.checkAppUpdate] remoto.
 *     Se o servidor voltar a confirmar `force:true`, o cache é
 *     actualizado e mostramos o diálogo. Se o servidor tiver relaxado
 *     a obrigatoriedade, a próxima resposta grava um cache não-força
 *     e o bloqueio desaparece nas próximas aberturas.
 *
 * O diálogo é não-cancelável: o único caminho normal é "Descarregar"
 * (abre o [AppUpdateInfo.downloadUrl] no browser). "Sair" fecha o app.
 */
object ForceUpdateGate {

    fun enforce(activity: Activity) {
        // 1) Bloqueio offline via cache.
        UpdateService.getBlockingUpdate(activity)?.let { showBlockingDialog(activity, it) }

        // 2) Refresh remoto — actualiza o cache e re-avalia.
        UpdateService.checkAppUpdate(activity) { hasUpdate, info, _ ->
            if (activity.isFinishing || activity.isDestroyed) return@checkAppUpdate
            if (hasUpdate && info != null && info.force) {
                showBlockingDialog(activity, info)
            }
        }
    }

    private var dialogShown = false

    private fun showBlockingDialog(activity: Activity, info: AppUpdateInfo) {
        if (dialogShown) return
        dialogShown = true

        val changelog = if (info.changelog.isEmpty()) "—"
        else info.changelog.joinToString("\n") { "• $it" }

        val msg = buildString {
            append(activity.getString(R.string.force_update_message, info.versionName))
            append("\n\n")
            append(changelog)
        }

        val builder = AppDialog.builder(activity)
            .setTitle(R.string.force_update_title)
            .setMessage(msg)
            .setCancelable(false)

        if (!info.downloadUrl.isNullOrBlank()) {
            builder.setPositiveButton(R.string.update_download) { _, _ ->
                dialogShown = false
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl)))
                activity.finishAffinity()
            }
        }
        builder.setNegativeButton(R.string.force_update_exit) { _, _ ->
            activity.finishAffinity()
        }

        val dlg = builder.create()
        dlg.setOnDismissListener { dialogShown = false }
        dlg.show()
    }
}
