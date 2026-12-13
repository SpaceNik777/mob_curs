package ru.course.cityservices

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import ru.course.cityservices.ui.theme.CityServicesTheme

/**
 * Активность только показывает интерфейс. Инфраструктура создаётся один раз
 * в Application и переживает пересоздание Activity (ADR-007).
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val dependencies = (application as CityServicesApplication).dependencies

        setContent {
            CityServicesTheme {
                CityServicesApp(dependencies = dependencies)
            }
        }
    }
}
