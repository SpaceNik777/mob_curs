package ru.course.cityservices.ui.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.course.cityservices.core.AppDependencies
import ru.course.cityservices.core.SubmitResult
import ru.course.cityservices.domain.ServiceInfo
import ru.course.cityservices.storage.RequestDraft
import ru.course.cityservices.ui.appViewModel

/**
 * Форма заявки: черновик сохраняется на диск за владельцем (ADR-007) и
 * восстанавливается после пересоздания экрана и перезапуска процесса.
 * Восстановление не инициирует отправку.
 */
class RequestDetailViewModel(
    private val dependencies: AppDependencies,
    private val userId: Long,
    private val serviceId: Long,
) : ViewModel() {

    data class UiState(
        val comment: String = "",
        val address: String = "",
        val errors: List<String> = emptyList(),
        val sending: Boolean = false,
        val queuedMessage: String? = null,
    )

    private val uiState = MutableStateFlow(UiState())

    val state: StateFlow<UiState> = uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val draft = dependencies.drafts.load(userId = userId, serviceId = serviceId)
            if (draft != null) {
                uiState.update { it.copy(comment = draft.comment, address = draft.address) }
            }
        }
    }

    fun onCommentChange(value: String) {
        uiState.update { it.copy(comment = value, errors = emptyList()) }
        saveDraft()
    }

    fun onAddressChange(value: String) {
        uiState.update { it.copy(address = value, errors = emptyList()) }
        saveDraft()
    }

    private fun saveDraft() {
        val current = uiState.value
        viewModelScope.launch {
            dependencies.drafts.save(
                userId = userId,
                serviceId = serviceId,
                draft = RequestDraft(comment = current.comment, address = current.address),
            )
        }
    }

    fun submit(onDelivered: () -> Unit) {
        val current = uiState.value
        uiState.update { it.copy(sending = true, errors = emptyList(), queuedMessage = null) }

        viewModelScope.launch {
            when (val result = dependencies.requestService.submit(
                userId = userId,
                serviceId = serviceId,
                comment = current.comment,
                address = current.address,
            )) {
                is SubmitResult.Invalid -> uiState.update {
                    it.copy(sending = false, errors = result.errors)
                }

                is SubmitResult.Queued -> {
                    dependencies.drafts.clear(userId = userId, serviceId = serviceId)
                    uiState.update {
                        it.copy(
                            sending = false,
                            comment = "",
                            address = "",
                            queuedMessage = "Не удалось отправить заявку. Заявка сохранена и будет отправлена автоматически.",
                        )
                    }
                }

                is SubmitResult.Delivered -> {
                    dependencies.drafts.clear(userId = userId, serviceId = serviceId)
                    uiState.update { it.copy(sending = false) }
                    onDelivered()
                }
            }
        }
    }
}

@Composable
fun ServiceDetailScreen(
    dependencies: AppDependencies,
    userId: Long,
    service: ServiceInfo,
    onBack: () -> Unit,
    onCreated: () -> Unit,
) {
    val viewModel: RequestDetailViewModel = appViewModel(
        dependencies = dependencies,
        key = "detail_${userId}_${service.id}",
    ) {
        RequestDetailViewModel(dependencies = dependencies, userId = userId, serviceId = service.id)
    }
    val state by viewModel.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(all = 20.dp)
    ) {
        Text(
            text = service.title,
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = service.category,
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.labelMedium,
        )
        Spacer(modifier = Modifier.height(height = 8.dp))
        Text(text = service.description)
        Spacer(modifier = Modifier.height(height = 20.dp))
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = state.comment,
            onValueChange = viewModel::onCommentChange,
            label = {
                Text(text = "Комментарий")
            },
            minLines = 3
        )
        Spacer(modifier = Modifier.height(height = 12.dp))
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = state.address,
            onValueChange = viewModel::onAddressChange,
            label = {
                Text(text = "Адрес (улица, дом)")
            },
            singleLine = true
        )
        Spacer(modifier = Modifier.height(height = 12.dp))

        state.errors.forEach { text ->
            Text(
                text = text,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (state.errors.isNotEmpty()) {
            Spacer(modifier = Modifier.height(height = 12.dp))
        }

        state.queuedMessage?.let { text ->
            Text(
                text = text,
                color = MaterialTheme.colorScheme.tertiary,
            )
            Spacer(modifier = Modifier.height(height = 12.dp))
        }

        Row {
            OutlinedButton(
                onClick = onBack,
                enabled = !state.sending
            ) {
                Text(text = "Назад")
            }
            Spacer(modifier = Modifier.width(width = 8.dp))
            Button(
                onClick = { viewModel.submit(onDelivered = onCreated) },
                enabled = !state.sending
            ) {
                Text(text = if (state.sending) "Отправка…" else "Создать заявку")
            }
        }
    }
}
