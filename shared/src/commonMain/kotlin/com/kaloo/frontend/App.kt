package com.kaloo.frontend

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed class Screen {
    object Login : Screen()
    object Register : Screen()
    object Recover : Screen()
    data class Admin(val username: String) : Screen()
    data class Coach(val username: String) : Screen()
    data class Client(val username: String) : Screen()
}

private fun buildLocalUsernameSuggestion(fullName: String): String {
    val map = mapOf(
        'á' to 'a', 'é' to 'e', 'í' to 'i', 'ó' to 'o', 'ú' to 'u',
        'ü' to 'u', 'ñ' to 'n'
    )
    return fullName.trim()
        .lowercase()
        .map { map[it] ?: it }
        .joinToString("")
        .replace("\\s+".toRegex(), ".")
        .filter { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '_' }
        .trim('.')
}

@Composable
fun App(onBiometricRequest: (onSuccess: () -> Unit) -> Unit = {}) {
    KalooTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            var currentScreen by remember { mutableStateOf<Screen>(Screen.Login) }

            when (val screen = currentScreen) {
                is Screen.Login -> LoginView(
                    onBiometricClick = {
                        onBiometricRequest {
                            currentScreen = Screen.Client("admin")
                        }
                    },
                    onGoToRegister = { currentScreen = Screen.Register },
                    onGoToRecover = { currentScreen = Screen.Recover },
                    onLoginSuccess = { username, role, loginAsCoach ->
                        currentScreen = when {
                            loginAsCoach -> Screen.Coach(username)
                            role?.uppercase() in listOf("ADMINISTRADOR", "ADMIN") -> Screen.Admin(username)
                            role?.uppercase() in listOf("ENTRENADOR", "COACH") -> Screen.Coach(username)
                            else -> Screen.Client(username)
                        }
                    }
                )
                is Screen.Register -> RegisterView(
                    onBackToLogin = { currentScreen = Screen.Login },
                    onRegisterSuccess = { username, role ->
                        currentScreen = if (role == "ENTRENADOR") Screen.Coach(username) else Screen.Client(username)
                    }
                )
                is Screen.Recover -> RecoverAccountView(
                    onBackToLogin = { currentScreen = Screen.Login }
                )
                is Screen.Admin -> KalooAdminDashboard(screen.username) { currentScreen = Screen.Login }
                is Screen.Coach -> CoachScreen(screen.username) { currentScreen = Screen.Login }
                is Screen.Client -> KalooMemberDashboard(screen.username) { currentScreen = Screen.Login }
            }
        }
    }
}

@Composable
fun LoginView(
    onBiometricClick: () -> Unit,
    onGoToRegister: () -> Unit,
    onGoToRecover: () -> Unit,
    onLoginSuccess: (String, String?, Boolean) -> Unit
) {
    val api = remember { AuthApi() }
    val scope = rememberCoroutineScope()

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var loginAsCoach by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "KALOO",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = KalooEmerald,
                    letterSpacing = 3.sp
                )
                Text(
                    text = "Entrenamiento inteligente y nutrición",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KalooTextSecondary
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Selector rápido: Cliente o Entrenador
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val modes = listOf("Cliente / Admin" to false, "Ingresar como Entrenador" to true)
                    modes.forEach { (label, isCoachMode) ->
                        val selected = loginAsCoach == isCoachMode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) KalooEmerald.copy(alpha = 0.18f)
                                    else KalooSurfaceVariant
                                )
                                .border(
                                    1.dp,
                                    if (selected) KalooEmerald else KalooBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { loginAsCoach = isCoachMode }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) KalooEmerald else KalooTextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Usuario") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Contraseña") },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Text(
                            text = if (passwordVisible) "Ocultar" else "Mostrar",
                            color = KalooEmerald,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clickable { passwordVisible = !passwordVisible }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    TextButton(onClick = onGoToRecover) {
                        Text(
                            text = "¿Olvidaste tu usuario o contraseña?",
                            color = KalooTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (errorMessage.isNotEmpty()) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Button(
                    onClick = {
                        scope.launch {
                            isLoading = true
                            errorMessage = ""
                            val response = api.login(LoginRequest(username, password))
                            isLoading = false

                            if (response.success && response.username != null) {
                                onLoginSuccess(response.username, response.role, loginAsCoach)
                            } else {
                                errorMessage = response.message ?: "Credenciales inválidas"
                            }
                        }
                    },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        text = when {
                            isLoading -> "Verificando..."
                            loginAsCoach -> "Entrar como Entrenador"
                            else -> "Iniciar Sesión"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onBiometricClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Entrar con Huella Digital", color = KalooTextPrimary)
                }

                Spacer(modifier = Modifier.height(16.dp))

                TextButton(onClick = onGoToRegister) {
                    Text("¿Nuevo en Kaloo? Crear cuenta", color = KalooEmerald, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun KalooAdminDashboard(adminUsername: String, onLogout: () -> Unit) {
    val api = remember { KalooFeatureApi() }
    val scope = rememberCoroutineScope()

    var users by remember { mutableStateOf<List<KalooAdminUser>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var actionMessage by remember { mutableStateOf("") }

    fun reloadUsers() {
        scope.launch {
            isLoading = true
            users = api.getAllUsers()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        reloadUsers()
    }

    val totalUsers = users.size
    val totalCoaches = users.count { it.role.uppercase() in listOf("ENTRENADOR", "COACH") }
    val totalClients = users.count { it.role.uppercase() !in listOf("ADMIN", "ADMINISTRADOR", "ENTRENADOR", "COACH") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Encabezado
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Panel de Administrador",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = KalooTextPrimary
                    )
                    Text(
                        text = "Bienvenido, @$adminUsername · Base de datos en vivo",
                        style = MaterialTheme.typography.bodySmall,
                        color = KalooEmerald
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { reloadUsers() },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Actualizar", color = KalooTextPrimary)
                    }
                    Button(
                        onClick = onLogout,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Salir", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Tarjetas de resumen reales
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = KalooSurface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Total Usuarios", fontSize = 12.sp, color = KalooTextSecondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("$totalUsers", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = KalooTextPrimary)
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = KalooSurface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Clientes", fontSize = 12.sp, color = KalooTextSecondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("$totalClients", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = KalooEmerald)
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = KalooSurface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Entrenadores", fontSize = 12.sp, color = KalooTextSecondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("$totalCoaches", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = KalooOrange)
                    }
                }
            }

            if (actionMessage.isNotEmpty()) {
                Text(
                    text = actionMessage,
                    color = KalooEmerald,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = "Usuarios Registrados (${users.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = KalooTextPrimary
            )

            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = KalooEmerald)
                    Text("Cargando usuarios de Neon...", color = KalooTextSecondary)
                }
            } else if (users.isEmpty()) {
                Text("No hay usuarios registrados todavía.", color = KalooTextSecondary)
            } else {
                users.forEach { user ->
                    val isMainAdmin = user.username.equals("admin", ignoreCase = true)
                    val isTrainer = user.role.uppercase() in listOf("ENTRENADOR", "COACH")

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = KalooSurface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.nombre,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = KalooTextPrimary
                                )
                                Text(
                                    text = "@${user.username} · ${user.role.uppercase()} · Objetivo: ${user.objetivo}",
                                    fontSize = 12.sp,
                                    color = if (isTrainer) KalooOrange else KalooTextSecondary
                                )
                                Text(
                                    text = "Peso: ${user.peso} kg · Altura: ${user.altura} m",
                                    fontSize = 12.sp,
                                    color = KalooTextSecondary
                                )
                            }

                            if (!isMainAdmin) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val nextRole = if (isTrainer) "CLIENTE" else "ENTRENADOR"
                                            scope.launch {
                                                val ok = api.updateUserRole(user.username, nextRole)
                                                if (ok) {
                                                    actionMessage = "@${user.username} ahora es $nextRole"
                                                    reloadUsers()
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = if (isTrainer) "Hacer Cliente" else "Hacer Entrenador",
                                            color = KalooEmerald,
                                            fontSize = 12.sp
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val ok = api.deleteUser(user.username)
                                                if (ok) {
                                                    actionMessage = "Usuario @${user.username} eliminado"
                                                    reloadUsers()
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Eliminar", color = Color.White, fontSize = 12.sp)
                                    }
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = KalooEmerald.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "Principal",
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        color = KalooEmerald,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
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
fun RecoverAccountView(onBackToLogin: () -> Unit) {
    val api = remember { KalooFeatureApi() }
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf(0) }

    var resetUser by remember { mutableStateOf("") }
    var resetNombre by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var newPassVisible by remember { mutableStateOf(false) }

    var recoverNombre by remember { mutableStateOf("") }
    var foundUsernames by remember { mutableStateOf<List<String>>(emptyList()) }

    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var isSuccess by remember { mutableStateOf(false) }

    val modes = listOf("Restablecer contraseña", "Olvidé mi usuario")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.widthIn(max = 450.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Recuperar Acceso",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = KalooEmerald
                )
                Text(
                    text = "Restablece tu contraseña o consulta tu usuario",
                    style = MaterialTheme.typography.bodySmall,
                    color = KalooTextSecondary
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    modes.forEachIndexed { index, title ->
                        val selected = mode == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) KalooEmerald.copy(alpha = 0.18f)
                                    else KalooSurfaceVariant
                                )
                                .border(
                                    1.dp,
                                    if (selected) KalooEmerald else KalooBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    mode = index
                                    statusMessage = ""
                                    isSuccess = false
                                    foundUsernames = emptyList()
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = if (selected) KalooEmerald else KalooTextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                if (mode == 0) {
                    OutlinedTextField(
                        value = resetUser,
                        onValueChange = {
                            resetUser = it
                            statusMessage = ""
                        },
                        label = { Text("Usuario") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = resetNombre,
                        onValueChange = {
                            resetNombre = it
                            statusMessage = ""
                        },
                        label = { Text("Nombre completo registrado") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = {
                            newPassword = it
                            statusMessage = ""
                        },
                        label = { Text("Nueva contraseña") },
                        visualTransformation = if (newPassVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Text(
                                text = if (newPassVisible) "Ocultar" else "Mostrar",
                                color = KalooEmerald,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .clickable { newPassVisible = !newPassVisible }
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    if (statusMessage.isNotEmpty()) {
                        Text(
                            text = statusMessage,
                            color = if (isSuccess) KalooEmerald else MaterialTheme.colorScheme.error,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                isLoading = true
                                statusMessage = ""
                                val res = api.resetPassword(resetUser, resetNombre, newPassword)
                                isLoading = false
                                isSuccess = res.success
                                statusMessage = res.message ?: ""
                            }
                        },
                        enabled = !isLoading && resetUser.isNotBlank() && resetNombre.isNotBlank() && newPassword.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(
                            if (isLoading) "Actualizando..." else "Actualizar contraseña",
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = recoverNombre,
                        onValueChange = {
                            recoverNombre = it
                            statusMessage = ""
                            foundUsernames = emptyList()
                        },
                        label = { Text("Nombre completo registrado") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    if (statusMessage.isNotEmpty()) {
                        Text(
                            text = statusMessage,
                            color = if (isSuccess) KalooEmerald else MaterialTheme.colorScheme.error,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    if (foundUsernames.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(KalooSurfaceVariant)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Usuario(s) asociado(s):",
                                fontSize = 12.sp,
                                color = KalooTextSecondary
                            )
                            foundUsernames.forEach { userFound ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "@$userFound",
                                        color = KalooEmerald,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        text = "Restablecer clave",
                                        color = KalooOrange,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable {
                                            resetUser = userFound
                                            resetNombre = recoverNombre
                                            mode = 0
                                            statusMessage = ""
                                        }
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                isLoading = true
                                statusMessage = ""
                                val res = api.recoverUsername(recoverNombre)
                                isLoading = false
                                isSuccess = res.success
                                statusMessage = res.message
                                foundUsernames = res.usernames
                            }
                        },
                        enabled = !isLoading && recoverNombre.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(
                            if (isLoading) "Buscando..." else "Buscar mi usuario",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                TextButton(onClick = onBackToLogin) {
                    Text("Volver a Iniciar Sesión", color = KalooTextSecondary)
                }
            }
        }
    }
}

@Composable
fun RegisterView(
    onBackToLogin: () -> Unit,
    onRegisterSuccess: (String, String) -> Unit
) {
    val featureApi = remember { KalooFeatureApi() }
    val scope = rememberCoroutineScope()

    var nombre by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var userEditedUsername by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var roleSelected by remember { mutableStateOf("CLIENTE") }
    var objetivo by remember { mutableStateOf("Ganar músculo") }
    var pesoText by remember { mutableStateOf("70.0") }
    var alturaText by remember { mutableStateOf("1.70") }

    var isUsernameAvailable by remember { mutableStateOf<Boolean?>(null) }
    var usernameStatusText by remember { mutableStateOf("") }
    var suggestedUsername by remember { mutableStateOf("") }
    var isCheckingUser by remember { mutableStateOf(false) }

    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    val objetivos = listOf("Ganar músculo", "Bajar grasa", "Resistencia", "Mantenimiento")

    LaunchedEffect(username, nombre) {
        if (username.isBlank() && nombre.isBlank()) {
            isUsernameAvailable = null
            usernameStatusText = ""
            suggestedUsername = ""
            return@LaunchedEffect
        }
        isCheckingUser = true
        delay(350)
        val res = featureApi.checkUsername(username, nombre)
        isCheckingUser = false
        if (res != null) {
            isUsernameAvailable = res.available
            usernameStatusText = res.message
            suggestedUsername = res.suggestion
            if (!userEditedUsername && !res.available && res.suggestion.isNotBlank()) {
                username = res.suggestion
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Crear Perfil Kaloo",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = KalooEmerald
                )
                Text(
                    text = "Personaliza tus rutinas y dietas con IA",
                    style = MaterialTheme.typography.bodySmall,
                    color = KalooTextSecondary
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Selector de tipo de cuenta: Cliente o Entrenador
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("CLIENTE" to "Soy Cliente", "ENTRENADOR" to "Soy Entrenador").forEach { (roleCode, label) ->
                        val selected = roleSelected == roleCode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) KalooEmerald.copy(alpha = 0.18f)
                                    else KalooSurfaceVariant
                                )
                                .border(
                                    1.dp,
                                    if (selected) KalooEmerald else KalooBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { roleSelected = roleCode }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) KalooEmerald else KalooTextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nuevoNombre ->
                        nombre = nuevoNombre
                        if (!userEditedUsername) {
                            username = buildLocalUsernameSuggestion(nuevoNombre)
                        }
                    },
                    label = { Text("Nombre completo") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = username,
                    onValueChange = { nuevoUsuario ->
                        userEditedUsername = true
                        username = nuevoUsuario.filter { !it.isWhitespace() }
                    },
                    label = { Text("Usuario (único)") },
                    isError = isUsernameAvailable == false && username.isNotBlank(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (username.isNotBlank() || suggestedUsername.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                isCheckingUser -> "Verificando disponibilidad..."
                                usernameStatusText.isNotBlank() -> usernameStatusText
                                else -> ""
                            },
                            fontSize = 12.sp,
                            color = when {
                                isCheckingUser -> KalooTextSecondary
                                isUsernameAvailable == true -> KalooEmerald
                                isUsernameAvailable == false -> MaterialTheme.colorScheme.error
                                else -> KalooTextSecondary
                            }
                        )

                        if (suggestedUsername.isNotBlank() && suggestedUsername != username) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        username = suggestedUsername
                                        userEditedUsername = false
                                    },
                                color = KalooEmerald.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "Usar: $suggestedUsername",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    color = KalooEmerald,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Contraseña") },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Text(
                            text = if (passwordVisible) "Ocultar" else "Mostrar",
                            color = KalooEmerald,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .clickable { passwordVisible = !passwordVisible }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Objetivo principal",
                    style = MaterialTheme.typography.labelLarge,
                    color = KalooTextSecondary,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    objetivos.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { item ->
                                val selected = objetivo == item
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { objetivo = item }
                                        .border(
                                            1.dp,
                                            if (selected) KalooEmerald else KalooBorder,
                                            RoundedCornerShape(10.dp)
                                        ),
                                    color = if (selected) KalooEmerald.copy(alpha = 0.18f) else KalooSurfaceVariant
                                ) {
                                    Text(
                                        text = item,
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                        color = if (selected) KalooEmerald else KalooTextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = pesoText,
                        onValueChange = { pesoText = it },
                        label = { Text("Peso (kg)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = alturaText,
                        onValueChange = { alturaText = it },
                        label = { Text("Altura (m)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (errorMessage.isNotEmpty()) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                }

                val canSubmit = !isLoading &&
                        !isCheckingUser &&
                        username.isNotBlank() &&
                        password.isNotBlank() &&
                        isUsernameAvailable != false

                Button(
                    onClick = {
                        scope.launch {
                            isLoading = true
                            errorMessage = ""
                            val res = featureApi.register(
                                KalooRegisterRequest(
                                    username = username,
                                    password = password,
                                    nombre = nombre,
                                    role = roleSelected,
                                    objetivo = objetivo,
                                    peso = pesoText.toDoubleOrNull() ?: 70.0,
                                    altura = alturaText.toDoubleOrNull() ?: 1.70
                                )
                            )
                            isLoading = false
                            if (res.success) {
                                onRegisterSuccess(username.trim(), res.role ?: roleSelected)
                            } else {
                                errorMessage = res.message ?: "No se pudo completar el registro"
                            }
                        }
                    },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        if (isLoading) "Creando cuenta..." else "Registrarme y Entrar",
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(onClick = onBackToLogin) {
                    Text("Ya tengo cuenta · Iniciar Sesión", color = KalooTextSecondary)
                }
            }
        }
    }
}

@Composable
fun KalooMemberDashboard(username: String, onLogout: () -> Unit) {
    val api = remember { KalooFeatureApi() }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) }
    var profile by remember { mutableStateOf<KalooUserProfile?>(null) }
    var streak by remember { mutableStateOf<KalooStreakResponse?>(null) }
    var checkInLoading by remember { mutableStateOf(false) }

    var editNombre by remember { mutableStateOf("") }
    var editObjetivo by remember { mutableStateOf("Mantenimiento") }
    var editPesoText by remember { mutableStateOf("70.0") }
    var editAlturaText by remember { mutableStateOf("1.70") }
    var isSavingProfile by remember { mutableStateOf(false) }
    var profileStatusMsg by remember { mutableStateOf("") }

    var aiResponse by remember { mutableStateOf("Selecciona 'Rutina de Hoy' o 'Plan de Dieta' para recibir recomendaciones basadas en tu perfil.") }
    var aiLoading by remember { mutableStateOf(false) }
    var customQuestion by remember { mutableStateOf("") }

    val tabs = listOf("Inicio", "Coach IA", "Perfil")
    val objetivos = listOf("Ganar músculo", "Bajar grasa", "Resistencia", "Mantenimiento")

    LaunchedEffect(username) {
        val loaded = api.getProfile(username)
        profile = loaded
        if (loaded != null) {
            editNombre = loaded.nombre
            editObjetivo = loaded.objetivo
            editPesoText = loaded.peso.toString()
            editAlturaText = loaded.altura.toString()
        } else {
            editNombre = username
        }
        streak = api.getStreak(username)
    }

    Scaffold(
        containerColor = KalooBgDark,
        bottomBar = {
            Surface(
                color = KalooSurface,
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    tabs.forEachIndexed { index, title ->
                        val isSelected = selectedTab == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) KalooEmerald.copy(alpha = 0.18f)
                                    else Color.Transparent
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) KalooEmerald else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    selectedTab = index
                                    profileStatusMsg = ""
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = if (isSelected) KalooEmerald else KalooTextSecondary,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Hola, ${profile?.nombre ?: username}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = KalooTextPrimary
                        )
                        Text(
                            text = "Objetivo: ${profile?.objetivo ?: "Mantenimiento"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = KalooEmerald
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = KalooOrange.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "Racha: ${streak?.current ?: 0} d",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            color = KalooOrange,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                when (selectedTab) {
                    0 -> {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = KalooSurface)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("RACHA ACTUAL", fontSize = 12.sp, color = KalooTextSecondary, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "${streak?.current ?: 0} días seguidos",
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = KalooOrange
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Récord: ${streak?.best ?: 0} d", fontSize = 13.sp, color = KalooTextPrimary)
                                        Text("Total: ${streak?.totalDays ?: 0} d", fontSize = 12.sp, color = KalooTextSecondary)
                                    }
                                }

                                val weekDays = streak?.week ?: listOf("L", "M", "X", "J", "V", "S", "D").map {
                                    KalooStreakDay(it, "", false)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    weekDays.forEach { day ->
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(if (day.done) KalooEmerald else KalooSurfaceVariant),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = day.label,
                                                    color = if (day.done) Color(0xFF042F2E) else KalooTextSecondary,
                                                    fontWeight = if (day.done) FontWeight.ExtraBold else FontWeight.Normal,
                                                    fontSize = 13.sp
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = if (day.done) "Listo" else "-",
                                                fontSize = 10.sp,
                                                color = if (day.done) KalooEmerald else KalooTextSecondary
                                            )
                                        }
                                    }
                                }

                                val doneToday = streak?.checkedInToday == true
                                Button(
                                    onClick = {
                                        scope.launch {
                                            checkInLoading = true
                                            val updated = api.checkInStreak(username)
                                            if (updated != null) streak = updated
                                            checkInLoading = false
                                        }
                                    },
                                    enabled = !doneToday && !checkInLoading,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (doneToday) KalooSurfaceVariant else KalooOrange
                                    ),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(
                                        text = when {
                                            checkInLoading -> "Registrando..."
                                            doneToday -> "Entrenamiento de hoy completado"
                                            else -> "Registrar entrenamiento de hoy"
                                        },
                                        fontWeight = FontWeight.Bold,
                                        color = if (doneToday) KalooEmerald else Color.White
                                    )
                                }
                            }
                        }

                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = KalooSurface)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Asistente Inteligente Kaloo", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(
                                    "Obtén una rutina o plan nutricional diseñado con IA para tus datos físicos.",
                                    fontSize = 13.sp,
                                    color = KalooTextSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            selectedTab = 1
                                            scope.launch {
                                                aiLoading = true
                                                aiResponse = api.askAi(username, "rutina").respuesta
                                                aiLoading = false
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Rutina IA")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            selectedTab = 1
                                            scope.launch {
                                                aiLoading = true
                                                aiResponse = api.askAi(username, "dieta").respuesta
                                                aiLoading = false
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Dieta IA", color = KalooEmerald)
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = KalooSurface)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Coach Fitness & Nutrición IA", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = KalooEmerald)

                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                aiLoading = true
                                                aiResponse = api.askAi(username, "rutina").respuesta
                                                aiLoading = false
                                            }
                                        },
                                        enabled = !aiLoading,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Rutina de Hoy")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                aiLoading = true
                                                aiResponse = api.askAi(username, "dieta").respuesta
                                                aiLoading = false
                                            }
                                        },
                                        enabled = !aiLoading,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Plan de Dieta", color = KalooEmerald)
                                    }
                                }

                                OutlinedTextField(
                                    value = customQuestion,
                                    onValueChange = { customQuestion = it },
                                    label = { Text("Pregunta algo (ej. ejercicios para espalda)") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = {
                                        if (customQuestion.isNotBlank()) {
                                            scope.launch {
                                                aiLoading = true
                                                aiResponse = api.askAi(username, "consulta", customQuestion).respuesta
                                                aiLoading = false
                                            }
                                        }
                                    },
                                    enabled = !aiLoading && customQuestion.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Consultar al Coach IA")
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(KalooSurfaceVariant)
                                        .padding(16.dp)
                                ) {
                                    if (aiLoading) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = KalooEmerald)
                                            Text("Generando recomendación personalizada...", color = KalooTextSecondary)
                                        }
                                    } else {
                                        Text(aiResponse, color = KalooTextPrimary, fontSize = 14.sp, lineHeight = 20.sp)
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = KalooSurface)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Ficha Física", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = KalooEmerald)

                                OutlinedTextField(
                                    value = "@$username",
                                    onValueChange = {},
                                    readOnly = true,
                                    enabled = false,
                                    label = { Text("Usuario (único, no editable)") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = editNombre,
                                    onValueChange = {
                                        editNombre = it
                                        profileStatusMsg = ""
                                    },
                                    label = { Text("Nombre completo") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text(
                                    text = "Objetivo principal",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = KalooTextSecondary
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    objetivos.chunked(2).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { item ->
                                                val selected = editObjetivo == item
                                                Surface(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable {
                                                            editObjetivo = item
                                                            profileStatusMsg = ""
                                                        }
                                                        .border(
                                                            1.dp,
                                                            if (selected) KalooEmerald else KalooBorder,
                                                            RoundedCornerShape(10.dp)
                                                        ),
                                                    color = if (selected) KalooEmerald.copy(alpha = 0.18f) else KalooSurfaceVariant
                                                ) {
                                                    Text(
                                                        text = item,
                                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                                        color = if (selected) KalooEmerald else KalooTextPrimary,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = editPesoText,
                                        onValueChange = {
                                            editPesoText = it
                                            profileStatusMsg = ""
                                        },
                                        label = { Text("Peso (kg)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = editAlturaText,
                                        onValueChange = {
                                            editAlturaText = it
                                            profileStatusMsg = ""
                                        },
                                        label = { Text("Altura (m)") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                if (profileStatusMsg.isNotEmpty()) {
                                    Text(
                                        text = profileStatusMsg,
                                        color = if (profileStatusMsg.startsWith("Error")) MaterialTheme.colorScheme.error else KalooEmerald,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Button(
                                    onClick = {
                                        scope.launch {
                                            isSavingProfile = true
                                            profileStatusMsg = ""
                                            val updated = api.updateProfile(
                                                KalooUpdateProfileRequest(
                                                    username = username,
                                                    nombre = editNombre,
                                                    objetivo = editObjetivo,
                                                    peso = editPesoText.toDoubleOrNull() ?: 70.0,
                                                    altura = editAlturaText.toDoubleOrNull() ?: 1.70
                                                )
                                            )
                                            isSavingProfile = false
                                            if (updated != null) {
                                                profile = updated
                                                editNombre = updated.nombre
                                                editObjetivo = updated.objetivo
                                                editPesoText = updated.peso.toString()
                                                editAlturaText = updated.altura.toString()
                                                profileStatusMsg = "Cambios guardados correctamente"
                                            } else {
                                                profileStatusMsg = "Error al guardar los cambios"
                                            }
                                        }
                                    },
                                    enabled = !isSavingProfile,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(
                                        if (isSavingProfile) "Guardando..." else "Guardar cambios",
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                OutlinedButton(
                                    onClick = onLogout,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Cerrar Sesión", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}