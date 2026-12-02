package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.media.ImageUtils
import com.example.domain.VisionFocusMode
import com.example.domain.VisionLanguage
import com.example.ui.components.GlowingCaptureButton
import com.example.ui.components.LanguagePillToggle
import com.example.ui.components.NeuralBadgeChip
import com.example.ui.components.ScannerReticleOverlay
import com.example.ui.theme.BorderGlowBlue
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlassNavy
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.SurfaceCardNavy
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private const val TAG = "CameraScreen"

@Composable
fun CameraScreen(
    selectedLanguage: VisionLanguage,
    selectedFocusMode: VisionFocusMode,
    historyCount: Int,
    cameraError: String?,
    onSelectLanguage: (VisionLanguage) -> Unit,
    onSelectFocusMode: (VisionFocusMode) -> Unit,
    onImageCaptured: (Bitmap) -> Unit,
    onGalleryUriSelected: (Uri) -> Unit,
    onOpenHistory: () -> Unit,
    onCameraFailure: (String) -> Unit,
    onDismissCameraError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            onCameraFailure(
                if (selectedLanguage == VisionLanguage.TELUGU) {
                    "కెమెరా అనుమతి నిరాకరించబడింది. మీరు గ్యాలరీ నుండి ఫోటోను అప్‌లోడ్ చేయవచ్చు."
                } else {
                    "Camera permission denied. You can still upload any photo from your gallery."
                }
            )
        } else {
            onDismissCameraError()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onGalleryUriSelected(uri)
        }
    }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashEnabled by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var cameraReady by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(flashEnabled, boundCamera) {
        try {
            boundCamera?.cameraControl?.enableTorch(flashEnabled)
        } catch (_: Exception) {
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(hasCameraPermission, lensFacing, lifecycleOwner) {
        var cameraProvider: ProcessCameraProvider? = null
        if (hasCameraPermission) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                try {
                    val provider = future.get()
                    cameraProvider = provider
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()

                    val selector = CameraSelector.Builder()
                        .requireLensFacing(lensFacing)
                        .build()

                    val finalSelector = if (provider.hasCamera(selector)) {
                        selector
                    } else if (provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        null
                    }

                    if (finalSelector == null) {
                        cameraReady = false
                        onCameraFailure("No camera sensor detected on this device. Upload a photo from gallery to scan.")
                        return@addListener
                    }

                    provider.unbindAll()
                    val cam = provider.bindToLifecycle(lifecycleOwner, finalSelector, preview, capture)
                    boundCamera = cam
                    imageCapture = capture
                    cameraReady = true
                    onDismissCameraError()
                } catch (e: Exception) {
                    Log.e(TAG, "Camera initialization failed", e)
                    cameraReady = false
                    onCameraFailure(
                        "Camera preview unavailable (${e.localizedMessage ?: "hardware error"}). Use gallery upload below."
                    )
                }
            }, ContextCompat.getMainExecutor(context))
        }

        onDispose {
            try {
                cameraProvider?.unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
    ) {
        // Live Camera Feed or Futuristic Atmospheric Fallback
        if (hasCameraPermission && cameraReady) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        } else if (hasCameraPermission && cameraError == null) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                ElevatedGlassNavy,
                                MidnightNavy,
                                DeepSpaceNavy
                            )
                        )
                    )
            )
        }

        // Animated Scanning Reticle & HUD Overlay
        ScannerReticleOverlay(isActiveScanning = isCapturing || cameraReady)

        // Top HUD Header
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            DeepSpaceNavy.copy(alpha = 0.86f),
                            DeepSpaceNavy.copy(alpha = 0.45f),
                            Color.Transparent
                        )
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.vision_mode_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (selectedLanguage == VisionLanguage.TELUGU) {
                            "జెమిని మల్టీమోడల్ రియాలిటీ లెన్స్"
                        } else {
                            "GEMINI MULTIMODAL LENS"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan.copy(alpha = 0.85f)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LanguagePillToggle(
                        selectedLanguage = selectedLanguage,
                        onSelect = onSelectLanguage
                    )

                    Surface(
                        shape = CircleShape,
                        color = ElevatedGlassNavy.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, BorderGlowBlue)
                    ) {
                        IconButton(
                            onClick = onOpenHistory,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("history_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (historyCount > 0) {
                                        Badge(
                                            containerColor = NeonPurple,
                                            contentColor = TextPrimary
                                        ) {
                                            Text(historyCount.coerceAtMost(99).toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = stringResource(R.string.open_history),
                                    tint = TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                NeuralBadgeChip(
                    text = when {
                        isCapturing -> if (selectedLanguage == VisionLanguage.TELUGU) "చిత్రాన్ని సేకరిస్తోంది…" else "CAPTURING FRAME…"
                        cameraReady -> if (selectedLanguage == VisionLanguage.TELUGU) "లైవ్ స్కానర్ సిద్ధంగా ఉంది" else "NEURAL LENS ACTIVE"
                        else -> if (selectedLanguage == VisionLanguage.TELUGU) "ఫోటో అప్‌లోడ్ మోడ్" else "UPLOAD OR ENABLE CAMERA"
                    }
                )
            }
        }

        // Center Permission / Camera Error Card when camera feed is not active
        if (!hasCameraPermission || (!cameraReady && cameraError != null)) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MidnightNavy.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, BorderGlowBlue),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 460.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(ElectricBlue.copy(alpha = 0.18f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideocamOff,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Text(
                        text = if (!hasCameraPermission) {
                            stringResource(R.string.camera_permission_title)
                        } else {
                            "Camera Unavailable"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = cameraError ?: stringResource(R.string.camera_permission_rationale),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (!hasCameraPermission) {
                            Button(
                                onClick = {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = DeepSpaceNavy
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("grant_camera_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.grant_camera_access),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            border = BorderStroke(1.dp, ElectricCyan),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gallery_fallback_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.upload_from_gallery))
                        }
                    }
                }
            }
        }

        // Dismissible Camera Error Toast Banner (when camera was ready or gallery decode failed)
        AnimatedVisibility(
            visible = cameraError != null && hasCameraPermission && cameraReady,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfaceCardNavy.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, CoralError.copy(alpha = 0.7f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = cameraError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismissCameraError,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss error",
                            tint = TextSecondary
                        )
                    }
                }
            }
        }

        // Bottom Control Dock
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            DeepSpaceNavy.copy(alpha = 0.78f),
                            DeepSpaceNavy.copy(alpha = 0.96f)
                        )
                    )
                )
                .navigationBarsPadding()
                .padding(bottom = 16.dp, top = 16.dp)
        ) {
            // Vision Focus Modes
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(VisionFocusMode.entries) { mode ->
                    val selected = mode == selectedFocusMode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFocusMode(mode) },
                        label = {
                            Text(
                                text = if (selectedLanguage == VisionLanguage.TELUGU) mode.labelTe else mode.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = ElevatedGlassNavy.copy(alpha = 0.8f),
                            labelColor = TextSecondary,
                            selectedContainerColor = ElectricBlue.copy(alpha = 0.35f),
                            selectedLabelColor = ElectricCyan
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = BorderGlowBlue,
                            selectedBorderColor = ElectricCyan
                        ),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("focus_mode_${mode.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Primary Camera Action Row: Gallery | Glowing Shutter | Flash & Switch
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 24.dp)
            ) {
                // Gallery Upload via Android Photo Picker (Zero Storage Permissions)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = ElevatedGlassNavy.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, BorderGlowBlue)
                    ) {
                        IconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("gallery_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = stringResource(R.string.upload_from_gallery),
                                tint = ElectricCyan
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (selectedLanguage == VisionLanguage.TELUGU) "గ్యాలరీ" else "Gallery",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                // Glowing Futuristic Shutter
                GlowingCaptureButton(
                    enabled = hasCameraPermission && cameraReady && imageCapture != null,
                    isCapturing = isCapturing,
                    contentDesc = stringResource(R.string.capture_photo),
                    onClick = {
                        val capture = imageCapture ?: return@GlowingCaptureButton
                        isCapturing = true
                        capture.takePicture(
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    try {
                                        val bitmap = ImageUtils.imageProxyToBitmap(image)
                                        if (bitmap != null) {
                                            onImageCaptured(bitmap)
                                        } else {
                                            onCameraFailure("Failed to process captured frame.")
                                        }
                                    } finally {
                                        image.close()
                                        isCapturing = false
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    Log.e(TAG, "Capture failed", exception)
                                    isCapturing = false
                                    onCameraFailure(
                                        "Capture failed: ${exception.localizedMessage ?: "Camera error"}"
                                    )
                                }
                            }
                        )
                    }
                )

                // Flash + Camera Switch Controls
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = if (flashEnabled) ElectricCyan.copy(alpha = 0.2f) else ElevatedGlassNavy.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, if (flashEnabled) ElectricCyan else BorderGlowBlue)
                    ) {
                        IconButton(
                            onClick = { flashEnabled = !flashEnabled },
                            enabled = cameraReady && lensFacing == CameraSelector.LENS_FACING_BACK,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("flash_button")
                        ) {
                            Icon(
                                imageVector = if (flashEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = stringResource(R.string.toggle_flash),
                                tint = if (flashEnabled) ElectricCyan else TextSecondary
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = ElevatedGlassNavy.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, BorderGlowBlue)
                    ) {
                        IconButton(
                            onClick = {
                                flashEnabled = false
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            },
                            enabled = cameraReady,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("switch_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cameraswitch,
                                contentDescription = stringResource(R.string.switch_camera),
                                tint = TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
