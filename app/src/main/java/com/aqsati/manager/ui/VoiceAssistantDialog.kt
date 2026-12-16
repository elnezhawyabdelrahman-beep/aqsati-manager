package com.aqsati.manager.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import java.util.Locale

private data class AssistantLine(val text: String, val fromUser: Boolean)

@Composable
fun VoiceAssistantDialog(
    onDismiss: () -> Unit,
    onAsk: (String) -> String
) {
    val context = LocalContext.current
    val latestOnAsk by rememberUpdatedState(onAsk)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val lines = remember {
        mutableStateListOf(
            AssistantLine("أهلاً بيك. اضغط ابدأ المحادثة واتكلم، وهفضل سامعك بعد كل رد لحد ما توقف بنفسك.", false)
        )
    }
    val listState = rememberLazyListState()
    var question by remember { mutableStateOf("") }
    var sessionActive by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("المحادثة متوقفة") }
    var ttsReady by remember { mutableStateOf(false) }
    var recognizerError by remember { mutableIntStateOf(0) }

    val tts = remember(context) {
        TextToSpeech(context) { result -> ttsReady = result == TextToSpeech.SUCCESS }
    }
    LaunchedEffect(ttsReady) {
        if (ttsReady) {
            val egyptianVoice = tts.voices
                ?.filter { it.locale.language == "ar" && it.locale.country.equals("EG", true) }
                ?.maxByOrNull { it.quality }
            if (egyptianVoice != null) tts.voice = egyptianVoice
            else tts.language = Locale("ar", "EG")
            tts.setSpeechRate(0.90f)
            tts.setPitch(0.96f)
        }
    }

    val recognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    fun speechIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG")
        putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
    }

    val startListening = remember(recognizer) {
        {
            if (sessionActive && recognizer != null &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            ) {
                runCatching {
                    recognizer.cancel()
                    recognizer.startListening(speechIntent())
                    status = "سامعك... اتكلم براحتك"
                }.onFailure {
                    listening = false
                    status = "مش قادر أبدأ الاستماع دلوقتي. جرّب تاني."
                }
            }
        }
    }

    DisposableEffect(tts) {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    speaking = true
                    status = "بتكلم..."
                }
            }
            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    speaking = false
                    if (sessionActive) {
                        status = "سامعك، كمل كلامك..."
                        mainHandler.postDelayed({ startListening() }, 350L)
                    } else status = "المحادثة متوقفة"
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    speaking = false
                    if (sessionActive) mainHandler.postDelayed({ startListening() }, 500L)
                }
            }
        })
        onDispose {
            sessionActive = false
            mainHandler.removeCallbacksAndMessages(null)
            tts.stop()
            tts.shutdown()
        }
    }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                listening = true
                status = "سامعك... اتكلم"
            }
            override fun onBeginningOfSpeech() { listening = true }
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                listening = false
                if (sessionActive) status = "بفهم كلامك..."
            }
            override fun onError(error: Int) {
                listening = false
                if (!sessionActive) return
                status = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "مسمعتش كلام واضح، هفضل مستنيك..."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "اتأكد من اتصال الإنترنت، وهحاول أسمعك تاني."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "لازم تسمح باستخدام الميكروفون."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ثانية واحدة..."
                    else -> "حصلت مشكلة مؤقتة في الاستماع، بحاول تاني."
                }
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
                    error == SpeechRecognizer.ERROR_CLIENT) {
                    sessionActive = false
                    return
                }
                mainHandler.postDelayed({ startListening() }, if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 450L else 1100L)
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                if (spoken.isNotBlank()) {
                    question = spoken
                    lines.add(AssistantLine(spoken, true))
                    val answer = runCatching { latestOnAsk(spoken) }
                        .getOrElse { "معلش، حصلت مشكلة وأنا بحاول أجيب الإجابة." }
                    lines.add(AssistantLine(answer, false))
                    if (ttsReady) {
                        speaking = true
                        tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "aqsati-assistant-answer")
                    } else {
                        status = "تم الرد، لكن خدمة تحويل النص لصوت مش جاهزة."
                        if (sessionActive) mainHandler.postDelayed({ startListening() }, 500L)
                    }
                } else if (sessionActive) {
                    status = "مسمعتش سؤال واضح، اتكلم تاني."
                    mainHandler.postDelayed({ startListening() }, 450L)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        onDispose {
            recognizer?.cancel()
            recognizer?.destroy()
        }
    }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
    }

    fun stopConversation(message: String = "تم إيقاف المحادثة.") {
        sessionActive = false
        listening = false
        speaking = false
        mainHandler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        tts.stop()
        status = message
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            sessionActive = true
            startListening()
        } else {
            sessionActive = false
            status = "لازم تسمح باستخدام الميكروفون عشان نبدأ المحادثة."
        }
    }

    Dialog(onDismissRequest = {
        stopConversation("تم إغلاق المساعد.")
        latestOnDismiss()
    }) {
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(max = 700.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.VolumeUp, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("المساعد الصوتي", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("محادثة مستمرة باللهجة المصرية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        stopConversation("تم إغلاق المساعد.")
                        latestOnDismiss()
                    }) { Icon(Icons.Rounded.Close, contentDescription = "إغلاق") }
                }
                HorizontalDivider()
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f, fill = false).heightIn(min = 150.dp, max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(lines) { line ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (line.fromUser) Arrangement.Start else Arrangement.End
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (line.fromUser) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.widthIn(max = 290.dp)
                            ) {
                                Text(line.text, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
                Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("اكتب رسالتك هنا") },
                        singleLine = true
                    )
                    IconButton(
                        onClick = {
                            val q = question.trim()
                            if (q.isNotBlank()) {
                                lines.add(AssistantLine(q, true))
                                val answer = runCatching { latestOnAsk(q) }.getOrElse { "معلش، حصلت مشكلة في الرد." }
                                lines.add(AssistantLine(answer, false))
                                question = ""
                                if (ttsReady) tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "aqsati-assistant-answer")
                                else status = "تم الرد."
                            }
                        },
                        enabled = question.isNotBlank()
                    ) { Icon(Icons.Rounded.Send, contentDescription = "إرسال") }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (sessionActive) {
                                stopConversation()
                            } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                sessionActive = true
                                startListening()
                            } else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }) {
                        Icon(if (sessionActive) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (sessionActive) "إيقاف المحادثة" else "ابدأ المحادثة")
                    }
                    Spacer(Modifier.width(10.dp))
                    OutlinedButton(
                        onClick = {
                            tts.stop()
                            speaking = false
                            status = if (sessionActive) "تم إيقاف الصوت، ولسه سامعك." else "تم إيقاف الصوت."
                            if (sessionActive) mainHandler.postDelayed({ startListening() }, 250L)
                        },
                        enabled = speaking
                    ) {
                        Icon(Icons.Rounded.VolumeOff, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("إيقاف الصوت")
                    }
                }
                Text(
                    "المحادثة المستمرة بتعيد تشغيل الاستماع بعد كل رد. جودة الصوت المصري ونوع الصوت المتاحان بيعتمدان على محرك النطق المثبّت على الجهاز.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
