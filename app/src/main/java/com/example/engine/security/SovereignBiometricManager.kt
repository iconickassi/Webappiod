package com.example.engine.security

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricCapabilityState(val label: String, val canAuthenticate: Boolean) {
    BIOMETRIC_STRONG_READY("Hardware Biometrics Ready", true),
    DEVICE_CREDENTIAL_READY("Device PIN / Pattern Ready", true),
    NOT_ENROLLED("No Biometrics / Screen Lock Enrolled", false),
    UNAVAILABLE("Biometric Hardware Unavailable", false)
}

data class BiometricAvailabilityReport(
    val state: BiometricCapabilityState,
    val detail: String,
    val supportsStrongBiometrics: Boolean,
    val supportsDeviceCredential: Boolean
)

/**
 * Zero-Trust biometric authentication layer powered by Android's BiometricPrompt API.
 * Secures both app entry and sensitive settings (Air-Gap disable, Git credentials, ledger wipes,
 * vault policy changes, and factory resets) with hardware-backed Samsung biometrics + device PIN fallback.
 */
object SovereignBiometricManager {

    private fun allowedAuthenticators(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }

    fun checkAvailability(context: Context): BiometricAvailabilityReport {
        val manager = BiometricManager.from(context)
        val strongCode = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        val combinedCode = manager.canAuthenticate(allowedAuthenticators())

        return when {
            strongCode == BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailabilityReport(
                state = BiometricCapabilityState.BIOMETRIC_STRONG_READY,
                detail = "Samsung fingerprint / strong biometric sensor + device credential fallback ready.",
                supportsStrongBiometrics = true,
                supportsDeviceCredential = true
            )
            combinedCode == BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailabilityReport(
                state = BiometricCapabilityState.DEVICE_CREDENTIAL_READY,
                detail = "Device PIN, pattern, or biometric credential lock is active and ready.",
                supportsStrongBiometrics = false,
                supportsDeviceCredential = true
            )
            combinedCode == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailabilityReport(
                state = BiometricCapabilityState.NOT_ENROLLED,
                detail = "Enroll a fingerprint, face unlock, or screen lock PIN in Samsung Settings to enable biometric gates.",
                supportsStrongBiometrics = false,
                supportsDeviceCredential = false
            )
            else -> BiometricAvailabilityReport(
                state = BiometricCapabilityState.UNAVAILABLE,
                detail = "Biometric authentication is unavailable on this device configuration.",
                supportsStrongBiometrics = false,
                supportsDeviceCredential = false
            )
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        description: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancelled: () -> Unit = {}
    ) {
        val report = checkAvailability(activity)
        if (!report.state.canAuthenticate) {
            onError(report.detail)
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                val cancelledCodes = setOf(
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_CANCELED
                )
                if (errorCode in cancelledCodes) {
                    onCancelled()
                } else {
                    onError(errString.toString().ifBlank { "Biometric authentication failed ($errorCode)" })
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                // BiometricPrompt keeps the sheet open for retries; no terminal callback needed.
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setDescription(description)
            .setConfirmationRequired(false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            promptInfoBuilder.setAllowedAuthenticators(allowedAuthenticators())
        } else {
            @Suppress("DEPRECATION")
            promptInfoBuilder.setDeviceCredentialAllowed(true)
        }

        runCatching {
            prompt.authenticate(promptInfoBuilder.build())
        }.onFailure { err ->
            onError(err.message ?: "Unable to present Android BiometricPrompt")
        }
    }
}
