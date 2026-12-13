package ru.course.cityservices.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.course.cityservices.core.LoginOutcome
import ru.course.cityservices.core.SessionManager
import ru.course.cityservices.ui.appViewModel
import ru.course.cityservices.core.AppDependencies

/**
 * Результат входа живёт в состоянии ViewModel (ADR-001): переживает пересоздание
 * экрана, навигация выполняется корневой композицией по изменению сессии.
 */
class LoginViewModel(private val sessions: SessionManager) : ViewModel() {

    data class UiState(val loading: Boolean = false, val error: String? = null)

    private val uiState = MutableStateFlow(UiState())

    val state: StateFlow<UiState> = uiState.asStateFlow()

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            uiState.value = UiState(loading = false, error = "Заполните имя пользователя и пароль")

            return
        }

        uiState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val outcome = sessions.login(username = username, password = password)
            val error = (outcome as? LoginOutcome.Rejected)?.message
            uiState.update { it.copy(loading = false, error = error) }
        }
    }
}

@Composable
fun LoginScreen(dependencies: AppDependencies) {
    val viewModel: LoginViewModel = appViewModel(dependencies = dependencies) { LoginViewModel(sessions = sessionManager) }
    val state by viewModel.state.collectAsState()

    var username by remember { mutableStateOf(value = "") }
    var password by remember { mutableStateOf(value = "") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(all = 24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Городские услуги",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Личный кабинет жителя",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(height = 24.dp))
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = username,
            onValueChange = { text -> username = text },
            label = {
                Text(text = "Имя пользователя")
            },
            singleLine = true
        )
        Spacer(modifier = Modifier.height(height = 8.dp))
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = password,
            onValueChange = { text -> password = text },
            label = {
                Text(text = "Пароль")
            },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true
        )
        Spacer(modifier = Modifier.height(height = 16.dp))
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = { viewModel.login(username = username, password = password) },
            enabled = !state.loading,
        ) {
            if (state.loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(size = 18.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(width = 8.dp))
            }
            Text(text = if (state.loading) "Выполняется вход…" else "Войти")
        }

        state.error?.let { text ->
            Spacer(modifier = Modifier.height(height = 8.dp))
            Text(
                text = text,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(modifier = Modifier.height(height = 24.dp))
        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                username = "RUT"
                password = "RUT"
            },
        ) {
            Text(text = "Заполнить демо-доступ")
        }
        Spacer(modifier = Modifier.height(height = 8.dp))
        Text(
            text = "Демо-доступ: RUT / RUT",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
