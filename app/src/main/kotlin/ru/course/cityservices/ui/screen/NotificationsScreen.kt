package ru.course.cityservices.ui.screen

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
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.course.cityservices.core.AppDependencies
import ru.course.cityservices.domain.UserNotification
import ru.course.cityservices.ui.appViewModel
import ru.course.cityservices.util.TimeFormat

/**
 * Уведомления хранятся в базе с владельцем (ADR-005, ADR-006): отметка прочтения
 * записывается через сервис и сразу видна всем подписчикам, включая счётчик
 * непрочитанных на каталоге (устранение A06 первого этапа).
 */
class NotificationsViewModel(
    private val dependencies: AppDependencies,
    private val userId: Long,
) : ViewModel() {

    data class UiState(val notifications: List<UserNotification> = emptyList())

    val state: StateFlow<UiState> = dependencies.requestService
        .observeNotifications(userId = userId)
        .map { notifications -> UiState(notifications = notifications) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UiState(),
        )

    fun markRead(notification: UserNotification) {
        viewModelScope.launch {
            dependencies.requestService.markNotificationRead(
                userId = userId,
                notificationId = notification.id,
            )
        }
    }
}

@Composable
fun NotificationsScreen(
    dependencies: AppDependencies,
    userId: Long,
    onBack: () -> Unit,
) {
    val viewModel: NotificationsViewModel = appViewModel(
        dependencies = dependencies,
        key = "notifications_$userId",
    ) {
        NotificationsViewModel(dependencies = dependencies, userId = userId)
    }
    val state by viewModel.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(all = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                modifier = Modifier.weight(weight = 1f),
                text = "Уведомления",
                style = MaterialTheme.typography.headlineSmall,
            )
            TextButton(onClick = onBack) {
                Text(text = "Назад")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        if (state.notifications.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(weight = 1f),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "Уведомлений пока нет")
            }
        } else {
            LazyColumn(modifier = Modifier.weight(weight = 1f)) {
                items(items = state.notifications, key = { notification -> notification.id }) { notification ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        onClick = { viewModel.markRead(notification = notification) }
                    ) {
                        Column(modifier = Modifier.padding(all = 16.dp)) {
                            Text(
                                text = notification.text,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (notification.isRead) FontWeight.Normal else FontWeight.SemiBold
                            )
                            Text(
                                text = TimeFormat.relative(instant = notification.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
