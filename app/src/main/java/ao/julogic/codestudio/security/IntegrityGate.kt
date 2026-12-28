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

package ao.julogic.codestudio.security

import android.app.Activity
import android.content.Context
import androidx.appcompat.app.AlertDialog
import ao.julogic.codestudio.BuildConfig
import ao.julogic.codestudio.R

/**
 * Combina as verificações de integridade e apresenta o estado ao
 * utilizador na tela inicial:
 *  - [TamperCheck] (package + debuggable + assinatura)
 *  - [DebuggerCheck] (opcional, apenas em release)
 *
 * `evaluate` é *puro*: retorna o estado. `enforce` decide o que fazer
 * — em release, se a assinatura não bate, mostramos um diálogo não
 * cancelável e fechamos o app.
 */
object IntegrityGate {

    enum class Status { OK, TAMPERED, DEBUGGER, SIGNATURE_MISMATCH }

    data class Report(
        val status: Status,
        val signatureSha256: String?,
        val expectedSha256: String,
        val reason: String?
    )

    fun evaluate(context: Context): Report {
        val expected = BuildConfig.EXPECTED_SIGNATURE_SHA256
        val current = AppSignature.currentSha256(context)

        val tamper = TamperCheck.check(context)
        if (!tamper.ok) {
            val status = if (tamper.reason == "signature_mismatch") Status.SIGNATURE_MISMATCH
                         else Status.TAMPERED
            return Report(status, current, expected, tamper.reason)
        }
        if (DebuggerCheck.isDebuggerAttached()) {
            return Report(Status.DEBUGGER, current, expected, "debugger_attached")
        }
        return Report(Status.OK, current, expected, null)
    }

    /**
     * Em release, se detectarmos assinatura errada ou tampering
     * bloqueamos com diálogo não-cancelável. Em debug apenas
     * devolvemos o report para a UI mostrar.
     */
    fun enforce(activity: Activity): Report {
        val report = evaluate(activity)
        if (BuildConfig.DEBUG) return report

        when (report.status) {
            Status.SIGNATURE_MISMATCH, Status.TAMPERED -> {
                AlertDialog.Builder(activity)
                    .setTitle(R.string.integrity_blocked_title)
                    .setMessage(activity.getString(R.string.integrity_blocked_msg, report.reason ?: "unknown"))
                    .setCancelable(false)
                    .setPositiveButton(R.string.force_update_exit) { _, _ -> activity.finishAffinity() }
                    .show()
            }
            else -> Unit
        }
        return report
    }
}
