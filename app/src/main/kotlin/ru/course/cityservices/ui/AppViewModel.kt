package ru.course.cityservices.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ru.course.cityservices.CityServicesApplication
import ru.course.cityservices.core.AppDependencies

/**
 * Экраны получают зависимости из составного корня приложения (ADR-001)
 * и передают их своим ViewModel; глобального ServiceLocator больше нет.
 */
@Composable
fun rememberAppDependencies(): AppDependencies {
    val context = LocalContext.current

    return remember { (context.applicationContext as CityServicesApplication).dependencies }
}

@Composable
inline fun <reified T : ViewModel> appViewModel(
    dependencies: AppDependencies,
    key: String? = null,
    noinline initializer: AppDependencies.() -> T,
): T {
    val factory = remember(dependencies) {
        viewModelFactory { initializer { dependencies.initializer() } }
    }

    return androidx.lifecycle.viewmodel.compose.viewModel(
        modelClass = T::class.java,
        key = key,
        factory = factory,
    )
}

@Suppress("unused")
private val factoryProbe: ViewModelProvider.Factory? = null
