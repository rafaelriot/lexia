package com.lexia.legalassistant.ui.screens.auth

import android.accounts.AccountManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.lexia.legalassistant.data.repository.AuthRepository
import com.lexia.legalassistant.ui.components.LexiaLogoMark
import com.lexia.legalassistant.ui.theme.*

@Composable
fun AuthScreen(
    onLoginSuccess: () -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AuthRepository.init(context)
    }


    var showAccountPickerDialog by remember { mutableStateOf(false) }
    var showManualEmailDialog by remember { mutableStateOf(false) }
    var manualNameInput by remember { mutableStateOf("") }
    var manualEmailInput by remember { mutableStateOf("") }
    var deviceGoogleAccounts by remember { mutableStateOf<List<String>>(emptyList()) }

    // Configuración del cliente oficial de Google Sign-In
    val gso = remember {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .build()
    }
    val googleSignInClient = remember { GoogleSignIn.getClient(context, gso) }

    // Activity Launcher para el diálogo nativo de Google Play Services / Cuentas de Gmail
    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account: GoogleSignInAccount = task.getResult(ApiException::class.java)
            val email = account.email
            if (email.isNullOrBlank()) {
                showManualEmailDialog = true
            } else {
                val name = account.displayName ?: email.substringBefore("@")
                val photoUrl = account.photoUrl?.toString()
                AuthRepository.loginWithGoogle(email, name, account.idToken, photoUrl)
                Toast.makeText(context, "Bienvenido, $name", Toast.LENGTH_SHORT).show()
                onLoginSuccess()
            }
        } catch (e: Exception) {
            // Si Google Sign-In no devuelve cuenta (ej. APK de prueba), intentamos leer las cuentas reales
            // del dispositivo; si no hay permiso/cuentas visibles, pedimos al usuario su propio correo.
            try {
                val am = AccountManager.get(context)
                val accounts = am.getAccountsByType("com.google").map { it.name }.filter { it.contains("@") }
                if (accounts.isNotEmpty()) {
                    deviceGoogleAccounts = accounts
                    showAccountPickerDialog = true
                } else {
                    val lastAccount = GoogleSignIn.getLastSignedInAccount(context)
                    if (!lastAccount?.email.isNullOrBlank()) {
                        val photo = lastAccount?.photoUrl?.toString()
                        val email = lastAccount!!.email!!
                        AuthRepository.loginWithGoogle(email, lastAccount.displayName ?: email.substringBefore("@"), photoUrl = photo)
                        Toast.makeText(context, "Sesión iniciada con $email", Toast.LENGTH_SHORT).show()
                        onLoginSuccess()
                    } else {
                        showManualEmailDialog = true
                    }
                }
            } catch (err: Exception) {
                showManualEmailDialog = true
            }
        }
    }

    // DIÁLOGO PARA INGRESAR NOMBRE Y CORREO PROPIO (NUNCA CUENTAS FALSAS NI COMPARTIDAS)
    if (showManualEmailDialog) {
        AlertDialog(
            onDismissRequest = { showManualEmailDialog = false },
            title = {
                Text(
                    text = "Inicia sesión con tu correo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = LexiaPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Ingresa tu nombre y correo personal para guardar tu propio historial de consultas de forma privada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LexiaOnSurfaceVariant
                    )
                    OutlinedTextField(
                        value = manualNameInput,
                        onValueChange = { manualNameInput = it },
                        label = { Text("Tu nombre") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualEmailInput,
                        onValueChange = { manualEmailInput = it },
                        label = { Text("Tu correo electrónico") },
                        placeholder = { Text("ejemplo@correo.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanEmail = manualEmailInput.trim().lowercase()
                        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
                            Toast.makeText(context, "Ingresa un correo electrónico válido", Toast.LENGTH_SHORT).show()
                        } else {
                            val cleanName = manualNameInput.trim().ifBlank { cleanEmail.substringBefore("@") }
                            AuthRepository.loginWithGoogle(cleanEmail, cleanName)
                            showManualEmailDialog = false
                            Toast.makeText(context, "Bienvenido, $cleanName", Toast.LENGTH_SHORT).show()
                            onLoginSuccess()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LexiaPrimary, contentColor = LexiaOnPrimary)
                ) {
                    Text("Continuar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualEmailDialog = false }) {
                    Text("Cancelar", color = LexiaSecondary)
                }
            }
        )
    }

    // DIÁLOGO SELECTOR DE CUENTAS VINCULADAS EN EL CELULAR
    if (showAccountPickerDialog) {
        AlertDialog(
            onDismissRequest = { showAccountPickerDialog = false },
            icon = {
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    modifier = Modifier.size(42.dp),
                    shadowElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("G", fontWeight = FontWeight.Bold, color = Color(0xFF4285F4), fontSize = 24.sp)
                    }
                }
            },
            title = {
                Text(
                    text = "Elige una cuenta de Google",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = LexiaPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Cuentas activas en este dispositivo Android vinculadas a LexIA Asistente Legal:",
                        style = MaterialTheme.typography.bodySmall,
                        color = LexiaOnSurfaceVariant
                    )

                    deviceGoogleAccounts.forEach { email ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = LexiaSurfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val name = email.substringBefore("@").replace(".", " ")
                                        .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                                    AuthRepository.loginWithGoogle(email, name)
                                    showAccountPickerDialog = false
                                    Toast.makeText(context, "Sesión iniciada con $email", Toast.LENGTH_SHORT).show()
                                    onLoginSuccess()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = LexiaPrimaryContainer,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = email.take(1).uppercase(),
                                            fontWeight = FontWeight.Bold,
                                            color = LexiaPrimary,
                                            fontSize = 16.sp
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = email.substringBefore("@").replace(".", " "),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = LexiaOnSurface
                                    )
                                    Text(
                                        text = email,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LexiaSecondary
                                    )
                                }
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LexiaSuccess600, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccountPickerDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LexiaSurface)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Emblema oficial LexIA
        Surface(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.size(84.dp),
            shadowElevation = 8.dp
        ) {
            LexiaLogoMark(
                size = 84.dp,
                cornerRadius = 22.dp
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "LexIA",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = LexiaPrimary
            )
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = LexiaSecondaryContainer
            ) {
                Text(
                    text = "MÉXICO",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = LexiaOnSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Text(
            text = "Asistente Jurídico Inteligente para el Derecho Mexicano",
            style = MaterialTheme.typography.bodyMedium,
            color = LexiaSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
        )

        Spacer(modifier = Modifier.height(36.dp))

        // BOTÓN PRINCIPAL DE GOOGLE AUTH / GMAIL
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            shadowElevation = 3.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, LexiaOutlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clickable {
                    // Iniciar el selector nativo de Google Play Services
                    val signInIntent = googleSignInClient.signInIntent
                    googleSignInLauncher.launch(signInIntent)
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                // Isotipo de Google
                Surface(
                    shape = CircleShape,
                    color = Color.Transparent,
                    modifier = Modifier.size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "G",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = Color(0xFF4285F4)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Continuar con Google (Gmail)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1F1F1F)
                )
            }
        }
    }
}
