package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.SovereignCard
import com.example.ui.components.StatusBeaconPill
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald
import kotlinx.coroutines.delay

@Composable
fun VaultLockScreen(
    operatorName: String,
    authError: String?,
    lockoutUntilMs: Long,
    hasPassphraseConfigured: Boolean,
    canUseBiometricPrompt: Boolean,
    biometricStatusLabel: String,
    autoTriggerBiometric: Boolean,
    onUnlockWithPassphrase: (String) -> Unit,
    onRequestBiometricUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var didAutoPrompt by remember { mutableStateOf(false) }

    LaunchedEffect(canUseBiometricPrompt, autoTriggerBiometric) {
        if (canUseBiometricPrompt && autoTriggerBiometric && !didAutoPrompt) {
            didAutoPrompt = true
            onRequestBiometricUnlock()
        }
    }

    LaunchedEffect(lockoutUntilMs) {
        while (System.currentTimeMillis() < lockoutUntilMs) {
            nowMs = System.currentTimeMillis()
            delay(500)
        }
        nowMs = System.currentTimeMillis()
    }

    val remainingLockSec = ((lockoutUntilMs - nowMs) / 1000L).coerceAtLeast(0L)
    val isLockedOut = remainingLockSec > 0L

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        SovereignCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp),
            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (canUseBiometricPrompt) Icons.Default.Fingerprint else Icons.Default.Shield,
                            contentDescription = "Sovereign Vault Sealed",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Text(
                    text = "Aegis Zero-Trust Vault",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "Operator: $operatorName",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontFamily = JetBrainsMonoFontFamily
                )

                StatusBeaconPill(
                    label = if (canUseBiometricPrompt) "BIOMETRICPROMPT · $biometricStatusLabel" else "ZERO-TRUST · LOCAL PBKDF2-SHA256",
                    accentColor = SovereignEmerald
                )

                Text(
                    text = "Workspaces, autonomous agents, encrypted Git tokens, and your SHA-256 audit ledger require hardware-verified Samsung authentication.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(4.dp))

                if (canUseBiometricPrompt) {
                    Button(
                        onClick = onRequestBiometricUnlock,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("vault_biometric_prompt_button")
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Unlock with Samsung Biometrics / PIN")
                    }
                }

                if (hasPassphraseConfigured) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Vault Passphrase") },
                        singleLine = true,
                        enabled = !isLockedOut,
                        visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                Icon(
                                    imageVector = if (showPassphrase) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPassphrase) "Hide passphrase" else "Show passphrase"
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (passphrase.isNotBlank() && !isLockedOut) {
                                    onUnlockWithPassphrase(passphrase)
                                    passphrase = ""
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_passphrase_input")
                    )

                    if (canUseBiometricPrompt) {
                        OutlinedButton(
                            onClick = {
                                if (passphrase.isNotBlank()) {
                                    onUnlockWithPassphrase(passphrase)
                                    passphrase = ""
                                }
                            },
                            enabled = passphrase.isNotBlank() && !isLockedOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("vault_unlock_button")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("Unlock with Vault Passphrase")
                        }
                    } else {
                        Button(
                            onClick = {
                                if (passphrase.isNotBlank()) {
                                    onUnlockWithPassphrase(passphrase)
                                    passphrase = ""
                                }
                            },
                            enabled = passphrase.isNotBlank() && !isLockedOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("vault_unlock_button")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("Unlock Sovereign Vault")
                        }
                    }
                }

                if (authError != null || isLockedOut) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = CrimsonLock.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, CrimsonLock.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isLockedOut) "Cooldown active: retry in ${remainingLockSec}s" else authError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonLock,
                            modifier = Modifier.padding(10.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "0 Cloud Auth · Android BiometricPrompt + Hardware Keystore",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }
        }
    }
}
