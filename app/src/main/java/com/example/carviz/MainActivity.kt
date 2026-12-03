package com.example.carviz

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.carviz.ui.CarVisualizerScreen
import com.example.carviz.ui.PlayerViewModel
import com.example.carviz.ui.theme.CarVisualizerTheme

class MainActivity : ComponentActivity() {
    private val viewModel: PlayerViewModel by viewModels()

    private val audioPermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun requiredPermissions(): Array<String> = buildList {
        add(audioPermission)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        setContent {
            val context = LocalContext.current
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val audioGranted = results[audioPermission] == true ||
                    ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
                viewModel.onPermissionStatusChanged(audioGranted)
            }

            LaunchedEffect(Unit) {
                val audioGranted = ContextCompat.checkSelfPermission(
                    context,
                    audioPermission,
                ) == PackageManager.PERMISSION_GRANTED
                viewModel.onPermissionStatusChanged(audioGranted)
                if (!audioGranted) {
                    permissionLauncher.launch(requiredPermissions())
                }
            }

            CarVisualizerTheme {
                val noMusicMsg = context.getString(R.string.empty_library_title)
                CarVisualizerScreen(
                    uiState = uiState,
                    onPlayAllClick = { viewModel.playAll(noMusicMsg) },
                    onRequestPermissionClick = { permissionLauncher.launch(requiredPermissions()) },
                    onRefreshLibraryClick = { viewModel.refreshLibrary() },
                    onTrackClick = { viewModel.playTrack(it) },
                    onTogglePlayPause = { viewModel.togglePlayPause() },
                    onPreviousClick = { viewModel.skipToPrevious() },
                    onNextClick = { viewModel.skipToNext() },
                    onSeekTo = { viewModel.seekTo(it) },
                    onStatusMessageConsumed = { viewModel.consumeStatusMessage() },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.connectController()
    }

    override fun onStop() {
        viewModel.disconnectController()
        super.onStop()
    }
}
