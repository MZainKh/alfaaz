@file:OptIn(ExperimentalCoroutinesApi::class)

package io.github.mzainkh.alfaaz

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ProviderInfo
import android.content.pm.Signature
import android.net.Uri
import io.github.mzainkh.alfaaz.lyrics.MaxBodyInterceptor
import io.github.mzainkh.alfaaz.lyrics.httpClient
import io.github.mzainkh.alfaaz.media.ArtAccess
import io.github.mzainkh.alfaaz.media.ArtRequest
import io.github.mzainkh.alfaaz.media.ArtSource
import io.github.mzainkh.alfaaz.media.ArtworkProcessor
import io.github.mzainkh.alfaaz.media.CallerValidator
import io.github.mzainkh.alfaaz.media.artworkClient
import io.github.mzainkh.alfaaz.media.isPublicAddress
import io.github.mzainkh.alfaaz.media.literalAddress
import io.github.mzainkh.alfaaz.media.readCapped
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

class PublicAddressTest {
    private fun ip(text: String) = InetAddress.getByName(text)

    @Test
    fun refusesAddressesThatAreNotOnThePublicInternet() {
        listOf(
            "127.0.0.1", "127.8.8.8", "0.0.0.0", "0.1.2.3", "169.254.169.254", "10.0.0.1", "10.255.255.255",
            "172.16.0.1", "172.31.255.255", "192.168.1.1", "100.64.0.1", "100.127.255.255", "224.0.0.1",
            "::1", "::", "fe80::1", "fc00::1", "fd12:3456::1", "ff02::1", "::ffff:127.0.0.1", "::ffff:10.0.0.1",
            "255.255.255.255", "240.0.0.1", "198.18.0.1", "198.19.255.255", "64:ff9b::a00:1", "64:ff9b::7f00:1",
            "2002:a00:1::1", "2002:7f00:1::1", "::a00:1", "::808:808", "64:ff9b:1::808:808", "64:ff9b:1::a00:1",
            "2001:0:4136:e378:8000:63bf:3fff:fdd2",
        ).forEach { assertFalse(it, isPublicAddress(ip(it))) }
    }

    @Test
    fun allowsPublicAddresses() {
        listOf(
            "8.8.8.8", "1.1.1.1", "172.15.255.255", "172.32.0.1", "100.63.255.255", "100.128.0.1", "192.169.0.1",
            "2606:4700:4700::1111", "2001:4860:4860::8888", "198.17.255.255", "198.20.0.1", "223.255.255.255",
            "64:ff9b::808:808", "2002:808:808::1",
        ).forEach { assertTrue(it, isPublicAddress(ip(it))) }
    }
}

class LiteralAddressTest {
    @Test
    fun readsOnlyPlainDecimalIpv4() {
        assertEquals(InetAddress.getByName("8.8.8.8"), literalAddress("8.8.8.8"))
        assertEquals(InetAddress.getByName("10.0.0.1"), literalAddress("10.0.0.1"))
        assertEquals(InetAddress.getByName("0.0.0.0"), literalAddress("0.0.0.0"))
        assertEquals(InetAddress.getByName("::1"), literalAddress("::1"))
    }

    @Test
    fun refusesWhatResolversReadDifferently() {
        // Octal, single number, too many or too few parts, out of range, empty parts.
        listOf("012.0.0.1", "0127.0.0.1", "2130706433", "1.2.3.4.5", "127.1", "256.1.1.1", "1..1.1", "1.2.3.", "")
            .forEach { assertNull(it, literalAddress(it)) }
    }

    @Test
    fun theArtworkClientRefusesThemWithoutALookup() {
        val client = artworkClient(OkHttpClient())
        listOf("https://012.0.0.1/", "https://2130706433/", "https://1.2.3.4.5/").forEach {
            assertThrows(it, IOException::class.java) { client.newCall(Request.Builder().url(it).build()).execute() }
        }
    }
}

class ArtworkClientTest {
    private val server = MockWebServer()

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun doesNotFollowRedirects() {
        val client = artworkClient(OkHttpClient())
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
    }

    @Test
    fun refusesAnAddressWrittenInTheLink() {
        server.enqueue(MockResponse().setBody("secret"))
        server.start()
        val client = artworkClient(OkHttpClient())
        // The server listens on loopback.
        assertThrows(IOException::class.java) {
            client.newCall(Request.Builder().url(server.url("/")).build()).execute()
        }
        assertEquals(0, server.requestCount)
        listOf("http://[::1]/", "http://10.1.2.3/", "http://169.254.169.254/latest/", "http://192.168.0.1:8080/").forEach {
            assertThrows(it, IOException::class.java) { client.newCall(Request.Builder().url(it).build()).execute() }
        }
    }

    @Test
    fun refusesNamesThatResolveToLocalAddresses() {
        server.enqueue(MockResponse().setBody("secret"))
        server.start()
        val client = artworkClient(OkHttpClient())
        // A name, not an address, so only the client's Dns stands between it and the server.
        assertThrows(IOException::class.java) {
            client.newCall(Request.Builder().url("http://localhost:${server.port}/").build()).execute()
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun ignoresTheSystemProxy() {
        assertEquals(Proxy.NO_PROXY, artworkClient(OkHttpClient()).proxy)
    }

    @Test
    fun cancellingTheCoroutineCancelsTheCall() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        server.start()
        val call = OkHttpClient().newCall(Request.Builder().url(server.url("/")).build())
        val job = async(start = CoroutineStart.UNDISPATCHED) { call.readCapped(1_000) }
        withTimeout(5_000) { server.takeRequest(5, TimeUnit.SECONDS) }
        job.cancel()
        withTimeout(5_000) { while (!call.isCanceled()) Thread.sleep(10) }
        assertTrue(call.isCanceled())
    }

    @Test
    fun readsOnlyUpToTheCap() = runBlocking {
        server.enqueue(MockResponse().setBody("12345"))
        server.enqueue(MockResponse().setBody("123456"))
        server.enqueue(MockResponse().setResponseCode(404).setBody("1"))
        server.start()
        val http = OkHttpClient()
        fun call() = http.newCall(Request.Builder().url(server.url("/")).build())
        assertArrayEquals("12345".toByteArray(), call().readCapped(5))
        assertNull(call().readCapped(5))
        assertNull(call().readCapped(5))
    }
}

class ReplyLimitTest {
    private val server = MockWebServer()
    private val client = OkHttpClient.Builder().addInterceptor(MaxBodyInterceptor(100)).build()

    @After
    fun tearDown() = server.shutdown()

    private fun get(): String = client.newCall(Request.Builder().url(server.url("/")).build()).execute().use { it.body!!.string() }

    @Test
    fun passesSmallReplies() {
        server.enqueue(MockResponse().setBody("x".repeat(100)))
        assertEquals("x".repeat(100), get())
    }

    @Test
    fun refusesReplyThatSaysItIsTooLarge() {
        server.enqueue(MockResponse().setBody("x".repeat(101)))
        assertThrows(IOException::class.java) { get() }
    }

    @Test
    fun refusesReplyThatOnlyShowsItWhenRead() {
        server.enqueue(MockResponse().setChunkedBody("x".repeat(5_000), 50))
        assertThrows(IOException::class.java) { get() }
    }

    @Test
    fun theSharedClientHasACallTimeout() {
        assertTrue(httpClient().callTimeoutMillis in 1..60_000)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ArtAccessTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val readers = mutableSetOf<Pair<Uri, Int>>()
    private val access = ArtAccess(context) { uri, uid -> uri to uid in readers }
    private val pm get() = shadowOf(context.packageManager)

    private fun install(name: String, uid: Int, internet: Boolean) {
        pm.installPackage(
            PackageInfo().apply {
                packageName = name
                applicationInfo = ApplicationInfo().apply { packageName = name; this.uid = uid }
                if (internet) {
                    requestedPermissions = arrayOf(Manifest.permission.INTERNET)
                    requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
                }
            },
        )
    }

    private fun provider(player: String, authority: String) = pm.addOrUpdateProvider(
        ProviderInfo().apply {
            packageName = player
            name = "$player.Art"
            this.authority = authority
            applicationInfo = ApplicationInfo().apply { packageName = player }
        },
    )

    @Test
    fun onlyPlayersWithInternetMayHaveArtDownloaded() {
        install("with.net", 10_001, internet = true)
        install("no.net", 10_002, internet = false)
        assertTrue(access.mayDownload("with.net"))
        assertFalse(access.mayDownload("no.net"))
        assertFalse(access.mayDownload("not.installed"))
        assertFalse(access.mayDownload(""))
    }

    @Test
    fun contentLinksOfThePlayersOwnProviderAreOpened() {
        install("player", 10_003, internet = false)
        install("other", 10_004, internet = false)
        provider("player", "player.art")
        provider("other", "other.private")
        assertTrue(access.mayOpen("player", Uri.parse("content://player.art/cover/1")))
        assertFalse(access.mayOpen("player", Uri.parse("content://other.private/secret")))
        assertFalse(access.mayOpen("player", Uri.parse("content://unknown.authority/x")))
        assertFalse(access.mayOpen("", Uri.parse("content://player.art/cover/1")))
    }

    @Test
    fun contentLinksOfAnotherProviderNeedAGrantToThePlayer() {
        install("player", 10_003, internet = false)
        install("other", 10_004, internet = false)
        provider("other", "other.shared")
        val uri = Uri.parse("content://other.shared/cover/1")
        assertFalse(access.mayOpen("player", uri))
        readers += uri to 10_003
        assertTrue(access.mayOpen("player", uri))
        // Another app's grant does not count.
        assertFalse(access.mayOpen("other.player", uri))
    }

    @Test
    fun resourceLinksMustBelongToThePlayer() {
        assertTrue(access.mayOpen("player", Uri.parse("android.resource://player/drawable/cover")))
        assertFalse(access.mayOpen("player", Uri.parse("android.resource://other/drawable/cover")))
    }

    @Test
    fun otherSchemesAreNeverOpened() {
        assertFalse(access.mayOpen("player", Uri.parse("file:///data/data/io.github.mzainkh.alfaaz/databases/lyrics.db")))
        assertFalse(access.mayOpen("player", Uri.parse("https://example.com/a.jpg")))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ArtworkDownloadTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val asked = CopyOnWriteArrayList<String>()

    /** Answers every request itself, so a test sees exactly which links would have been fetched. */
    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        asked += chain.request().url.toString()
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(404).message("")
            .body("".toResponseBody()).build()
    }.build()
    private val processor = ArtworkProcessor(context, http, artHttp = http)

    private fun install(name: String, uid: Int, internet: Boolean) {
        shadowOf(context.packageManager).installPackage(
            PackageInfo().apply {
                packageName = name
                applicationInfo = ApplicationInfo().apply { packageName = name; this.uid = uid }
                if (internet) {
                    requestedPermissions = arrayOf(Manifest.permission.INTERNET)
                    requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
                }
            },
        )
    }

    private fun fetch(player: String, link: String) = runBlocking {
        processor.process(ArtRequest("track", link, ArtSource.Link(link), player))
    }

    @Test
    fun fetchesNothingForAPlayerWithoutInternet() {
        install("no.net", 10_030, internet = false)
        fetch("no.net", "https://art.example/a.jpg")
        assertEquals(emptyList<String>(), asked.toList())
    }

    @Test
    fun fetchesOnlyOverHttps() {
        install("with.net", 10_031, internet = true)
        fetch("with.net", "http://art.example/a.jpg")
        assertEquals(emptyList<String>(), asked.toList())
        fetch("with.net", "https://art.example/a.jpg")
        assertEquals(listOf("https://art.example/a.jpg"), asked.toList())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CallerValidatorTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val pm get() = shadowOf(context.packageManager)
    private val cert = byteArrayOf(1, 2, 3, 4)
    private val certHex = MessageDigest.getInstance("SHA-256").digest(cert).joinToString("") { "%02x".format(it) }
    private val auto = "com.google.android.projection.gearhead"

    private fun install(name: String, uid: Int, vararg signers: ByteArray) {
        pm.installPackage(
            PackageInfo().apply {
                packageName = name
                applicationInfo = ApplicationInfo().apply { packageName = name; this.uid = uid }
                signatures = signers.map(::Signature).toTypedArray()
            },
        )
    }

    /** Robolectric cannot answer hasSigningCertificate, so this stands in for the system's check by uid. */
    private val uidHasCert = { uid: Int, digest: ByteArray ->
        context.packageManager.getPackagesForUid(uid).orEmpty().any { name ->
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(name, PackageManager.GET_SIGNATURES).signatures.orEmpty()
                .any { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).contentEquals(digest) }
        }
    }

    private fun validator(sdk: Int) = CallerValidator(context.packageManager, sdk, auto, listOf(certHex), uidHasCert)

    @Test
    fun acceptsAndroidAutoWithItsCertificate() {
        install(auto, 10_010, cert)
        assertTrue(validator(26).isAllowed(auto, 10_010))
        assertTrue(validator(27).isAllowed(auto, 10_010))
        assertTrue(validator(28).isAllowed(auto, 10_010))
        assertTrue(validator(35).isAllowed(auto, 10_010))
    }

    @Test
    fun refusesAnotherPackage() {
        install("some.app", 10_011, cert)
        assertFalse(validator(26).isAllowed("some.app", 10_011))
        assertFalse(validator(35).isAllowed("some.app", 10_011))
    }

    @Test
    fun refusesTheRightNameWithAnotherCertificate() {
        install(auto, 10_012, byteArrayOf(9, 9, 9))
        assertFalse(validator(26).isAllowed(auto, 10_012))
        assertFalse(validator(35).isAllowed(auto, 10_012))
    }

    @Test
    fun beforeApi28EverySignerMustBeAllowed() {
        install(auto, 10_016, cert, byteArrayOf(9, 9, 9))
        assertFalse(validator(26).isAllowed(auto, 10_016))
        assertFalse(validator(27).isAllowed(auto, 10_016))
    }

    @Test
    fun refusesWhenTheUidDoesNotBelongToThePackage() {
        install(auto, 10_013, cert)
        install("some.app", 10_014, cert)
        assertFalse(validator(26).isAllowed(auto, 10_014))
        assertFalse(validator(35).isAllowed(auto, 10_014))
        assertFalse(validator(26).isAllowed(auto, 99_999))
    }

    @Test
    fun refusesWhenAndroidAutoIsNotInstalled() {
        assertFalse(validator(26).isAllowed(auto, 10_015))
        assertFalse(validator(35).isAllowed(auto, 10_015))
    }

    @Test
    fun theBuiltInDigestsAreBothReleaseKeys() {
        // Guards against a typo in the pinned certificates.
        val field = Class.forName("io.github.mzainkh.alfaaz.media.CallerValidatorKt")
            .getDeclaredField("ANDROID_AUTO_CERTS_SHA256").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val digests = field.get(null) as List<String>
        assertEquals(
            setOf(
                "fdb00c43dbde8b51cb312aa81d3b5fa17713adb94b28f598d77f8eb89daceedf",
                "1ca8dcc0bed3cbd872d2cb791200c0292ca9975768a82d676b8b424fb65b5295",
            ),
            digests.toSet(),
        )
        assertNotNull(CallerValidator(context.packageManager))
    }
}

/** The test application is not [AlfaazApp], so touching the app's graph would fail with a ClassCastException. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CardServiceStartTest {
    @Test
    fun startsNoWorkUntilAnAcceptedCallerConnects() {
        val service = org.robolectric.Robolectric.setupService(io.github.mzainkh.alfaaz.media.LyricsCardService::class.java)
        assertNull(service.onGetRoot("some.app", 10_020, null))
        assertNull(service.onGetRoot("com.google.android.projection.gearhead", 10_021, null))
    }

    /** The service is exported, so any app can start it: a start must not keep Alfaaz running or come back. */
    @Test
    fun aStartIsNotStickyAndStopsAgain() {
        val service = org.robolectric.Robolectric.setupService(io.github.mzainkh.alfaaz.media.LyricsCardService::class.java)
        assertEquals(android.app.Service.START_NOT_STICKY, service.onStartCommand(null, 0, 1))
        assertTrue(org.robolectric.Shadows.shadowOf(service).isStoppedBySelf)
    }
}
