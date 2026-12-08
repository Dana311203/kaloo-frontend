package com.kaloo.frontend

import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class KalooRegisterRequest(
    val username: String,
    val password: String,
    val nombre: String,
    val role: String = "CLIENTE",
    val objetivo: String = "Mantenimiento",
    val peso: Double = 70.0,
    val altura: Double = 1.70
)

@Serializable
data class KalooBasicResponse(
    val success: Boolean,
    val username: String? = null,
    val role: String? = null,
    val message: String? = null
)

@Serializable
data class KalooAdminUser(
    val id: Int,
    val username: String,
    val nombre: String,
    val role: String,
    val objetivo: String,
    val peso: Double,
    val altura: Double
)

@Serializable
data class KalooUpdateRoleRequest(
    val username: String,
    val role: String
)

@Serializable
data class KalooDeleteUserRequest(
    val username: String
)

@Serializable
data class KalooCoachQuestion(
    val id: String,
    val clientUsername: String,
    val clientName: String,
    val question: String,
    val answer: String? = null,
    val answeredBy: String? = null,
    val createdAt: String
)

@Serializable
data class KalooCreateQuestionRequest(
    val clientUsername: String,
    val clientName: String,
    val question: String
)

@Serializable
data class KalooReplyQuestionRequest(
    val questionId: String,
    val coachUsername: String,
    val answer: String
)

@Serializable
data class KalooRecoverUsernameRequest(val nombre: String)

@Serializable
data class KalooRecoverUsernameResponse(
    val success: Boolean,
    val usernames: List<String> = emptyList(),
    val message: String
)

@Serializable
data class KalooResetPasswordRequest(
    val username: String,
    val nombre: String,
    val newPassword: String
)

@Serializable
data class KalooUserProfile(
    val username: String,
    val nombre: String,
    val objetivo: String,
    val peso: Double,
    val altura: Double
)

@Serializable
data class KalooUpdateProfileRequest(
    val username: String,
    val nombre: String,
    val objetivo: String,
    val peso: Double,
    val altura: Double
)

@Serializable
data class KalooUsernameAvailability(
    val available: Boolean,
    val suggestion: String,
    val message: String
)

@Serializable
data class KalooStreakRequest(val username: String)

@Serializable
data class KalooStreakDay(
    val label: String,
    val date: String,
    val done: Boolean
)

@Serializable
data class KalooStreakResponse(
    val username: String,
    val current: Int,
    val best: Int,
    val totalDays: Int,
    val checkedInToday: Boolean,
    val firstCheckInToday: Boolean,
    val week: List<KalooStreakDay>
)

@Serializable
data class KalooAiRequest(
    val username: String,
    val tipo: String,
    val pregunta: String = ""
)

@Serializable
data class KalooAiResponse(
    val success: Boolean,
    val respuesta: String
)

class KalooFeatureApi {
    private val baseUrl = "https://kaloo-backend.onrender.com"

    private val client = HttpClient {
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                isLenient = true
            })
        }
    }

    suspend fun getAllUsers(): List<KalooAdminUser> {
        return try {
            client.get("$baseUrl/api/admin/users").body()
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun updateUserRole(username: String, newRole: String): Boolean {
        return try {
            val res: KalooBasicResponse = client.post("$baseUrl/api/admin/users/role") {
                contentType(ContentType.Application.Json)
                setBody(KalooUpdateRoleRequest(username, newRole))
            }.body()
            res.success
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteUser(username: String): Boolean {
        return try {
            val res: KalooBasicResponse = client.post("$baseUrl/api/admin/users/delete") {
                contentType(ContentType.Application.Json)
                setBody(KalooDeleteUserRequest(username))
            }.body()
            res.success
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getCoachQuestions(): List<KalooCoachQuestion> {
        return try {
            client.get("$baseUrl/api/coach/questions").body()
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun sendCoachQuestion(clientUsername: String, clientName: String, question: String): Boolean {
        return try {
            client.post("$baseUrl/api/coach/questions") {
                contentType(ContentType.Application.Json)
                setBody(KalooCreateQuestionRequest(clientUsername, clientName, question))
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun replyCoachQuestion(questionId: String, coachUsername: String, answer: String): Boolean {
        return try {
            val res: KalooBasicResponse = client.post("$baseUrl/api/coach/questions/reply") {
                contentType(ContentType.Application.Json)
                setBody(KalooReplyQuestionRequest(questionId, coachUsername, answer))
            }.body()
            res.success
        } catch (_: Exception) {
            false
        }
    }

    suspend fun recoverUsername(nombre: String): KalooRecoverUsernameResponse {
        return try {
            client.post("$baseUrl/api/auth/recover-username") {
                contentType(ContentType.Application.Json)
                setBody(KalooRecoverUsernameRequest(nombre))
            }.body()
        } catch (e: Exception) {
            KalooRecoverUsernameResponse(false, emptyList(), "Error de conexión: ${e.message}")
        }
    }

    suspend fun resetPassword(username: String, nombre: String, newPassword: String): KalooBasicResponse {
        return try {
            client.post("$baseUrl/api/auth/reset-password") {
                contentType(ContentType.Application.Json)
                setBody(KalooResetPasswordRequest(username, nombre, newPassword))
            }.body()
        } catch (e: Exception) {
            KalooBasicResponse(success = false, message = "Error de conexión: ${e.message}")
        }
    }

    suspend fun checkUsername(username: String, nombre: String): KalooUsernameAvailability? {
        return try {
            client.get("$baseUrl/api/users/availability") {
                parameter("username", username)
                parameter("nombre", nombre)
            }.body()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun register(req: KalooRegisterRequest): KalooBasicResponse {
        return try {
            client.post("$baseUrl/register") {
                contentType(ContentType.Application.Json)
                setBody(req)
            }.body()
        } catch (e: Exception) {
            KalooBasicResponse(success = false, message = "Error de conexión: ${e.message}")
        }
    }

    suspend fun getProfile(username: String): KalooUserProfile? {
        return try {
            client.get("$baseUrl/api/user/$username").body()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun updateProfile(req: KalooUpdateProfileRequest): KalooUserProfile? {
        return try {
            client.post("$baseUrl/api/user/update") {
                contentType(ContentType.Application.Json)
                setBody(req)
            }.body()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun checkInStreak(username: String): KalooStreakResponse? {
        return try {
            client.post("$baseUrl/api/streak/checkin") {
                contentType(ContentType.Application.Json)
                setBody(KalooStreakRequest(username))
            }.body()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getStreak(username: String): KalooStreakResponse? {
        return try {
            client.get("$baseUrl/api/streak/$username").body()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun askAi(username: String, tipo: String, pregunta: String = ""): KalooAiResponse {
        return try {
            client.post("$baseUrl/api/ai/recommend") {
                contentType(ContentType.Application.Json)
                setBody(KalooAiRequest(username, tipo, pregunta))
            }.body()
        } catch (e: Exception) {
            KalooAiResponse(success = false, respuesta = "No se pudo conectar con el Coach IA: ${e.message}")
        }
    }
}