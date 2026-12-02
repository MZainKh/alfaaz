package io.github.mzainkh.alfaaz.media

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okio.BufferedSource
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import kotlin.coroutines.resume

/**
 * Resolves names like the system does but drops every address that is not on the public internet,
 * so a player cannot aim this app at the user's own network or at the phone itself.
 */
object PublicOnlyDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val allowed = Dns.SYSTEM.lookup(hostname).filter(::isPublicAddress)
        if (allowed.isEmpty()) throw UnknownHostException("$hostname has no public address")
        return allowed
    }
}

/** False for loopback, unspecified, link-local, private (RFC 1918, 100.64/10, fc00::/7) and multicast addresses. */
fun isPublicAddress(address: InetAddress): Boolean {
    if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
        address.isSiteLocalAddress || address.isMulticastAddress
    ) {
        return false
    }
    val bytes = address.address
    return when (bytes.size) {
        4 -> {
            val first = bytes[0].toInt() and 0xFF
            val second = bytes[1].toInt() and 0xFF
            first != 0 && !(first == 100 && second in 64..127)
        }
        16 -> (bytes[0].toInt() and 0xFE) != 0xFC
        else -> false
    }
}

/** OkHttp connects to an address written in the link without asking [Dns], so those are checked here. */
private val literalAddressGuard = Interceptor { chain ->
    val host = chain.request().url.host
    if (host.contains(':') || host.all { it.isDigit() || it == '.' }) {
        // Only a literal reaches this call, so nothing is resolved over the network.
        val address = try {
            InetAddress.getByName(host)
        } catch (e: UnknownHostException) {
            throw IOException("Not an address", e)
        }
        if (!isPublicAddress(address)) throw IOException("Not a public address")
    }
    chain.proceed(chain.request())
}

/**
 * The client for links a player supplied: no redirects, and only public addresses. Shares the base
 * client's connection pool and timeouts.
 */
fun artworkClient(base: OkHttpClient): OkHttpClient = base.newBuilder()
    .followRedirects(false)
    .followSslRedirects(false)
    .dns(PublicOnlyDns)
    .addInterceptor(literalAddressGuard)
    .build()

/** The body as bytes, or null if it is longer than [max] or the reply is not a success. */
internal fun BufferedSource.capped(max: Long): ByteArray? = if (request(max + 1)) null else readByteArray()

/**
 * Runs the call without holding a thread while waiting, and cancels it, connection included, if the
 * caller is cancelled.
 */
internal suspend fun Call.readCapped(max: Long): ByteArray? = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = continuation.resume(null)

        override fun onResponse(call: Call, response: Response) {
            val bytes = try {
                response.use { if (it.isSuccessful) it.body?.source()?.capped(max) else null }
            } catch (e: IOException) {
                null
            }
            continuation.resume(bytes)
        }
    })
}
