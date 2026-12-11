package com.dharmanishitrust.app

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate

/** Summaries by fund / method / month / donor for any date range, exportable as Excel-readable CSV. */
@Composable
internal fun ReportsScreen(snap: Snapshot, onClose: () -> Unit) {
    val context = LocalContext.current
    val str = LocalStrings.current
    val lang = LocalAppLang.current
    val today = LocalDate.now().toEpochDay()
    val fy = Reports.financialYearRange(today)
    var fromText by remember { mutableStateOf(formatDate(LocalDate.ofEpochDay(fy.first))) }
    var toText by remember { mutableStateOf(formatDate(LocalDate.ofEpochDay(fy.second))) }
    var note by remember { mutableStateOf("") }

    val from = parseDate(fromText)
    val to = parseDate(toText)
    val rangeBad = from == null || to == null || to.isBefore(from)
    val report = if (rangeBad) null else remember(snap, from, to) {
        Reports.build(snap.entries, from.toEpochDay(), to.toEpochDay())
    }

    fun setRange(r: Pair<Long, Long>) {
        fromText = formatDate(LocalDate.ofEpochDay(r.first)); toText = formatDate(LocalDate.ofEpochDay(r.second))
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        LightStatusBarEffect()
        Surface(Modifier.fillMaxSize(), color = WarmIvory) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(str.reportsTitle, Modifier.weight(1f), color = Burgundy, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onClose) { Text(str.close, color = Burgundy, fontWeight = FontWeight.Bold) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ setRange(Reports.monthRange(today)) }, Modifier.weight(1f)) { Text(str.thisMonth, fontSize = 12.sp) }
                    OutlinedButton({ setRange(Reports.financialYearRange(today)) }, Modifier.weight(1f)) { Text(str.thisYear, fontSize = 12.sp) }
                    OutlinedButton({ setRange(Reports.financialYearRange(fy.first - 1)) }, Modifier.weight(1f)) { Text(str.lastYear, fontSize = 12.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fromText, onValueChange = { fromText = it.take(10) }, singleLine = true,
                        isError = from == null, label = { Text(str.fromDateLabel) }, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = toText, onValueChange = { toText = it.take(10) }, singleLine = true,
                        isError = to == null, label = { Text(str.toDateLabel) }, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                if (rangeBad) {
                    Text(str.invalidRangeError, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
                if (report != null) {
                    Totals(report)
                    FlowTable(
                        str.byFundTitle,
                        report.byFund.map { f ->
                            val title = Fund.entries.firstOrNull { it.title == f.label }?.displayTitle(lang) ?: f.label
                            f.copy(label = title)
                        },
                        showOut = true
                    )
                    FlowTable(
                        str.byMethodTitle,
                        report.byMethod.map { f ->
                            val label = Method.entries.firstOrNull { it.label == f.label }?.displayLabel(lang) ?: f.label
                            f.copy(label = label)
                        },
                        showOut = true
                    )
                    FlowTable(str.byMonthTitle, report.byMonth, showOut = true)
                    FlowTable(str.byDonorTitle, report.byDonor, showOut = false)
                    Text(str.reportsNote, color = Ink.copy(alpha = 0.7f), fontSize = 12.sp)
                    Button(
                        onClick = {
                            note = shareCsv(context, "Summary", Reports.summaryCsv(report), report, lang).orEmpty()
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Burgundy)
                    ) { Text(str.shareSummaryExcel, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = {
                            note = shareCsv(
                                context, "Ledger", Reports.ledgerCsv(snap.entries, report.fromDay, report.toDay), report, lang
                            ).orEmpty()
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)
                    ) { Text(str.shareFullLedgerExcel, color = Burgundy, fontWeight = FontWeight.Bold) }
                    if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun Totals(r: Report) {
    val str = LocalStrings.current
    Surface(shape = RoundedCornerShape(16.dp), color = androidx.compose.ui.graphics.Color.White, tonalElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TotalLine(str.donationsReceived, r.donationsPaise)
            TotalLine(str.expensesLabel, r.expensesPaise)
            TotalLine(str.surplusDeficit, r.netPaise, bold = true)
        }
    }
}

@Composable
private fun TotalLine(label: String, paise: Long, bold: Boolean = false) {
    Row {
        Text(label, Modifier.weight(1f), color = Ink, fontSize = 16.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(formatRupees(paise), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FlowTable(title: String, rows: List<Flow>, showOut: Boolean) {
    val str = LocalStrings.current
    val ta = LocalAppLang.current == AppLang.TA
    Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    Surface(shape = RoundedCornerShape(14.dp), color = androidx.compose.ui.graphics.Color.White, tonalElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (rows.isEmpty()) Text(str.noEntriesInPeriod, color = Ink.copy(alpha = 0.7f), fontSize = 14.sp)
            rows.forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(f.label, Modifier.weight(1f), color = Ink, fontSize = 14.sp)
                    Column(horizontalAlignment = Alignment.End) {
                        Text((if (ta) "வரவு " else "In ") + formatRupees(f.inPaise), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        if (showOut) Text((if (ta) "செலவு " else "Out ") + formatRupees(f.outPaise), color = Ink.copy(alpha = 0.7f), fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** Writes the CSV (with a byte-order mark so Excel reads rupee text and Tamil names correctly) and opens the share sheet. */
private fun shareCsv(context: Context, kind: String, csv: String, r: Report, lang: AppLang): String? = try {
    val dir = File(context.cacheDir, "reports").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val name = "DharmaNidhi_${kind}_${LocalDate.ofEpochDay(r.fromDay)}_to_${LocalDate.ofEpochDay(r.toDay)}.csv"
    val file = File(dir, name)
    file.writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + csv.toByteArray(Charsets.UTF_8))
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Dharma Nidhi Trust - $kind")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, if (lang == AppLang.TA) "அறிக்கையைப் பகிர்" else "Share report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    null
} catch (_: Exception) {
    if (lang == AppLang.TA) "அறிக்கை கோப்பை உருவாக்க முடியவில்லை. மீண்டும் முயற்சிக்கவும்."
    else "Could not create the report file. Please try again."
}
