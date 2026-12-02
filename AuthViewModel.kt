package com.example.ui.auth

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.repository.SocietyRepository
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AuthUiState {
    data object Loading : AuthUiState
    data object SignedOut : AuthUiState
    data class SignedIn(
        val user: FirebaseUser,
        val isRealAdmin: Boolean,
    ) : AuthUiState
}

class AuthViewModel(
    private val repository: SocietyRepository,
) : ViewModel() {

    private val auth: FirebaseAuth = repository.auth

    private val _authState = MutableStateFlow<AuthUiState>(AuthUiState.Loading)
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var hasAttemptedAutoSignIn = false

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val user = firebaseAuth.currentUser
        if (user == null) {
            if (_authState.value !is AuthUiState.Loading) {
                _authState.value = AuthUiState.SignedOut
            }
        } else {
            refreshUserSession(user)
        }
    }

    init {
        auth.addAuthStateListener(authListener)
    }

    override fun onCleared() {
        super.onCleared()
        auth.removeAuthStateListener(authListener)
    }

    private fun refreshUserSession(user: FirebaseUser) {
        viewModelScope.launch {
            repository.ensureUserProfile(user)
            val admin = repository.checkIsAdmin(user)
            if (auth.currentUser?.uid == user.uid) {
                _authState.value = AuthUiState.SignedIn(user = user, isRealAdmin = admin)
                _isSigningIn.value = false
                _errorMessage.value = null
            }
        }
    }

    fun attemptAutoSignIn(context: Context) {
        if (hasAttemptedAutoSignIn) return
        hasAttemptedAutoSignIn = true

        val existing = auth.currentUser
        if (existing != null) {
            refreshUserSession(existing)
            return
        }

        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            Log.w("Auth", "default_web_client_id missing during auto sign-in: ${e.message}")
            _authState.value = AuthUiState.SignedOut
            return
        }

        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        viewModelScope.launch {
            try {
                val result = credentialManager.getCredential(context, request)
                val cred = result.credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val authResult = auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    val signedInUser = authResult.user
                    if (signedInUser != null) {
                        refreshUserSession(signedInUser)
                    } else {
                        _authState.value = AuthUiState.SignedOut
                    }
                } else {
                    _authState.value = AuthUiState.SignedOut
                }
            } catch (e: Exception) {
                Log.d("Auth", "Silent auto sign-in skipped: ${e.javaClass.simpleName}")
                if (auth.currentUser == null) {
                    _authState.value = AuthUiState.SignedOut
                }
            }
        }
    }

    fun signInWithGoogle(context: Context) {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            _errorMessage.value = "Google લૉગિન સેટઅપ ઉપલબ્ધ નથી (default_web_client_id)."
            return
        }

        _isSigningIn.value = true
        _errorMessage.value = null

        val credentialManager = CredentialManager.create(context)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        viewModelScope.launch {
            try {
                val result = credentialManager.getCredential(context, request)
                val cred = result.credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val authResult = auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    val user = authResult.user
                    if (user != null) {
                        refreshUserSession(user)
                    } else {
                        _isSigningIn.value = false
                        _errorMessage.value = "Google લૉગિન પૂર્ણ થઈ શક્યું નથી."
                    }
                } else {
                    _isSigningIn.value = false
                    _errorMessage.value = "અમાન્ય લૉગિન પ્રકાર મળ્યો છે."
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                _isSigningIn.value = false
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In failed", e)
                _isSigningIn.value = false
                _errorMessage.value = e.localizedMessage
                    ?: "Google લૉગિન પૂર્ણ થઈ શક્યું નથી. કૃપા કરીને ફરી પ્રયાસ કરો."
            }
        }
    }

    fun signOut(context: Context) {
        val credentialManager = CredentialManager.create(context)
        viewModelScope.launch {
            withContext(NonCancellable) {
                // Transition UI to SignedOut first so uid-keyed ViewModels tear down listeners cleanly
                _authState.value = AuthUiState.SignedOut
                _isSigningIn.value = false
                _errorMessage.value = null
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    auth.signOut()
                }
            }
        }
    }
}
