package com.aqsati.manager.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    val lines = remember {
        mutableStateListOf(
            AssistantLine("أهلاً بيك. اسألني عن التحصيلات أو الأقساط أو العملاء أو الصندوق.", false)
        )
    }
    var question by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("اضغط على الميكروفون واتكلم") }
    var speechReady by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }

    val tts = remember(context) {
        TextToSpeech(context) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts.language = Locale("ar", "EG")
                tts.setSpeechRate(0.96f)
            }
        }
    }
    DisposableEffect(tts) {
        onDispose { tts.stop(); tts.shutdown() }
    }

    val recognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    DisposableEffect(recognizer) {
        if (recognizer != null) {
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { listening = true; status = "سامعك، اتكلم..." }
                override fun onBeginningOfSpeech() { listening = true }
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { listening = false; status = "بفهم كلامك..." }
                override fun onError(error: Int) {
                    listening = false
                    status = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "ملحقتش أفهم الكلام، جرّب تاني."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "خدمة تحويل الصوت لنص محتاجة اتصال إنترنت."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "اسمح للتطبيق باستخدام الميكروفون."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "استنى لحظة وجرب تاني."
                        else -> "حصلت مشكلة في استقبال الصوت. جرّب مرة تانية."
                    }
                }
                override fun onResults(results: Bundle?) {
                    listening = false
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (spoken.isNotBlank()) {
                        question = spoken
                        submitAssistantQuestion(spoken, lines, latestOnAsk, tts, ttsReady) { status = it }
                    } else status = "مسمعتش سؤال واضح، جرّب تاني."
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        } else {
            speechReady = false
        }
        onDispose { recognizer?.cancel(); recognizer?.destroy() }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            if (recognizer != null) recognizer.startListening(intent)
            else status = "ميزة التعرف على الصوت غير متاحة على الجهاز."
        } else status = "لازم تسمح باستخدام الميكروفون عشان أسمعك."
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(max = 680.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(46.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.VolumeUp, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("المساعد الصوتي", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("اتكلم مع أقساطي باللهجة المصرية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "إغلاق") }
                }
                HorizontalDivider()
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false).heightIn(min = 130.dp, max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(lines) { line ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (line.fromUser) Arrangement.Start else Arrangement.End) {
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
                        placeholder = { Text("اكتب سؤالك هنا") },
                        singleLine = true
                    )
                    IconButton(
                        onClick = {
                            val q = question.trim()
                            if (q.isNotBlank()) {
                                submitAssistantQuestion(q, lines, latestOnAsk, tts, ttsReady) { status = it }
                                question = ""
                            }
                        },
                        enabled = question.isNotBlank()
                    ) { Icon(Icons.Rounded.Send, contentDescription = "إرسال") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    FilledIconButton(
                        onClick = {
                            if (listening) {
                                recognizer?.stopListening()
                                listening = false
                                status = "تم إيقاف الاستماع."
                            } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG")
                                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                                }
                                if (recognizer != null) recognizer.startListening(intent) else status = "ميزة التعرف على الصوت غير متاحة على الجهاز."
                            } else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.size(62.dp),
                        enabled = recognizer != null
                    ) {
                        Icon(if (listening) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = if (listening) "إيقاف الاستماع" else "ابدأ التحدث", modifier = Modifier.size(30.dp))
                    }
                }
                Text(
                    "النسخة الحالية ترد على استفسارات البيانات المحلية المحددة. المحادثة الذكية المفتوحة تحتاج ربط خدمة AI آمنة.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun submitAssistantQuestion(
    question: String,
    lines: MutableList<AssistantLine>,
    onAsk: (String) -> String,
    tts: TextToSpeech,
    ttsReady: Boolean,
    onStatus: (String) -> Unit
) {
    lines.add(AssistantLine(question, true))
    val answer = runCatching { onAsk(question) }.getOrElse { "معلش، مقدرتش أجيب الإجابة دلوقتي." }
    lines.add(AssistantLine(answer, false))
    if (ttsReady) tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "aqsati-assistant-answer")
    onStatus("تم الرد.")
}
