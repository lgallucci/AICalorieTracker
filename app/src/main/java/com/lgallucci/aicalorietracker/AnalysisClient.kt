package com.lgallucci.aicalorietracker

import android.content.Context
import android.net.Uri
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import java.io.IOException
import java.util.concurrent.TimeUnit

object AnalysisClient {
    private val service: AnalysisService by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()

        Retrofit.Builder()
            .baseUrl(BuildConfig.ANALYSIS_API_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AnalysisService::class.java)
    }

    suspend fun analyze(context: Context, uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("Could not read the captured photo")
        if (bytes.size > MAX_IMAGE_BYTES) {
            throw IOException("Photo is too large; the maximum is 10 MB")
        }

        val mediaType = context.contentResolver.getType(uri) ?: "image/jpeg"
        val requestBody = bytes.toRequestBody(mediaType.toMediaTypeOrNull())
        val image = MultipartBody.Part.createFormData("image", "meal.jpg", requestBody)
        val authorization = BuildConfig.ANALYSIS_API_KEY
            .takeIf { it.isNotBlank() }
            ?.let { "Bearer $it" }

        return service.analyze(image, authorization).analysis
    }

    private const val MAX_IMAGE_BYTES = 10 * 1024 * 1024
}

private interface AnalysisService {
    @Multipart
    @POST("analyze")
    suspend fun analyze(
        @Part image: MultipartBody.Part,
        @Header("Authorization") authorization: String?,
    ): AnalysisResponse
}

private data class AnalysisResponse(
    val analysis: String,
)

