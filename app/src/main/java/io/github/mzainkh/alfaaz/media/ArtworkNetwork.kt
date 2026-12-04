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

/**
 * False for loopback, unspecified, link-local, private (RFC 1918, 100.64/10, fc00::/7), benchmarking
 * (198.18/15), reserved (240/4, broadcast included) and multicast addresses. NAT64 (64:ff9b::/96) and
 * 6to4 (2002::/16) addresses are judged by the IPv4 address they carry.
 */
fun isPublicAddress(address: InetAddress): Boolean {
    if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
        address.isSiteLocalAddress || address.isMulticastAddress
    ) {
        return false
    }
    val bytes = address.address
    return when (bytes.size) {
        4 -> isPublicIpv4(bytes)
        16 -> when {
            (bytes[0].toInt() and 0xFE) == 0xFC -> false
            isNat64(bytes) -> isPublicAddress(InetAddress.getByAddress(bytes.copyOfRange(12, 16)))
            bytes[0] == 0x20.toByte() && bytes[1] == 0x02.toByte() ->
                isPublicAddress(InetAddress.getByAddress(bytes.copyOfRange(2, 6)))
            else -> true
        }
        else -> false
    }
}

private fun isPublicIpv4(bytes: ByteArray): Boolean {
    val first = bytes[0].toInt() and 0xFF
    val second = bytes[1].toInt() and 0xFF
    return first != 0 && first < 240 &&
        !(first == 100 && second in 64..127) &&
        !(first == 198 && second in 18..19)
}

/** The well-known NAT64 prefix, 64:ff9b::/96. */
private fun isNat64(bytes: ByteArray): Boolean {
    val prefix = byteArrayOf(0x00, 0x64, 0xFF.toByte(), 0x9B.toByte())
    return (0 until 4).all { bytes[it] == prefix[it] } && (4 until 12).all { bytes[it] == 0.toByte() }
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
