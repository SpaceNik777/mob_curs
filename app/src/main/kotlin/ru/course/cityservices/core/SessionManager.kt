package ru.course.cityservices.core

import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import ru.course.cityservices.analytic.AnalyticsTracker
import ru.course.cityservices.domain.SessionInfo
import ru.course.cityservices.network.CityApi
import ru.course.cityservices.storage.SessionStore
import java.io.IOException

/**
 * Состояние сессии имеет единственного владельца (ADR-001, ADR-005).
 * Экраны подписаны на состояние: навигация меняется сама, результат входа
 * не доставляется callback'ом в старую композицию.
 */
sealed interface SessionState {

    data object Loading : SessionState

    data object SignedOut : SessionState

    data class Active(val info: SessionInfo) : SessionState
}

class SessionManager(
    private val api: CityApi,
    private val sessions: SessionStore,
    private val analytics: AnalyticsTracker,
) {

    private val state = MutableStateFlow<SessionState>(SessionState.Loading)

    fun observe(): StateFlow<SessionState> = state.asStateFlow()

    fun currentUserId(): Long? =
        (state.value as? SessionState.Active)?.info?.userId

    suspend fun restore() {
        val saved = sessions.load()

        state.value = saved?.let { savedData ->
            SessionState.Active(
                info = SessionInfo(
                    userId = savedData.userId,
                    username = savedData.username,
                    displayName = savedData.displayName,
                )
            )
        } ?: SessionState.SignedOut
    }

    suspend fun login(username: String, password: String): LoginOutcome = try {
        val response = api.login(username = username, password = password)

        if (!response.success) {
            analytics.track(event = "login_failed", params = mapOf("reason" to (response.error ?: "unknown")))

            LoginOutcome.Rejected(response.error ?: "Неверное имя пользователя или пароль.")
        } else {
            sessions.save(username = username, userId = response.userId, displayName = response.displayName)
            state.value = SessionState.Active(
                info = SessionInfo(userId = response.userId, username = username, displayName = response.displayName)
            )
            analytics.track(event = "login_success", params = mapOf("user" to username))

            LoginOutcome.Success
        }
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: IOException) {
        analytics.track(event = "login_error", params = mapOf("type" to exception.javaClass.simpleName))

        LoginOutcome.Rejected("Не удалось выполнить вход. Проверьте соединение.")
    } catch (exception: Exception) {
        analytics.track(event = "login_error", params = mapOf("type" to exception.javaClass.simpleName))

        LoginOutcome.Rejected("Не удалось выполнить вход. Проверьте соединение.")
    }

    suspend fun logout() {
        sessions.clear()
        state.value = SessionState.SignedOut
        analytics.track(event = "logout")
    }
}

sealed interface LoginOutcome {

    data object Success : LoginOutcome

    data class Rejected(val message: String) : LoginOutcome
}
