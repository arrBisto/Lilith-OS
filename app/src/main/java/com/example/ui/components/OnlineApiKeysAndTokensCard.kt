package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Token
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.OnlineProvider
import com.example.data.ai.OnlineTokenPoolManager
import com.example.data.ai.OnlineTokenPoolSummary
import com.example.data.ai.ProviderQuotaSummary
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberDanger
import com.example.ui.theme.CyberSurfaceCard
import com.example.ui.theme.CyberSurfaceElevated
import com.example.ui.theme.CyberWarning
import com.example.ui.theme.OledBlack
import java.util.Locale

@Composable
fun OnlineApiKeysAndTokensCard(
    summary: OnlineTokenPoolSummary,
    accent: Color,
    onSaveApiKey: (alias: String, secret: String) -> Unit,
    onDeleteApiKey: (alias: String) -> Unit,
    onRefreshQuotas: () -> Unit,
    modifier: Modifier = Modifier,
    editingProvider: OnlineProvider? = null,
    onEditingProviderChange: ((OnlineProvider?) -> Unit)? = null
) {
    var keysExpanded by remember {
        mutableStateOf(summary.configuredProvidersCount == 0)
    }
    var localEditingProvider by remember { mutableStateOf<OnlineProvider?>(null) }
    val activeEditingProvider = if (onEditingProviderChange != null) editingProvider else localEditingProvider
    val setActiveEditingProvider: (OnlineProvider?) -> Unit = { next ->
        if (onEditingProviderChange != null) {
            onEditingProviderChange(next)
        } else {
            localEditingProvider = next
        }
    }
    var secretDraft by remember(activeEditingProvider) { mutableStateOf("") }

    Surface(
        color = CyberSurfaceCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("online_token_pool_card")
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.08f),
                            CyberSurfaceCard
                        )
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.Token,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "ONLINE TOKEN POOL & API KEYS",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        Text(
                            text = "Combined capacity across unlocked cloud models",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = if (summary.configuredProvidersCount > 0) CyberCyan.copy(alpha = 0.16f) else CyberWarning.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (summary.configuredProvidersCount > 0) CyberCyan else CyberWarning
                    )
                ) {
                    Text(
                        text = "${summary.configuredProvidersCount}/${summary.totalProvidersCount} KEYS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (summary.configuredProvidersCount > 0) CyberCyan else CyberWarning,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Combined Total Box
            Surface(
                color = CyberSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TOTAL AVAILABLE ACROSS UNLOCKED MODELS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${OnlineTokenPoolManager.formatCompactTokens(summary.totalUnlockedContextTokens)} tokens",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (summary.totalUnlockedContextTokens > 0L) accent else CyberWarning,
                                modifier = Modifier.testTag("total_online_tokens_readout")
                            )
                        }
                        Text(
                            text = "${summary.unlockedOnlineModelsCount}/${summary.totalOnlineModelsCount} models active",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = CyberCyan
                        )
                    }

                    Text(
                        text = "${String.format(Locale.US, "%,d", summary.totalUnlockedContextTokens)} / ${
                            String.format(Locale.US, "%,d", summary.totalCatalogContextTokens)
                        } catalog context tokens unlocked",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val progress = if (summary.totalCatalogContextTokens > 0L) {
                        (summary.totalUnlockedContextTokens.toFloat() / summary.totalCatalogContextTokens.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    LinearProgressIndicator(
                        progress = { progress },
                        color = accent,
                        trackColor = OledBlack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )

                    if (summary.totalLiveRemainingRateTokens != null || summary.totalLiveCreditsUsd != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            summary.totalLiveRemainingRateTokens?.let { rem ->
                                Surface(
                                    color = CyberCyan.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "Live Rate Left: ${OnlineTokenPoolManager.formatCompactTokens(rem)} tok",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberCyan,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            summary.totalLiveCreditsUsd?.let { usd ->
                                Surface(
                                    color = accent.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = String.format(Locale.US, "Live Credits: $%.2f", usd),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Action Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onRefreshQuotas,
                    enabled = !summary.isRefreshing && summary.configuredProvidersCount > 0,
                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_online_quotas_button")
                ) {
                    if (summary.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = CyberCyan
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = CyberCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (summary.isRefreshing) "Checking..." else "Check Quotas",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberCyan,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = { keysExpanded = !keysExpanded },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (keysExpanded) CyberSurfaceElevated else accent,
                        contentColor = if (keysExpanded) accent else OledBlack
                    ),
                    border = if (keysExpanded) BorderStroke(1.dp, accent.copy(alpha = 0.6f)) else null,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("toggle_api_keys_panel_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (keysExpanded) "Hide Keys" else "API Keys",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (keysExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            AnimatedVisibility(visible = keysExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    summary.providers.forEach { item ->
                        val isEditingThis = activeEditingProvider == item.provider
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ProviderApiKeyRow(
                                item = item,
                                accent = accent,
                                onAddOrEdit = {
                                    if (isEditingThis) {
                                        setActiveEditingProvider(null)
                                        secretDraft = ""
                                    } else {
                                        secretDraft = ""
                                        setActiveEditingProvider(item.provider)
                                    }
                                },
                                onDelete = {
                                    if (isEditingThis) {
                                        setActiveEditingProvider(null)
                                        secretDraft = ""
                                    }
                                    onDeleteApiKey(item.provider.alias)
                                }
                            )
                            if (isEditingThis) {
                                Surface(
                                    color = OledBlack,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Encrypting ${item.provider.alias} into AndroidKeyStore (shared with Vault & C++ Brain)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CyberCyan
                                        )
                                        OutlinedTextField(
                                            value = secretDraft,
                                            onValueChange = { secretDraft = it },
                                            label = { Text("Paste ${item.provider.alias} (${item.provider.keyHint})") },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("provider_api_key_input"),
                                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent)
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    setActiveEditingProvider(null)
                                                    secretDraft = ""
                                                }
                                            ) {
                                                Text("Cancel")
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Button(
                                                onClick = {
                                                    if (secretDraft.isNotBlank()) {
                                                        onSaveApiKey(item.provider.alias, secretDraft.trim())
                                                        secretDraft = ""
                                                        setActiveEditingProvider(null)
                                                    }
                                                },
                                                enabled = secretDraft.isNotBlank(),
                                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = OledBlack),
                                                modifier = Modifier.testTag("confirm_save_provider_key_button")
                                            ) {
                                                Text("Encrypt & Save")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderApiKeyRow(
    item: ProviderQuotaSummary,
    accent: Color,
    onAddOrEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        onClick = onAddOrEdit,
        color = CyberSurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.dp,
            when {
                item.verified == true -> accent.copy(alpha = 0.55f)
                item.verified == false -> CyberDanger.copy(alpha = 0.65f)
                item.hasKey -> CyberCyan.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("provider_key_row_${item.provider.alias}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (item.hasKey) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = when {
                        item.verified == false -> CyberDanger
                        item.hasKey -> accent
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (item.hasKey) {
                            "${item.provider.displayName} • ${OnlineTokenPoolManager.formatCompactTokens(item.unlockedContextTokens)} ctx"
                        } else {
                            "${item.provider.displayName} • ${item.totalCatalogModels} models locked"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (item.hasKey) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (item.hasKey) {
                            "${item.maskedKey} • ${item.statusNote}"
                        } else {
                            item.statusNote
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.verified == false) CyberDanger else CyberCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.hasKey) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_provider_key_${item.provider.alias}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Remove ${item.provider.alias}",
                            tint = CyberDanger,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                OutlinedButton(
                    onClick = onAddOrEdit,
                    border = BorderStroke(1.dp, if (item.hasKey) CyberCyan.copy(alpha = 0.6f) else accent),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("provider_key_action_${item.provider.alias}")
                ) {
                    Icon(
                        imageVector = if (item.hasKey) Icons.Rounded.Edit else Icons.Rounded.Add,
                        contentDescription = null,
                        tint = if (item.hasKey) CyberCyan else accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (item.hasKey) "Key" else "Add",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.hasKey) CyberCyan else accent
                    )
                }
            }
        }
    }
}
