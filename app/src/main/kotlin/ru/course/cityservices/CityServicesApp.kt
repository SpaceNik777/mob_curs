package ru.course.cityservices

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.course.cityservices.core.AppDependencies
import ru.course.cityservices.core.SessionState
import ru.course.cityservices.domain.ServiceInfo
import ru.course.cityservices.ui.screen.LoginScreen
import ru.course.cityservices.ui.screen.NotificationsScreen
import ru.course.cityservices.ui.screen.RequestsScreen
import ru.course.cityservices.ui.screen.ServiceDetailScreen
import ru.course.cityservices.ui.screen.ServicesScreen
import kotlin.time.Duration.Companion.seconds

/**
 * Корневая композиция подписана на сессию: вход и выход меняют экран сами,
 * результат входа не доставляется callback'ом (ADR-001).
 *
 * Время жизни (ADR-007): маршрут и выбранная услуга сохраняются при пересоздании
 * экрана (rememberSaveable); инфраструктура живёт в Application и не пересоздаётся.
 */
@Composable
fun CityServicesApp(dependencies: AppDependencies) {
    val session by dependencies.sessionManager.observe().collectAsState()

    var route by rememberSaveable { mutableStateOf("services") }
    var selectedServiceId by rememberSaveable { mutableLongStateOf(-1L) }
    var selectedService by rememberSaveable(stateSaver = ServiceInfoSaver) { mutableStateOf<ServiceInfo?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    // Восстановление сохранённой сессии при запуске (ADR-007): без него
    // состояние оставалось бы Loading и приложение не выходило бы с splash
    LaunchedEffect(Unit) {
        dependencies.sessionManager.restore()
    }

    // Выход: сессия стала SignedOut — выбранная услуга больше не актуальна
    LaunchedEffect(session) {
        if (session == SessionState.SignedOut) {
            selectedService = null
            selectedServiceId = -1L
            route = "services"
        }
    }

    when (val current = session) {
        SessionState.Loading -> SplashScreen()

        SessionState.SignedOut -> LoginScreen(dependencies = dependencies)

        is SessionState.Active -> {
            val userId = current.info.userId

            // Периодический опрос и доставка очереди идут через координатор (ADR-006):
            // параллельные вызовы сериализуются общей блокировкой
            LaunchedEffect(userId) {
                while (true) {
                    delay(duration = 30.seconds)
                    dependencies.syncCoordinator.refresh(userId = userId)
                    dependencies.requestService.deliverPending(userId = userId)
                }
            }

            Scaffold { innerPadding ->
                Box(modifier = Modifier.padding(paddingValues = innerPadding)) {
                    when (route) {
                        "service" -> {
                            val service = selectedService

                            if (service != null) {
                                ServiceDetailScreen(
                                    dependencies = dependencies,
                                    userId = userId,
                                    service = service,
                                    onBack = { route = "services" },
                                    onCreated = { route = "requests" },
                                )
                            } else {
                                // Услуга недоступна (например, после холодного перезапуска
                                // процесса) — возврат в каталог, черновик сохранён и
                                // будет восстановлен при повторном выборе услуги
                                LaunchedEffect(userId) { route = "services" }
                            }
                        }

                        "requests" -> RequestsScreen(
                            dependencies = dependencies,
                            userId = userId,
                            onBack = { route = "services" },
                        )

                        "notifications" -> NotificationsScreen(
                            dependencies = dependencies,
                            userId = userId,
                            onBack = { route = "services" },
                        )

                        else -> ServicesScreen(
                            dependencies = dependencies,
                            userId = userId,
                            onOpen = { opened ->
                                selectedService = opened
                                selectedServiceId = opened.id
                                route = "service"
                            },
                            onRequests = { route = "requests" },
                            onNotifications = { route = "notifications" },
                            onLogout = {
                                scope.launch { dependencies.sessionManager.logout() }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Выбранная услуга сохраняется в savedInstanceState целиком, чтобы форма
 * открылась после пересоздания экрана без повторного обращения к сети
 */
private val ServiceInfoSaver = androidx.compose.runtime.saveable.listSaver<ServiceInfo?, Any>(
    save = { service -> service?.let { listOf(it.id, it.title, it.description, it.category) } ?: emptyList() },
    restore = { values ->
        if (values.isEmpty()) {
            null
        } else {
            ServiceInfo(
                id = values[0] as Long,
                title = values[1] as String,
                description = values[2] as String,
                category = values[3] as String,
            )
        }
    },
)

@Composable
private fun SplashScreen() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}
