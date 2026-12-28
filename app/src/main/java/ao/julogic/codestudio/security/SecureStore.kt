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
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Wrapper sobre [EncryptedSharedPreferences] para armazenar dados
 * sensíveis (tokens, chaves, preferências privadas) cifrados em
 * repouso com uma chave gerida pelo Android Keystore.
 *
 * Uso:
 * ```
 * val prefs = SecureStore.get(context)
 * prefs.edit().putString("api_token", token).apply()
 * val token = prefs.getString("api_token", null)
 * ```
 *
 * Fallback: se por qualquer razão (dispositivo com Keystore corrompido,
 * emuladores antigos) a criação falhar, caímos para um SharedPreferences
 * regular chamado `codestudio_secure_fallback` — o app continua a
 * funcionar mas os dados NÃO ficam cifrados. Nunca guarde segredos de
 * produção sem antes confirmar via [isEncrypted].
 */
object SecureStore {

    private const val PREF_NAME = "codestudio_secure"
    private const val FALLBACK_NAME = "codestudio_secure_fallback"

    @Volatile
    private var cached: SharedPreferences? = null

    @Volatile
    private var encrypted: Boolean = false

    fun get(context: Context): SharedPreferences {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val appCtx = context.applicationContext
            val prefs = try {
                val masterKey = MasterKey.Builder(appCtx)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                val p = EncryptedSharedPreferences.create(
                    appCtx,
                    PREF_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
                encrypted = true
                p
            } catch (_: Throwable) {
                encrypted = false
                appCtx.getSharedPreferences(FALLBACK_NAME, Context.MODE_PRIVATE)
            }
            cached = prefs
            return prefs
        }
    }

    /** true se o storage retornado por [get] é efectivamente cifrado. */
    fun isEncrypted(): Boolean = encrypted
}
