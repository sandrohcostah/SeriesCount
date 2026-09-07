package com.example.cronometroseries.presentation

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.wear.compose.material.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try { createNotificationChannel() } catch (e: Exception) {}

        setContent {
            // Mantém tela ligada
            val currentActivity = LocalContext.current as? ComponentActivity
            DisposableEffect(Unit) {
                try { currentActivity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } catch (e: Exception) {}
                onDispose {
                    try { currentActivity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } catch (e: Exception) {}
                }
            }

            CronometroTheme {
                AppLogic(context = this)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Cronômetro Treino"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel("TREINO_WATCH_CHANNEL", name, importance).apply {
                description = "Avisa o fim do descanso"
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
}

enum class AppState { CONFIG, EXERCITANDO, DESCANSANDO, FINISHED }

@Composable
fun AppLogic(context: Context) {
    // --- NOVO: Bloco que pede permissão automaticamente ---
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            Log.d("Cronometro", "Permissão de notificação: $isGranted")
        }
    )

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    // -----------------------------------------------------

    // Configurações
    var numSeries by remember { mutableIntStateOf(3) }
    var minutos by remember { mutableIntStateOf(1) }
    var segundos by remember { mutableIntStateOf(0) }

    // Estado
    var serieAtual by remember { mutableIntStateOf(1) }
    var tempoTotalSegundos by remember { mutableLongStateOf(60L) }
    var tempoRestante by remember { mutableLongStateOf(0L) }
    var estadoAtual by remember { mutableStateOf(AppState.CONFIG) }

    var timer: CountDownTimer? by remember { mutableStateOf(null) }

    fun avancarParaProximaSerie() {
        if (serieAtual < numSeries) {
            serieAtual++
            estadoAtual = AppState.EXERCITANDO
        } else {
            estadoAtual = AppState.FINISHED
        }
    }

    fun alarmeFimDescanso() {
        try {
            // Vibração
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vibratorManager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator.hasVibrator()) {
                val pattern = longArrayOf(0, 500, 200, 500, 200, 500)
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        } catch (e: Exception) {}

        try {
            // Notificação
            val builder = NotificationCompat.Builder(context, "TREINO_WATCH_CHANNEL")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Descanso finalizado!")
                .setContentText("Descanso série $serieAtual terminou")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL) // Importante para som/vibração padrão
                .setAutoCancel(true)

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(99, builder.build())
        } catch (e: Exception) {
            Log.e("Cronometro", "Erro notificação: ${e.message}")
        }
    }

    fun iniciarDescanso() {
        timer?.cancel()
        timer = object : CountDownTimer(tempoTotalSegundos * 1000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                tempoRestante = millisUntilFinished / 1000
            }

            override fun onFinish() {
                tempoRestante = 0
                alarmeFimDescanso()
                avancarParaProximaSerie()
            }
        }.start()
        estadoAtual = AppState.DESCANSANDO
    }

    fun pularDescanso() {
        timer?.cancel()
        avancarParaProximaSerie()
    }

    Scaffold(timeText = { TimeText() }) {
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colors.background),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (estadoAtual) {
                AppState.CONFIG -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp)
                    ) {
                        Spacer(modifier = Modifier.height(20.dp))
                        Text("Configurar", style = MaterialTheme.typography.caption2, color = MaterialTheme.colors.secondary)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CompactButton(onClick = { if(numSeries > 1) numSeries-- }) { Icon(Icons.Default.Remove, "-") }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("$numSeries Séries", style = MaterialTheme.typography.body2)
                            Spacer(modifier = Modifier.width(4.dp))
                            CompactButton(onClick = { numSeries++ }) { Icon(Icons.Default.Add, "+") }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CompactButton(onClick = { if(minutos > 0) minutos-- }) { Icon(Icons.Default.Remove, "-") }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("$minutos Min", style = MaterialTheme.typography.body2)
                            Spacer(modifier = Modifier.width(4.dp))
                            CompactButton(onClick = { minutos++ }) { Icon(Icons.Default.Add, "+") }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CompactButton(onClick = { if(segundos >= 10) segundos -= 10 }) { Icon(Icons.Default.Remove, "-") }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("${segundos}s", style = MaterialTheme.typography.body2)
                            Spacer(modifier = Modifier.width(4.dp))
                            CompactButton(onClick = { if(segundos < 50) segundos += 10 }) { Icon(Icons.Default.Add, "+") }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val total = (minutos * 60) + segundos
                                tempoTotalSegundos = if (total > 0) total.toLong() else 10L
                                serieAtual = 1
                                estadoAtual = AppState.EXERCITANDO
                            },
                            modifier = Modifier.fillMaxWidth(0.9f),
                            colors = ButtonDefaults.primaryButtonColors()
                        ) { Icon(Icons.Default.PlayArrow, "Iniciar") }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                AppState.EXERCITANDO -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Série $serieAtual / $numSeries", style = MaterialTheme.typography.title3, color = MaterialTheme.colors.secondary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Faça o exercício...", style = MaterialTheme.typography.body2)
                        Spacer(modifier = Modifier.height(15.dp))
                        Chip(
                            onClick = {
                                tempoRestante = tempoTotalSegundos
                                iniciarDescanso()
                            },
                            label = { Text("DESCANSAR", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold) },
                            colors = ChipDefaults.primaryChipColors(),
                            modifier = Modifier.fillMaxWidth(0.9f)
                        )
                    }
                }

                AppState.DESCANSANDO -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = if (tempoTotalSegundos > 0) tempoRestante.toFloat() / tempoTotalSegundos.toFloat() else 0f,
                            modifier = Modifier.fillMaxSize(),
                            startAngle = 290f,
                            endAngle = 250f,
                            strokeWidth = 5.dp
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Descanso $serieAtual / $numSeries", style = MaterialTheme.typography.caption2, color = Color.Gray)
                            Text(text = formatTime(tempoRestante), style = MaterialTheme.typography.display2.copy(fontSize = 40.sp, fontWeight = FontWeight.Bold), color = MaterialTheme.colors.primary)
                            Spacer(modifier = Modifier.height(8.dp))
                            CompactButton(onClick = { pularDescanso() }, colors = ButtonDefaults.secondaryButtonColors()) { Text("Pular", style = MaterialTheme.typography.caption2) }
                        }
                    }
                }

                AppState.FINISHED -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Exercício Concluído!", style = MaterialTheme.typography.title2, color = MaterialTheme.colors.primary, textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(15.dp))
                        Chip(
                            onClick = { estadoAtual = AppState.CONFIG },
                            label = { Text("Novo Exercício") },
                            icon = { Icon(Icons.Default.Refresh, "Reiniciar") },
                            colors = ChipDefaults.secondaryChipColors()
                        )
                    }
                }
            }
        }
    }
}

fun formatTime(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)
}

@Composable
fun CronometroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colors = Colors(primary = Color(0xFF052CF3),
            primaryVariant = Color(0xFF0027B2),
            secondary = Color(0xFF6D99EF),
            background = Color.Black,
            surface = Color(0xFF202124),
            onPrimary = Color.Black,
            onSurface = Color.White,
            error = Color.Red,
            onSecondary = Color.Black,
            onBackground = Color.White,
            onError = Color.White),
        content = content
    )
}