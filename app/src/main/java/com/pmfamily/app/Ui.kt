package com.pmfamily.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState

private val Blue = Color(0xFF1D5FB4)
private val Bg = Color(0xFFF3F5F9)
private val Red = Color(0xFFC62828)

@Composable
fun PMFamilyApp(vm: MainViewModel, onAskUnlock: () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(primary = Blue, background = Bg, surface = Color.White)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
            val state by vm.state.collectAsState()
            val busy by vm.busy.collectAsState()
            val error by vm.error.collectAsState()
            val notes by vm.notes.collectAsState()

            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(20.dp)
            ) {
                when (val s = state) {
                    UiState.Loading -> Centered { CircularProgressIndicator() }
                    UiState.SignedOut -> LoginScreen(busy, error, vm::login)
                    is UiState.RecoverySetup -> RecoverySetupScreen(s.code, busy, error, vm::confirmRecoverySaved)
                    UiState.RecoveryEntry -> RecoveryEntryScreen(busy, error, vm::submitRecoveryCode, vm::forgetThisPhone)
                    UiState.Locked -> LockedScreen(error, onAskUnlock, vm::signOut)
                    UiState.Unlocked -> HomeScreen(vm.username, notes, error, vm::addNote, vm::lock, vm::signOut, vm::forgetThisPhone)
                }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) { content() }
}

@Composable
private fun ErrorText(error: String?) {
    if (error != null) {
        Spacer(Modifier.height(8.dp))
        Text(error, color = Red, fontSize = 14.sp)
    }
}

@Composable
private fun LoginScreen(busy: Boolean, error: String?, onLogin: (String, String) -> Unit) {
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        Text("PM Family", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Blue)
        Text("Private space for our family", color = Color.Gray)
        Spacer(Modifier.height(28.dp))
        OutlinedTextField(
            value = user, onValueChange = { user = it },
            label = { Text("Username") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = pass, onValueChange = { pass = it },
            label = { Text("Password") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        ErrorText(error)
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { onLogin(user, pass) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp) else Text("Sign in") }
    }
}

@Composable
private fun RecoverySetupScreen(code: String, busy: Boolean, error: String?, onSaved: () -> Unit) {
    var checked by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Your recovery code", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Write this code on paper now. Keep the paper in a safe place.")
        Spacer(Modifier.height(16.dp))
        Surface(shape = RoundedCornerShape(12.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
            Text(
                code, modifier = Modifier.padding(20.dp), fontFamily = FontFamily.Monospace,
                fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "If you lose this phone, this code is the ONLY way to open your data on a new phone. " +
                "Nobody can reset it for you, not even the admin. Do not take a photo of it. Do not send it in chat.",
            color = Red, fontSize = 14.sp
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(checked = checked, onCheckedChange = { checked = it })
            Text("I wrote the code on paper")
        }
        ErrorText(error)
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onSaved, enabled = checked && !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp) else Text("Continue") }
    }
}

@Composable
private fun RecoveryEntryScreen(
    busy: Boolean, error: String?, onSubmit: (String) -> Unit, onForget: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
        Text("New phone", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Type the recovery code from your paper (24 letters and numbers).")
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = code, onValueChange = { code = it },
            label = { Text("Recovery code") }, modifier = Modifier.fillMaxWidth()
        )
        ErrorText(error)
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { onSubmit(code) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp) else Text("Open my data") }
        TextButton(onClick = onForget) { Text("Cancel and sign out") }
    }
}

@Composable
private fun LockedScreen(error: String?, onUnlock: () -> Unit, onSignOut: () -> Unit) {
    Centered {
        Text("PM Family is locked", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onUnlock, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Unlock") }
        ErrorText(error)
        TextButton(onClick = onSignOut) { Text("Sign out") }
    }
}

@Composable
private fun HomeScreen(
    username: String,
    notes: List<String>,
    error: String?,
    onAdd: (String) -> Unit,
    onLock: () -> Unit,
    onSignOut: () -> Unit,
    onForget: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Hello, $username", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Phase 1 test: your data is locked and synced", color = Color.Gray, fontSize = 13.sp)
            }
            TextButton(onClick = onLock) { Text("Lock") }
        }
        Spacer(Modifier.height(16.dp))
        Text("Test notes (encrypted on this phone before they go to Google)", fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text("Write a note") }, singleLine = true, modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.size(8.dp))
            Button(onClick = { onAdd(text); text = "" }) { Text("Add") }
        }
        ErrorText(error)
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(notes) { n ->
                Surface(shape = RoundedCornerShape(12.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Text(n, modifier = Modifier.padding(14.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            OutlinedButton(onClick = onSignOut) { Text("Sign out") }
            OutlinedButton(
                onClick = onForget,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Red)
            ) { Text("Forget this phone") }
        }
    }
}
