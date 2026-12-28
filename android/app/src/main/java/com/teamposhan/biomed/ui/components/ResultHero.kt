@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.teamposhan.biomed.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** What a check found, in a few words, before any number. Every result page opens with this. */
@Composable
fun ResultHero(icon: ImageVector, tint: Color, title: String, body: String, modifier: Modifier = Modifier, note: String? = null) =
    PoshanCard(modifier, container = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(64.dp).background(tint, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) {
                Icon(icon, contentDescription = null, Modifier.size(32.dp), Color.White)
            }
            Column {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Gap(12)
        Text(body, style = MaterialTheme.typography.bodyLarge)
    }
