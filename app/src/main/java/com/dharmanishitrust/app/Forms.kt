package com.dharmanishitrust.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID

@Composable
private fun FieldText(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboard: KeyboardType = KeyboardType.Text,
    caps: KeyboardCapitalization = KeyboardCapitalization.None
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = caps),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ChoiceRow(selected: Boolean, title: String, sub: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp)) {
            Text(title, fontSize = 15.sp, color = Ink)
            if (sub != null) Text(sub, fontSize = 12.sp, color = Ink.copy(alpha = 0.6f))
        }
    }
}

/** Full-screen form for a donation, an expense or a cash <-> bank transfer. */
@Composable
internal fun EntryForm(
    kind: Kind,
    summary: Summary,
    initialDraft: VoiceDraft? = null,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val str = LocalStrings.current
    val lang = LocalAppLang.current
    val uid = remember { UUID.randomUUID().toString() }

    var activeKind by remember(kind, initialDraft) { mutableStateOf(initialDraft?.kind ?: kind) }
    var amount by remember(initialDraft) { mutableStateOf(initialDraft?.amountInputText().orEmpty()) }
    var party by remember(initialDraft) { mutableStateOf(initialDraft?.party.orEmpty().take(80)) }
    var phone by remember(initialDraft) { mutableStateOf(initialDraft?.phone.orEmpty().filter(Char::isDigit).take(10)) }
    var reference by remember(initialDraft) { mutableStateOf(initialDraft?.reference.orEmpty().take(40)) }
    var purpose by remember(initialDraft) { mutableStateOf(initialDraft?.purpose.orEmpty().take(100)) }
    var remarks by remember(initialDraft) { mutableStateOf(initialDraft?.remarks.orEmpty().take(200)) }
    var dateText by remember(initialDraft) {
        mutableStateOf(
            formatDate(
                initialDraft?.let { LocalDate.ofEpochDay(it.epochDay) } ?: LocalDate.now()
            )
        )
    }
    var method by remember(kind, initialDraft) {
        mutableStateOf(
            initialDraft?.method ?: if (kind == Kind.TRANSFER) Method.TO_BANK else Method.CASH
        )
    }
    var fund by remember(initialDraft) { mutableStateOf(initialDraft?.fund) }
    var split by remember { mutableStateOf(false) }
    val splitText = remember { mutableStateMapOf<Fund, String>() }
    var error by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var duplicateNote by remember { mutableStateOf<String?>(null) }
    var showVoice by remember { mutableStateOf(false) }

    fun applyDraft(d: VoiceDraft) {
        activeKind = d.kind
        amount = d.amountInputText()
        party = d.party.take(80)
        phone = d.phone.filter(Char::isDigit).take(10)
        reference = d.reference.take(40)
        purpose = d.purpose.take(100)
        if (d.remarks.isNotBlank()) remarks = d.remarks.take(200)
        dateText = formatDate(LocalDate.ofEpochDay(d.epochDay))
        method = d.method
        fund = d.fund
        split = false
        error = ""
    }

    if (showVoice) {
        VoiceDraftDialog(
            initialKind = activeKind,
            onDismiss = { showVoice = false },
            onUseDraft = { draft ->
                showVoice = false
                applyDraft(draft)
            }
        )
    }

    fun submit(allowDuplicate: Boolean) {
        if (saving) return
        val paise = parseRupeesToPaise(amount)
        val date = parseDate(dateText)
        if (paise == null) { error = str.enterAmountError; return }
        if (date == null) { error = str.enterDateError; return }
        val allocations: List<Allocation> = when (activeKind) {
            Kind.TRANSFER -> emptyList()
            Kind.EXPENSE -> {
                val f = fund
                if (f == null) { error = str.chooseExpenseFundError; return }
                listOf(Allocation(f, paise))
            }
            Kind.DONATION -> if (!split) {
                val f = fund
                if (f == null) { error = str.chooseDonationFundError; return }
                listOf(Allocation(f, paise))
            } else {
                val list = ArrayList<Allocation>()
                for (f in Fund.entries) {
                    val text = splitText[f].orEmpty().trim()
                    if (text.isEmpty()) continue
                    val p = parseRupeesToPaise(text)
                    if (p == null) { error = str.invalidSplitFundError(f); return }
                    list += Allocation(f, p)
                }
                list
            }
        }
        val entry = NewEntry(
            uid = uid, kind = activeKind, method = method, amountPaise = paise, epochDay = date.toEpochDay(),
            party = party.trim(), phone = phone.trim(), reference = reference.trim(),
            purpose = purpose.trim(), remarks = remarks.trim(), allocations = allocations
        )
        error = ""
        saving = true
        scope.launch {
            val outcome = try {
                withContext(Dispatchers.IO) { TrustStore.get(context).add(entry, allowDuplicate) }
            } catch (_: Exception) {
                null
            }
            saving = false
            when (outcome) {
                null -> error = str.saveFailedError
                is AddOutcome.Saved -> onSaved(str.savedMessage(activeKind, outcome.receiptNo, paise))
                is AddOutcome.Rejected -> {
                    val v = outcome.verdict
                    if (v is Verdict.PossibleDuplicate) duplicateNote = str.verdictMessage(v)
                    else error = str.verdictMessage(v)
                }
            }
        }
    }

    duplicateNote?.let { note ->
        AlertDialog(
            onDismissRequest = { duplicateNote = null },
            title = { Text(str.possibleDuplicateTitle) },
            text = { Text(str.possibleDuplicateBody(note)) },
            confirmButton = {
                TextButton(onClick = { duplicateNote = null; submit(true) }) {
                    Text(str.saveAnyway, color = Burgundy, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { duplicateNote = null }) { Text(str.goBack) } }
        )
    }

    val title = str.formTitle(activeKind)

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        LightStatusBarEffect()
        Surface(Modifier.fillMaxSize(), color = WarmIvory) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, color = Burgundy, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showVoice = true }, enabled = !saving) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = Burgundy, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(str.voiceDraftButton, color = Burgundy, fontWeight = FontWeight.SemiBold)
                    }
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeKind == Kind.TRANSFER) {
                        Text(str.directionLabel, fontWeight = FontWeight.SemiBold, color = Ink)
                        ChoiceRow(method == Method.TO_BANK, str.cashToBankTitle, str.cashAvailSub(summary.cashPaise)) { method = Method.TO_BANK; error = "" }
                        ChoiceRow(method == Method.TO_CASH, str.bankToCashTitle, str.bankAvailSub(summary.bankPaise)) { method = Method.TO_CASH; error = "" }
                        Text(str.transferHint, fontSize = 12.sp, color = Ink.copy(alpha = 0.7f))
                    } else {
                        FieldText(
                            if (activeKind == Kind.DONATION) str.donorName else str.paidTo,
                            party, { party = it.take(80); error = "" }, caps = KeyboardCapitalization.Words
                        )
                        if (activeKind == Kind.DONATION) {
                            FieldText(str.donorMobile, phone, { phone = it.filter(Char::isDigit).take(10); error = "" }, KeyboardType.Number)
                        }
                    }
                    FieldText(str.amountLabel, amount, { next -> amount = next.filter { it.isDigit() || it == '.' || it == ',' }.take(15); error = "" }, KeyboardType.Decimal)
                    FieldText(str.dateLabel, dateText, { dateText = it.take(10); error = "" }, KeyboardType.Number)

                    if (activeKind != Kind.TRANSFER) {
                        Text(str.paymentMethod, fontWeight = FontWeight.SemiBold, color = Ink)
                        Method.payment.forEach { m ->
                            val sub = if (activeKind == Kind.EXPENSE) {
                                str.availSub(if (m == Method.CASH) summary.cashPaise else summary.bankPaise)
                            } else if (m == Method.CHEQUE) str.chequeCountedHint else null
                            ChoiceRow(method == m, m.displayLabel(lang), sub) { method = m; error = "" }
                        }
                        if (method != Method.CASH) {
                            val label = when (method) {
                                Method.CHEQUE -> str.chequeNumberLabel
                                Method.UPI -> str.upiRefLabel
                                else -> str.bankRefLabel
                            }
                            FieldText(label, reference, { reference = it.take(40); error = "" })
                        }

                        Text(
                            if (activeKind == Kind.DONATION) str.fundLabel else str.paidFromFundLabel,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink
                        )
                        if (activeKind == Kind.DONATION) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(str.divideBetweenFunds, modifier = Modifier.weight(1f), color = Ink, fontSize = 15.sp)
                                Switch(checked = split, onCheckedChange = { split = it; error = "" })
                            }
                        }
                        if (activeKind == Kind.EXPENSE || !split) {
                            Fund.entries.forEach { option ->
                                ChoiceRow(
                                    fund == option, option.displayTitle(lang),
                                    if (activeKind == Kind.EXPENSE) str.availSub(summary.funds[option] ?: 0L) else null
                                ) { fund = option; error = "" }
                            }
                        } else {
                            Fund.entries.forEach { option ->
                                FieldText(
                                    option.displayTitle(lang), splitText[option].orEmpty(),
                                    { next -> splitText[option] = next.filter { it.isDigit() || it == '.' || it == ',' }.take(15); error = "" },
                                    KeyboardType.Decimal
                                )
                            }
                            val total = parseRupeesToPaise(amount)
                            val allocated = Fund.entries.sumOf { parseRupeesToPaise(splitText[it].orEmpty()) ?: 0L }
                            if (total != null) {
                                val diff = total - allocated
                                Text(
                                    str.splitDiffText(allocated, total, diff),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (diff == 0L) Teal else MaterialTheme.colorScheme.error
                                )
                            } else {
                                Text(str.enterTotalForSplit, fontSize = 13.sp, color = Ink.copy(alpha = 0.7f))
                            }
                        }
                        FieldText(
                            if (activeKind == Kind.EXPENSE) str.purposeExpense else str.purposeOptional,
                            purpose, { purpose = it.take(100); error = "" }, caps = KeyboardCapitalization.Sentences
                        )
                    }
                    FieldText(str.remarksOptional, remarks, { remarks = it.take(200); error = "" }, caps = KeyboardCapitalization.Sentences)
                }
                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !saving) { Text(str.cancel) }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { submit(false) }, enabled = !saving) {
                        Text(if (saving) str.saving else str.save, color = Burgundy, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    if (value.isBlank()) return
    Column(Modifier.padding(bottom = 6.dp)) {
        Text(label, fontSize = 12.sp, color = Ink.copy(alpha = 0.6f))
        Text(value, fontSize = 15.sp, color = Ink)
    }
}

internal fun entryTitle(e: Entry, lang: AppLang = AppLang.EN): String = when (e.kind) {
    Kind.TRANSFER -> e.method.displayLabel(lang)
    else -> e.party
}

/** All details of one line of the books, with the option to cancel it (by adding a reversal). */
@Composable
internal fun EntryDetailDialog(
    entry: Entry,
    cancelled: Boolean,
    onDismiss: () -> Unit,
    onCancel: suspend (String) -> String?
) {
    val scope = rememberCoroutineScope()
    val str = LocalStrings.current
    val lang = LocalAppLang.current
    var asking by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val canCancel = entry.reversalOf == null && entry.mult == 1 && !cancelled
    val context = LocalContext.current
    var shareNote by remember { mutableStateOf("") }
    var askNumber by remember { mutableStateOf(false) }
    var receiptLang by remember(lang) { mutableStateOf(lang) }
    var waPhone by remember { mutableStateOf(entry.phone.filter { it.isDigit() }.takeLast(10)) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(str.detailTitle(entry)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (cancelled) Text(str.cancelledTag, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
                DetailLine(str.receiptNumberLabel, entry.receiptNo.orEmpty())
                DetailLine(
                    if (entry.kind == Kind.DONATION) str.donorName else if (entry.kind == Kind.EXPENSE) str.paidTo else str.voiceTypeLabel,
                    entryTitle(entry, lang)
                )
                DetailLine(str.mobileLabel, entry.phone)
                DetailLine(str.amountFieldLabel, formatRupees(entry.amountPaise))
                DetailLine(str.dateFieldLabel, formatDate(LocalDate.ofEpochDay(entry.epochDay)))
                DetailLine(str.paymentMethod, entry.method.displayLabel(lang))
                DetailLine(str.referenceFieldLabel, entry.reference)
                entry.chequeStatus?.let { DetailLine(str.chequeStatusFieldLabel, it.displayLabel(lang)) }
                if (entry.allocations.isNotEmpty()) {
                    DetailLine(str.fundsFieldLabel, entry.allocations.joinToString("\n") { "${it.fund.displayTitle(lang)}: ${formatRupees(it.paise)}" })
                }
                DetailLine(str.purposeFieldLabel, entry.purpose)
                DetailLine(if (entry.mult == -1) str.reasonForCancellingLabel else str.remarksFieldLabel, entry.remarks)
                if (hasReceipt(entry) && !asking) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = receiptLang == AppLang.EN,
                            onClick = { receiptLang = AppLang.EN },
                            label = { Text("English") }
                        )
                        FilterChip(
                            selected = receiptLang == AppLang.TA,
                            onClick = { receiptLang = AppLang.TA },
                            label = { Text("தமிழ்") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { askNumber = !askNumber; shareNote = "" }) {
                            Text(str.whatsappReceipt, color = Teal, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = {
                            shareNote = shareReceipt(context, entry, cancelled, whatsApp = false, phone = null, lang = receiptLang).orEmpty()
                        }) {
                            Text(str.shareText, color = Burgundy, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (askNumber) {
                        OutlinedTextField(
                            value = waPhone,
                            onValueChange = { waPhone = it.filter(Char::isDigit).take(10); shareNote = "" },
                            label = { Text(str.whatsappNumberLabel) },
                            prefix = { Text("+91 ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(onClick = {
                            shareNote = if (waPhone.length != 10) str.enter10DigitPhone
                            else shareReceipt(context, entry, cancelled, whatsApp = true, phone = waPhone, lang = receiptLang).orEmpty()
                        }) { Text(str.sendOnWhatsapp, color = Teal, fontWeight = FontWeight.Bold) }
                    }
                    if (shareNote.isNotBlank()) Text(shareNote, fontSize = 12.sp, color = Ink.copy(alpha = 0.7f))
                }
                if (asking) {
                    Spacer(Modifier.padding(4.dp))
                    OutlinedTextField(
                        value = reason, onValueChange = { reason = it.take(200); error = "" },
                        label = { Text(str.reasonForCancellingLabel) }, modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        str.cancelNoteHint,
                        fontSize = 12.sp, color = Ink.copy(alpha = 0.7f), modifier = Modifier.padding(top = 4.dp)
                    )
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        },
        confirmButton = {
            if (canCancel && asking) {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        val message = onCancel(reason)
                        busy = false
                        if (message != null) error = message
                    }
                }) { Text(if (busy) str.working else str.confirmCancel, color = Burgundy, fontWeight = FontWeight.Bold) }
            } else {
                TextButton(onClick = onDismiss) { Text(str.close) }
            }
        },
        dismissButton = {
            if (canCancel && !asking) TextButton(onClick = { asking = true }) { Text(str.cancelThisEntry, color = Burgundy) }
            else if (asking) TextButton(enabled = !busy, onClick = { asking = false; error = "" }) { Text(str.back) }
        }
    )
}
