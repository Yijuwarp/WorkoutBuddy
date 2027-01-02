package com.example.workoutbuddy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.workoutbuddy.data.Equipment
import androidx.compose.foundation.Image
import com.example.workoutbuddy.theme.*

// Shared equipment row list (icon, name, check mark) reused by the equipment screen and the
// onboarding equipment step, so the two stay in lockstep with no duplicated UI.
@Composable
fun EquipmentPickerColumn(
    selected: Set<Equipment>,
    onToggle: (Equipment, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = Warm.colors.ink,
    /** Shown under a piece of equipment once it is ticked. */
    details: @Composable (Equipment) -> Unit = {}
) {
    Column(modifier = modifier) {
        Equipment.entries.forEach { equipment ->
            EquipmentRow(
                equipment = equipment,
                isOwned = equipment in selected,
                onToggle = { onToggle(equipment, it) },
                textColor = textColor
            )
            if (equipment in selected) details(equipment)
            HorizontalDivider(color = Warm.colors.line)
        }
    }
}

@Composable
private fun EquipmentRow(
    equipment: Equipment,
    isOwned: Boolean,
    onToggle: (Boolean) -> Unit,
    textColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = isOwned, role = Role.Checkbox, onValueChange = onToggle)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = equipment.iconRes),
            contentDescription = equipment.displayName,
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                // The drawings need a light backing in both modes.
                .background(if (Warm.colors.isDark) Warm.colors.ink else Warm.colors.surface)
                .padding(5.dp),
            contentScale = ContentScale.Fit
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = equipment.displayName,
            style = MaterialTheme.typography.titleSmall,
            color = textColor,
            modifier = Modifier.weight(1f)
        )
        CheckMark(checked = isOwned)
    }
}
