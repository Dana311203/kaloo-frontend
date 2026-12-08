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
import androidx.compose.ui.text.style.TextOverflow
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

private fun isLeapYear(year: Int): Boolean =
    (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

private fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (isLeapYear(year)) 29 else 28
    else -> 30
}

private fun firstDayOfWeekMondayZero(year: Int, month: Int): Int {
    val t = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)
    val y = if (month < 3) year - 1 else year
    val sundayZero = (y + y / 4 - y / 100 + y / 400 + t[month - 1] + 1) % 7
    return (sundayZero + 6) % 7
}

private fun monthNameEs(month: Int): String = when (month) {
    1 -> "Enero"; 2 -> "Febrero"; 3 -> "Marzo"; 4 -> "Abril"
    5 -> "Mayo"; 6 -> "Junio"; 7 -> "Julio"; 8 -> "Agosto"
    9 -> "Septiembre"; 10 -> "Octubre"; 11 -> "Noviembre"; 12 -> "Diciembre"
    else -> ""
}

private fun formatIsoDate(year: Int, month: Int, day: Int): String {
    val m = month.toString().padStart(2, '0')
    val d = day.toString().padStart(2, '0')
    return "$year-$m-$d"
}

@Composable
fun App(
    onBiometricAction: (
        action: String,
        username: String,
        role: String,
        onSuccess: (String, String) -> Unit,
        onError: (String) -> Unit
    ) -> Unit = { _, _, _, _, onError ->
        onError("La autenticación por huella no está configurada en esta plataforma.")
    }
) {
    KalooTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            var currentScreen by remember { mutableStateOf<Screen>(Screen.Login) }

            when (val screen = currentScreen) {
                is Screen.Login -> LoginView(
                    onBiometricAction = onBiometricAction,
                    onGoToRegister = { currentScreen = Screen.Register },
                    onGoToRecover = { currentScreen = Screen.Recover },
                    onLoginSuccess = { username, role ->
                        currentScreen = when (role?.uppercase()) {
                            "ADMINISTRADOR", "ADMIN" -> Screen.Admin(username)
                            "ENTRENADOR", "COACH" -> Screen.Coach(username)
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
                is Screen.Coach -> KalooCoachDashboard(screen.username) { currentScreen = Screen.Login }
                is Screen.Client -> KalooMemberDashboard(screen.username) { currentScreen = Screen.Login }
            }
        }
    }
}

@Composable
fun LoginView(
    onBiometricAction: (
        action: String,
        username: String,
        role: String,
        onSuccess: (String, String) -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onGoToRegister: () -> Unit,
    onGoToRecover: () -> Unit,
    onLoginSuccess: (String, String?) -> Unit
) {
    val api = remember { AuthApi() }
    val scope = rememberCoroutineScope()

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var loginAsCoach by remember { mutableStateOf(false) }
    var linkBiometric by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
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
                    color = KalooTextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Dana",
                    style = MaterialTheme.typography.bodySmall,
                    color = KalooTextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val modes = listOf("Cliente / Admin" to false, "Entrenador" to true)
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
                                .clickable {
                                    loginAsCoach = isCoachMode
                                    errorMessage = ""
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) KalooEmerald else KalooTextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it
                        errorMessage = ""
                    },
                    label = { Text("Usuario") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = ""
                    },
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { linkBiometric = !linkBiometric }
                    ) {
                        Checkbox(
                            checked = linkBiometric,
                            onCheckedChange = { linkBiometric = it },
                            colors = CheckboxDefaults.colors(checkedColor = KalooEmerald)
                        )
                        Text(
                            text = "Vincular huella",
                            color = KalooTextSecondary,
                            fontSize = 12.sp
                        )
                    }

                    TextButton(onClick = onGoToRecover) {
                        Text(
                            text = "¿Olvidaste tu clave?",
                            color = KalooTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (errorMessage.isNotEmpty()) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Button(
                    onClick = {
                        scope.launch {
                            isLoading = true
                            errorMessage = ""
                            val response = api.login(LoginRequest(username, password))

                            if (response.success && response.username != null) {
                                val upperRole = response.role?.uppercase() ?: "CLIENTE"
                                val isTrainerRole = upperRole in listOf("ENTRENADOR", "COACH")
                                val isAdminRole = upperRole in listOf("ADMIN", "ADMINISTRADOR")

                                if (loginAsCoach && !isTrainerRole && !isAdminRole) {
                                    isLoading = false
                                    errorMessage = "Tu cuenta es de Cliente y no tiene acceso al Panel de Entrenador."
                                } else if (!loginAsCoach && isTrainerRole) {
                                    isLoading = false
                                    errorMessage = "Tu cuenta es de Entrenador. Selecciona la pestaña 'Entrenador' para ingresar."
                                } else {
                                    val targetRole = if (loginAsCoach) "ENTRENADOR" else upperRole
                                    val validUser = response.username
                                    if (linkBiometric) {
                                        onBiometricAction(
                                            "REGISTER",
                                            validUser,
                                            targetRole,
                                            { _, _ ->
                                                isLoading = false
                                                onLoginSuccess(validUser, targetRole)
                                            },
                                            { _ ->
                                                isLoading = false
                                                onLoginSuccess(validUser, targetRole)
                                            }
                                        )
                                    } else {
                                        isLoading = false
                                        onLoginSuccess(validUser, targetRole)
                                    }
                                }
                            } else {
                                isLoading = false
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
                    onClick = {
                        isLoading = true
                        errorMessage = ""
                        onBiometricAction(
                            "AUTH",
                            username.trim(),
                            "",
                            { savedUser, savedRole ->
                                isLoading = false
                                onLoginSuccess(savedUser, savedRole)
                            },
                            { err ->
                                isLoading = false
                                errorMessage = err
                            }
                        )
                    },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Entrar con Huella Digital", color = KalooTextPrimary)
                }

                Spacer(modifier = Modifier.height(14.dp))

                TextButton(onClick = onGoToRegister) {
                    Text("¿Nuevo en Kaloo? Crear cuenta", color = KalooEmerald, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun StatMetricCard(
    title: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = KalooSurface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                fontSize = 12.sp,
                color = KalooTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun KalooCoachDashboard(coachUsername: String, onLogout: () -> Unit) {
    val api = remember { KalooFeatureApi() }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) }
    var clients by remember { mutableStateOf<List<KalooAdminUser>>(emptyList()) }
    var questions by remember { mutableStateOf<List<KalooCoachQuestion>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    var selectedClientForAi by remember { mutableStateOf<KalooAdminUser?>(null) }
    var aiPlanTipo by remember { mutableStateOf("DIETA") }
    var aiPlanTitle by remember { mutableStateOf("") }
    var aiPlanContent by remember { mutableStateOf("") }
    var coachExtraNote by remember { mutableStateOf("") }
    var aiPlanLoading by remember { mutableStateOf(false) }
    var sendingPlan by remember { mutableStateOf(false) }
    var planSentBanner by remember { mutableStateOf("") }

    val replyDrafts = remember { mutableStateMapOf<String, String>() }
    var sendingReplyId by remember { mutableStateOf<String?>(null) }

    fun reloadAll() {
        scope.launch {
            isLoading = true
            val allUsers = api.getAllUsers()
            clients = allUsers.filter {
                it.role.uppercase() !in listOf("ADMIN", "ADMINISTRADOR", "ENTRENADOR", "COACH")
            }
            questions = api.getCoachQuestions()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        reloadAll()
    }

    val pendingCount = questions.count { it.answer.isNullOrBlank() }
    val answeredCount = questions.count { !it.answer.isNullOrBlank() }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        val isCompact = maxWidth < 600.dp

        Column(
            modifier = Modifier.widthIn(max = 860.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Encabezado con icono/pastilla de notificación de dudas pendientes
            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Panel de Entrenador",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = KalooTextPrimary
                            )
                            Text(
                                text = "Bienvenido, @$coachUsername",
                                style = MaterialTheme.typography.bodySmall,
                                color = KalooEmerald
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (pendingCount > 0) KalooOrange.copy(alpha = 0.22f) else KalooSurfaceVariant,
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (pendingCount > 0) KalooOrange else KalooBorder,
                                    RoundedCornerShape(20.dp)
                                )
                                .clickable { selectedTab = 1 }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (pendingCount > 0) KalooOrange else KalooTextSecondary)
                                )
                                Text(
                                    text = if (pendingCount > 0) "Dudas ($pendingCount)" else "Sin dudas",
                                    color = if (pendingCount > 0) KalooOrange else KalooTextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { reloadAll() },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Actualizar", color = KalooTextPrimary, maxLines = 1, fontSize = 13.sp)
                        }
                        Button(
                            onClick = onLogout,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Salir", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Panel de Entrenador",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = KalooTextPrimary
                        )
                        Text(
                            text = "Bienvenido, @$coachUsername",
                            style = MaterialTheme.typography.bodySmall,
                            color = KalooEmerald
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (pendingCount > 0) KalooOrange.copy(alpha = 0.22f) else KalooSurfaceVariant,
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (pendingCount > 0) KalooOrange else KalooBorder,
                                    RoundedCornerShape(20.dp)
                                )
                                .clickable { selectedTab = 1 }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (pendingCount > 0) KalooOrange else KalooTextSecondary)
                                )
                                Text(
                                    text = if (pendingCount > 0) "Dudas ($pendingCount)" else "Sin dudas",
                                    color = if (pendingCount > 0) KalooOrange else KalooTextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { reloadAll() },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Actualizar", color = KalooTextPrimary, maxLines = 1)
                        }
                        Button(
                            onClick = onLogout,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Salir", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            // Métricas
            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMetricCard("Alumnos Activos", "${clients.size}", KalooEmerald, Modifier.weight(1f))
                        StatMetricCard("Dudas Pendientes", "$pendingCount", KalooOrange, Modifier.weight(1f))
                    }
                    StatMetricCard("Conversaciones al día", "$answeredCount", KalooTextPrimary, Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatMetricCard("Alumnos Activos", "${clients.size}", KalooEmerald, Modifier.weight(1f))
                    StatMetricCard("Dudas Pendientes", "$pendingCount", KalooOrange, Modifier.weight(1f))
                    StatMetricCard("Al día", "$answeredCount", KalooTextPrimary, Modifier.weight(1f))
                }
            }

            // Pestañas con indicador naranja si hay mensajes sin responder
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Alumnos (${clients.size})", "Chats (${questions.size})").forEachIndexed { idx, label ->
                    val selected = selectedTab == idx
                    val showBadge = idx == 1 && pendingCount > 0

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) KalooEmerald.copy(alpha = 0.18f) else KalooSurface)
                            .border(1.dp, if (selected) KalooEmerald else KalooBorder, RoundedCornerShape(12.dp))
                            .clickable { selectedTab = idx }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (selected) KalooEmerald else KalooTextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                            if (showBadge) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(KalooOrange)
                                )
                            }
                        }
                    }
                }
            }

            if (planSentBanner.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = KalooEmerald.copy(alpha = 0.18f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = planSentBanner,
                        modifier = Modifier.padding(14.dp),
                        color = KalooEmerald,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = KalooEmerald)
                    Text("Cargando datos reales...", color = KalooTextSecondary)
                }
            } else if (selectedTab == 0) {
                val targetClient = selectedClientForAi
                if (targetClient != null) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = KalooSurfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = aiPlanTitle,
                                    fontWeight = FontWeight.Bold,
                                    color = KalooEmerald,
                                    fontSize = 15.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Cerrar",
                                    color = KalooTextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .padding(start = 8.dp)
                                        .clickable { selectedClientForAi = null }
                                )
                            }

                            if (aiPlanLoading) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = KalooEmerald)
                                    Text("Generando propuesta con IA...", color = KalooTextSecondary, fontSize = 13.sp)
                                }
                            } else {
                                OutlinedTextField(
                                    value = aiPlanContent,
                                    onValueChange = { aiPlanContent = it },
                                    label = { Text("Contenido del plan (editable)") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp)
                                )

                                OutlinedTextField(
                                    value = coachExtraNote,
                                    onValueChange = { coachExtraNote = it },
                                    label = { Text("Recomendación propia del entrenador (opcional)") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = {
                                        sendingPlan = true
                                        scope.launch {
                                            val ok = api.savePlan(
                                                KalooSavePlanRequest(
                                                    clientUsername = targetClient.username,
                                                    tipo = aiPlanTipo,
                                                    title = aiPlanTitle,
                                                    content = aiPlanContent,
                                                    coachNote = coachExtraNote,
                                                    sender = "@$coachUsername"
                                                )
                                            )
                                            sendingPlan = false
                                            if (ok) {
                                                planSentBanner = "Plan enviado a ${targetClient.nombre} (@${targetClient.username})"
                                                coachExtraNote = ""
                                                selectedClientForAi = null
                                            }
                                        }
                                    },
                                    enabled = !sendingPlan && aiPlanContent.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(
                                        text = if (sendingPlan) "Enviando..." else "Enviar al cliente",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                if (clients.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = KalooSurface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Aún no hay clientes registrados en la plataforma.",
                            modifier = Modifier.padding(20.dp),
                            color = KalooTextSecondary
                        )
                    }
                } else {
                    clients.forEach { client ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = KalooSurface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column {
                                    Text(
                                        text = client.nombre,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = KalooTextPrimary
                                    )
                                    Text(
                                        text = "@${client.username} · Objetivo: ${client.objetivo}",
                                        fontSize = 12.sp,
                                        color = KalooEmerald
                                    )
                                    Text(
                                        text = "Peso: ${client.peso} kg · Altura: ${client.altura} m · Plan: ${client.membershipPlan}",
                                        fontSize = 12.sp,
                                        color = KalooTextSecondary
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            planSentBanner = ""
                                            selectedClientForAi = client
                                            aiPlanTipo = "RUTINA"
                                            aiPlanTitle = "Rutina para ${client.nombre}"
                                            coachExtraNote = ""
                                            aiPlanLoading = true
                                            scope.launch {
                                                aiPlanContent = api.askAi(client.username, "rutina").respuesta
                                                aiPlanLoading = false
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Rutina IA", fontSize = 12.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            planSentBanner = ""
                                            selectedClientForAi = client
                                            aiPlanTipo = "DIETA"
                                            aiPlanTitle = "Dieta para ${client.nombre}"
                                            coachExtraNote = ""
                                            aiPlanLoading = true
                                            scope.launch {
                                                aiPlanContent = api.askAi(client.username, "dieta").respuesta
                                                aiPlanLoading = false
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Dieta IA", color = KalooEmerald, fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Conversación única por alumno
                if (questions.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = KalooSurface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "Sin conversaciones activas",
                                fontWeight = FontWeight.Bold,
                                color = KalooTextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Cuando un alumno envíe una consulta desde su cuenta, aparecerá aquí su hilo de chat.",
                                fontSize = 13.sp,
                                color = KalooTextSecondary
                            )
                        }
                    }
                } else {
                    questions.forEach { item ->
                        val isAnswered = !item.answer.isNullOrBlank()
                        val draft = replyDrafts[item.id] ?: ""
                        val lines = item.question.split("\n").filter { it.isNotBlank() }

                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = KalooSurface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${item.clientName} (@${item.clientUsername})",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = KalooTextPrimary
                                        )
                                        Text(
                                            text = "Última actividad: ${item.createdAt}",
                                            fontSize = 11.sp,
                                            color = KalooTextSecondary
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isAnswered) KalooEmerald.copy(alpha = 0.18f) else KalooOrange.copy(alpha = 0.18f)
                                    ) {
                                        Text(
                                            text = if (isAnswered) "Respondido" else "Pendiente",
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            color = if (isAnswered) KalooEmerald else KalooOrange,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }

                                // Historial completo de la conversación en burbujas
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    lines.forEach { line ->
                                        val isCoachMsg = line.startsWith("Entrenador")
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (isCoachMsg) KalooEmerald.copy(alpha = 0.14f)
                                                    else KalooSurfaceVariant
                                                )
                                                .padding(10.dp)
                                        ) {
                                            Text(
                                                text = line,
                                                fontSize = 13.sp,
                                                color = if (isCoachMsg) KalooEmerald else KalooTextPrimary,
                                                fontWeight = if (isCoachMsg) FontWeight.Medium else FontWeight.Normal
                                            )
                                        }
                                    }
                                }

                                // Campo siempre disponible para continuar la misma conversación
                                OutlinedTextField(
                                    value = draft,
                                    onValueChange = { replyDrafts[item.id] = it },
                                    label = { Text("Responder a ${item.clientName}...") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        if (draft.isNotBlank()) {
                                            sendingReplyId = item.id
                                            scope.launch {
                                                val ok = api.replyCoachQuestion(item.id, coachUsername, draft)
                                                sendingReplyId = null
                                                if (ok) {
                                                    replyDrafts.remove(item.id)
                                                    reloadAll()
                                                }
                                            }
                                        }
                                    },
                                    enabled = draft.isNotBlank() && sendingReplyId != item.id,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (sendingReplyId == item.id) "Enviando..." else "Enviar mensaje",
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
fun KalooAdminDashboard(adminUsername: String, onLogout: () -> Unit) {
    val api = remember { KalooFeatureApi() }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) }
    var users by remember { mutableStateOf<List<KalooAdminUser>>(emptyList()) }
    var analytics by remember { mutableStateOf(KalooAdminAnalytics()) }
    var isLoading by remember { mutableStateOf(true) }
    var actionMessage by remember { mutableStateOf("") }
    var renewTargetUser by remember { mutableStateOf<KalooAdminUser?>(null) }

    fun reloadAll() {
        scope.launch {
            isLoading = true
            users = api.getAllUsers()
            analytics = api.getAdminAnalytics()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        reloadAll()
    }

    val totalUsers = users.size
    val totalCoaches = users.count { it.role.uppercase() in listOf("ENTRENADOR", "COACH") }
    val totalClients = users.count { it.role.uppercase() !in listOf("ADMIN", "ADMINISTRADOR", "ENTRENADOR", "COACH") }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        val isCompact = maxWidth < 600.dp

        Column(
            modifier = Modifier.widthIn(max = 900.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Encabezado adaptable a móvil y escritorio
            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column {
                        Text(
                            text = "Panel de Administrador",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = KalooTextPrimary
                        )
                        Text(
                            text = "Bienvenido, @$adminUsername · Control en vivo",
                            style = MaterialTheme.typography.bodySmall,
                            color = KalooEmerald
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { reloadAll() },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Actualizar", color = KalooTextPrimary, maxLines = 1, fontSize = 13.sp)
                        }
                        Button(
                            onClick = onLogout,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Salir", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp)
                        }
                    }
                }
            } else {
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
                            text = "Bienvenido, @$adminUsername · Control y métricas en vivo",
                            style = MaterialTheme.typography.bodySmall,
                            color = KalooEmerald
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { reloadAll() },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Actualizar", color = KalooTextPrimary, maxLines = 1)
                        }
                        Button(
                            onClick = onLogout,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Salir", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            // Tarjetas de resumen: cuadrícula 2x2 en celular, 4 en fila en escritorio
            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMetricCard("Total Usuarios", "$totalUsers", KalooTextPrimary, Modifier.weight(1f))
                        StatMetricCard("Clientes", "$totalClients", KalooEmerald, Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMetricCard("Por vencer (1d)", "${analytics.expiringSoonMemberships}", KalooOrange, Modifier.weight(1f))
                        StatMetricCard("Entrenadores", "$totalCoaches", KalooTextPrimary, Modifier.weight(1f))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatMetricCard("Total Usuarios", "$totalUsers", KalooTextPrimary, Modifier.weight(1f))
                    StatMetricCard("Clientes", "$totalClients", KalooEmerald, Modifier.weight(1f))
                    StatMetricCard("Por vencer (1d)", "${analytics.expiringSoonMemberships}", KalooOrange, Modifier.weight(1f))
                    StatMetricCard("Entrenadores", "$totalCoaches", KalooTextPrimary, Modifier.weight(1f))
                }
            }

            // Pestañas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Usuarios", "Gráficas Asistencia").forEachIndexed { idx, label ->
                    val selected = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) KalooEmerald.copy(alpha = 0.18f) else KalooSurface)
                            .border(1.dp, if (selected) KalooEmerald else KalooBorder, RoundedCornerShape(12.dp))
                            .clickable { selectedTab = idx }
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) KalooEmerald else KalooTextSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp,
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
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

            val targetRenew = renewTargetUser
            if (targetRenew != null) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = KalooSurfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Renovar a ${targetRenew.nombre}",
                                fontWeight = FontWeight.Bold,
                                color = KalooEmerald,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Cerrar",
                                color = KalooTextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.clickable { renewTargetUser = null }
                            )
                        }
                        listOf("Visita", "Semanal", "Mensual", "Anual").chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { planName ->
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val updated = api.renewMembership(targetRenew.username, planName)
                                                if (updated != null) {
                                                    actionMessage = "Membresía de @${targetRenew.username} renovada a $planName (vence ${updated.endDate})"
                                                    renewTargetUser = null
                                                    reloadAll()
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(planName, fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = KalooEmerald)
                    Text("Cargando información...", color = KalooTextSecondary)
                }
            } else if (selectedTab == 0) {
                Text(
                    text = "Usuarios Registrados (${users.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = KalooTextPrimary
                )

                users.forEach { user ->
                    val isMainAdmin = user.username.equals("admin", ignoreCase = true)
                    val isTrainer = user.role.uppercase() in listOf("ENTRENADOR", "COACH")
                    val isClient = !isMainAdmin && !isTrainer

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = KalooSurface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = user.nombre,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = KalooTextPrimary
                                )
                                Text(
                                    text = "@${user.username} · ${user.role.uppercase()}",
                                    fontSize = 12.sp,
                                    color = if (isTrainer) KalooOrange else KalooEmerald
                                )
                                if (isClient) {
                                    Text(
                                        text = "Objetivo: ${user.objetivo} · Peso: ${user.peso} kg · Altura: ${user.altura} m",
                                        fontSize = 12.sp,
                                        color = KalooTextSecondary
                                    )

                                    val statusLabel = when {
                                        user.daysRemaining < 0 -> "Vencida"
                                        user.daysRemaining in 0..1 -> "Vence en ${user.daysRemaining}d"
                                        else -> "${user.daysRemaining}d restantes"
                                    }
                                    val badgeColor = when {
                                        user.daysRemaining < 0 -> MaterialTheme.colorScheme.error
                                        user.daysRemaining in 0..1 -> KalooOrange
                                        else -> KalooEmerald
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = badgeColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "Membresía ${user.membershipPlan} · $statusLabel",
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            color = badgeColor,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            if (!isMainAdmin) {
                                if (isClient) {
                                    OutlinedButton(
                                        onClick = { renewTargetUser = user },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Renovar Membresía", color = KalooOrange, fontSize = 12.sp, maxLines = 1)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val nextRole = if (isTrainer) "CLIENTE" else "ENTRENADOR"
                                            scope.launch {
                                                val ok = api.updateUserRole(user.username, nextRole)
                                                if (ok) {
                                                    actionMessage = "@${user.username} ahora es $nextRole"
                                                    reloadAll()
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (isTrainer) "Hacer Cliente" else "Hacer Entrenador",
                                            color = KalooEmerald,
                                            fontSize = 12.sp,
                                            maxLines = 1
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val ok = api.deleteUser(user.username)
                                                if (ok) {
                                                    actionMessage = "Usuario @${user.username} eliminado"
                                                    reloadAll()
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Eliminar", color = Color.White, fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = KalooSurface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "Asistencia Diaria (Últimos 7 días)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = KalooEmerald
                        )

                        val maxDayCount = (analytics.last7Days.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(KalooSurfaceVariant)
                                .padding(horizontal = 10.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            analytics.last7Days.forEach { day ->
                                val ratio = (day.count.toFloat() / maxDayCount.toFloat()).coerceIn(0.06f, 1f)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                ) {
                                    Text(
                                        text = "${day.count}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (day.count > 0) KalooEmerald else KalooTextSecondary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(20.dp)
                                            .fillMaxHeight(ratio * 0.72f)
                                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                            .background(if (day.count > 0) KalooEmerald else KalooBorder)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = day.label,
                                        fontSize = 10.sp,
                                        color = KalooTextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = KalooSurface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Asistencia Acumulada por Cliente",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = KalooTextPrimary
                        )

                        if (analytics.topClients.isEmpty()) {
                            Text("No hay clientes registrados todavía.", color = KalooTextSecondary, fontSize = 13.sp)
                        } else {
                            val maxClientDays = (analytics.topClients.maxOfOrNull { it.totalDays } ?: 1).coerceAtLeast(1)
                            analytics.topClients.forEach { item ->
                                val barFraction = (item.totalDays.toFloat() / maxClientDays.toFloat()).coerceIn(0.04f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${item.nombre} (@${item.username})",
                                            fontSize = 13.sp,
                                            color = KalooTextPrimary,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${item.totalDays} d",
                                            fontSize = 12.sp,
                                            color = KalooEmerald,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(KalooSurfaceVariant)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(if (item.totalDays > 0) barFraction else 0.02f)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (item.totalDays > 0) KalooOrange else KalooBorder)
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

    val modes = listOf("Restablecer clave", "Olvidé mi usuario")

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
                    color = KalooTextSecondary,
                    textAlign = TextAlign.Center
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
                                maxLines = 1,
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
    var membresia by remember { mutableStateOf("Mensual") }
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
    val planesMembresia = listOf("Visita", "Semanal", "Mensual", "Anual")
    val isTrainer = roleSelected == "ENTRENADOR"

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
                    text = if (isTrainer) "Registro de Entrenador" else "Crear Perfil Kaloo",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = KalooEmerald
                )
                Text(
                    text = if (isTrainer) "Gestiona alumnos y responde consultas" else "Personaliza tus rutinas y dietas con IA",
                    style = MaterialTheme.typography.bodySmall,
                    color = KalooTextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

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
                                fontSize = 13.sp,
                                maxLines = 1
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
                            modifier = Modifier.weight(1f),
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

                if (!isTrainer) {
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Tipo de membresía",
                        style = MaterialTheme.typography.labelLarge,
                        color = KalooTextSecondary,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        planesMembresia.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { plan ->
                                    val selected = membresia == plan
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) KalooOrange.copy(alpha = 0.18f) else KalooSurfaceVariant)
                                            .border(1.dp, if (selected) KalooOrange else KalooBorder, RoundedCornerShape(10.dp))
                                            .clickable { membresia = plan }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = plan,
                                            color = if (selected) KalooOrange else KalooTextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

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
                                            maxLines = 1,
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
                                    objetivo = if (isTrainer) "Entrenador" else objetivo,
                                    peso = if (isTrainer) 0.0 else (pesoText.toDoubleOrNull() ?: 70.0),
                                    altura = if (isTrainer) 0.0 else (alturaText.toDoubleOrNull() ?: 1.70),
                                    membresia = membresia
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
    var membership by remember { mutableStateOf<KalooMembershipStatus?>(null) }
    var checkInLoading by remember { mutableStateOf(false) }

    var savedPlans by remember { mutableStateOf<List<KalooSavedPlan>>(emptyList()) }
    var lastAiType by remember { mutableStateOf("DIETA") }
    var selectedAiMode by remember { mutableStateOf("") } // "RUTINA", "DIETA" o "CONSULTA"
    var hasGeneratedAi by remember { mutableStateOf(false) }
    var savingPlanLoading by remember { mutableStateOf(false) }
    var savePlanFeedback by remember { mutableStateOf("") }

    var calYear by remember { mutableStateOf(2026) }
    var calMonth by remember { mutableStateOf(12) }
    var selectedDateStr by remember { mutableStateOf("2026-12-07") }
    var calendarRoutines by remember { mutableStateOf<List<KalooCalendarRoutine>>(emptyList()) }
    var newRoutineTitle by remember { mutableStateOf("") }
    var newRoutineNotes by remember { mutableStateOf("") }
    var savingCalLoading by remember { mutableStateOf(false) }

    var editNombre by remember { mutableStateOf("") }
    var editObjetivo by remember { mutableStateOf("Mantenimiento") }
    var editPesoText by remember { mutableStateOf("70.0") }
    var editAlturaText by remember { mutableStateOf("1.70") }
    var isSavingProfile by remember { mutableStateOf(false) }
    var profileStatusMsg by remember { mutableStateOf("") }

    var aiResponse by remember { mutableStateOf("Selecciona 'Rutina de Hoy' o 'Plan de Dieta' para recibir recomendaciones basadas en tu perfil.") }
    var aiLoading by remember { mutableStateOf(false) }
    var customQuestion by remember { mutableStateOf("") }

    var trainerQuestion by remember { mutableStateOf("") }
    var sendingTrainerQ by remember { mutableStateOf(false) }
    var trainerQStatus by remember { mutableStateOf("") }
    var myQuestions by remember { mutableStateOf<List<KalooCoachQuestion>>(emptyList()) }

    // Control de notificaciones y réplicas al entrenador
    var seenAnsweredIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var activeReplyQuestionId by remember { mutableStateOf<String?>(null) }
    val clientFollowUpDrafts = remember { mutableStateMapOf<String, String>() }
    var sendingFollowUpId by remember { mutableStateOf<String?>(null) }

    val tabs = listOf("Inicio", "Agenda", "Coach IA", "Perfil")
    val objetivos = listOf("Ganar músculo", "Bajar grasa", "Resistencia", "Mantenimiento")

    val answeredQuestions = myQuestions.filter { !it.answer.isNullOrBlank() }
    val unreadRepliesCount = answeredQuestions.count { it.id !in seenAnsweredIds }

    suspend fun loadMyQuestions() {
        myQuestions = api.getCoachQuestions().filter {
            it.clientUsername.equals(username, ignoreCase = true)
        }
    }

    suspend fun loadSavedPlans() {
        savedPlans = api.getSavedPlans(username)
    }

    suspend fun loadCalendar() {
        calendarRoutines = api.getCalendarRoutines(username)
    }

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
        membership = api.getMembership(username)
        loadSavedPlans()
        loadCalendar()
        loadMyQuestions()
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
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tabs.forEachIndexed { index, title ->
                        val isSelected = selectedTab == index
                        val showTabBadge = index == 2 && unreadRepliesCount > 0

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) KalooEmerald.copy(alpha = 0.18f)
                                    else Color.Transparent
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) KalooEmerald else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    selectedTab = index
                                    profileStatusMsg = ""
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = title,
                                    color = if (isSelected) KalooEmerald else KalooTextSecondary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center
                                )
                                if (showTabBadge) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(KalooOrange)
                                    )
                                }
                            }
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
                .padding(16.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier.widthIn(max = 580.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Encabezado con icono de notificación de respuestas del entrenador
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hola, ${profile?.nombre ?: username}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = KalooTextPrimary
                        )
                        Text(
                            text = "Objetivo: ${profile?.objetivo ?: "Mantenimiento"} · Plan: ${membership?.plan ?: "Mensual"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = KalooEmerald
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Botón / icono de notificación de respuestas del entrenador
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (unreadRepliesCount > 0) KalooEmerald.copy(alpha = 0.22f) else KalooSurfaceVariant,
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    if (unreadRepliesCount > 0) KalooEmerald else KalooBorder,
                                    RoundedCornerShape(20.dp)
                                )
                                .clickable {
                                    selectedTab = 2
                                    seenAnsweredIds = answeredQuestions.map { it.id }.toSet()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (unreadRepliesCount > 0) KalooEmerald else KalooTextSecondary)
                                )
                                Text(
                                    text = if (unreadRepliesCount > 0) "Coach ($unreadRepliesCount)" else "Avisos",
                                    color = if (unreadRepliesCount > 0) KalooEmerald else KalooTextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = KalooOrange.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "Racha: ${streak?.current ?: 0} d",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                color = KalooOrange,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                val notifMsg = membership?.notificationMessage
                if (!notifMsg.isNullOrBlank()) {
                    val isExpired = membership?.isExpired == true
                    val alertColor = if (isExpired) MaterialTheme.colorScheme.error else KalooOrange
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = alertColor.copy(alpha = 0.18f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, alertColor, RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = if (isExpired) "SUSCRIPCIÓN VENCIDA" else "RECORDATORIO DE SUSCRIPCIÓN",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = alertColor
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = notifMsg,
                                fontSize = 13.sp,
                                color = KalooTextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                when (selectedTab) {
                    0 -> {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = KalooSurface)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("RACHA ACTUAL", fontSize = 11.sp, color = KalooTextSecondary, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "${streak?.current ?: 0} días seguidos",
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = KalooOrange
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Récord: ${streak?.best ?: 0} d", fontSize = 12.sp, color = KalooTextPrimary)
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
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(if (day.done) KalooEmerald else KalooSurfaceVariant),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = day.label,
                                                    color = if (day.done) Color(0xFF042F2E) else KalooTextSecondary,
                                                    fontWeight = if (day.done) FontWeight.ExtraBold else FontWeight.Normal,
                                                    fontSize = 12.sp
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
                                            api.recordAttendance(username)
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
                                        fontSize = 13.sp,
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
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Asistente Inteligente Kaloo", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(
                                    "Genera y guarda tu rutina o dieta personalizada con IA.",
                                    fontSize = 13.sp,
                                    color = KalooTextSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            selectedTab = 2
                                            selectedAiMode = "RUTINA"
                                            lastAiType = "RUTINA"
                                            customQuestion = ""
                                            savePlanFeedback = ""
                                            scope.launch {
                                                aiLoading = true
                                                val res = api.askAi(username, "rutina")
                                                aiResponse = res.respuesta
                                                hasGeneratedAi = res.success
                                                aiLoading = false
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Rutina IA", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            selectedTab = 2
                                            selectedAiMode = "DIETA"
                                            lastAiType = "DIETA"
                                            customQuestion = ""
                                            savePlanFeedback = ""
                                            scope.launch {
                                                aiLoading = true
                                                val res = api.askAi(username, "dieta")
                                                aiResponse = res.respuesta
                                                hasGeneratedAi = res.success
                                                aiLoading = false
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Dieta IA", color = KalooEmerald, maxLines = 1)
                                    }
                                }
                            }
                        }

                        membership?.let { mem ->
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = KalooSurface)
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Membresía ${mem.plan}", fontWeight = FontWeight.Bold, color = KalooTextPrimary)
                                        Text("Vence: ${mem.endDate}", fontSize = 12.sp, color = KalooTextSecondary)
                                    }
                                    Text(
                                        text = if (mem.daysRemaining < 0) "Vencida" else "${mem.daysRemaining}d restantes",
                                        color = if (mem.isExpiringSoon || mem.isExpired) KalooOrange else KalooEmerald,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1
                                    )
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
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            if (calMonth == 1) {
                                                calMonth = 12
                                                calYear -= 1
                                            } else {
                                                calMonth -= 1
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("<", color = KalooEmerald, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        text = "${monthNameEs(calMonth)} $calYear",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = KalooTextPrimary
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            if (calMonth == 12) {
                                                calMonth = 1
                                                calYear += 1
                                            } else {
                                                calMonth += 1
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(">", color = KalooEmerald, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth()) {
                                    listOf("L", "M", "X", "J", "V", "S", "D").forEach { d ->
                                        Text(
                                            text = d,
                                            modifier = Modifier.weight(1f),
                                            textAlign = TextAlign.Center,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = KalooTextSecondary
                                        )
                                    }
                                }

                                val totalDays = daysInMonth(calYear, calMonth)
                                val offset = firstDayOfWeekMondayZero(calYear, calMonth)
                                val totalCells = offset + totalDays
                                val rows = (totalCells + 6) / 7

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    for (r in 0 until rows) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            for (c in 0 until 7) {
                                                val cellIndex = r * 7 + c
                                                val dayNum = cellIndex - offset + 1
                                                if (dayNum in 1..totalDays) {
                                                    val iso = formatIsoDate(calYear, calMonth, dayNum)
                                                    val isSelected = selectedDateStr == iso
                                                    val dayEntries = calendarRoutines.filter { it.dateStr == iso }
                                                    val hasRoutine = dayEntries.isNotEmpty()
                                                    val allDone = hasRoutine && dayEntries.all { it.completed }

                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(40.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(
                                                                when {
                                                                    isSelected -> KalooEmerald.copy(alpha = 0.25f)
                                                                    hasRoutine -> KalooSurfaceVariant
                                                                    else -> Color.Transparent
                                                                }
                                                            )
                                                            .border(
                                                                1.dp,
                                                                when {
                                                                    isSelected -> KalooEmerald
                                                                    hasRoutine -> KalooOrange.copy(alpha = 0.6f)
                                                                    else -> KalooBorder.copy(alpha = 0.4f)
                                                                },
                                                                RoundedCornerShape(10.dp)
                                                            )
                                                            .clickable { selectedDateStr = iso },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                            Text(
                                                                text = "$dayNum",
                                                                fontSize = 12.sp,
                                                                fontWeight = if (isSelected || hasRoutine) FontWeight.Bold else FontWeight.Normal,
                                                                color = if (isSelected) KalooEmerald else KalooTextPrimary
                                                            )
                                                            if (hasRoutine) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(5.dp)
                                                                        .clip(CircleShape)
                                                                        .background(if (allDone) KalooEmerald else KalooOrange)
                                                                )
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    Spacer(modifier = Modifier.weight(1f).height(40.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = KalooSurface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Rutinas para el $selectedDateStr",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = KalooEmerald
                                )

                                val routinesForDay = calendarRoutines.filter { it.dateStr == selectedDateStr }
                                if (routinesForDay.isEmpty()) {
                                    Text(
                                        text = "No tienes rutinas agendadas este día. Agrega una abajo:",
                                        fontSize = 13.sp,
                                        color = KalooTextSecondary
                                    )
                                } else {
                                    routinesForDay.forEach { entry ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(KalooSurfaceVariant)
                                                .padding(12.dp)
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = entry.routineTitle,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (entry.completed) KalooEmerald else KalooTextPrimary,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Text(
                                                        text = if (entry.completed) "Completada" else "Pendiente",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (entry.completed) KalooEmerald else KalooOrange
                                                    )
                                                }
                                                if (entry.notes.isNotBlank()) {
                                                    Text(entry.notes, fontSize = 12.sp, color = KalooTextSecondary)
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            scope.launch {
                                                                api.toggleCalendarRoutine(entry.id)
                                                                loadCalendar()
                                                            }
                                                        },
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Text(
                                                            text = if (entry.completed) "Desmarcar" else "Completada",
                                                            color = KalooEmerald,
                                                            fontSize = 11.sp,
                                                            maxLines = 1
                                                        )
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            scope.launch {
                                                                api.deleteCalendarRoutine(entry.id)
                                                                loadCalendar()
                                                            }
                                                        },
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Text("Quitar", color = MaterialTheme.colorScheme.error, fontSize = 11.sp, maxLines = 1)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Pecho/Tríceps", "Espalda/Bíceps", "Pierna", "Cardio").chunked(2).forEach { pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            pair.forEach { preset ->
                                                Surface(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { newRoutineTitle = preset },
                                                    color = KalooSurfaceVariant
                                                ) {
                                                    Text(
                                                        text = preset,
                                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                                        fontSize = 12.sp,
                                                        color = KalooEmerald,
                                                        maxLines = 1,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = newRoutineTitle,
                                    onValueChange = { newRoutineTitle = it },
                                    label = { Text("Nombre de la rutina") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = newRoutineNotes,
                                    onValueChange = { newRoutineNotes = it },
                                    label = { Text("Ejercicios o notas (opcional)") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                val savedRoutines = savedPlans.filter { it.tipo == "RUTINA" }
                                if (savedRoutines.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = {
                                            val latest = savedRoutines.first()
                                            newRoutineTitle = latest.title
                                            newRoutineNotes = latest.content
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Cargar rutina guardada",
                                            color = KalooOrange,
                                            fontSize = 12.sp,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        if (newRoutineTitle.isNotBlank()) {
                                            savingCalLoading = true
                                            scope.launch {
                                                val ok = api.saveCalendarRoutine(
                                                    KalooSaveCalendarRequest(
                                                        username = username,
                                                        dateStr = selectedDateStr,
                                                        routineTitle = newRoutineTitle,
                                                        notes = newRoutineNotes
                                                    )
                                                )
                                                savingCalLoading = false
                                                if (ok) {
                                                    newRoutineTitle = ""
                                                    newRoutineNotes = ""
                                                    loadCalendar()
                                                }
                                            }
                                        }
                                    },
                                    enabled = !savingCalLoading && newRoutineTitle.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(
                                        if (savingCalLoading) "Guardando..." else "Agregar rutina al $selectedDateStr",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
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
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Coach Fitness & Nutrición IA", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = KalooEmerald)

                                // Botones dinámicos: se rellena en verde el seleccionado y limpia el recuadro de pregunta
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    val isRutinaSelected = selectedAiMode == "RUTINA"
                                    val isDietaSelected = selectedAiMode == "DIETA"

                                    Button(
                                        onClick = {
                                            selectedAiMode = "RUTINA"
                                            lastAiType = "RUTINA"
                                            customQuestion = ""
                                            savePlanFeedback = ""
                                            scope.launch {
                                                aiLoading = true
                                                val res = api.askAi(username, "rutina")
                                                aiResponse = res.respuesta
                                                hasGeneratedAi = res.success
                                                aiLoading = false
                                            }
                                        },
                                        enabled = !aiLoading,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isRutinaSelected) KalooEmerald else KalooSurfaceVariant,
                                            contentColor = if (isRutinaSelected) Color(0xFF042F2E) else KalooEmerald
                                        ),
                                        border = if (isRutinaSelected) null else androidx.compose.foundation.BorderStroke(1.dp, KalooBorder),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "Rutina de Hoy",
                                            fontSize = 12.sp,
                                            fontWeight = if (isRutinaSelected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            selectedAiMode = "DIETA"
                                            lastAiType = "DIETA"
                                            customQuestion = ""
                                            savePlanFeedback = ""
                                            scope.launch {
                                                aiLoading = true
                                                val res = api.askAi(username, "dieta")
                                                aiResponse = res.respuesta
                                                hasGeneratedAi = res.success
                                                aiLoading = false
                                            }
                                        },
                                        enabled = !aiLoading,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isDietaSelected) KalooEmerald else KalooSurfaceVariant,
                                            contentColor = if (isDietaSelected) Color(0xFF042F2E) else KalooEmerald
                                        ),
                                        border = if (isDietaSelected) null else androidx.compose.foundation.BorderStroke(1.dp, KalooBorder),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "Plan de Dieta",
                                            fontSize = 12.sp,
                                            fontWeight = if (isDietaSelected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = customQuestion,
                                    onValueChange = {
                                        customQuestion = it
                                        if (it.isNotBlank()) {
                                            selectedAiMode = "CONSULTA"
                                        }
                                    },
                                    label = { Text("Pregunta algo a la IA (ej. espalda)") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = {
                                        if (customQuestion.isNotBlank()) {
                                            selectedAiMode = "CONSULTA"
                                            lastAiType = "CONSULTA"
                                            savePlanFeedback = ""
                                            scope.launch {
                                                aiLoading = true
                                                val res = api.askAi(username, "consulta", customQuestion)
                                                aiResponse = res.respuesta
                                                hasGeneratedAi = res.success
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
                                            Text("Generando recomendación...", color = KalooTextSecondary)
                                        }
                                    } else {
                                        Text(aiResponse, color = KalooTextPrimary, fontSize = 14.sp, lineHeight = 20.sp)
                                    }
                                }

                                if (hasGeneratedAi && !aiLoading) {
                                    Button(
                                        onClick = {
                                            savingPlanLoading = true
                                            scope.launch {
                                                val planTitle = when (lastAiType) {
                                                    "DIETA" -> "Plan de Dieta IA (${profile?.objetivo ?: "Personalizado"})"
                                                    "RUTINA" -> "Rutina IA (${profile?.objetivo ?: "Personalizada"})"
                                                    else -> "Recomendación Coach IA"
                                                }
                                                val ok = api.savePlan(
                                                    KalooSavePlanRequest(
                                                        clientUsername = username,
                                                        tipo = lastAiType,
                                                        title = planTitle,
                                                        content = aiResponse,
                                                        sender = "Coach IA"
                                                    )
                                                )
                                                savingPlanLoading = false
                                                if (ok) {
                                                    savePlanFeedback = "Guardado en 'Mis Dietas y Rutinas'"
                                                    loadSavedPlans()
                                                }
                                            }
                                        },
                                        enabled = !savingPlanLoading,
                                        colors = ButtonDefaults.buttonColors(containerColor = KalooOrange),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(46.dp)
                                    ) {
                                        Text(
                                            text = if (savingPlanLoading) "Guardando..." else "Guardar esta recomendación",
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }

                                if (savePlanFeedback.isNotEmpty()) {
                                    Text(
                                        text = savePlanFeedback,
                                        color = KalooEmerald,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = KalooSurface)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Mis Dietas y Rutinas Guardadas (${savedPlans.size})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = KalooEmerald
                                )

                                if (savedPlans.isEmpty()) {
                                    Text(
                                        text = "Aún no tienes planes guardados. Genera una dieta o rutina arriba y presiona 'Guardar esta recomendación', o espera a que tu entrenador te envíe un plan.",
                                        fontSize = 13.sp,
                                        color = KalooTextSecondary
                                    )
                                } else {
                                    savedPlans.forEach { plan ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(KalooSurfaceVariant)
                                                .padding(14.dp)
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = plan.title,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 14.sp,
                                                            color = KalooTextPrimary
                                                        )
                                                        Text(
                                                            text = "Enviado por ${plan.sender} · ${plan.createdAt}",
                                                            fontSize = 11.sp,
                                                            color = KalooEmerald
                                                        )
                                                    }
                                                    Text(
                                                        text = "Eliminar",
                                                        color = MaterialTheme.colorScheme.error,
                                                        fontSize = 11.sp,
                                                        modifier = Modifier.clickable {
                                                            scope.launch {
                                                                api.deleteSavedPlan(plan.id)
                                                                loadSavedPlans()
                                                            }
                                                        }
                                                    )
                                                }

                                                if (plan.coachNote.isNotBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = KalooOrange.copy(alpha = 0.16f),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Column(modifier = Modifier.padding(10.dp)) {
                                                            Text(
                                                                text = "Recomendación del entrenador:",
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = KalooOrange
                                                            )
                                                            Text(
                                                                text = plan.coachNote,
                                                                fontSize = 13.sp,
                                                                color = KalooTextPrimary
                                                            )
                                                        }
                                                    }
                                                }

                                                Text(
                                                    text = plan.content,
                                                    fontSize = 13.sp,
                                                    color = KalooTextPrimary,
                                                    lineHeight = 19.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Conversación única con el Entrenador
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = KalooSurface)
                        ) {
                            val activeThread = myQuestions.firstOrNull()
                            val threadLines = myQuestions
                                .flatMap { it.question.split("\n") }
                                .filter { it.isNotBlank() }

                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Chat con tu Entrenador",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = KalooTextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (unreadRepliesCount > 0) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = KalooEmerald.copy(alpha = 0.2f),
                                            modifier = Modifier.clickable {
                                                seenAnsweredIds = answeredQuestions.map { it.id }.toSet()
                                            }
                                        ) {
                                            Text(
                                                text = "Nueva respuesta",
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                color = KalooEmerald,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                if (threadLines.isEmpty()) {
                                    Text(
                                        text = "Envía una duda sobre tu rutina o alimentación para iniciar conversación con un entrenador.",
                                        fontSize = 13.sp,
                                        color = KalooTextSecondary
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        threadLines.forEach { line ->
                                            val isCoachMsg = line.startsWith("Entrenador")
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (isCoachMsg) KalooEmerald.copy(alpha = 0.14f)
                                                        else KalooSurfaceVariant
                                                    )
                                                    .padding(10.dp)
                                            ) {
                                                Text(
                                                    text = line,
                                                    fontSize = 13.sp,
                                                    color = if (isCoachMsg) KalooEmerald else KalooTextPrimary,
                                                    fontWeight = if (isCoachMsg) FontWeight.Medium else FontWeight.Normal
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = if (activeThread?.answer.isNullOrBlank()) "Estado: Esperando respuesta del entrenador"
                                        else "Respondido por @${activeThread?.answeredBy ?: "Entrenador"}",
                                        fontSize = 11.sp,
                                        color = if (activeThread?.answer.isNullOrBlank()) KalooOrange else KalooEmerald,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                OutlinedTextField(
                                    value = trainerQuestion,
                                    onValueChange = {
                                        trainerQuestion = it
                                        trainerQStatus = ""
                                    },
                                    label = {
                                        Text(
                                            if (threadLines.isEmpty()) "Escribe tu duda para el entrenador"
                                            else "Escribe un mensaje al entrenador..."
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (trainerQStatus.isNotEmpty()) {
                                    Text(
                                        text = trainerQStatus,
                                        color = KalooEmerald,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Button(
                                    onClick = {
                                        if (trainerQuestion.isNotBlank()) {
                                            scope.launch {
                                                sendingTrainerQ = true
                                                val ok = api.sendCoachQuestion(
                                                    clientUsername = username,
                                                    clientName = profile?.nombre ?: username,
                                                    question = trainerQuestion
                                                )
                                                sendingTrainerQ = false
                                                if (ok) {
                                                    trainerQuestion = ""
                                                    trainerQStatus = "Mensaje enviado al entrenador"
                                                    seenAnsweredIds = answeredQuestions.map { it.id }.toSet()
                                                    loadMyQuestions()
                                                }
                                            }
                                        }
                                    },
                                    enabled = !sendingTrainerQ && trainerQuestion.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (sendingTrainerQ) "Enviando..." else "Enviar mensaje",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    3 -> {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = KalooSurface)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Ficha Física y Suscripción", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = KalooEmerald)

                                membership?.let { mem ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = KalooSurfaceVariant,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = "Plan actual: ${mem.plan}",
                                                fontWeight = FontWeight.Bold,
                                                color = KalooOrange
                                            )
                                            Text(
                                                text = "Vigencia: ${mem.startDate} al ${mem.endDate} (${mem.daysRemaining} días restantes)",
                                                fontSize = 12.sp,
                                                color = KalooTextSecondary
                                            )
                                        }
                                    }
                                }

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
                                                        maxLines = 1,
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