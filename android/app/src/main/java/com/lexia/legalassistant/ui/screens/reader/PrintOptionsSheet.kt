package com.lexia.legalassistant.ui.screens.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lexia.legalassistant.ui.theme.LexiaOnSurface
import com.lexia.legalassistant.ui.theme.LexiaOnSurfaceVariant
import com.lexia.legalassistant.ui.theme.LexiaOutlineVariant
import com.lexia.legalassistant.ui.theme.LexiaPrimary
import com.lexia.legalassistant.ui.theme.LexiaSecondary
import com.lexia.legalassistant.ui.theme.LexiaSurfaceContainerLow
import com.lexia.legalassistant.ui.theme.LexiaSurfaceContainerLowest

/**
 * Hoja inferior simple con 3 opciones claras para imprimir:
 * - Solo el artículo (con la coincidencia resaltada)
 * - Solo la opinión / explicación de la IA
 * - Ambos documentos juntos
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrintOptionsSheet(
    hasAiOpinion: Boolean,
    hasHighlights: Boolean,
    onDismiss: () -> Unit,
    onSelect: (ArticlePrintHelper.PrintContent) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LexiaSurfaceContainerLowest,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "¿Qué deseas imprimir?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = LexiaPrimary
            )
            Text(
                text = "En la pantalla siguiente puedes elegir tu impresora o \"Guardar como PDF\".",
                style = MaterialTheme.typography.bodySmall,
                color = LexiaSecondary
            )

            Spacer(modifier = Modifier.height(4.dp))

            PrintOptionRow(
                icon = Icons.Default.Article,
                title = if (hasHighlights) "Artículo con coincidencia resaltada" else "Artículo completo",
                subtitle = if (hasHighlights) "Incluye el texto del artículo marcando lo que buscaste" else "Texto del artículo y datos de reforma",
                onClick = { onSelect(ArticlePrintHelper.PrintContent.ARTICLE) }
            )

            PrintOptionRow(
                icon = Icons.Default.AutoAwesome,
                title = "Opinión de la IA",
                subtitle = if (hasAiOpinion) "Imprimir la explicación generada" else "Se generará primero la explicación y luego se abrirá imprimir",
                onClick = { onSelect(ArticlePrintHelper.PrintContent.AI_OPINION) }
            )

            PrintOptionRow(
                icon = Icons.Default.LibraryBooks,
                title = "Ambos (artículo + opinión de la IA)",
                subtitle = if (hasAiOpinion) "El artículo resaltado junto con la explicación" else "Generará la explicación y preparará ambos en un solo documento",
                onClick = { onSelect(ArticlePrintHelper.PrintContent.BOTH) }
            )
        }
    }
}

@Composable
private fun PrintOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = LexiaSurfaceContainerLow,
        border = BorderStroke(1.dp, LexiaOutlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = LexiaPrimary,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = LexiaOnSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LexiaOnSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = LexiaSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
