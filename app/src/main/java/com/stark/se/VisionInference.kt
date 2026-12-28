package com.stark.se

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.DataType
import ai.onnxruntime.*
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class VisionInference {
    private interface Engine : AutoCloseable { fun predict(bitmap: Bitmap): String }
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val busy = AtomicBoolean(false)
    private var engine: Engine? = null
    private var closed = false
    private var generation = 0
    private var last = 0L
    var ready by mutableStateOf(false); private set
    var loading by mutableStateOf(false); private set
    var modelStatus by mutableStateOf("No model selected"); private set
    var installed by mutableStateOf(emptyList<String>()); private set
    private fun dir(c: Context) = File(c.filesDir,"models").apply { mkdirs() }
    private fun prefs(c: Context) = c.getSharedPreferences("ai_models", Context.MODE_PRIVATE)
    private fun refresh(c: Context) { installed = dir(c).listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }?.map { it.name }?.sorted() ?: emptyList() }
    fun restore(c: Context) { refresh(c); prefs(c).getString("active",null)?.let { if(it in installed) select(c,it) } }
    private fun copy(input: InputStream, file: File) { input.use { source -> file.outputStream().use { out -> val b=ByteArray(65536); var total=0L; while(true){ val n=source.read(b); if(n<0) break; total+=n; require(total<=128L*1024*1024){"Model exceeds 128 MiB"}; out.write(b,0,n) } } } }
    private fun activate(c: Context, name: String, obtain: ((File)->Unit)? = null) {
        if(closed || loading) return
        loading=true; ready=false; modelStatus="Preparing $name…"; val token=++generation
        worker.execute {
            val file=File(dir(c),name); val temp=File(dir(c),"$name.part")
            var candidate: Engine?=null
            try {
                if(obtain!=null) { obtain(temp); candidate=open(c,temp,name); require(temp.renameTo(file)){"Cannot save model"} }
                else candidate=open(c,file,name)
                engine?.close(); engine=candidate; candidate=null
                prefs(c).edit().putString("active",name).apply()
                main.post { if(!closed && token==generation){ refresh(c); ready=true; loading=false; modelStatus="$name · On-device" } }
            } catch(e:Exception) { candidate?.close(); temp.delete(); main.post { if(!closed && token==generation){ refresh(c); loading=false; ready=false; modelStatus="Model error: ${e.message}" } } }
        }
    }
    fun load(c:Context,uri:Uri):String {
        val raw=c.contentResolver.query(uri,null,null,null,null)?.use { q -> if(q.moveToFirst()) q.getString(q.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null } ?: "model"
        val name=raw.replace(Regex("[^A-Za-z0-9._-]"),"_")
        if(name.substringAfterLast('.').lowercase() !in listOf("tflite","onnx")){modelStatus="Unsupported format: export PT to ONNX or TFLite"; return modelStatus}
        activate(c,name){ file -> copy(c.contentResolver.openInputStream(uri) ?: error("Cannot read model"),file) }; return "Loading"
    }
    fun download(c:Context) = activate(c,"efficientdet-lite0.detector.tflite") { file ->
        val connection=java.net.URL("https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/int8/1/efficientdet_lite0.tflite").openConnection() as java.net.HttpURLConnection
        try { connection.connectTimeout=15000; connection.readTimeout=30000; require(connection.responseCode==200){"HTTP ${connection.responseCode}"}; copy(connection.inputStream,file) } finally { connection.disconnect() }
    }
    fun select(c:Context,name:String){ if(name in installed) activate(c,name) }
    fun delete(c:Context,name:String){ if(closed || loading || name !in installed)return; if(prefs(c).getString("active",null)==name){ready=false; generation++; modelStatus="No model selected"; prefs(c).edit().remove("active").apply(); worker.execute{engine?.close();engine=null}}; File(dir(c),name).delete(); refresh(c) }
    private fun pixels(bitmap:Bitmap,w:Int,h:Int):IntArray { val scaled=Bitmap.createScaledBitmap(bitmap,w,h,true); return IntArray(w*h).also { scaled.getPixels(it,0,w,0,0,w,h); if(scaled!==bitmap)scaled.recycle() } }
    private fun score(values:FloatArray):String { val i=values.indices.maxByOrNull{values[it]} ?: error("Empty output"); return "Class $i · score %.3f".format(values[i]) }
    private fun open(c:Context,file:File,name:String):Engine {
        if(name=="efficientdet-lite0.detector.tflite") {
            val buffer=ByteBuffer.allocateDirect(file.length().toInt()).order(ByteOrder.nativeOrder()); buffer.put(file.readBytes()); buffer.rewind()
            val options=ObjectDetector.ObjectDetectorOptions.builder().setBaseOptions(BaseOptions.builder().setModelAssetBuffer(buffer).build()).setMaxResults(5).setScoreThreshold(0.5f).build()
            val detector=ObjectDetector.createFromOptions(c,options)
            return object:Engine { override fun predict(bitmap:Bitmap):String { val image=BitmapImageBuilder(bitmap).build(); try { return detector.detect(image).detections().joinToString("\n"){d->d.categories().joinToString { "${it.categoryName()} · %.0f%%".format(it.score()*100) }}.ifBlank{"No objects detected"} } finally {image.close()} }; override fun close(){detector.close()} }
        }
        if(name.endsWith(".onnx",true)) {
            val env=OrtEnvironment.getEnvironment(); val session=OrtSession.SessionOptions().use { env.createSession(file.absolutePath,it) }
            try {
                require(session.inputInfo.size==1 && session.outputInfo.size==1)
                val entry=session.inputInfo.entries.first(); val info=entry.value.info as TensorInfo; val a=info.shape; val o=session.outputInfo.values.first().info as TensorInfo
                require(info.type==OnnxJavaType.FLOAT && o.type==OnnxJavaType.FLOAT && a.size==4 && a[0]==1L && a[1]==3L && a[2] in 1L..1024L && a[3] in 1L..1024L && o.shape.size==2 && o.shape[0]==1L && o.shape[1] in 1L..10000L){"Requires fixed NCHW float RGB classifier"}
                val h=a[2].toInt();val w=a[3].toInt()
                return object:Engine { override fun predict(bitmap:Bitmap):String { val p=pixels(bitmap,w,h); val f=FloatArray(p.size*3); for(i in p.indices){f[i]=(p[i] shr 16 and 255)/255f; f[i+p.size]=(p[i] shr 8 and 255)/255f;f[i+2*p.size]=(p[i] and 255)/255f}; return OnnxTensor.createTensor(env,FloatBuffer.wrap(f),a).use { t -> session.run(mapOf(entry.key to t)).use { r -> score((r[0].value as Array<*>)[0] as FloatArray) } } };override fun close(){session.close()} }
            } catch(e:Exception){session.close();throw e}
        }
        val b=ByteBuffer.allocateDirect(file.length().toInt()).order(ByteOrder.nativeOrder());b.put(file.readBytes());b.rewind();val m=Interpreter(b)
        try { val i=m.getInputTensor(0);val o=m.getOutputTensor(0);val a=i.shape();val z=o.shape();require(m.inputTensorCount==1 && m.outputTensorCount==1 && i.dataType()==DataType.FLOAT32 && o.dataType()==DataType.FLOAT32 && a.size==4 && a[0]==1 && a[1] in 1..1024 && a[2] in 1..1024 && a[3]==3 && z.size==2 && z[0]==1 && z[1] in 1..10000){"Requires NHWC float RGB classifier"}
            return object:Engine { override fun predict(bitmap:Bitmap):String { val p=pixels(bitmap,a[2],a[1]);val input=ByteBuffer.allocateDirect(p.size*12).order(ByteOrder.nativeOrder());for(v in p){input.putFloat((v shr 16 and 255)/255f);input.putFloat((v shr 8 and 255)/255f);input.putFloat((v and 255)/255f)};input.rewind();val out=Array(1){FloatArray(z[1])};m.run(input,out);return score(out[0]) };override fun close(){m.close()} }
        }catch(e:Exception){m.close();throw e}
    }
    fun submit(bitmap:Bitmap,result:(String)->Unit){val now=android.os.SystemClock.elapsedRealtime();if(closed || !ready || now-last<750 || !busy.compareAndSet(false,true))return;last=now;val token=generation;worker.execute{val start=android.os.SystemClock.elapsedRealtime();val msg=try{(engine?:error("No model")).predict(bitmap)+" · ${android.os.SystemClock.elapsedRealtime()-start} ms"}catch(e:Exception){"Inference failed: ${e.message}"}finally{busy.set(false)};main.post{if(!closed && token==generation)result(msg)}}}
    fun close(){closed=true;generation++;worker.execute{engine?.close();engine=null};worker.shutdown()}
}
