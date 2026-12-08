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
import java.net.Proxy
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
 * (198.18/15), reserved (240/4, broadcast included) and multicast addresses, and for tunnels that can
 * reach them: IPv4-compatible (::/96), local-use NAT64 (64:ff9b:1::/48) and Teredo (2001::/32). NAT64
 * (64:ff9b::/96) and 6to4 (2002::/16) addresses are judged by the IPv4 address they carry.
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
            bytes.startsWith(IPV4_COMPATIBLE) -> false
            bytes.startsWith(NAT64) -> isPublicAddress(InetAddress.getByAddress(bytes.copyOfRange(12, 16)))
            bytes.startsWith(NAT64_LOCAL) -> false
            bytes.startsWith(TEREDO) -> false
            bytes.startsWith(SIX_TO_FOUR) -> isPublicAddress(InetAddress.getByAddress(bytes.copyOfRange(2, 6)))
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

private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
private val IPV4_COMPATIBLE = ByteArray(12)
private val NAT64 = bytes(0x00, 0x64, 0xFF, 0x9B, 0, 0, 0, 0, 0, 0, 0, 0)
private val NAT64_LOCAL = bytes(0x00, 0x64, 0xFF, 0x9B, 0x00, 0x01)
private val TEREDO = bytes(0x20, 0x01, 0x00, 0x00)
private val SIX_TO_FOUR = bytes(0x20, 0x02)

private fun ByteArray.startsWith(prefix: ByteArray) = prefix.indices.all { this[it] == prefix[it] }

/**
 * [host] as an address if OkHttp would connect to it as one, parsed without any lookup; null if it is
 * not a valid literal. IPv4 must be four plain decimal parts: forms like `012.0.0.1` or `2130706433`
 * are read differently by different resolvers, so they are refused rather than guessed at.
 */
internal fun literalAddress(host: String): InetAddress? {
    // OkHttp keeps a host with a colon only after parsing it as IPv6, so this is never a lookup.
    if (host.contains(':')) return runCatching { InetAddress.getByName(host) }.getOrNull()
    val parts = host.split('.')
    val valid = parts.size == 4 && parts.all { part ->
        part.length in 1..3 && part.all(Char::isDigit) && (part == "0" || !part.startsWith('0')) && part.toInt() <= 255
    }
    return if (valid) InetAddress.getByAddress(ByteArray(4) { parts[it].toInt().toByte() }) else null
}

/**
 * OkHttp connects to an address written in the link without asking [Dns], and looks up anything that
 * merely looks like one with the system resolver, so those hosts are settled here.
 */
private val literalAddressGuard = Interceptor { chain ->
    val host = chain.request().url.host
    if (host.contains(':') || host.all { it.isDigit() || it == '.' }) {
        val address = literalAddress(host) ?: throw IOException("Not an address")
        if (!isPublicAddress(address)) throw IOException("Not a public address")
    }
    chain.proceed(chain.request())
}

/**
 * The client for links a player supplied: no redirects, no proxy, and only public addresses. A proxy
 * would resolve the name itself and skip [PublicOnlyDns]. Shares the base client's connection pool
 * and timeouts.
 */
fun artworkClient(base: OkHttpClient): OkHttpClient = base.newBuilder()
    .proxy(Proxy.NO_PROXY)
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
