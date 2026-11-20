package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.studio.AnimaStudioScreen
import com.example.ui.theme.AnimaStudioTheme
import com.example.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        try {
            configureAppCheck(this, intent)
        } catch (_: Exception) {
        }

        // STEP 2: Enable Edge-to-Edge and render Compose workspace
        enableEdgeToEdge()
        setContent {
            AnimaStudioTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val auth = remember {
        try {
            Firebase.auth
        } catch (_: Exception) {
            null
        }
    }
    var currentUser by remember { mutableStateOf(auth?.currentUser) }

    var isGuestMode by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    DisposableEffect(auth) {
        val currentAuth = auth ?: return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
            if (firebaseAuth.currentUser != null) {
                isGuestMode = false
            }
        }
        currentAuth.addAuthStateListener(listener)
        onDispose {
            currentAuth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null && !isGuestMode) {
        AuthScreen(
            onAuthSuccess = {
                isGuestMode = false
                currentUser = auth?.currentUser
            },
            onSkip = {
                isGuestMode = true
            }
        )
    } else {
        val isOfflineGuest = user == null
        val uid = user?.uid ?: "guest_offline"
        key(uid) {
            val studioViewModel: StudioViewModel = viewModel(
                key = uid,
                factory = StudioViewModel.provideFactory(
                    currentUserId = uid,
                    isGuestMode = isOfflineGuest
                )
            )
            AnimaStudioScreen(
                viewModel = studioViewModel,
                onSignOut = {
                    if (isOfflineGuest) {
                        isGuestMode = false
                    } else {
                        scope.launch {
                            withContext(NonCancellable) {
                                try {
                                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                                } catch (e: Exception) {
                                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                                } finally {
                                    isGuestMode = false
                                    auth?.signOut()
                                }
                            }
                        }
                    }
                }
            )
        }
    }
}

