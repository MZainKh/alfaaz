package io.github.mzainkh.alfaaz.media

import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

internal const val ANDROID_AUTO = "com.google.android.projection.gearhead"

/**
 * SHA-256 of Android Auto's release certificates, as listed in Google's UAMP sample
 * (`allowed_media_browser_callers.xml`). The rotated key matches `apksigner verify --print-certs` on
 * a current base.apk. Builds signed only with the earlier key, and Android 8, which predates key
 * rotation, may report the original one.
 */
private val ANDROID_AUTO_CERTS_SHA256 = listOf(
    // Original release key.
    "fdb00c43dbde8b51cb312aa81d3b5fa17713adb94b28f598d77f8eb89daceedf",
    // Rotated release key.
    "1ca8dcc0bed3cbd872d2cb791200c0292ca9975768a82d676b8b424fb65b5295",
)

/**
 * Decides who may connect to the card. A package name is only a label any app can claim in its own
 * manifest, so the caller's signing certificate has to match as well.
 */
class CallerValidator(
    private val packages: PackageManager,
    private val sdk: Int = Build.VERSION.SDK_INT,
    private val allowedPackage: String = ANDROID_AUTO,
    allowedCertSha256: List<String> = ANDROID_AUTO_CERTS_SHA256,
    /** From API 28: whether the app with this uid is signed with the certificate with this SHA-256. */
    private val uidHasCert: (Int, ByteArray) -> Boolean = { uid, digest ->
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            packages.hasSigningCertificate(uid, digest, PackageManager.CERT_INPUT_SHA256)
    },
) {
    private val allowed = allowedCertSha256.map { it.lowercase() }

    fun isAllowed(clientPackage: String, clientUid: Int): Boolean {
        if (clientPackage != allowedPackage) return false
        if (packages.getPackagesForUid(clientUid)?.contains(clientPackage) != true) return false
        return try {
            if (sdk >= Build.VERSION_CODES.P) hasCertificate(clientUid) else signedByAllowed(clientPackage)
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun hasCertificate(uid: Int) =
        allowed.any { uidHasCert(uid, hexToBytes(it)) }

    /** Before API 28 the signatures are read from the package and hashed here. */
    @Suppress("DEPRECATION")
    private fun signedByAllowed(clientPackage: String): Boolean {
        val signatures = packages.getPackageInfo(clientPackage, PackageManager.GET_SIGNATURES).signatures
        return !signatures.isNullOrEmpty() && signatures.all { sha256Hex(it.toByteArray()) in allowed }
    }
}

internal fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private fun hexToBytes(hex: String) = ByteArray(hex.length / 2) { hex.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
