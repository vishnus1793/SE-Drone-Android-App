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
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary=Color(0xFF83B9FF), background=Color(0xFF10151E), surface=Color(0xFF1A2330))) { Stark() } }
    }
}

@Composable fun Stark() {
    var tab by remember { mutableIntStateOf(0) }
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
    var camera by remember { mutableStateOf("") }
    var selectedMotor by remember { mutableIntStateOf(1) }
    var simulatedMotor by remember { mutableFloatStateOf(0f) }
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
    Scaffold(bottomBar={ NavigationBar { listOf("Home","Control","Vision","Test","Setup").forEachIndexed { i,n -> NavigationBarItem(selected=tab==i,onClick={tab=i; throttle=0f; yaw=0f; pitch=0f; roll=0f; simulatedMotor=0f},icon={Text(listOf("⌂","⊕","▣","≋","⚙")[i])},label={Text(n)}) } } }) { padding ->
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding).padding(horizontal=18.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(12.dp)); Text("SE",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
            Text("Stark",style=MaterialTheme.typography.headlineLarge); Text(status,style=MaterialTheme.typography.bodySmall)
            when(tab) {
                0 -> { Text("Flight overview",style=MaterialTheme.typography.titleLarge); Drone(motors); Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){ Metric("Ground distance",distance,Modifier.weight(1f)); Metric("Battery","—",Modifier.weight(1f)) }; Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){ Metric("ESP uptime",uptime,Modifier.weight(1f)); Metric("Airframe","X$motors",Modifier.weight(1f)) }; Text("Event log"); history.forEach { Text(it,style=MaterialTheme.typography.bodySmall) }; if(history.isEmpty()) Text("No connection events") }
                1 -> { Text("Flight controls · simulator",style=MaterialTheme.typography.titleLarge); Text("No physical flight commands are transmitted."); Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){ Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){ Stick { x,y -> yaw=x; throttle=-y }; Text("Yaw / throttle") }; Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){ Stick { x,y -> roll=x; pitch=-y }; Text("Roll / pitch") } }; Text("Throttle ${ (throttle.coerceAtLeast(0f)*100).toInt() }% · Yaw ${(yaw*100).toInt()}"); Text("Pitch ${(pitch*100).toInt()} · Roll ${(roll*100).toInt()}"); OutlinedButton(onClick={throttle=0f;yaw=0f;pitch=0f;roll=0f},modifier=Modifier.fillMaxWidth()){Text("Reset controls")}; Text("DISARMED · physical flight unavailable") }
                2 -> { Text("AI Vision",style=MaterialTheme.typography.titleLarge); Card(Modifier.fillMaxWidth().height(180.dp)){ Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Text("Camera not connected")} }; OutlinedTextField(camera,{camera=it},label={Text("Future camera stream URL")},modifier=Modifier.fillMaxWidth(),singleLine=true); Text("Configuration placeholder only. Video decoding and ML inference are not implemented.") }
                3 -> { Text("Motor diagnostics",style=MaterialTheme.typography.titleLarge); Text("Simulation only · ESC output disabled"); (1..motors).forEach { n -> Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selectedMotor==n,{selectedMotor=n;simulatedMotor=0f});Text("Motor %02d".format(n));Spacer(Modifier.weight(1f));Text(if(n==selectedMotor) "${simulatedMotor.toInt()}% (sim)" else "0%") } }; Slider(simulatedMotor,{simulatedMotor=it},valueRange=0f..100f); Button(onClick={simulatedMotor=0f},modifier=Modifier.fillMaxWidth()){Text("Stop simulation")} }
                4 -> { Text("Configuration",style=MaterialTheme.typography.titleLarge); Text("Airframe"); Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){ listOf(4,6).forEach { n -> FilterChip(selected=motors==n,onClick={motors=n;selectedMotor=1;simulatedMotor=0f},label={Text("X$n")}) } }; OutlinedTextField(host,{host=it},label={Text("ESP32 IPv4 address")},singleLine=true,enabled=!monitor,modifier=Modifier.fillMaxWidth()); Button(onClick={monitor=!monitor},modifier=Modifier.fillMaxWidth()){Text(if(monitor) "Disconnect" else "Connect telemetry")}; Text("Join the ESP32 Wi-Fi network in Android settings first. No internet required."); Text("Physical control requires a separately validated flight controller and safety system.") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
@Composable fun Metric(label:String,value:String,modifier:Modifier=Modifier){ Card(modifier){Column(Modifier.padding(14.dp)){Text(label,style=MaterialTheme.typography.labelMedium);Text(value,style=MaterialTheme.typography.titleLarge)}} }
@Composable fun Drone(motors:Int){ Canvas(Modifier.fillMaxWidth().height(190.dp)){val c=center;val r=size.minDimension*.33f; drawCircle(Color(0xFF304358),r*1.35f,c,style=androidx.compose.ui.graphics.drawscope.Stroke(2f)); repeat(motors){i->val a=(i*2*PI/motors+PI/4);val p=c+Offset((cos(a)*r).toFloat(),(sin(a)*r).toFloat());drawLine(Color(0xFF6686A6),c,p,12f);drawCircle(Color(0xFF334C65),r*.35f,p);drawLine(Color(0xFFABC5DE),p-Offset(r*.28f,0f),p+Offset(r*.28f,0f),5f)};drawCircle(Color(0xFF83B9FF),r*.28f,c)} }
@Composable fun Stick(onMove:(Float,Float)->Unit){var pos by remember{mutableStateOf(Offset.Zero)};val callback by rememberUpdatedState(onMove);Canvas(Modifier.fillMaxWidth().aspectRatio(1f).pointerInput(Unit){detectDragGestures(onDragEnd={pos=Offset.Zero;callback(0f,0f)},onDragCancel={pos=Offset.Zero;callback(0f,0f)}){change,_->change.consume();val d=(change.position-Offset(size.width/2f,size.height/2f))/(size.width*.32f);val m=max(1f,d.getDistance());pos=d/m;callback(pos.x,pos.y)}}){val r=size.minDimension*.47f;drawCircle(Color(0xFF243449),r);drawLine(Color(0xFF52677F),center-Offset(r,0f),center+Offset(r,0f));drawLine(Color(0xFF52677F),center-Offset(0f,r),center+Offset(0f,r));drawCircle(Color(0xFF83B9FF),r*.32f,center+pos*(size.width*.32f))} }
