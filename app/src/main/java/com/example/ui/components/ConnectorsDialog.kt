package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.ui.theme.LocalMolysPalette

@Composable
fun ConnectorsDialog(onDismiss: () -> Unit) {
    val palette = LocalMolysPalette.current
    var notice by remember { mutableStateOf<String?>(null) }
    val permissions = remember {
        mutableStateMapOf(
            "Read repository files" to false,
            "Read issues and pull requests" to false,
            "Read build and workflow status" to false,
            "Create or edit files" to false
        )
    }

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
            Text("Choose which services MolysAI may use. Nothing is connected until you approve a secure sign-in.",
                style = MaterialTheme.typography.bodyMedium, color = palette.muted)
            Spacer(Modifier.height(16.dp))
            ConnectorService(
                title = "GitHub",
                subtitle = "Repositories, issues, pull requests and build status",
                connected = false,
                onConnect = { notice = "GitHub secure sign-in is not configured yet. Your account has not been connected." }
            )
            Spacer(Modifier.height(10.dp))
            ConnectorService(
                title = "Google Drive",
                subtitle = "Choose specific files or folders to share",
                connected = false,
                onConnect = { notice = "Google Drive secure sign-in is not configured yet. Your account has not been connected." }
            )
            Spacer(Modifier.height(10.dp))
            ConnectorService(
                title = "Cloudflare",
                subtitle = "View selected Workers and deployment status",
                connected = false,
                onConnect = { notice = "Cloudflare secure sign-in is not configured yet. Your account has not been connected." }
            )
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(Icons.Outlined.Lock, null, tint = palette.accent)
                Spacer(Modifier.width(8.dp))
                Text("GitHub permission preferences", style = MaterialTheme.typography.titleMedium,
                    color = palette.foreground)
            }
            Spacer(Modifier.height(4.dp))
            Text("These are your requested access levels. They are not active until GitHub OAuth is implemented and you approve them.",
                style = MaterialTheme.typography.bodySmall, color = palette.muted)
            permissions.forEach { (label, checked) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { permissions[label] = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = palette.accent,
                            uncheckedColor = palette.muted
                        )
                    )
                    Text(label, color = palette.foreground, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (notice != null) {
                Spacer(Modifier.height(8.dp))
                Text(notice!!, color = palette.muted, style = MaterialTheme.typography.bodySmall)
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
    connected: Boolean,
    onConnect: () -> Unit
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
            Text(if (connected) "Connected" else "Not connected",
                color = palette.muted, style = MaterialTheme.typography.labelSmall)
        }
        OutlinedButton(onClick = onConnect) { Text(if (connected) "Manage" else "Connect") }
    }
}
