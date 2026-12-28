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

import android.content.Context
import android.content.pm.ApplicationInfo
import ao.julogic.codestudio.BuildConfig

/**
 * Anti-tamper básico. Detecta cenários comuns de repackaging /
 * modificação do APK original:
 *
 *  - `applicationId` foi renomeado (defesa contra clones).
 *  - APK release marcado como `debuggable` (build re-empacotado).
 *  - Assinatura não corresponde ao SHA-256 esperado.
 *
 * Todas as verificações são combinadas em [check] que retorna um
 * [TamperResult] com o motivo do primeiro problema encontrado.
 */
object TamperCheck {

    data class TamperResult(
        val ok: Boolean,
        val reason: String? = null
    )

    fun check(context: Context): TamperResult {
        // 1) Nome de pacote esperado.
        val expectedPkg = BuildConfig.EXPECTED_PACKAGE_NAME
        val actualPkg = context.packageName
        if (expectedPkg.isNotBlank() && expectedPkg != actualPkg) {
            return TamperResult(false, "package_mismatch")
        }

        // 2) Release não pode ser debuggable.
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!BuildConfig.DEBUG && debuggable) {
            return TamperResult(false, "release_debuggable")
        }

        // 3) Assinatura tem de bater com a esperada (só release; em debug
        //    a chave é a `debug.keystore` do dev, ignoramos).
        if (!BuildConfig.DEBUG) {
            val expected = BuildConfig.EXPECTED_SIGNATURE_SHA256
            if (expected.isNotBlank() && !AppSignature.isValid(context, expected)) {
                return TamperResult(false, "signature_mismatch")
            }
        }

        return TamperResult(true)
    }
}
