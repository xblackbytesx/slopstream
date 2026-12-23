package com.xblackbytesx.slopstream.data

import com.xblackbytesx.slopstream.data.sync.SyncClient
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException

/**
 * What every request of the shared client keeps to. Network interceptors, so each hop of a
 * redirect is checked, not only the URL that was asked for.
 */
fun OkHttpClient.Builder.withHttpRules(): OkHttpClient.Builder = this
    .addNetworkInterceptor(HomeOnlyCleartext)
    .addNetworkInterceptor(CookieStaysHome)

/**
 * Android's own block on plain http is off (res/xml/network_security_config.xml), because it
 * cannot name "any LAN address" and a sync server may live on one (decision 18). This puts it
 * back for every other host.
 */
internal object HomeOnlyCleartext : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        if (!url.isHttps && !SyncClient.isPrivate(url.host)) throw IOException("Refused plain http to ${url.host}")
        return chain.proceed(chain.request())
    }
}

/**
 * A service's session cookie goes to the host it was meant for only. OkHttp drops
 * `Authorization` when a redirect leaves the host, but passes a `Cookie` header set by hand on.
 */
internal object CookieStaysHome : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val asked = chain.call().request().url
        val moved = request.url.host != asked.host || (asked.isHttps && !request.url.isHttps)
        return chain.proceed(if (moved) request.newBuilder().removeHeader("Cookie").build() else request)
    }
}
