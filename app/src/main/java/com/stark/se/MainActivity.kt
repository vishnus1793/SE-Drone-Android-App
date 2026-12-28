package com.stark.se

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlin.math.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary=Color(0xFF83B9FF), background=Color(0xFF10151E), surface=Color(0xFF1A2330))) { var opening by rememberSaveable { mutableStateOf(true) }; if (opening) DroneStartup { opening = false } else Stark() } }
    }
}

@Composable fun Stark() {
    var tab by remember { mutableIntStateOf(0) }
    val cameraState = rememberSaveableStateHolder()
    val ai = remember { VisionInference() }
    val aiContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(ai) { ai.restore(aiContext) }
    DisposableEffect(ai) { onDispose { ai.close() } }
    var motors by remember { mutableIntStateOf(4) }
    var host by remember { mutableStateOf("192.168.4.1") }
    var connected by remember { mutableStateOf(false) }
    var monitor by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Offline") }
    var distance by remember { mutableStateOf("—") }
    var uptime by remember { mutableStateOf("—") }
    var throttle by remember { mutableFloatStateOf(0f) }
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    var roll by remember { mutableFloatStateOf(0f) }
    var selectedMotor by remember { mutableIntStateOf(1) }
    var motorSpeeds by rememberSaveable { mutableStateOf(FloatArray(6)) }
    val simulatedMotor = motorSpeeds[selectedMotor - 1]
    var history by remember { mutableStateOf(listOf<String>()) }
    LaunchedEffect(monitor,host) {
        connected=false; distance="—"; uptime="—"
        if (!monitor) { status="Offline"; return@LaunchedEffect }
        while (true) {
            try {
                val data=StarkLink(host).telemetry()
                if (!connected) history=(listOf("ESP32 connected")+history).take(30)
                connected=true; status="ESP32 online · telemetry only"
                distance=if(data.isNull("distance_cm")) "—" else "${data.optDouble("distance_cm")} cm"
                uptime="${data.optLong("uptime_s")} s"
            } catch(e: CancellationException) { throw e } catch(e: Exception) {
                if(connected) history=(listOf("Connection lost")+history).take(30)
                connected=false; status="Unavailable: ${e.message ?: "network error"}"; distance="—"; uptime="—"
            }
            delay(1000)
        }
    }
    Scaffold(bottomBar={ StarkNavigation(tab) { i -> tab=i; throttle=0f; yaw=0f; pitch=0f; roll=0f } }) { padding ->
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding).padding(horizontal=18.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(8.dp))
            when(tab) {
                0 -> { Text("Overview",style=MaterialTheme.typography.titleLarge); Text(status,style=MaterialTheme.typography.bodySmall); AnimatedOverviewDrone(motors, selectedMotor, motorSpeeds); Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){ Metric("Ground distance",distance,Modifier.weight(1f)); Metric("Battery","—",Modifier.weight(1f)) }; Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){ Metric("ESP uptime",uptime,Modifier.weight(1f)); Metric("Airframe","X$motors",Modifier.weight(1f)) } }
                1 -> cameraState.SaveableStateProvider("camera") { VisionScreen(ai, compact = true) }
                2 -> cameraState.SaveableStateProvider("camera") { VisionScreen(ai) }
                3 -> {
                    Text("Motor Test",style=MaterialTheme.typography.headlineSmall)
                    Text("Simulation only · ESC output disabled",style=MaterialTheme.typography.bodySmall)
                    AnimatedOverviewDrone(motors, selectedMotor, motorSpeeds)
                    (1..motors).chunked(if(motors==4) 4 else 3).forEach { group ->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            group.forEach { n ->
                                OutlinedButton(onClick={selectedMotor=n},modifier=Modifier.weight(1f),
                                    contentPadding=PaddingValues(vertical=10.dp),
                                    shape=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                    colors=ButtonDefaults.outlinedButtonColors(containerColor=if(selectedMotor==n) Color(0xFF087DEB) else Color(0xFF151E2C),contentColor=Color.White)) {
                                    Column(horizontalAlignment=Alignment.CenterHorizontally) { Text("M%02d".format(n)); Text("${motorSpeeds[n-1].toInt()}%",style=MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                    }
                    Card(Modifier.fillMaxWidth(),shape=androidx.compose.foundation.shape.RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF151F2E))) { Column(Modifier.padding(20.dp)) {
                        Text("Motor %02d".format(selectedMotor),style=MaterialTheme.typography.titleMedium,color=Color(0xFFAAB8CA))
                        Text("${simulatedMotor.toInt()}%",style=MaterialTheme.typography.displaySmall)
                        Slider(simulatedMotor,{ value -> motorSpeeds=motorSpeeds.copyOf().apply { this[selectedMotor-1]=value } },valueRange=0f..100f)
                    } }
                    OutlinedButton(onClick={motorSpeeds=FloatArray(6)},modifier=Modifier.fillMaxWidth().height(54.dp),shape=androidx.compose.foundation.shape.RoundedCornerShape(16.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Color(0xFF69AFFF))){Text("■   Stop Simulation",color=Color(0xFF69AFFF))}
                }
                4 -> { Text("Setup",style=MaterialTheme.typography.titleLarge); Text(status,style=MaterialTheme.typography.bodySmall); Text("Airframe"); Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){ listOf(4,6).forEach { n -> FilterChip(selected=motors==n,onClick={if(motors!=n){motors=n;selectedMotor=1;motorSpeeds=FloatArray(6)}},label={Text("X$n")}) } }; OutlinedTextField(host,{host=it},label={Text("ESP32 IPv4 address")},singleLine=true,enabled=!monitor,modifier=Modifier.fillMaxWidth()); Button(onClick={monitor=!monitor},modifier=Modifier.fillMaxWidth()){Text(if(monitor) "Disconnect" else "Connect telemetry")}; Text("Join the ESP32 Wi-Fi network in Android settings first. No internet required."); AiModelSettings(ai); Text("Physical control requires a separately validated flight controller and safety system.") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
@Composable fun Metric(label:String,value:String,modifier:Modifier=Modifier){ Card(modifier){Column(Modifier.padding(14.dp)){Text(label,style=MaterialTheme.typography.labelMedium);Text(value,style=MaterialTheme.typography.titleLarge)}} }
@Composable fun Drone(motors:Int){ Canvas(Modifier.fillMaxWidth().height(190.dp)){val c=center;val r=size.minDimension*.33f; drawCircle(Color(0xFF304358),r*1.35f,c,style=androidx.compose.ui.graphics.drawscope.Stroke(2f)); repeat(motors){i->val a=(i*2*PI/motors+PI/4);val p=c+Offset((cos(a)*r).toFloat(),(sin(a)*r).toFloat());drawLine(Color(0xFF6686A6),c,p,12f);drawCircle(Color(0xFF334C65),r*.35f,p);drawLine(Color(0xFFABC5DE),p-Offset(r*.28f,0f),p+Offset(r*.28f,0f),5f)};drawCircle(Color(0xFF83B9FF),r*.28f,c)} }
@Composable fun Stick(onMove:(Float,Float)->Unit){var pos by remember{mutableStateOf(Offset.Zero)};val callback by rememberUpdatedState(onMove);Canvas(Modifier.fillMaxWidth().aspectRatio(1f).pointerInput(Unit){detectDragGestures(onDragEnd={pos=Offset.Zero;callback(0f,0f)},onDragCancel={pos=Offset.Zero;callback(0f,0f)}){change,_->change.consume();val d=(change.position-Offset(size.width/2f,size.height/2f))/(size.width*.32f);val m=max(1f,d.getDistance());pos=d/m;callback(pos.x,pos.y)}}){val r=size.minDimension*.47f;drawCircle(Color(0xFF243449),r);drawLine(Color(0xFF52677F),center-Offset(r,0f),center+Offset(r,0f));drawLine(Color(0xFF52677F),center-Offset(0f,r),center+Offset(0f,r));drawCircle(Color(0xFF83B9FF),r*.32f,center+pos*(size.width*.32f))} }
