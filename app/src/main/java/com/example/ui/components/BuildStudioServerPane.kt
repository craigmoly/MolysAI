package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.buildstudio.BuildRunnerHealth
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMolysPalette

@Composable
fun BuildStudioServerPane(
    initialUrl: String,
    initialToken: String,
    testing: Boolean,
    health: BuildRunnerHealth?,
    healthError: String?,
    onSave: (url: String, token: String) -> Unit,
    onTest: (url: String, token: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMolysPalette.current
    val clipboard = LocalClipboardManager.current
    var urlField by remember(initialUrl) { mutableStateOf(TextFieldValue(initialUrl)) }
    var tokenField by remember(initialToken) { mutableStateOf(TextFieldValue(initialToken)) }
    var showToken by remember { mutableStateOf(false) }

    val dockerCmd = "cd backend/build-runner\ncp .env.example .env\n# Set BUILD_RUNNER_TOKEN in .env\ndocker compose up -d --build"

    LazyColumn(
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "server_config") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.card)
                    .border(1.dp, palette.line, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "MolysAI Build Server",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = palette.foreground
                )
                Text(
                    text = "Runs OpenJDK 21 + Android SDK 36 outside GitHub Actions. Your access token is encrypted on this device with Android Keystore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted
                )
                OutlinedTextField(
                    value = urlField,
                    onValueChange = { urlField = it },
                    label = { Text("Server URL") },
                    placeholder = { Text("https://build.yourdomain.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("build_server_url_input")
                )
                OutlinedTextField(
                    value = tokenField,
                    onValueChange = { tokenField = it },
                    label = { Text("Access token (Bearer)") },
                    singleLine = true,
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { showToken = !showToken },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (showToken) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showToken) "Hide token" else "Show token",
                                tint = palette.muted
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("build_server_token_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onTest(urlField.text, tokenField.text) },
                        enabled = !testing && urlField.text.trim().isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.line),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("build_server_test_button")
                    ) {
                        if (testing) {
                            CircularProgressIndicator(
                                color = palette.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(stringResource(R.string.build_studio_test_connection), maxLines = 1)
                    }
                    Button(
                        onClick = { onSave(urlField.text, tokenField.text) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.accentForeground
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("build_server_save_button")
                    ) {
                        Text(stringResource(R.string.build_studio_save_server), maxLines = 1)
                    }
                }

                if (health != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent.copy(alpha = 0.12f))
                            .padding(10.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = "Connected", tint = palette.accent, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Connected · JDK ${health.jdk} · ${health.sdk}" +
                                (if (health.busy) " · Build running" else " · Ready") +
                                (if (!health.authConfigured) " (set BUILD_RUNNER_TOKEN!)" else ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.foreground
                        )
                    }
                } else if (!healthError.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.danger.copy(alpha = 0.12f))
                            .padding(10.dp)
                    ) {
                        Icon(Icons.Filled.ErrorOutline, contentDescription = "Error", tint = palette.danger, modifier = Modifier.size(18.dp))
                        Text(healthError, style = MaterialTheme.typography.bodySmall, color = palette.danger)
                    }
                }
            }
        }

        item(key = "docker_instructions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.card)
                    .border(1.dp, palette.line, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Self-host with Docker",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = palette.foreground,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { clipboard.setText(AnnotatedString(dockerCmd)) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("build_server_copy_docker_cmd")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy Docker command", tint = palette.accent, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    text = "Launch the standalone runner included in backend/build-runner on any PC, VPS, Railway, Fly.io, or Cloud Run:",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted
                )
                Text(
                    text = dockerCmd,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = palette.foreground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.background)
                        .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                )
            }
        }
    }
}
