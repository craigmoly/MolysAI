package com.example

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.configureAppCheck
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.remote.FirestoreStudioRepository
import com.example.ui.AuthScreen
import com.example.ui.StudioScreen
import com.example.ui.theme.MolysTheme
import com.example.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    private var oauthReturnSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)
        handleOAuthReturn(intent)

        enableEdgeToEdge()
        setContent {
            MolysTheme {
                MolysAppRoot(oauthReturnSignal = oauthReturnSignal)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthReturn(intent)
    }

    private fun handleOAuthReturn(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "molysai" && (data.host == "github" || data.host == "google-drive")) {
            oauthReturnSignal++
        }
    }
}

@Composable
private fun MolysAppRoot(oauthReturnSignal: Int) {
    val authFlow = remember { Firebase.auth.authStateFlow() }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    if (currentUser == null) {
        AuthScreen(
            onAuthSuccess = {
                // Navigation reacts to Firebase.auth.authStateFlow() automatically.
            }
        )
    } else {
        val user = currentUser!!
        key(user.uid) {
            val app = LocalContext.current.applicationContext as Application
            val credentialManager = remember(app) { CredentialManager.create(app) }
            val scope = rememberCoroutineScope()
            val firestoreRepo = remember(user.uid, app) {
                val databaseId = app.getString(R.string.firestore_database_id)
                FirestoreStudioRepository(
                    db = FirebaseFirestore.getInstance(databaseId),
                    auth = Firebase.auth
                )
            }
            val studioViewModel: StudioViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        StudioViewModel(
                            app = app,
                            cloudRepo = firestoreRepo,
                            currentUserId = user.uid
                        )
                    }
                }
            )
            StudioScreen(
                viewModel = studioViewModel,
                userDisplayName = user.displayName,
                userEmail = user.email,
                oauthReturnSignal = oauthReturnSignal,
                onSignOut = {
                    signOut(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }
    }
}
