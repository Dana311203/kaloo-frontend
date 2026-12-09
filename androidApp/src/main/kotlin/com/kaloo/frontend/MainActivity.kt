package com.kaloo.frontend // Usa tu paquete real
 https://kaloo-frontend-production-c8c52c2f.up.railway.app
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.util.concurrent.Executor

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            // App() recibe onBiometricAction(action, username, role, onSuccess, onError):
            // al autenticarse la huella, devolvemos el usuario/rol que ya traía la acción.
            App(onBiometricAction = { _, username, role, onSuccess, onError ->
                mostrarLectorBiometrico(
                    onSuccess = { onSuccess(username, role) },
                    onError = { mensaje -> onError(mensaje) }
                )
            })
        }
    }

    // Agregamos los parámetros onSuccess y onError
    private fun mostrarLectorBiometrico(onSuccess: () -> Unit, onError: (String) -> Unit) {
        val executor: Executor = ContextCompat.getMainExecutor(this)

        val biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    Toast.makeText(applicationContext, "Error: $errString", Toast.LENGTH_SHORT).show()
                    onError("Error de autenticación: $errString")
                }

                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    Toast.makeText(applicationContext, "¡Huella aceptada!", Toast.LENGTH_SHORT).show()

                    // ¡AQUÍ ESTÁ LA MAGIA! Le avisamos a Compose que cambie de pantalla
                    onSuccess()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    Toast.makeText(applicationContext, "Huella no reconocida", Toast.LENGTH_SHORT).show()
                }
            })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Iniciar sesión en Kaloo")
            .setSubtitle("Toca el sensor de huella")
            .setNegativeButtonText("Cancelar")
            .build()

        biometricPrompt.authenticate(promptInfo)
    }
}
