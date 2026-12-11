package com.dharmanishitrust.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
internal fun DashboardScreen(onLock: () -> Unit, onToggleLang: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val str = LocalStrings.current
    val lang = LocalAppLang.current
    var snapshot by remember { mutableStateOf<Snapshot?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var form by remember { mutableStateOf<Kind?>(null) }
    var formDraft by remember { mutableStateOf<VoiceDraft?>(null) }
    var showVoiceDraft by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Entry?>(null) }
    var notice by remember { mutableStateOf("") }
    var showActivity by remember { mutableStateOf(false) }
    var showReports by remember { mutableStateOf(false) }
    var chequeAction by remember { mutableStateOf<Pair<Entry, ChequeStatus>?>(null) }

    LaunchedEffect(refresh) {
        try {
            snapshot = withContext(Dispatchers.IO) {
                TrustStore.get(context).snapshot(LocalDate.now().toEpochDay())
            }
            loadError = null
        } catch (_: Exception) {
            loadError = str.dbLoadError
        }
    }

    val snap = snapshot

    if (snap != null) {
        if (showVoiceDraft) {
            VoiceDraftDialog(
                onDismiss = { showVoiceDraft = false },
                onUseDraft = { draft ->
                    showVoiceDraft = false
                    formDraft = draft
                    form = draft.kind
                }
            )
        }
        form?.let { kind ->
            EntryForm(
                kind = kind,
                summary = snap.summary,
                initialDraft = formDraft,
                onDismiss = { form = null; formDraft = null },
                onSaved = { message -> notice = message; form = null; formDraft = null; refresh++ }
            )
        }
        if (showActivity) {
            ActivityScreen(snap, onSelect = { selected = it }, onClose = { showActivity = false })
        }
        if (showReports) ReportsScreen(snap, onClose = { showReports = false })
        selected?.let { entry ->
            EntryDetailDialog(
                entry = entry,
                cancelled = entry.id in snap.cancelledIds,
                onDismiss = { selected = null },
                onCancel = { reason ->
                    val verdict = try {
                        withContext(Dispatchers.IO) { TrustStore.get(context).cancel(entry.id, reason) }
                    } catch (_: Exception) {
                        Verdict.Invalid(str.cancelFailedNotice)
                    }
                    if (verdict == Verdict.Ok) {
                        notice = str.entryCancelledNotice
                        selected = null
                        refresh++
                        null
                    } else str.cancelOutcomeMessage(verdict)
                }
            )
        }
        chequeAction?.let { (entry, status) ->
            val cleared = status == ChequeStatus.CLEARED
            AlertDialog(
                onDismissRequest = { chequeAction = null },
                title = { Text(str.chequeDialogTitle(cleared)) },
                text = { Text(str.chequeDialogBody(entry.reference, entry.party, entry.amountPaise, cleared)) },
                confirmButton = {
                    TextButton(onClick = {
                        chequeAction = null
                        scope.launch {
                            val verdict = withContext(Dispatchers.IO) {
                                try { TrustStore.get(context).setChequeStatus(entry.id, status) }
                                catch (_: Exception) { Verdict.Invalid(str.chequeUpdateFailed) }
                            }
                            notice = if (verdict == Verdict.Ok) {
                                str.chequeMarkedNotice(entry.reference, status)
                            } else str.verdictMessage(verdict)
                            refresh++
                        }
                    }) { Text(if (cleared) str.markCleared else str.markRejected, color = Burgundy, fontWeight = FontWeight.Bold) }
                },
                dismissButton = { TextButton(onClick = { chequeAction = null }) { Text(str.cancel) } }
            )
        }
    }

    val s = snap?.summary
    fun money(paise: Long?): String = if (paise == null) "…" else formatRupees(paise)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(str.appTitle, color = Burgundy, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(str.trustAdmin, color = Ink.copy(alpha = 0.7f), fontSize = 13.sp)
            }
            LanguageToggleChip(lang, onToggleLang)
            TextButton(onClick = onLock) { Text(str.lockApp, color = Burgundy, fontWeight = FontWeight.Bold) }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = Burgundy),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(22.dp)) {
                Text(str.totalFundBalance, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
                Text(money(s?.totalBalancePaise), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text(str.totalBalanceSubtitle, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            }
        }
        loadError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (notice.isNotBlank()) {
            Text(notice, color = Teal, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(str.todaysCollections, money(s?.todayDonationsPaise), Teal, Modifier.weight(1f))
            StatCard(str.todaysExpenses, money(s?.todayExpensesPaise), Burgundy, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(str.cashAvailable, money(s?.cashPaise), Ink, Modifier.weight(1f))
            StatCard(str.bankBalance, money(s?.bankPaise), Ink, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                str.pendingCheques,
                if (s == null) "…" else formatRupees(s.pendingChequePaise) + " (${s.pendingChequeCount})",
                Ink, Modifier.weight(1f)
            )
            StatCard(str.totalDonations, money(s?.totalDonationsPaise), Teal, Modifier.weight(1f))
        }
        StatCard(str.totalExpenses, money(s?.totalExpensesPaise), Burgundy, Modifier.fillMaxWidth())

        Text(str.quickActions, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTile(str.addDonation, Burgundy, Modifier.weight(1f), enabled = snap != null) {
                formDraft = null
                form = Kind.DONATION
            }
            QuickTile(str.addExpense, Teal, Modifier.weight(1f), enabled = snap != null) {
                formDraft = null
                form = Kind.EXPENSE
            }
        }
        Button(
            onClick = { showVoiceDraft = true },
            enabled = snap != null,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AntiqueGold, contentColor = Color.White)
        ) {
            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(str.voiceEntryAction, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
            onClick = { formDraft = null; form = Kind.TRANSFER },
            enabled = snap != null,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp)
        ) { Text(str.transferAction, color = Burgundy, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }

        Text(str.fiveFunds, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Fund.entries.forEach { fund ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(fund.displayTitle(lang), modifier = Modifier.weight(1f), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        money(s?.funds?.get(fund) ?: if (s == null) null else 0L),
                        color = Burgundy, fontSize = 19.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        val pending = snap?.entries?.filter {
            it.kind == Kind.DONATION && it.method == Method.CHEQUE && it.mult == 1 && it.reversalOf == null &&
                it.chequeStatus == ChequeStatus.PENDING && it.id !in snap.cancelledIds
        }.orEmpty()
        if (pending.isNotEmpty()) {
            Text(str.chequesAwaitingClearance, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            pending.forEach { cheque ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(cheque.party, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${Method.CHEQUE.displayLabel(lang)} ${cheque.reference} • " +
                                        formatDate(LocalDate.ofEpochDay(cheque.epochDay)),
                                    color = Ink.copy(alpha = 0.7f), fontSize = 12.sp
                                )
                            }
                            Text(formatRupees(cheque.amountPaise), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { chequeAction = cheque to ChequeStatus.CLEARED },
                                colors = ButtonDefaults.buttonColors(containerColor = Teal),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text(str.cleared, fontWeight = FontWeight.Bold) }
                            OutlinedButton(
                                onClick = { chequeAction = cheque to ChequeStatus.REJECTED },
                                shape = RoundedCornerShape(12.dp)
                            ) { Text(str.rejected, color = Burgundy) }
                        }
                    }
                }
            }
        }

        Text(str.recentTransactions, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        val recent = snap?.entries?.take(20).orEmpty()
        if (recent.isEmpty() && snap != null) {
            Text(str.noTransactionsYet, color = Ink.copy(alpha = 0.7f), fontSize = 14.sp)
        }
        recent.forEach { e ->
            TransactionRow(e, cancelled = snap != null && e.id in snap.cancelledIds) { selected = e }
        }
        OutlinedButton(
            onClick = { showActivity = true },
            enabled = snap != null,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp)
        ) { Text(str.seeAllActivity, color = Burgundy, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        OutlinedButton(
            onClick = { showReports = true },
            enabled = snap != null,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp)
        ) { Text(str.reportsExcelExport, color = Burgundy, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        BackupCard(onRestored = { refresh++ })
        Spacer(Modifier.height(8.dp))
        Text(str.ledgerFooterNote, color = Ink.copy(alpha = 0.7f), fontSize = 12.sp)
    }
}

@Composable
private fun StatCard(label: String, value: String, valueColor: Color, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(label, color = Ink.copy(alpha = 0.7f), fontSize = 12.sp)
            Text(value, color = valueColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun TransactionRow(e: Entry, cancelled: Boolean, onClick: () -> Unit) {
    val str = LocalStrings.current
    val lang = LocalAppLang.current
    val sign = when (e.kind) {
        Kind.DONATION -> e.mult
        Kind.EXPENSE -> -e.mult
        Kind.TRANSFER -> 0
    }
    val amountColor = when {
        e.kind == Kind.TRANSFER -> Ink
        sign > 0 -> Teal
        else -> Burgundy
    }
    val prefix = when {
        e.kind == Kind.TRANSFER -> ""
        sign > 0 -> "+"
        else -> "-"
    }
    val funds = when (e.allocations.size) {
        0 -> e.method.displayLabel(lang)
        1 -> e.allocations[0].fund.displayTitle(lang)
        else -> if (lang == AppLang.TA) "${e.allocations.size} நிதிகள்" else "${e.allocations.size} funds"
    }
    val tags = buildList {
        if (e.mult == -1) add(str.cancellationTag)
        if (cancelled) add(str.cancelledTag)
        if (e.kind == Kind.DONATION && e.method == Method.CHEQUE && e.mult == 1) {
            val statusLabel = e.chequeStatus?.displayLabel(lang).orEmpty()
            add("${Method.CHEQUE.displayLabel(lang)} $statusLabel".trim())
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(entryTitle(e, lang), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "$funds • ${e.method.displayLabel(lang)} • ${formatDate(LocalDate.ofEpochDay(e.epochDay))}",
                    color = Ink.copy(alpha = 0.7f), fontSize = 12.sp
                )
                e.receiptNo?.let {
                    Text(
                        "${str.receiptNumberLabel} $it",
                        color = Ink.copy(alpha = 0.7f),
                        fontSize = 12.sp
                    )
                }
                if (tags.isNotEmpty()) {
                    Text(tags.joinToString(" • "), color = Burgundy, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                prefix + formatRupees(e.amountPaise),
                color = amountColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textDecoration = if (cancelled) TextDecoration.LineThrough else TextDecoration.None
            )
        }
    }
}

@Composable
private fun QuickTile(label: String, color: Color, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(76.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color),
        contentPadding = PaddingValues(10.dp)
    ) {
        Text(label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}
