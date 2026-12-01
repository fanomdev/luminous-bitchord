package com.luminous.app.data.remote

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.create
import java.util.concurrent.TimeUnit
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

interface LuminousApi {
    @retrofit2.http.GET("api/health")
    suspend fun health(): HealthDto

    @retrofit2.http.GET("api/search")
    suspend fun search(
        @retrofit2.http.Query("q") query: String,
        @retrofit2.http.Query("limit") limit: Int = 20,
    ): SearchDto

    @retrofit2.http.GET("api/explore")
    suspend fun explore(@retrofit2.http.Query("country") country: String = "ZZ"): ExploreDto

    @retrofit2.http.GET("api/lyrics")
    suspend fun lyrics(
        @retrofit2.http.Query("title") title: String,
        @retrofit2.http.Query("artist") artist: String,
        @retrofit2.http.Query("album") album: String? = null,
        @retrofit2.http.Query("duration_ms") durationMs: Long = 0L,
    ): LyricsDto

    @retrofit2.http.GET("api/providers/status")
    suspend fun providerStatus(@retrofit2.http.Query("probe") probe: Boolean = false): ProvidersStatusDto
}

/** Rewrites the host at request time so Settings can point at a LAN or HTTPS backend. */
class BaseUrlInterceptor(private val getUrl: () -> String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val request = chain.request()
        val target = getUrl().trim().toHttpUrlOrNull()
            ?: return chain.proceed(request)
        val url = request.url.newBuilder()
            .scheme(target.scheme)
            .host(target.host)
            .port(target.port)
            .build()
        return chain.proceed(request.newBuilder().url(url).build())
    }
}

object ApiClient {
    // Base URL is a stable placeholder; BaseUrlInterceptor applies the real target.
    private const val PLACEHOLDER = "https://luminous-gateway.ayanbasit269.workers.dev/"
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    @Volatile
    private var baseUrlProvider: () -> String = { PLACEHOLDER }

    @Volatile
    private var api: LuminousApi? = null

    fun configure(getUrl: () -> String) {
        baseUrlProvider = getUrl
    }

    fun api(): LuminousApi {
        api?.let { return it }
        return synchronized(this) {
            api ?: run {
                val logging = HttpLoggingInterceptor().apply {
                    // Never log auth headers or bodies; query text is not a secret.
                    level = HttpLoggingInterceptor.Level.BASIC
                }
                val client = OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .callTimeout(30, TimeUnit.SECONDS)
                    .addInterceptor(BaseUrlInterceptor { baseUrlProvider() })
                    .addInterceptor(logging)
                    .build()
                Retrofit.Builder()
                    .baseUrl(PLACEHOLDER)
                    .client(client)
                    .addConverterFactory(MoshiConverterFactory.create(moshi))
                    .build()
                    .create<LuminousApi>()
                    .also { api = it }
            }
        }
    }
}
