package com.voicenotes.app.data

import android.content.Context
import com.voicenotes.app.audio.RecordedClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.File
import java.io.IOException

class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(prefs.getString("token", null))
    val token = current.asStateFlow()
    fun save(value: String?) {
        prefs.edit().putString("token", value).apply()
        current.value = value
    }
}

class ApiException(message: String): Exception(message)

class NotesRepository(private val api: VoiceNotesApi, private val session: SessionStore,
                      private val cacheDir: File) {
    private suspend fun <T> request(block: suspend () -> T): T = try {
        block()
    } catch (e: HttpException) {
        if (e.code() == 401) session.save(null)
        throw ApiException(when (e.code()) {
            401 -> "Проверьте email и пароль или войдите снова"
            409 -> "Этот email уже зарегистрирован"
            404 -> "Запись не найдена"
            422 -> "Проверьте введённые данные"
            else -> "Ошибка сервера: ${e.code()}"
        })
    } catch (e: IOException) {
        throw ApiException("Не удалось выполнить запрос. Проверьте соединение")
    } catch (e: SerializationException) {
        throw ApiException("Не удалось прочитать ответ сервера")
    }
    suspend fun register(email: String, password: String) {
        request { api.register(Credentials(email.trim(), password)) }
        login(email, password)
    }
    suspend fun login(email: String, password: String) = request {
        session.save(api.login(email.trim(), password).value)
    }
    fun logout() = session.save(null)
    suspend fun notes() = request { api.notes() }
    suspend fun note(id: String) = request { api.note(id) }
    suspend fun saveNote(id: String?, title: String, text: String) = request {
        val input = NoteInput(title, text)
        if (id == null) api.create(input) else api.update(id, input)
    }
    suspend fun deleteNote(id: String) = request { api.deleteNote(id) }
    suspend fun uploadClip(id: String, clip: RecordedClip) = request {
        val body = clip.file.asRequestBody("audio/mp4".toMediaType())
        val part = MultipartBody.Part.createFormData("file", clip.file.name, body)
        api.upload(id, part, clip.seconds.toString().toRequestBody("text/plain".toMediaType()))
        clip.file.delete()
        Unit
    }
    suspend fun deleteAudio(id: String) = request { api.deleteAudio(id) }
    suspend fun audioFile(id: String): File = request {
        withContext(Dispatchers.IO) {
            val file = File.createTempFile("play-", ".m4a", cacheDir)
            api.audio(id).use { body ->
                file.outputStream().use { output -> body.byteStream().copyTo(output) }
            }
            file
        }
    }
}
