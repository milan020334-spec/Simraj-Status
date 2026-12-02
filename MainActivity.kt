package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.preferences.LocalPrefsStore
import com.example.data.repository.SocietyRepository
import com.example.ui.auth.AuthUiState
import com.example.ui.auth.AuthViewModel
import com.example.ui.auth.SignInScreen
import com.example.ui.screens.MainAppScaffold
import com.example.ui.theme.GharFaloTheme
import com.example.ui.viewmodel.SocietyViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GharFaloTheme {
                GharFaloAppRoot()
            }
        }
    }
}

@Composable
private fun GharFaloAppRoot() {
    val context = LocalContext.current
    val appContext = context.applicationContext

    val repository = remember(appContext) { SocietyRepository(appContext) }
    val prefsStore = remember(appContext) { LocalPrefsStore(appContext) }

    val authViewModel: AuthViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AuthViewModel(repository) }
        }
    )

    LaunchedEffect(Unit) {
        authViewModel.attemptAutoSignIn(context)
    }

    val authState by authViewModel.authState.collectAsStateWithLifecycle()
    val isSigningIn by authViewModel.isSigningIn.collectAsStateWithLifecycle()
    val errorMessage by authViewModel.errorMessage.collectAsStateWithLifecycle()

    when (val state = authState) {
        AuthUiState.Loading -> {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                        Text(
                            text = "એપ્લિકેશન લોડ થઈ રહી છે...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        AuthUiState.SignedOut -> {
            SignInScreen(
                isSigningIn = isSigningIn,
                errorMessage = errorMessage,
                onGoogleSignInClick = { authViewModel.signInWithGoogle(context) },
            )
        }

        is AuthUiState.SignedIn -> {
            val uid = state.user.uid
            val fallbackName = state.user.displayName?.takeIf { it.isNotBlank() }
                ?: state.user.email?.substringBefore("@").orEmpty().ifBlank { "સભ્ય" }
            key(uid, state.isRealAdmin) {
                val societyViewModel: SocietyViewModel = viewModel(
                    key = "${uid}_${state.isRealAdmin}",
                    factory = viewModelFactory {
                        initializer {
                            SocietyViewModel(
                                uid = uid,
                                userDisplayName = fallbackName,
                                isRealAdmin = state.isRealAdmin,
                                repository = repository,
                                prefsStore = prefsStore,
                            )
                        }
                    }
                )
                MainAppScaffold(
                    viewModel = societyViewModel,
                    onSignOut = { authViewModel.signOut(context) },
                )
            }
        }
    }
}
