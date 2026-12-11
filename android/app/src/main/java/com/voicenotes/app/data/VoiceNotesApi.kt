package com.voicenotes.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.*

@Serializable data class Credentials(val email: String, val password: String)
@Serializable data class AccessToken(@SerialName("access_token") val value: String)
@Serializable data class NoteInput(val title: String, val text: String)
@Serializable data class AudioDto(
    val id: String,
    @SerialName("duration_sec") val durationSec: Double,
    @SerialName("created_at") val createdAt: String
)
@Serializable data class NoteDto(
    val id: String, val title: String, val text: String? = null,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("audio_records") val audioRecords: List<AudioDto> = emptyList()
)

interface VoiceNotesApi {
    @POST("auth/register") suspend fun register(@Body credentials: Credentials)
    @FormUrlEncoded @POST("auth/login")
    suspend fun login(@Field("username") email: String, @Field("password") password: String): AccessToken
    @GET("notes") suspend fun notes(): List<NoteDto>
    @GET("notes/{id}") suspend fun note(@Path("id") id: String): NoteDto
    @POST("notes") suspend fun create(@Body note: NoteInput): NoteDto
    @PUT("notes/{id}") suspend fun update(@Path("id") id: String, @Body note: NoteInput): NoteDto
    @DELETE("notes/{id}") suspend fun deleteNote(@Path("id") id: String)
    @Multipart @POST("notes/{id}/audio")
    suspend fun upload(@Path("id") id: String, @Part file: MultipartBody.Part,
                       @Part("duration_sec") duration: RequestBody)
    @GET("audio/{id}") suspend fun audio(@Path("id") id: String): ResponseBody
    @DELETE("audio/{id}") suspend fun deleteAudio(@Path("id") id: String)
}

object ApiClient {
    const val BASE_URL = "http://10.0.2.2:8000/"
    fun create(session: SessionStore): VoiceNotesApi {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request().newBuilder()
            session.token.value?.let { request.header("Authorization", "Bearer $it") }
            chain.proceed(request.build())
        }.build()
        val json = Json { ignoreUnknownKeys = true }
        return Retrofit.Builder().baseUrl(BASE_URL).client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build().create(VoiceNotesApi::class.java)
    }
}
