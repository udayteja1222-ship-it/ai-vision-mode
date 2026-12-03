package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.util.Size
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.media.ImageUtils
import com.example.domain.LiveSessionStatus
import com.example.domain.LiveVisionUiState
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
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val TAG = "CameraScreen"
private const val LIVE_FRAME_INTERVAL_MS = 1000L

@Composable
fun CameraScreen(
    selectedLanguage: VisionLanguage,
    selectedFocusMode: VisionFocusMode,
    historyCount: Int,
    cameraError: String?,
    liveState: LiveVisionUiState,
    onSelectLanguage: (VisionLanguage) -> Unit,
    onSelectFocusMode: (VisionFocusMode) -> Unit,
    onImageCaptured: (Bitmap) -> Unit,
    onGalleryUriSelected: (Uri) -> Unit,
    onOpenHistory: () -> Unit,
    onCameraFailure: (String) -> Unit,
    onDismissCameraError: () -> Unit,
    onStartLiveConversation: () -> Unit,
    onEndLiveConversation: () -> Unit,
    onToggleLiveMute: () -> Unit,
    onToggleLivePause: () -> Unit,
    onToggleLiveVideoStreaming: () -> Unit,
    onLiveCameraAvailabilityChanged: (Boolean) -> Unit,
    onLiveCameraFrame: (ByteArray) -> Unit,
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
    var cameraPermissionPermanentlyDenied by remember { mutableStateOf(false) }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var audioPermissionBanner by remember { mutableStateOf<String?>(null) }
    var cameraRetryTrigger by remember { mutableIntStateOf(0) }

    // Re-check permissions when returning from System Settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val camGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                hasCameraPermission = camGranted
                if (camGranted) {
                    cameraPermissionPermanentlyDenied = false
                    onDismissCameraError()
                }
                hasAudioPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasAudioPermission) {
                    audioPermissionBanner = null
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            onLiveCameraAvailabilityChanged(false)
            val activity = context.findActivity()
            val canShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
            cameraPermissionPermanentlyDenied = !canShowRationale
            onCameraFailure(
                if (selectedLanguage == VisionLanguage.TELUGU) {
                    "కెమెరా అనుమతి నిరాకరించబడింది. లైవ్ కెమెరా కోసం సెట్టింగ్స్ నుండి అనుమతి ఇవ్వండి లేదా గ్యాలరీ నుండి ఫోటోను అప్‌లోడ్ చేయండి."
                } else {
                    "Camera permission denied. Enable camera access or upload any photo from your gallery."
                }
            )
        } else {
            cameraPermissionPermanentlyDenied = false
            onDismissCameraError()
        }
    }

    val audioPermissionForLiveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            audioPermissionBanner = null
            onStartLiveConversation()
        } else {
            audioPermissionBanner = if (selectedLanguage == VisionLanguage.TELUGU) {
                "లైవ్ వాయిస్ సంభాషణ కోసం మైక్రోఫోన్ అనుమతి అవసరం."
            } else {
                "Microphone permission is required for live Gemini voice conversation."
            }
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
    var isPreviewStreaming by remember { mutableStateOf(false) }
    var canSwitchCamera by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val latestLiveState by rememberUpdatedState(liveState)
    val latestOnLiveFrame by rememberUpdatedState(onLiveCameraFrame)
    val latestLanguage by rememberUpdatedState(selectedLanguage)

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(flashEnabled, boundCamera, hasFlashUnit) {
        try {
            if (hasFlashUnit) {
                boundCamera?.cameraControl?.enableTorch(flashEnabled)
            }
        } catch (_: Exception) {
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    // Observe PreviewView real streaming status and attach tap-to-focus
    DisposableEffect(previewView, lifecycleOwner) {
        val streamObserver = androidx.lifecycle.Observer<PreviewView.StreamState> { state ->
            isPreviewStreaming = state == PreviewView.StreamState.STREAMING
        }
        previewView.previewStreamState.observe(lifecycleOwner, streamObserver)

        @SuppressLint("ClickableViewAccessibility")
        val touchListener = android.view.View.OnTouchListener { view, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                val cam = boundCamera
                if (cam != null) {
                    val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                    val action = FocusMeteringAction.Builder(
                        point,
                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                    ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                    if (cam.cameraInfo.isFocusMeteringSupported(action)) {
                        cam.cameraControl.startFocusAndMetering(action)
                    }
                }
                view.performClick()
            }
            true
        }
        previewView.setOnTouchListener(touchListener)

        onDispose {
            previewView.previewStreamState.removeObserver(streamObserver)
            previewView.setOnTouchListener(null)
        }
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    DisposableEffect(hasCameraPermission, lensFacing, lifecycleOwner, liveState.isActive, cameraRetryTrigger) {
        var isDisposed = false
        var cameraProvider: ProcessCameraProvider? = null
        var boundCameraInfo: androidx.camera.core.CameraInfo? = null
        var cameraStateObserver: androidx.lifecycle.Observer<CameraState>? = null

        if (hasCameraPermission) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (isDisposed) return@addListener
                try {
                    val provider = future.get()
                    if (isDisposed) return@addListener
                    cameraProvider = provider

                    val hasBack = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                    val hasFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    val availableInfos = provider.availableCameraInfos
                    canSwitchCamera = (hasBack && hasFront) || availableInfos.size > 1

                    val requestedSelector = CameraSelector.Builder()
                        .requireLensFacing(lensFacing)
                        .build()

                    val finalSelector = when {
                        provider.hasCamera(requestedSelector) -> requestedSelector
                        hasBack -> {
                            lensFacing = CameraSelector.LENS_FACING_BACK
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                        hasFront -> {
                            lensFacing = CameraSelector.LENS_FACING_FRONT
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        }
                        availableInfos.isNotEmpty() -> availableInfos.first().cameraSelector
                        else -> null
                    }

                    if (finalSelector == null) {
                        cameraReady = false
                        hasFlashUnit = false
                        onLiveCameraAvailabilityChanged(false)
                        onCameraFailure(
                            if (latestLanguage == VisionLanguage.TELUGU) {
                                "ఈ పరికరంలో కెమెరా సెన్సార్ కనుగొనబడలేదు. గ్యాలరీ నుండి ఫోటోను అప్‌లోడ్ చేయండి."
                            } else {
                                "No camera detected on this device or emulator. Upload a photo from your gallery to analyze."
                            }
                        )
                        return@addListener
                    }

                    provider.unbindAll()

                    val previewResolutionSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .build()

                    val preview = Preview.Builder()
                        .setResolutionSelector(previewResolutionSelector)
                        .build()
                        .also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }

                    val cam: Camera = if (liveState.isActive) {
                        val analysisResolutionSelector = ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(640, 480),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                )
                            )
                            .build()

                        var lastSentTimestamp = 0L
                        val imageAnalysis = ImageAnalysis.Builder()
                            .setResolutionSelector(analysisResolutionSelector)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                            .build()
                            .also { analysis ->
                                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                    try {
                                        val now = System.currentTimeMillis()
                                        val state = latestLiveState
                                        if (
                                            state.isActive &&
                                            !state.isPaused &&
                                            state.isVideoStreamingEnabled &&
                                            (now - lastSentTimestamp) >= LIVE_FRAME_INTERVAL_MS
                                        ) {
                                            val jpeg = ImageUtils.imageAnalysisProxyToJpeg(imageProxy)
                                            if (jpeg != null) {
                                                lastSentTimestamp = now
                                                latestOnLiveFrame(jpeg)
                                            }
                                        }
                                    } finally {
                                        imageProxy.close()
                                    }
                                }
                            }

                        imageCapture = null
                        try {
                            provider.bindToLifecycle(lifecycleOwner, finalSelector, preview, imageAnalysis)
                        } catch (bindEx: IllegalArgumentException) {
                            Log.w(TAG, "Preview+ImageAnalysis unsupported on hardware, falling back to Preview", bindEx)
                            provider.bindToLifecycle(lifecycleOwner, finalSelector, preview)
                        }
                    } else {
                        val captureResolutionSelector = ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                            .build()

                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .setResolutionSelector(captureResolutionSelector)
                            .build()
                        imageCapture = capture
                        try {
                            provider.bindToLifecycle(lifecycleOwner, finalSelector, preview, capture)
                        } catch (bindEx: IllegalArgumentException) {
                            Log.w(TAG, "Preview+ImageCapture unsupported on hardware, falling back to Preview", bindEx)
                            imageCapture = null
                            provider.bindToLifecycle(lifecycleOwner, finalSelector, preview)
                        }
                    }

                    boundCamera = cam
                    hasFlashUnit = cam.cameraInfo.hasFlashUnit()
                    if (!hasFlashUnit && flashEnabled) {
                        flashEnabled = false
                    }

                    val observer = androidx.lifecycle.Observer<CameraState> { camState ->
                        val error = camState.error
                        if (error != null) {
                            val msg = mapCameraStateError(error.code, latestLanguage)
                            Log.e(TAG, "CameraState error code=${error.code}: $msg")
                            cameraReady = false
                            onLiveCameraAvailabilityChanged(false)
                            onCameraFailure(msg)
                        } else if (camState.type == CameraState.Type.OPEN) {
                            cameraReady = true
                            onLiveCameraAvailabilityChanged(true)
                            onDismissCameraError()
                        }
                    }
                    boundCameraInfo = cam.cameraInfo
                    cameraStateObserver = observer
                    cam.cameraInfo.cameraState.observe(lifecycleOwner, observer)

                    cameraReady = true
                    onLiveCameraAvailabilityChanged(true)
                    onDismissCameraError()
                } catch (e: Exception) {
                    Log.e(TAG, "Camera initialization failed", e)
                    cameraReady = false
                    hasFlashUnit = false
                    onLiveCameraAvailabilityChanged(false)
                    onCameraFailure(
                        if (latestLanguage == VisionLanguage.TELUGU) {
                            "కెమెరా ప్రివ్యూ అందుబాటులో లేదు (${e.localizedMessage ?: "హార్డ్‌వేర్ లోపం"}). గ్యాలరీ నుండి ఫోటోను అప్‌లోడ్ చేయండి."
                        } else {
                            "Camera preview unavailable (${e.localizedMessage ?: "hardware error"}). Check emulator/device camera or upload from gallery."
                        }
                    )
                }
            }, ContextCompat.getMainExecutor(context))
        } else {
            cameraReady = false
            isPreviewStreaming = false
            hasFlashUnit = false
            onLiveCameraAvailabilityChanged(false)
        }

        onDispose {
            isDisposed = true
            try {
                cameraStateObserver?.let { obs ->
                    boundCameraInfo?.cameraState?.removeObserver(obs)
                }
            } catch (_: Exception) {
            }
            try {
                cameraProvider?.unbindAll()
            } catch (_: Exception) {
            }
            boundCamera = null
        }
    }

    val startLiveClick = {
        val currentAudioGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasAudioPermission = currentAudioGranted
        if (currentAudioGranted) {
            audioPermissionBanner = null
            onStartLiveConversation()
        } else {
            audioPermissionForLiveLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val switchLensClick = {
        if (canSwitchCamera) {
            flashEnabled = false
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
    ) {
        // Real-time CameraX PreviewView stays mounted whenever permission is granted
        if (hasCameraPermission) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("camera_preview_view")
            )
        }

        // Solid dark backdrop only when permission is missing or camera hardware failed
        if (!hasCameraPermission || (!cameraReady && cameraError != null)) {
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
        ScannerReticleOverlay(
            isActiveScanning = isCapturing || isPreviewStreaming || cameraReady || (liveState.isActive && liveState.status == LiveSessionStatus.SPEAKING)
        )

        if (liveState.isActive) {
            // Unified Real-Time Camera + Gemini Live Voice Overlay
            LiveConversationOverlay(
                liveState = liveState,
                selectedLanguage = selectedLanguage,
                canSwitchCamera = cameraReady && canSwitchCamera,
                onSelectLanguage = onSelectLanguage,
                onToggleMute = onToggleLiveMute,
                onTogglePause = onToggleLivePause,
                onToggleVideoStreaming = onToggleLiveVideoStreaming,
                onSwitchCamera = switchLensClick,
                onRetryConnection = { startLiveClick() },
                onEndSession = onEndLiveConversation
            )
        } else {
            // Standard Camera Scan & Live Entry HUD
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
                    val lensLabel = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                        if (selectedLanguage == VisionLanguage.TELUGU) "ఫ్రంట్" else "FRONT"
                    } else {
                        if (selectedLanguage == VisionLanguage.TELUGU) "బ్యాక్" else "REAR"
                    }
                    NeuralBadgeChip(
                        text = when {
                            isCapturing -> if (selectedLanguage == VisionLanguage.TELUGU) "చిత్రాన్ని సేకరిస్తోంది…" else "CAPTURING FRAME…"
                            cameraReady || isPreviewStreaming ->
                                if (selectedLanguage == VisionLanguage.TELUGU) "లైవ్ కెమెరా ($lensLabel)" else "LIVE CAMERA • $lensLabel"
                            hasCameraPermission && cameraError == null ->
                                if (selectedLanguage == VisionLanguage.TELUGU) "కెమెరా ప్రారంభమవుతోంది…" else "INITIALIZING CAMERA…"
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
                        .testTag("camera_unavailable_card")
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
                                if (cameraPermissionPermanentlyDenied) {
                                    Button(
                                        onClick = {
                                            val settingsIntent = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null)
                                            )
                                            context.startActivity(settingsIntent)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricCyan,
                                            contentColor = DeepSpaceNavy
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("open_camera_settings_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Settings,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Open Settings", fontWeight = FontWeight.Bold)
                                    }
                                } else {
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
                            } else {
                                Button(
                                    onClick = {
                                        onDismissCameraError()
                                        cameraRetryTrigger++
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = DeepSpaceNavy
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("retry_camera_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry Camera", fontWeight = FontWeight.Bold)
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

            // Dismissible Camera or Microphone Error Toast Banner (keeps live preview visible)
            val bannerText = audioPermissionBanner ?: if (hasCameraPermission && cameraReady) cameraError else null
            AnimatedVisibility(
                visible = bannerText != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceCardNavy.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, CoralError.copy(alpha = 0.7f)),
                    modifier = Modifier.testTag("camera_error_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = bannerText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                if (audioPermissionBanner != null) {
                                    audioPermissionBanner = null
                                } else {
                                    onDismissCameraError()
                                }
                            },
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
                    .padding(bottom = 16.dp, top = 12.dp)
            ) {
                // Prominent Unified Live AI Voice + Camera Launch Button
                Button(
                    onClick = { startLiveClick() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = TextPrimary
                    ),
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .height(48.dp)
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    ElectricBlue.copy(alpha = 0.85f),
                                    NeonPurple.copy(alpha = 0.85f)
                                )
                            ),
                            shape = RoundedCornerShape(50)
                        )
                        .testTag("start_live_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 20.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (selectedLanguage == VisionLanguage.TELUGU) {
                                "లైవ్ AI వాయిస్ సంభాషణ"
                            } else {
                                "Start Live Voice + Camera"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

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

                Spacer(modifier = Modifier.height(14.dp))

                // Primary Camera Action Row: Gallery | Glowing Shutter | Flash & Switch
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .padding(horizontal = 24.dp)
                ) {
                    // Gallery Upload via Android Photo Picker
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
                                enabled = cameraReady && hasFlashUnit,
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
                                onClick = switchLensClick,
                                enabled = cameraReady && canSwitchCamera,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("switch_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = stringResource(R.string.switch_camera),
                                    tint = if (cameraReady && canSwitchCamera) TextPrimary else TextSecondary.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun mapCameraStateError(errorCode: Int, language: VisionLanguage): String {
    val isTe = language == VisionLanguage.TELUGU
    return when (errorCode) {
        CameraState.ERROR_CAMERA_IN_USE,
        CameraState.ERROR_MAX_CAMERAS_IN_USE ->
            if (isTe) "కెమెరా ప్రస్తుతం మరొక యాప్‌లో ఉపయోగించబడుతోంది. దయచేసి మళ్లీ ప్రయత్నించండి."
            else "Camera is currently in use by another app. Close it and tap Retry Camera."
        CameraState.ERROR_CAMERA_DISABLED ->
            if (isTe) "పరికర విధానాల వల్ల కెమెరా నిలిపివేయబడింది."
            else "Camera access is disabled by device policy."
        CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED ->
            if (isTe) "డూ నాట్ డిస్టర్బ్ మోడ్ వల్ల కెమెరా ప్రారంభం కాలేదు."
            else "Camera cannot open while Do Not Disturb restricts hardware."
        CameraState.ERROR_STREAM_CONFIG,
        CameraState.ERROR_CAMERA_FATAL_ERROR,
        CameraState.ERROR_OTHER_RECOVERABLE_ERROR ->
            if (isTe) "కెమెరా స్ట్రీమ్ ప్రారంభించలేకపోయాము. మళ్లీ ప్రయత్నించండి లేదా గ్యాలరీ ఫోటో వాడండి."
            else "Unable to start camera stream on this hardware. Tap Retry Camera or upload a photo."
        else ->
            if (isTe) "కెమెరా లోపం ఏర్పడింది ($errorCode)."
            else "Camera hardware error ($errorCode). Tap Retry Camera or upload a photo."
    }
}
