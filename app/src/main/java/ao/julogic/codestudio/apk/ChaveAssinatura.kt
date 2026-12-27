package ao.julogic.codestudio.apk

import com.android.apksig.ApkSigner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * Chave com que as APKs geradas são assinadas, num ficheiro PKCS12. Uma atualização de uma app só
 * instala se for assinada com a mesma chave: por isso o ficheiro pode ser exportado e importado.
 */
class ChaveAssinatura private constructor(private val chave: PrivateKey, private val certificado: X509Certificate) {

    fun assinar(entrada: File, saida: File, minSdk: Int) {
        val assinante = ApkSigner.SignerConfig.Builder("julogic", chave, listOf(certificado)).build()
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
        /** A palavra-passe dos ficheiros exportados (o apksigner e o keytool pedem-na). */
        const val SENHA = "julogic"
        private const val ALIAS = "julogic"

        fun abrir(dados: ByteArray): ChaveAssinatura {
            val cofre = KeyStore.getInstance("PKCS12")
            cofre.load(ByteArrayInputStream(dados), SENHA.toCharArray())
            val alias = cofre.aliases().asSequence().first { cofre.isKeyEntry(it) }
            return ChaveAssinatura(
                cofre.getKey(alias, SENHA.toCharArray()) as PrivateKey,
                cofre.getCertificate(alias) as X509Certificate
            )
        }

        fun obter(ficheiro: File): ChaveAssinatura {
            if (!ficheiro.exists()) {
                ficheiro.parentFile?.mkdirs()
                ficheiro.writeBytes(criar())
            }
            return abrir(ficheiro.readBytes())
        }

        private fun criar(): ByteArray {
            val par = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }.generateKeyPair()
            val cofre = KeyStore.getInstance("PKCS12")
            cofre.load(null, null)
            cofre.setKeyEntry(ALIAS, par.private, SENHA.toCharArray(), arrayOf(autoAssinado(par.public, par.private)))
            return ByteArrayOutputStream().also { cofre.store(it, SENHA.toCharArray()) }.toByteArray()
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
