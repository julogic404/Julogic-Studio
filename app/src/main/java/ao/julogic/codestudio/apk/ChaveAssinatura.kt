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

package ao.julogic.codestudio.apk

import ao.julogic.codestudio.util.tr
import android.content.Context
import ao.julogic.codestudio.model.apk.Chaves
import java.io.DataInputStream
import java.io.DataOutputStream
import com.android.apksig.ApkSigner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * Chave com que as APKs geradas são assinadas. Uma atualização de uma app só instala se for assinada
 * com a mesma chave: por isso pode ser exportada e importada.
 *
 * Fica em noBackupFilesDir (fora das cópias de segurança), com uma palavra-passe aleatória.
 */
class ChaveAssinatura private constructor(private val chave: Chaves.Chave) {

    fun assinar(entrada: File, saida: File, minSdk: Int) {
        val assinante = ApkSigner.SignerConfig.Builder("julogic", chave.privada, chave.cadeia.toList()).build()
        ApkSigner.Builder(listOf(assinante))
            .setInputApk(entrada)
            .setOutputApk(saida)
            .setMinSdkVersion(minSdk)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .build()
            .sign()
    }

    companion object {
        /** Palavra-passe fixa das versões anteriores; só serve para migrar a chave antiga. */
        private const val SENHA_ANTIGA = "julogic"

        private fun ficheiro(ctx: Context) = File(ctx.noBackupFilesDir, "chaves/julogic.chave")
        private fun antigo(ctx: Context) = File(ctx.filesDir, "chaves/julogic.p12")

        /** A chave guardada; migra a antiga ou cria uma nova se não houver nenhuma. */
        @Synchronized
        fun obter(ctx: Context): ChaveAssinatura {
            val atual = ficheiro(ctx)
            val velho = antigo(ctx)
            if (!atual.exists()) {
                val chave = if (velho.exists()) {
                    Chaves.abrir(velho.readBytes(), SENHA_ANTIGA.toCharArray(), null, null)
                } else {
                    criar()
                }
                guardar(ctx, chave)
            }
            velho.delete()
            return DataInputStream(atual.inputStream()).use { entrada ->
                val senha = entrada.readUTF().toCharArray()
                ChaveAssinatura(Chaves.abrir(entrada.readBytes(), senha, null, null))
            }
        }

        /** PKCS12 protegido com a palavra-passe escolhida pelo utilizador. */
        fun exportar(ctx: Context, senha: CharArray): ByteArray = Chaves.paraPkcs12(obter(ctx).chave, senha)

        /** Aceita JKS, PKCS12 ou BKS. Só substitui a chave atual se o ficheiro abrir. */
        @Synchronized
        fun importar(ctx: Context, dados: ByteArray, senha: CharArray, alias: String?, senhaChave: CharArray?) {
            guardar(ctx, Chaves.abrir(dados, senha, alias, senhaChave))
            antigo(ctx).delete()
        }

        private fun guardar(ctx: Context, chave: Chaves.Chave) {
            val aleatorio = ByteArray(24).also { SecureRandom().nextBytes(it) }
            val senha = aleatorio.joinToString("") { "%02x".format(it) }
            val destino = ficheiro(ctx).apply { parentFile?.mkdirs() }
            val parte = File(destino.path + ".parte")
            DataOutputStream(parte.outputStream()).use {
                it.writeUTF(senha)
                it.write(Chaves.paraPkcs12(chave, senha.toCharArray()))
            }
            check(parte.renameTo(destino)) { tr("Não foi possível guardar a chave", "Could not save the key") }
        }

        private fun criar(): Chaves.Chave {
            val par = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }.generateKeyPair()
            return Chaves.Chave(par.private, arrayOf(autoAssinado(par.public, par.private)))
        }

        // Certificado X.509 mínimo em DER: o Android não traz uma API para o criar fora do KeyStore
        private fun der(etiqueta: Int, vararg partes: ByteArray): ByteArray {
            val corpo = ByteArrayOutputStream().apply { partes.forEach { write(it) } }.toByteArray()
            val s = ByteArrayOutputStream()
            s.write(etiqueta)
            if (corpo.size < 128) {
                s.write(corpo.size)
            } else {
                val n = BigInteger.valueOf(corpo.size.toLong()).toByteArray().dropWhile { it == 0.toByte() }
                s.write(0x80 or n.size)
                n.forEach { s.write(it.toInt()) }
            }
            s.write(corpo)
            return s.toByteArray()
        }

        private fun autoAssinado(publica: PublicKey, privada: PrivateKey): X509Certificate {
            // sha256WithRSAEncryption (1.2.840.113549.1.1.11)
            val algoritmo = der(
                0x30,
                der(0x06, byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)),
                der(0x05)
            )
            val nome = der(0x30, der(0x31, der(0x30, der(0x06, byteArrayOf(0x55, 0x04, 0x03)), der(0x0C, "JuLogic404".toByteArray()))))
            val validade = der(0x30, der(0x17, "240101000000Z".toByteArray()), der(0x18, "20600101000000Z".toByteArray()))
            val serie = der(0x02, BigInteger(63, SecureRandom()).add(BigInteger.ONE).toByteArray())
            val corpo = der(
                0x30,
                der(0xA0, der(0x02, byteArrayOf(2))), // versão 3
                serie, algoritmo, nome, validade, nome, publica.encoded
            )
            val assinatura = Signature.getInstance("SHA256withRSA").run {
                initSign(privada)
                update(corpo)
                sign()
            }
            val certificado = der(0x30, corpo, algoritmo, der(0x03, byteArrayOf(0), assinatura))
            return CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(certificado)) as X509Certificate
        }
    }
}
