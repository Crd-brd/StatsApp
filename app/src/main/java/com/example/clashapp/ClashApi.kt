package com.example.clashapp

import android.util.Base64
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
    private val apiKey: String by lazy {
        String(Base64.decode(BuildConfig.CLASH_API_KEY_BASE64, Base64.DEFAULT), Charsets.UTF_8)
    }

    // RoyaleAPI proxy: lets the app work from any phone / network
    private const val BASE_URL = "https://proxy.royaleapi.dev/v1/"

    val service: ClashApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("Authorization", "Bearer $apiKey")
                        .build()
                )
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
