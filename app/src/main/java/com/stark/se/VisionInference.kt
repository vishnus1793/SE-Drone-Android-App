package com.stark.se

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.DataType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf

// Supports float RGB classifiers normalized to [0,1], not detection/LLM models.
class VisionInference {
    private val worker = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)
    private val main = Handler(Looper.getMainLooper())
    private var engine: Interpreter? = null
    private var closed = false
    private var generation = 0
    private var last = 0L
    var ready by mutableStateOf(false)
        private set
    var modelStatus by mutableStateOf("No model selected")
        private set
    fun load(context: Context, uri: Uri): String {
        if (closed) return "Engine closed"
        ready = false
        modelStatus = "Loading model…"
        val token = ++generation
        worker.execute {
            var candidate: Interpreter? = null
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream(); val chunk = ByteArray(8192)
                    while (true) { val n = input.read(chunk); if (n < 0) break; require(out.size() + n <= 64 * 1024 * 1024); out.write(chunk,0,n) }; out.toByteArray()
                } ?: error("Cannot open model")
                val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply { put(bytes); rewind() }
                val model = Interpreter(buffer); candidate = model
                val i = model.getInputTensor(0); val o = model.getOutputTensor(0); val a = i.shape(); val b = o.shape()
                require(model.inputTensorCount == 1 && model.outputTensorCount == 1 && i.dataType() == DataType.FLOAT32 && o.dataType() == DataType.FLOAT32 && a.size == 4 && a[0] == 1 && a[1] in 1..1024 && a[2] in 1..1024 && a[3] == 3 && b.size == 2 && b[0] == 1 && b[1] in 1..10000)
                engine?.close(); engine = model; candidate = null
                main.post { if (!closed && token == generation) { ready = true; modelStatus = "Model loaded" } }
            } catch (e: Exception) { candidate?.close(); main.post { if (!closed && token == generation) { ready = false; modelStatus = "Model invalid or unsupported" } } }
        }
        return "Loading model · unsupported models cannot enable AI"
    }
    fun submit(bitmap: Bitmap, result: (String) -> Unit) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (closed || !ready || now-last < 750 || !busy.compareAndSet(false,true)) return
        last = now; val token = generation
        worker.execute {
            val message = try {
                val m = engine ?: error("No model"); val a = m.getInputTensor(0).shape(); val n = m.getOutputTensor(0).shape()[1]
                val scaled = Bitmap.createScaledBitmap(bitmap,a[2],a[1],true)
                val pixels = IntArray(a[1]*a[2]); scaled.getPixels(pixels,0,a[2],0,0,a[2],a[1])
                val input = ByteBuffer.allocateDirect(pixels.size*12).order(ByteOrder.nativeOrder())
                for (pixel in pixels) { input.putFloat((pixel shr 16 and 255)/255f); input.putFloat((pixel shr 8 and 255)/255f); input.putFloat((pixel and 255)/255f) }; input.rewind()
                val output = Array(1){FloatArray(n)}; m.run(input,output)
                val scores = output[0]; val best = scores.indices.maxByOrNull { scores[it] } ?: 0
                "Class $best · score ${"%.3f".format(scores[best])}"
            } catch (e: Exception) { "Inference failed: ${e.javaClass.simpleName}" }
            finally { busy.set(false) }
            main.post { if (!closed && token == generation) result(message) }
        }
    }
    fun close() { closed = true; generation++; worker.execute { engine?.close(); engine = null }; worker.shutdown() }
}
