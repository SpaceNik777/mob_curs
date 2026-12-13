package ru.course.cityservices.ui.screen

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.course.cityservices.core.AppDependencies
import ru.course.cityservices.domain.DeliveryStatus
import ru.course.cityservices.domain.RequestStatus
import ru.course.cityservices.domain.UserRequest
import ru.course.cityservices.ui.appViewModel
import ru.course.cityservices.ui.component.StatusBadge
import ru.course.cityservices.util.TimeFormat

/**
 * История наблюдается из базы (ADR-004): изменение статуса на сервере
 * появляется на открытом экране без повторного входа. Обновление выполняет
 * координатор — параллельные вызовы не создают дубли (ADR-006).
 */
class RequestsViewModel(
    private val dependencies: AppDependencies,
    private val userId: Long,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val requests: List<UserRequest> = emptyList(),
        val syncing: Boolean = false,
        val syncError: String? = null,
    )

    private val syncing = MutableStateFlow(false)
    private val syncError = MutableStateFlow<String?>(null)

    val state: StateFlow<UiState> = combine(
        dependencies.requestService.observeHistory(userId = userId),
        syncing,
        syncError,
    ) { requests, isSyncing, error ->
        UiState(loading = false, requests = requests, syncing = isSyncing, syncError = error)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UiState(),
    )

    fun refresh() {
        if (syncing.value) return

        syncing.value = true
        viewModelScope.launch {
            syncError.value = dependencies.syncCoordinator.refresh(userId = userId)
            dependencies.requestService.deliverPending(userId = userId)
            syncing.value = false
        }
    }
}

@Composable
fun RequestsScreen(
    dependencies: AppDependencies,
    userId: Long,
    onBack: () -> Unit,
) {
    val viewModel: RequestsViewModel = appViewModel(
        dependencies = dependencies,
        key = "requests_$userId",
    ) {
        RequestsViewModel(dependencies = dependencies, userId = userId)
    }
    val state by viewModel.state.collectAsState()
    var filter by remember { mutableStateOf(value = "Все") }

    // Первое открытие: локальная история видна сразу, обновление с сервера идёт следом
    androidx.compose.runtime.LaunchedEffect(userId) {
        viewModel.refresh()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(all = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                modifier = Modifier.weight(weight = 1f),
                text = "Мои заявки",
                style = MaterialTheme.typography.headlineSmall,
            )
            TextButton(onClick = onBack) {
                Text(text = if (state.syncing) "Обновление…" else "Назад")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        StatusFilterChips(
            options = listOf("Все") + RequestStatus.entries.map { entry -> entry.title },
            selected = filter,
            onSelect = { newFilter -> filter = newFilter }
        )
        Spacer(modifier = Modifier.height(height = 8.dp))

        val visible = state.requests
            .filter { request ->
                filter == "Все" || ru.course.cityservices.domain.statusCodeTitle(request.statusCode) == filter
            }

        when {
            state.loading && visible.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(weight = 1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            visible.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(weight = 1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = if (state.syncError != null) "Не удалось обновить заявки" else "Заявок пока нет")
                }
            }

            else -> {
                LazyColumn(modifier = Modifier.weight(weight = 1f)) {
                    items(items = visible, key = { request -> request.operationKey }) { request ->
                        RequestCard(request = request)
                    }
                }
            }
        }

        state.syncError?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun RequestCard(
    request: UserRequest,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(all = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    modifier = Modifier.weight(weight = 1f),
                    text = "Заявка №${request.displayNumber}",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (request.delivery == DeliveryStatus.PENDING) {
                    Text(
                        text = DeliveryStatus.PENDING.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                StatusBadge(statusCode = request.statusCode)
            }
            Spacer(modifier = Modifier.height(height = 4.dp))
            Text(
                text = request.comment,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "Адрес: ${request.address}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = TimeFormat.relative(instant = request.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusFilterChips(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(state = rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = {
                    Text(text = option)
                }
            )
        }
    }
}
