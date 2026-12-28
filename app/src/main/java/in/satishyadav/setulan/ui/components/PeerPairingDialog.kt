package `in`.satishyadav.setulan.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.satishyadav.setulan.data.model.PairingDialogState
import `in`.satishyadav.setulan.ui.theme.SetuLanThemeExtras

@Composable
fun PeerPairingDialog(
    state: PairingDialogState,
    onDismiss: () -> Unit,
    onSubmitPin: (String) -> Unit
) {
    var pinInput by remember(state.targetDevice.id) { mutableStateOf("") }
    val extras = SetuLanThemeExtras.colors
    val isLocked = state.lockoutRemainingSeconds > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = if (isLocked) extras.danger else MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Pair with ${state.targetDevice.name}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the 4-digit Session PIN displayed on ${state.targetDevice.name} (${state.targetDevice.host}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )

                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { next ->
                        pinInput = next.filter { it.isDigit() }.take(4)
                    },
                    label = { Text("4-Digit PIN") },
                    singleLine = true,
                    enabled = !state.isSubmitting && !isLocked,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 6.sp
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!state.errorMessage.isNullOrBlank()) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.danger
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitPin(pinInput) },
                enabled = pinInput.length == 4 && !state.isSubmitting && !isLocked
            ) {
                if (state.isSubmitting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text("Pairing…")
                    }
                } else if (isLocked) {
                    Text("Locked (${state.lockoutRemainingSeconds}s)")
                } else {
                    Text("Pair")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
