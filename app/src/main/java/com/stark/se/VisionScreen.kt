package com.stark.se

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

@Composable fun VisionScreen(ai: VisionInference, compact: Boolean = false) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var foreground by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ -> foreground = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var source by rememberSaveable { mutableStateOf("Rear") }
    var mjpeg by rememberSaveable { mutableStateOf("http://192.168.4.2:81/stream") }
    var rtsp by rememberSaveable { mutableStateOf("rtsp://192.168.1.100:554/stream") }
    var running by rememberSaveable { mutableStateOf(false) }
    var status by remember { mutableStateOf("Disconnected") }
    var permitted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permitted = granted; running = granted; status = if (granted) "Connecting" else "Camera permission denied"
    }
    Text(if (compact) "Camera" else "AI Vision", style = MaterialTheme.typography.titleLarge)
    var aiEnabled by rememberSaveable { mutableStateOf(false) }
    var prediction by remember { mutableStateOf("Waiting for frame") }
    val activeAI = !compact && aiEnabled && ai.ready && running && foreground
    LaunchedEffect(activeAI, source) { if (activeAI) prediction = "Waiting for frame" }
    val analyze: (Bitmap) -> Unit = { bitmap -> if (activeAI) ai.submit(bitmap) { prediction = it } }
    listOf(listOf("Rear", "Front", "USB"), listOf("ESP32-CAM", "RTSP")).forEach { group ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            group.forEach { name -> FilterChip(selected = source == name, onClick = { running = false; source = name; status = "Disconnected" }, label = { Text(name) }) }
        }
    }
    if (source == "ESP32-CAM") OutlinedTextField(mjpeg, { mjpeg = it }, enabled = !running, label = { Text("MJPEG URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    if (source == "RTSP") OutlinedTextField(rtsp, { rtsp = it }, enabled = !running, label = { Text("RTSP URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    Card(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
        if (running && foreground) {
            when (source) {
                "ESP32-CAM" -> MjpegPreview(mjpeg, analyze) { status = it }
                "RTSP" -> RtspPreview(rtsp, analyze) { status = it }
                else -> if (permitted) LocalPreview(source, analyze) { status = it }
            }
        } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Camera not connected") }
    }
    Text(if (running && !foreground) "Paused" else status)
    Button(modifier = Modifier.fillMaxWidth(), onClick = {
        if (running) { running = false; status = "Disconnected" }
        else if (source in listOf("Rear", "Front", "USB")) {
            permitted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            if (!permitted) permission.launch(Manifest.permission.CAMERA) else { running = true; status = "Connecting" }
        } else { running = true; status = "Connecting" }
    }) { Text(if (running) "Disconnect" else "Connect camera") }
    if (source == "USB") Text("Requires an external camera exposed by Android Camera2. Raw USB UVC devices are not supported by this build.")
    if (!compact) {
        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("AI mode", modifier = Modifier.weight(1f)); Switch(aiEnabled, { aiEnabled = it }, enabled = ai.ready) }
            Text(if (ai.ready) "Model ready" else "Select a model in Setup", style = MaterialTheme.typography.bodySmall)
            Text(if (!ai.ready) ai.modelStatus else if (aiEnabled) prediction else "Model loaded · AI off", style = MaterialTheme.typography.bodyMedium)
        } }
    }
}

@Composable private fun LocalPreview(source: String, frame: (Bitmap) -> Unit, status: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    val report by rememberUpdatedState(status)
    val deliver by rememberUpdatedState(frame)
    LaunchedEffect(view) { while (isActive) { view.bitmap?.let { deliver(it) }; delay(750) } }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
    DisposableEffect(source, owner, view) {
        val future = ProcessCameraProvider.getInstance(context)
        var disposed = false
        var provider: ProcessCameraProvider? = null
        var preview: Preview? = null
        val observer = androidx.lifecycle.Observer<PreviewView.StreamState> { state -> if (!disposed) report(if (state == PreviewView.StreamState.STREAMING) "Live" else "Waiting for frames") }
        view.previewStreamState.observe(owner, observer)
        future.addListener({
            if (!disposed) try {
                val p = future.get(); provider = p
                val selector = CameraSelector.Builder().requireLensFacing(when(source) { "Front" -> CameraSelector.LENS_FACING_FRONT; "USB" -> 2; else -> CameraSelector.LENS_FACING_BACK }).build()
                if (!p.hasCamera(selector)) report("Camera unavailable on this device")
                else {
                    val useCase = Preview.Builder().build(); preview = useCase
                    useCase.setSurfaceProvider(view.surfaceProvider)
                    p.bindToLifecycle(owner, selector, useCase)
                }
            } catch (e: Exception) { report("Camera unavailable: ${e.javaClass.simpleName}") }
        }, ContextCompat.getMainExecutor(context))
        onDispose { disposed = true; view.previewStreamState.removeObserver(observer); preview?.let { provider?.unbind(it) } }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable private fun RtspPreview(url: String, frame: (Bitmap) -> Unit, status: (String) -> Unit) {
    val context = LocalContext.current
    val report by rememberUpdatedState(status)
    val player = remember(url) { ExoPlayer.Builder(context).build() }
    val texture = remember { android.view.TextureView(context) }
    val deliver by rememberUpdatedState(frame)
    AndroidView(factory = { texture }, modifier = Modifier.fillMaxSize())
    LaunchedEffect(texture) { while (isActive) { if (texture.isAvailable) texture.bitmap?.let { deliver(it) }; delay(750) } }
    DisposableEffect(player, url) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { report(when(state) { Player.STATE_READY -> "Live"; Player.STATE_BUFFERING -> "Buffering"; Player.STATE_ENDED -> "Stream ended"; else -> "Connecting" }) }
            override fun onPlayerError(error: PlaybackException) { report("RTSP error: ${error.errorCodeName}") }
        }
        player.setVideoTextureView(texture)
        player.addListener(listener)
        try {
            require(url.startsWith("rtsp://", true))
            player.setMediaSource(RtspMediaSource.Factory().setForceUseRtpTcp(true).createMediaSource(MediaItem.fromUri(url)))
            player.prepare(); player.playWhenReady = true
        } catch (e: Exception) { report("Invalid or unsupported RTSP URL") }
        onDispose { player.clearVideoTextureView(texture); player.removeListener(listener); player.release() }
    }
}

@Composable private fun MjpegPreview(url: String, onFrame: (Bitmap) -> Unit, status: (String) -> Unit) {
    val deliver by rememberUpdatedState(onFrame)
    var frame by remember(url) { mutableStateOf<Bitmap?>(null) }
    val report by rememberUpdatedState(status)
    LaunchedEffect(url) {
        try {
            withContext(Dispatchers.IO) {
                val endpoint = URL(url); require(endpoint.protocol in listOf("http", "https"))
                val connection = endpoint.openConnection() as HttpURLConnection
                connection.connectTimeout = 5000; connection.readTimeout = 5000
                try {
                    connection.inputStream.buffered().use { input ->
                        var previous = -1
                        var jpeg: ByteArrayOutputStream? = null
                        while (isActive) {
                            val b = input.read(); if (b == -1) error("Stream ended")
                            if (jpeg == null) {
                                if (previous == 255 && b == 216) jpeg = ByteArrayOutputStream().apply { write(255); write(216) }
                            } else {
                                jpeg.write(b)
                                if (jpeg.size() > 4 * 1024 * 1024) error("Frame too large")
                                if (previous == 255 && b == 217) {
                                    val bytes = jpeg.toByteArray(); jpeg = null
                                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                                    if (options.outWidth in 1..4096 && options.outHeight in 1..4096) {
                                        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                        if (bitmap != null) withContext(Dispatchers.Main) { frame = bitmap; report("Live"); deliver(bitmap) }
                                    }
                                }
                            }
                            previous = b
                        }
                    }
                } finally { connection.disconnect() }
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { report("MJPEG connection failed: ${e.javaClass.simpleName}") }
    }
    val bitmap = frame
    if (bitmap != null) Image(bitmap.asImageBitmap(), contentDescription = "Live camera", modifier = Modifier.fillMaxSize())
    else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Waiting for video") }
}

@Composable fun AiModelSettings(ai: VisionInference) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) ai.load(context, uri)
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("AI models", style = MaterialTheme.typography.titleMedium)
            Text(ai.modelStatus)
            Text("Download once · Run offline", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { ai.download(context) }, enabled = !ai.loading, modifier = Modifier.fillMaxWidth()) { Text("Download EfficientDet Lite0") }
            OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !ai.loading, modifier = Modifier.fillMaxWidth()) { Text("Import local model") }
            Text("TFLite / ONNX float RGB classifiers; EfficientDet Lite0 detector. PT checkpoints require export.", style = MaterialTheme.typography.bodySmall)
            ai.installed.forEach { name ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f))
                    TextButton(onClick = { ai.select(context, name) }, enabled = !ai.loading) { Text("Use") }
                    TextButton(onClick = { ai.delete(context, name) }, enabled = !ai.loading) { Text("Delete") }
                }
            }
        }
    }
}
