package com.dharmanishitrust.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate

/**
 * Dictates or types a Tamil / English sentence, parses it into a [VoiceDraft], and opens it inside
 * [EntryForm] so the administrator can review and validate every field before saving.
 */
@Composable
internal fun VoiceDraftDialog(
    initialKind: Kind? = null,
    onDismiss: () -> Unit,
    onUseDraft: (VoiceDraft) -> Unit
) {
    val s = LocalStrings.current
    val appLang = LocalAppLang.current
    val setSuppressBackgroundLock = LocalSetSuppressBackgroundLock.current
    var speechLang by remember { mutableStateOf(appLang) }
    var transcript by remember { mutableStateOf("") }
    var speechError by remember { mutableStateOf("") }
    val today = remember { LocalDate.now().toEpochDay() }

    val parsed = remember(transcript, today, initialKind) {
        val base = VoiceDraftParser.parse(transcript, today)
        if (initialKind != null && transcript.isBlank()) base.copy(kind = initialKind) else base
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        setSuppressBackgroundLock(false)
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                transcript = spoken
                speechError = ""
            }
        }
    }

    fun launchSpeech() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLang.speechTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, speechLang.speechTag)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (speechLang == AppLang.TA) {
                    "உதாரணம்: ரவி 5000 ரூபாய் கூகுள் பே புற்றுநோய் நிதி நன்கொடை"
                } else {
                    "Example: Donation from Ravi 5000 rupees GPay Special Care fund"
                }
            )
        }
        try {
            setSuppressBackgroundLock(true)
            launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            setSuppressBackgroundLock(false)
            speechError = s.speechUnavailable
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        LightStatusBarEffect()
        Surface(Modifier.fillMaxSize(), color = WarmIvory) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        s.voiceDraftTitle,
                        Modifier.weight(1f),
                        color = Burgundy,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onDismiss) { Text(s.close, color = Burgundy, fontWeight = FontWeight.Bold) }
                }

                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(s.voiceLanguageLabel, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = speechLang == AppLang.TA,
                            onClick = { speechLang = AppLang.TA },
                            label = { Text("தமிழ் (Tamil)") }
                        )
                        FilterChip(
                            selected = speechLang == AppLang.EN,
                            onClick = { speechLang = AppLang.EN },
                            label = { Text("English (India)") }
                        )
                    }

                    Button(
                        onClick = { launchSpeech() },
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Burgundy)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(s.voiceTapToSpeak, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }

                    if (speechError.isNotBlank()) {
                        Text(speechError, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }

                    OutlinedTextField(
                        value = transcript,
                        onValueChange = { transcript = it.take(300) },
                        label = { Text(s.voiceTranscriptLabel) },
                        placeholder = { Text(s.voiceTranscriptHint, fontSize = 13.sp) },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Text(s.voiceParsedPreview, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DraftPreviewRow(s.voiceTypeLabel, parsed.kind.displayLabel(appLang))
                            if (parsed.kind != Kind.TRANSFER) {
                                DraftPreviewRow(
                                    if (parsed.kind == Kind.DONATION) s.donorName else s.paidTo,
                                    parsed.party.ifBlank { s.voiceNotDetected }
                                )
                            }
                            DraftPreviewRow(
                                s.amountFieldLabel,
                                parsed.amountPaise?.let { formatRupees(it) } ?: s.voiceNotDetected
                            )
                            DraftPreviewRow(s.paymentMethod, parsed.method.displayLabel(appLang))
                            if (parsed.kind != Kind.TRANSFER) {
                                DraftPreviewRow(
                                    s.fundLabel,
                                    parsed.fund?.displayTitle(appLang) ?: s.voiceNotDetected
                                )
                            }
                            DraftPreviewRow(s.dateFieldLabel, formatDate(LocalDate.ofEpochDay(parsed.epochDay)))
                            if (parsed.phone.isNotBlank()) DraftPreviewRow(s.mobileLabel, parsed.phone)
                            if (parsed.reference.isNotBlank()) DraftPreviewRow(s.referenceFieldLabel, parsed.reference)
                            if (parsed.purpose.isNotBlank()) DraftPreviewRow(s.purposeFieldLabel, parsed.purpose)
                        }
                    }

                    Text(s.voiceReviewNote, color = Ink.copy(alpha = 0.72f), fontSize = 12.sp)
                }

                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onUseDraft(parsed) },
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Teal)
                ) {
                    Text(s.openInFormReview, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DraftPreviewRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(0.42f), color = Ink.copy(alpha = 0.68f), fontSize = 13.sp)
        Text(value, Modifier.weight(0.58f), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
