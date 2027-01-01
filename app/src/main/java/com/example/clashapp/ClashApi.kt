package com.example.clashapp

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface ClashApi {
    // encoded = true because we pass "%23TAG" ourselves
    @GET("players/{tag}")
    suspend fun getPlayer(@Path("tag", encoded = true) tag: String): Player

    @GET("players/{tag}/battlelog")
    suspend fun getBattleLog(@Path("tag", encoded = true) tag: String): List<Battle>

    @GET("clans")
    suspend fun searchClans(@Query("name") name: String): List<ClanSearchResult>

    @GET("clans/{tag}")
    suspend fun getClan(@Path("tag", encoded = true) tag: String): Clan

    @GET("clans/{tag}/riverracelog")
    suspend fun getRaceLog(
        @Path("tag", encoded = true) tag: String,
        @Query("limit") limit: Int = 5
    ): RaceLog

    @GET("clans/{tag}/currentriverrace")
    suspend fun getCurrentRace(@Path("tag", encoded = true) tag: String): CurrentRace
}

/** One shared client for the whole app (UI and background worker). */
object Api {
    // Keep API authentication straightforward: the token is injected as a normal
    // BuildConfig string at build time; there is no runtime Base64 decoding.
    private const val BASE_URL = "https://proxy.royaleapi.dev/v1/"

    val service: ClashApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                val key = BuildConfig.CLASH_API_KEY
                if (key.isNotBlank()) {
                    request.header("Authorization", "Bearer $key")
                }
                chain.proceed(request.build())
            }
            .build()
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ClashApi::class.java)
    }
}
