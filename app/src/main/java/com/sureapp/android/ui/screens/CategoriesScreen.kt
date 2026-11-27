package com.sureapp.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sureapp.android.data.FrictionConfig
import com.sureapp.android.data.PurposeCategory
import com.sureapp.android.ui.components.CategoryIconBadge
import com.sureapp.android.ui.components.firstGraphemeCluster
import com.sureapp.android.ui.theme.TabularStyle
import java.util.UUID

@Composable
fun CategoriesScreen(
    categories: List<PurposeCategory>,
    activeSessionCategoryId: String?,
    onSaveCategory: (PurposeCategory) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onResetDefaults: () -> Unit,
) {
    var editingCategory by remember { mutableStateOf<PurposeCategory?>(null) }
    var isNewCategory by remember { mutableStateOf(false) }
    var pendingDeleteCategory by remember { mutableStateOf<PurposeCategory?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Categories",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = "Customize unlock purposes and friction rules",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset defaults")
                }
            }
        }

        item {
            Button(
                onClick = {
                    isNewCategory = true
                    editingCategory = PurposeCategory(
                        id = "cat_${UUID.randomUUID().toString().take(8)}",
                        name = "",
                        emoji = "🎯",
                        defaultMinutes = 5,
                        presetMinutes = listOf(2, 5, 10),
                        friction = FrictionConfig(),
                        requireFrictionOnExtend = false,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                shape = CircleShape,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Category")
            }
        }

        items(categories, key = { it.id }) { category ->
            val isActiveCategory = category.id == activeSessionCategoryId
            val canDelete = categories.size > 1 && !isActiveCategory
            val hasFriction = category.friction.hasFriction

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CategoryIconBadge(
                        categoryId = category.id,
                        emoji = category.emoji,
                        containerColor = if (hasFriction) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentTint = if (hasFriction) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        size = 40.dp,
                        cornerRadius = 12.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${category.defaultMinutes}m · ${category.presetMinutes.joinToString(", ") { "${it}m" }}",
                            style = MaterialTheme.typography.bodyMedium.merge(TabularStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (category.friction.hasFriction || isActiveCategory) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (category.friction.hasFriction) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                    ) {
                                        Text(
                                            text = describeFriction(category),
                                            style = MaterialTheme.typography.labelSmall.merge(TabularStyle),
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                                if (isActiveCategory) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Text(
                                            text = "Active",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            isNewCategory = false
                            editingCategory = category
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit ${category.name}")
                    }
                    IconButton(
                        onClick = { pendingDeleteCategory = category },
                        enabled = canDelete,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete ${category.name}")
                    }
                }
            }
        }
    }

    editingCategory?.let { target ->
        CategoryEditorBottomSheet(
            initial = target,
            isNew = isNewCategory,
            onDismiss = { editingCategory = null },
            onSave = { saved ->
                editingCategory = null
                onSaveCategory(saved)
            },
        )
    }

    pendingDeleteCategory?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCategory = null },
            title = { Text("Delete category?") },
            text = { Text("Remove \"${target.name}\" from your unlock categories.") },
            confirmButton = {
                Button(onClick = {
                    pendingDeleteCategory = null
                    onDeleteCategory(target.id)
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCategory = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset categories?") },
            text = { Text("Restore the 6 default HoldOn categories and friction rules.") },
            confirmButton = {
                Button(onClick = {
                    showResetConfirm = false
                    onResetDefaults()
                }) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryEditorBottomSheet(
    initial: PurposeCategory,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (PurposeCategory) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var emoji by remember(initial.id) { mutableStateOf(initial.emoji) }
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var defaultMinutesText by remember(initial.id) { mutableStateOf(initial.defaultMinutes.toString()) }
    var presetsText by remember(initial.id) { mutableStateOf(initial.presetMinutes.joinToString(", ")) }
    var waitSecondsText by remember(initial.id) { mutableStateOf(initial.friction.waitSeconds.toString()) }
    var gibberishLenText by remember(initial.id) { mutableStateOf(initial.friction.gibberishLength.toString()) }
    var minReasonText by remember(initial.id) { mutableStateOf(initial.friction.minReasonChars.toString()) }
    var requireExtendFriction by remember(initial.id) { mutableStateOf(initial.requireFrictionOnExtend) }
    var isCustomPurpose by remember(initial.id) { mutableStateOf(initial.isCustomPurpose) }

    val nameTrimmed = name.trim()
    val parsedDefault = defaultMinutesText.toIntOrNull()
    val defaultValid = parsedDefault != null && parsedDefault in 1..120
    val parsedPresets = presetsText
        .split(',')
        .map { it.trim().removeSuffix("m") }
        .filter { it.isNotEmpty() }
    val presetsValid = parsedPresets.isNotEmpty() &&
        parsedPresets.all { it.toIntOrNull()?.let { n -> n in 1..120 } == true }
    val waitNum = waitSecondsText.toIntOrNull()
    val waitValid = waitSecondsText.isEmpty() || (waitNum != null && waitNum in 0..120)
    val gibNum = gibberishLenText.toIntOrNull()
    val gibValid = gibberishLenText.isEmpty() || (gibNum != null && gibNum in 0..16)
    val reasonNum = minReasonText.toIntOrNull()
    val reasonValid = minReasonText.isEmpty() || (reasonNum != null && reasonNum in 0..80)

    val canSave = nameTrimmed.isNotEmpty() && defaultValid && presetsValid && waitValid && gibValid && reasonValid

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = if (isNew) "New Category" else "Edit Category",
                style = MaterialTheme.typography.headlineSmall,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = emoji,
                    onValueChange = { next ->
                        emoji = if (next.isEmpty()) "" else firstGraphemeCluster(next)
                    },
                    label = { Text("Icon") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(0.28f),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = nameTrimmed.isEmpty(),
                    supportingText = if (nameTrimmed.isEmpty()) {
                        { Text("Name is required") }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.weight(0.72f),
                )
            }

            Text(
                text = "Timing",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = defaultMinutesText,
                    onValueChange = { defaultMinutesText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Default (1-120m)") },
                    singleLine = true,
                    isError = !defaultValid,
                    supportingText = if (!defaultValid) {
                        { Text("1 to 120") }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.9f),
                )
                OutlinedTextField(
                    value = presetsText,
                    onValueChange = { presetsText = it.take(30) },
                    label = { Text("Presets (e.g. 2, 5, 10)") },
                    singleLine = true,
                    isError = !presetsValid,
                    supportingText = if (!presetsValid) {
                        { Text("Comma-separated 1-120") }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.3f),
                )
            }

            Text(
                text = "Friction Rules",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = waitSecondsText,
                    onValueChange = { waitSecondsText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Wait (0-120s)") },
                    singleLine = true,
                    isError = !waitValid,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = gibberishLenText,
                    onValueChange = { gibberishLenText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Code len (0-16)") },
                    singleLine = true,
                    isError = !gibValid,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = minReasonText,
                onValueChange = { minReasonText = it.filter(Char::isDigit).take(2) },
                label = { Text("Minimum reason characters (0-80)") },
                singleLine = true,
                isError = !reasonValid,
                supportingText = if (!reasonValid) {
                    { Text("0 to 80") }
                } else {
                    null
                },
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Require friction on extend",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                )
                Switch(
                    checked = requireExtendFriction,
                    onCheckedChange = { requireExtendFriction = it },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                ) {
                    Text(
                        text = "Optional purpose note",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = "Shown on unlock popup when Min Reason is 0.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = isCustomPurpose,
                    onCheckedChange = { isCustomPurpose = it },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp),
                    shape = CircleShape,
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = canSave,
                    onClick = {
                        val defMins = (parsedDefault ?: 5).coerceIn(1, 120)
                        val presets = parsedPresets
                            .mapNotNull { it.toIntOrNull()?.coerceIn(1, 120) }
                            .distinct()
                            .sorted()
                            .ifEmpty { listOf(defMins) }
                        val waitSec = (waitSecondsText.toIntOrNull() ?: 0).coerceIn(0, 120)
                        val gibLen = (gibberishLenText.toIntOrNull() ?: 0).coerceIn(0, 16)
                        val minReason = (minReasonText.toIntOrNull() ?: 0).coerceIn(0, 80)

                        onSave(
                            initial.copy(
                                name = nameTrimmed,
                                emoji = emoji.trim().ifEmpty { "🎯" },
                                defaultMinutes = defMins,
                                presetMinutes = presets,
                                friction = FrictionConfig(
                                    waitSeconds = waitSec,
                                    gibberishLength = gibLen,
                                    minReasonChars = minReason,
                                ),
                                requireFrictionOnExtend = requireExtendFriction,
                                isCustomPurpose = isCustomPurpose,
                            ),
                        )
                    },
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 50.dp),
                    shape = CircleShape,
                ) {
                    Text("Save")
                }
            }
        }
    }
}

private fun describeFriction(category: PurposeCategory): String {
    if (!category.friction.hasFriction) return "No friction"
    val parts = mutableListOf<String>()
    if (category.friction.waitSeconds > 0) parts += "${category.friction.waitSeconds}s"
    if (category.friction.gibberishLength > 0) parts += "${category.friction.gibberishLength}-char code"
    if (category.friction.minReasonChars > 0) parts += "${category.friction.minReasonChars}+ chars"
    if (category.requireFrictionOnExtend) parts += "extend gated"
    return parts.joinToString(" · ")
}
