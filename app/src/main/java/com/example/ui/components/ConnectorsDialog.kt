package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.ui.theme.LocalMolysPalette

@Composable
fun ConnectorsDialog(
    onDismiss: () -> Unit,
    githubLogin: String?,
    busy: Boolean,
    notice: String?,
    onGitHubConnect: () -> Unit,
    onGitHubDisconnect: () -> Unit
) {
    val palette = LocalMolysPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.card)
                .border(1.dp, palette.line, RoundedCornerShape(18.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text("Connectors", style = MaterialTheme.typography.headlineMedium,
                color = palette.foreground, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Connect services securely. MolysAI keeps GitHub access tokens on its secure service, not on your phone.",
                style = MaterialTheme.typography.bodyMedium, color = palette.muted
            )
            Spacer(Modifier.height(16.dp))
            ConnectorService(
                title = "GitHub",
                subtitle = "Repositories, issues, pull requests and workflow status",
                account = githubLogin,
                busy = busy,
                onAction = if (githubLogin == null) onGitHubConnect else onGitHubDisconnect
            )
            Spacer(Modifier.height(10.dp))
            ConnectorService(
                title = "Google Drive",
                subtitle = "Choose specific files or folders to share",
                account = null,
                busy = false,
                onAction = {}
            )
            Spacer(Modifier.height(10.dp))
            ConnectorService(
                title = "Cloudflare",
                subtitle = "View selected Workers and deployment status",
                account = null,
                busy = false,
                onAction = {}
            )
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(Icons.Outlined.Lock, null, tint = palette.accent)
                Spacer(Modifier.width(8.dp))
                Text("GitHub access", style = MaterialTheme.typography.titleMedium,
                    color = palette.foreground)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "GitHub access supports repository discovery, file reads and writes, branch creation, and pull request creation. MolysAI will keep write actions behind your explicit approval.",
                style = MaterialTheme.typography.bodySmall, color = palette.muted
            )
            if (notice != null) {
                Spacer(Modifier.height(8.dp))
                Text(notice, color = palette.muted, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                border = BorderStroke(1.dp, palette.line),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.foreground)
            ) { Text("Done") }
        }
    }
}

@Composable
private fun ConnectorService(
    title: String,
    subtitle: String,
    account: String?,
    busy: Boolean,
    onAction: () -> Unit
) {
    val palette = LocalMolysPalette.current
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.card2)
            .border(1.dp, palette.line, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.foreground, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = palette.muted, style = MaterialTheme.typography.bodySmall)
            Text(
                text = if (account != null) "Connected as $account" else "Not connected",
                color = palette.muted, style = MaterialTheme.typography.labelSmall
            )
        }
        OutlinedButton(
            onClick = onAction,
            enabled = !busy && (title == "GitHub"),
        ) {
            Text(
                when {
                    busy -> "Please wait"
                    account != null -> "Disconnect"
                    title == "GitHub" -> "Connect"
                    else -> "Coming soon"
                }
            )
        }
    }
}
