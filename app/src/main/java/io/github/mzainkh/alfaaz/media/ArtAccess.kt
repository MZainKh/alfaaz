package io.github.mzainkh.alfaaz.media

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/**
 * Whether a player may have this app fetch or open its art. Links come from the player, so Alfaaz
 * only does what the player could do itself.
 */
class ArtAccess(
    private val context: Context,
    /** Whether the app with this uid is granted read access to a content link. */
    private val uidCanRead: (Uri, Int) -> Boolean = { uri, uid ->
        context.checkUriPermission(uri, -1, uid, Intent.FLAG_GRANT_READ_URI_PERMISSION) == PackageManager.PERMISSION_GRANTED
    },
) {
    private val packages: PackageManager get() = context.packageManager

    /** A player without the INTERNET permission must not be able to use this app's. */
    fun mayDownload(player: String): Boolean =
        player.isNotEmpty() && packages.checkPermission(Manifest.permission.INTERNET, player) == PackageManager.PERMISSION_GRANTED

    /** The player's own provider, or one whose data it has been granted. */
    fun mayOpen(player: String, uri: Uri): Boolean {
        if (player.isEmpty()) return false
        return when (uri.scheme?.lowercase()) {
            "content" -> ownsProvider(player, uri) || canRead(player, uri)
            // The host of these links is the package whose resource it is.
            "android.resource" -> uri.authority == player
            else -> false
        }
    }

    private fun ownsProvider(player: String, uri: Uri): Boolean {
        val authority = uri.authority ?: return false
        return packages.resolveContentProvider(authority, 0)?.packageName == player
    }

    private fun canRead(player: String, uri: Uri): Boolean = try {
        uidCanRead(uri, packages.getPackageUid(player, 0))
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }
}
