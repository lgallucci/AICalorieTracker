package com.lgallucci.aicalorietracker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.UUID

@Composable
fun CalorieTrackerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingCaptureUri by rememberSaveable { mutableStateOf<String?>(null) }
    var photoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var analysis by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var isAnalyzing by remember { mutableStateOf(false) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            photoUri = pendingCaptureUri
            analysis = null
            error = null
        }
    }

    fun openCamera() {
        try {
            val uri = context.newImageUri()
            pendingCaptureUri = uri.toString()
            takePicture.launch(uri)
        } catch (exception: IOException) {
            error = "Could not create a photo file: ${exception.message}"
        }
    }

    val requestCameraPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                openCamera()
            } else {
                error = "Camera permission is required to take a meal photo."
            }
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI Calorie Tracker") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Take a clear overhead photo of a meal, then ask Claude for a calorie estimate.",
                style = MaterialTheme.typography.bodyLarge,
            )

            if (photoUri != null) {
                AsyncImage(
                    model = Uri.parse(photoUri),
                    contentDescription = "Captured meal",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    contentScale = ContentScale.Fit,
                )
            }

            Button(
                onClick = {
                    if (
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA,
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        openCamera()
                    } else {
                        requestCameraPermission.launch(Manifest.permission.CAMERA)
                    }
                },
                enabled = !isAnalyzing,
            ) {
                Text(if (photoUri == null) "Take meal photo" else "Retake photo")
            }

            if (photoUri != null) {
                OutlinedButton(
                    onClick = {
                        val capturedUri = photoUri ?: return@OutlinedButton
                        isAnalyzing = true
                        error = null
                        analysis = null
                        scope.launch {
                            runCatching {
                                AnalysisClient.analyze(context, Uri.parse(capturedUri))
                            }.onSuccess {
                                analysis = it
                            }.onFailure {
                                error = it.message ?: "Analysis failed."
                            }
                            isAnalyzing = false
                        }
                    },
                    enabled = !isAnalyzing,
                ) {
                    Text("Analyze calories")
                }
            }

            if (isAnalyzing) {
                CircularProgressIndicator()
                Text("Analyzing the meal…")
            }

            error?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            analysis?.let {
                Text(
                    text = it,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

private fun Context.newImageUri(): Uri {
    val imageDirectory = File(cacheDir, "images").apply { mkdirs() }
    val imageFile = File(imageDirectory, "${UUID.randomUUID()}.jpg")
    if (!imageFile.createNewFile()) {
        throw IOException("Unable to reserve an image file")
    }
    return FileProvider.getUriForFile(
        this,
        "${applicationContext.packageName}.fileprovider",
        imageFile,
    )
}

