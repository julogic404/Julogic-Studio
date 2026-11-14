package ao.julogic.codestudio.security

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.security.MessageDigest

object AppSignature {

    @SuppressLint("PackageManagerGetSignatures")
    fun currentSha256(context: Context): String? {
        return try {
            val pm = context.packageManager
            val pkg = context.packageName
            val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val si = info.signingInfo?: return null
                // SEMPRE usar a assinatura atual do APK
                si.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?: return null
            }
            if (signatures.isEmpty()) return null

            val md = MessageDigest.getInstance("SHA-256")
            md.update(signatures[0].toByteArray())
            md.digest().toHex()
        } catch (_: Throwable) {
            null
        }
    }

    fun isValid(context: Context, expectedSha256: String): Boolean {
        val current = currentSha256(context)?: return false
        return current.equals(expectedSha256.trim().replace(":", ""), ignoreCase = true)
    }

    private fun ByteArray.toHex(): String {
        val sb = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xFF
            sb.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return sb.toString()
    }

    private val HEX = "0123456789abcdef".toCharArray()
}