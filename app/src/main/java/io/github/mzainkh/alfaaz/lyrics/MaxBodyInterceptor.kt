package io.github.mzainkh.alfaaz.lyrics

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/** Refuses replies larger than [max] bytes, whether they say so up front or only when read. */
class MaxBodyInterceptor(private val max: Long) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val body = response.body ?: return response
        if (body.contentLength() > max) {
            response.close()
            throw IOException("Reply larger than $max bytes")
        }
        // Looks at no more than max + 1 bytes, after any decompression.
        val copy = response.peekBody(max + 1)
        response.close()
        if (copy.contentLength() > max) throw IOException("Reply larger than $max bytes")
        return response.newBuilder().body(copy).build()
    }
}
