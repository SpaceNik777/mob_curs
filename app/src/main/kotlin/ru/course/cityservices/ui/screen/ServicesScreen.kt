package ru.course.cityservices.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.course.cityservices.core.AppDependencies
import ru.course.cityservices.core.SessionManager
import ru.course.cityservices.core.SessionState
import ru.course.cityservices.domain.ServiceInfo
import ru.course.cityservices.ui.appViewModel
import ru.course.cityservices.ui.component.ServiceCard

/**
 * Экран владеет только своим состоянием: ошибки каталога больше не видны
 * в истории и наоборот (устранение A15 первого этапа).
 */
class CatalogViewModel(
    private val catalogService: ru.course.cityservices.core.CatalogService,
    sessions: SessionManager,
    requests: ru.course.cityservices.core.RequestService,
    userId: Long,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val services: List<ServiceInfo> = emptyList(),
        val error: String? = null,
        val unread: Int = 0,
    )

    private val loaded = MutableStateFlow(UiState())

    val displayName: String =
        (sessions.observe().value as? SessionState.Active)?.info?.displayName ?: ""

    val state: StateFlow<UiState> = combine(
        loaded.asStateFlow(),
        requests.observeUnreadCount(userId = userId),
    ) { current, unread ->
        current.copy(unread = unread)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UiState(),
    )

    fun load() {
        loaded.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val services = catalogService.load()
            loaded.update {
                it.copy(
                    loading = false,
                    services = services.orEmpty(),
                    error = if (services == null) "Не удалось загрузить каталог услуг" else null,
                )
            }
        }
    }
}

@Composable
fun ServicesScreen(
    dependencies: AppDependencies,
    userId: Long,
    onOpen: (ServiceInfo) -> Unit,
    onRequests: () -> Unit,
    onNotifications: () -> Unit,
    onLogout: () -> Unit,
) {
    val viewModel: CatalogViewModel = appViewModel(
        dependencies = dependencies,
        key = "catalog_$userId",
    ) {
        CatalogViewModel(
            catalogService = catalogService,
            sessions = sessionManager,
            requests = requestService,
            userId = userId,
        )
    }
    val state by viewModel.state.collectAsState()

    LaunchedEffect(userId) {
        viewModel.load()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(all = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(weight = 1f)) {
                Text(
                    text = "Здравствуйте, ${viewModel.displayName}",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "Каталог городских услуг",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onLogout) {
                Text(text = "Выйти")
            }
        }

        Spacer(modifier = Modifier.height(height = 12.dp))
        Row {
            Button(
                modifier = Modifier.weight(weight = 1f),
                onClick = onRequests,
            ) {
                Text(text = "Мои заявки")
            }
            Spacer(modifier = Modifier.width(width = 8.dp))
            Button(
                modifier = Modifier.weight(weight = 1f),
                onClick = onNotifications,
            ) {
                Text(text = if (state.unread > 0) "Уведомления (${state.unread})" else "Уведомления")
            }
        }

        state.error?.let { message ->
            Spacer(modifier = Modifier.height(height = 8.dp))
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Spacer(modifier = Modifier.height(height = 12.dp))

        when {
            state.loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(weight = 1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            state.services.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(weight = 1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "Каталог пуст. Проверьте соединение.")
                }
            }

            else -> {
                LazyColumn(modifier = Modifier.weight(weight = 1f)) {
                    items(items = state.services, key = { service -> service.id }) { service ->
                        ServiceCard(
                            modifier = Modifier.padding(vertical = 6.dp),
                            service = service,
                            onOpen = onOpen,
                        )
                    }
                }
            }
        }
    }
}
