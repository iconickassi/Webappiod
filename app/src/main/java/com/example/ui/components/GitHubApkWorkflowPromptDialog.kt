package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BuildCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.PendingApkWorkflowPrompt
import com.example.ui.theme.JetBrainsMonoFontFamily

/**
 * Automatic opt-in prompt dialog asking the user whether to add a GitHub Actions workflow
 * (.github/workflows/build-android-apk.yml) so GitHub builds a downloadable phone APK on every push.
 * Allows opting out cleanly for projects that don't need Android APK builds.
 */
@Composable
fun GitHubApkWorkflowPromptDialog(
    prompt: PendingApkWorkflowPrompt,
    onAddWorkflow: () -> Unit,
    onDeclineForProject: () -> Unit,
    onSkipThisTime: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onSkipThisTime,
        icon = {
            Icon(
                imageVector = Icons.Default.BuildCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = "Auto-Build Phone APK on GitHub Push?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Would you like to add a GitHub Actions workflow to '${prompt.projectName}' so GitHub automatically builds a ready-to-install APK for your Samsung phone every time you push?",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "File: .github/workflows/build-android-apk.yml",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Choose 'No, Not Needed' if this repository is not an Android app or does not need automated APK builds.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onAddWorkflow,
                        modifier = Modifier.fillMaxWidth().testTag("apk_workflow_accept_button")
                    ) {
                        Text(
                            if (prompt.isPushFlow) "Yes, Add APK Workflow & Push"
                            else "Yes, Add APK Auto-Build Workflow"
                        )
                    }
                    OutlinedButton(
                        onClick = onDeclineForProject,
                        modifier = Modifier.fillMaxWidth().testTag("apk_workflow_decline_button")
                    ) {
                        Text(
                            if (prompt.isPushFlow) "No, Not Needed — Push Without It"
                            else "No, Not Needed for This Project"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onSkipThisTime,
                            modifier = Modifier.testTag("apk_workflow_later_button")
                        ) {
                            Spacer(Modifier.width(4.dp))
                            Text(if (prompt.isPushFlow) "Skip This Push" else "Ask Me Later")
                        }
                    }
                }
            }
        },
        confirmButton = {}
    )
}
