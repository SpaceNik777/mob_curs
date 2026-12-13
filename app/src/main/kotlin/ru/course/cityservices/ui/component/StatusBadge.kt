package ru.course.cityservices.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.course.cityservices.domain.RequestStatus
import ru.course.cityservices.domain.statusCodeTitle

/**
 * Бейдж статуса: цвет выбирается по устойчивому коду, надпись — по коду.
 * Неизвестный код отображается исходной строкой и красным цветом (ADR-008).
 */
@Composable
fun StatusBadge(
    statusCode: String,
    modifier: Modifier = Modifier,
) {
    val status = RequestStatus.fromCode(code = statusCode)
    val color = when (status) {
        RequestStatus.CREATED -> Color(0xFF6B7280)
        RequestStatus.ACCEPTED -> Color(0xFF2E5FA3)
        RequestStatus.IN_PROGRESS -> Color(0xFFB4762A)
        RequestStatus.DONE -> Color(0xFF3E7D4E)

        null -> Color(0xFFB00020)
    }

    Text(
        modifier = modifier
            .background(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(size = 6.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        text = statusCodeTitle(code = statusCode),
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
    )
}
