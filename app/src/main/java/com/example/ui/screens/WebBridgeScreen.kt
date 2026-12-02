package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.preferences.SovereignSettings
import com.example.engine.web.WebServerState
import com.example.ui.components.SovereignCard
import com.example.ui.components.StatusBeaconPill
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SovereignEmerald

@Composable
fun WebBridgeScreen(
    webState: WebServerState,
    settings: SovereignSettings,
    onToggleServer: (port: Int, bindLan: Boolean) -> Unit,
    onRebindServer: (port: Int, bindLan: Boolean) -> Unit,
    onRotateToken: () -> Unit,
    onActivateKillSwitch: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var portText by remember(settings.webServerPort) { mutableStateOf(settings.webServerPort.toString()) }
    var bindLan by remember(settings.webServerBindLan) { mutableStateOf(settings.webServerBindLan) }
    var revealToken by remember { mutableStateOf(false) }

    val parsedPort = portText.toIntOrNull()?.coerceIn(1024, 65535) ?: 8443

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Banner with Embedded Server Controls
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .border(
                            1.dp,
                            if (webState.isRunning) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline,
                            MaterialTheme.shapes.large
                        )
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_sovereign_hero_1795701019411),
                        contentDescription = stringResource(R.string.cd_hero_banner),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    val canvasBg = MaterialTheme.colorScheme.background
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        canvasBg.copy(alpha = 0.94f),
                                        canvasBg.copy(alpha = 0.72f),
                                        canvasBg.copy(alpha = 0.55f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBeaconPill(
                                label = if (webState.isRunning) "WEB APP LIVE" else "WEB APP OFFLINE",
                                accentColor = if (webState.isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = "REQ ${webState.totalRequests} · BLOCKED ${webState.blockedRequests}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = "Enterprise Web App & Browser IDE",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Full Operator Chat, browser file upload, live v0 preview, VS Code editor, and GitHub push served locally from your Samsung phone with your custom theme synced.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { onToggleServer(parsedPort, bindLan) },
                                colors = if (webState.isRunning) {
                                    ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    ButtonDefaults.buttonColors()
                                },
                                modifier = Modifier.testTag("toggle_web_server_button")
                            ) {
                                Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text(if (webState.isRunning) "Stop Server" else "Launch Web IDE")
                            }

                            OutlinedButton(
                                onClick = onActivateKillSwitch,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonLock),
                                modifier = Modifier.testTag("kill_switch_button")
                            ) {
                                Icon(Icons.Default.GppBad, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Kill Switch")
                            }
                        }

                        webState.lastError?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = CrimsonLock)
                        }
                    }
                }
            }

            // Access URLs Card
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Router, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                        Text("Web URL Access Endpoints", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))

                    EndpointRow(
                        label = "SAMSUNG PHONE WEB URL (AUTO-UNLOCKED)",
                        url = webState.loopbackUrl,
                        enabled = webState.isRunning,
                        onCopy = {
                            clipboard.setText(AnnotatedString(webState.instantAccessUrl))
                            onNotify("Copied instant auto-login Web URL for Chrome / Samsung Internet")
                        },
                        onOpen = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webState.instantAccessUrl)))
                            }.onFailure {
                                onNotify("Open ${webState.loopbackUrl} in your browser")
                            }
                        }
                    )

                    if (bindLan) {
                        Spacer(Modifier.height(8.dp))
                        val lanDisplay = webState.lanUrl ?: "Connect Wi-Fi & start server to bind LAN IP"
                        EndpointRow(
                            label = "LOCAL WI-FI LAN (TABLET / OTHER DEVICE)",
                            url = lanDisplay,
                            enabled = webState.isRunning && webState.lanUrl != null,
                            onCopy = {
                                (webState.instantLanUrl ?: webState.lanUrl)?.let {
                                    clipboard.setText(AnnotatedString(it))
                                    onNotify("Copied instant LAN Web URL")
                                }
                            },
                            onOpen = {
                                (webState.instantLanUrl ?: webState.lanUrl)?.let { url ->
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // Zero-Trust Session Token Vault
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text("256-Bit Ephemeral Session Token", style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton(
                            onClick = onRotateToken,
                            modifier = Modifier.testTag("rotate_token_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.action_rotate_token), tint = MaterialTheme.colorScheme.primary)
                        }
                    }

                    Text(
                        "Required on every Web App API request via constant-time Bearer authentication. Never stored in browser localStorage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (revealToken) webState.sessionToken else "${webState.sessionToken.take(10)}••••••••••••••••••••••••••••",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { revealToken = !revealToken }) {
                            Icon(
                                if (revealToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle token visibility",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(webState.sessionToken))
                                onNotify("Copied 256-bit Web App token")
                            },
                            modifier = Modifier.testTag("copy_token_button")
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy_token),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            // Network Bind & Port Configuration
            item {
                SovereignCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Bind Policy & Port", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Expose on Local Wi-Fi LAN (0.0.0.0)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Off = strict 127.0.0.1 loopback only. On = reachable from trusted LAN browsers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = bindLan,
                            onCheckedChange = { enabled ->
                                bindLan = enabled
                                onRebindServer(parsedPort, enabled)
                            },
                            modifier = Modifier.testTag("bind_lan_switch")
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                            label = { Text("Port (1024-65535)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        listOf(8443, 8080, 9000).forEach { preset ->
                            FilterChip(
                                selected = parsedPort == preset,
                                onClick = {
                                    portText = preset.toString()
                                    onRebindServer(preset, bindLan)
                                },
                                label = { Text(preset.toString(), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            // Live Request Feed
            item {
                Text(
                    "LIVE WEB IDE ACCESS TELEMETRY (${webState.recentRequests.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (webState.recentRequests.isEmpty()) {
                item {
                    SovereignCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No incoming browser requests yet. Start the server and open ${webState.loopbackUrl} to begin remote zero-trust editing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(webState.recentRequests) { req ->
                    val statusTint = when {
                        req.statusCode in 200..299 -> SovereignEmerald
                        req.statusCode == 401 || req.statusCode == 403 -> CrimsonLock
                        else -> AmberSignal
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${req.method} ${req.path}  ·  ${req.remoteIp}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = req.statusCode.toString(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusTint
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EndpointRow(
    label: String,
    url: String,
    enabled: Boolean,
    onCopy: () -> Unit,
    onOpen: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
            .padding(10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = url,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 13.sp,
                color = if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onCopy, enabled = enabled) {
                Icon(
                    Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_url),
                    tint = if (enabled) MaterialTheme.colorScheme.onSurface else Color.Gray
                )
            }
            IconButton(onClick = onOpen, enabled = enabled) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open in browser",
                    tint = if (enabled) MaterialTheme.colorScheme.primary else Color.Gray
                )
            }
        }
    }
}
