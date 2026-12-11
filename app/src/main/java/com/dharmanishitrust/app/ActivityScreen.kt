package com.dharmanishitrust.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Every line of the books with search and filters. Tapping a line opens its details (and receipt sharing). */
@Composable
internal fun ActivityScreen(snap: Snapshot, onSelect: (Entry) -> Unit, onClose: () -> Unit) {
    val str = LocalStrings.current
    val lang = LocalAppLang.current
    var text by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<Kind?>(null) }
    var method by remember { mutableStateOf<Method?>(null) }
    var fund by remember { mutableStateOf<Fund?>(null) }
    var fromText by remember { mutableStateOf("") }
    var toText by remember { mutableStateOf("") }

    val from = if (fromText.isBlank()) null else parseDate(fromText)
    val to = if (toText.isBlank()) null else parseDate(toText)
    val fromBad = fromText.isNotBlank() && from == null
    val toBad = toText.isNotBlank() && to == null
    val filter = EntryFilter(text, kind, fund, method, from?.toEpochDay(), to?.toEpochDay())
    val results = remember(snap, text, kind, method, fund, from, to) { Search.apply(snap.entries, filter) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        LightStatusBarEffect()
        Surface(Modifier.fillMaxSize(), color = WarmIvory) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(str.allActivity, Modifier.weight(1f), color = Burgundy, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onClose) { Text(str.close, color = Burgundy, fontWeight = FontWeight.Bold) }
                }
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(60) }, singleLine = true,
                    label = { Text(str.searchHint) },
                    modifier = Modifier.fillMaxWidth()
                )
                ChipRow {
                    FilterChip(kind == null, { kind = null }, { Text(str.filterAll) })
                    FilterChip(kind == Kind.DONATION, { kind = if (kind == Kind.DONATION) null else Kind.DONATION }, { Text(str.filterDonations) })
                    FilterChip(kind == Kind.EXPENSE, { kind = if (kind == Kind.EXPENSE) null else Kind.EXPENSE }, { Text(str.filterExpenses) })
                    FilterChip(kind == Kind.TRANSFER, { kind = if (kind == Kind.TRANSFER) null else Kind.TRANSFER }, { Text(str.filterTransfers) })
                }
                ChipRow {
                    Method.entries.forEach { m ->
                        FilterChip(method == m, { method = if (method == m) null else m }, { Text(m.displayLabel(lang)) })
                    }
                }
                ChipRow {
                    Fund.entries.forEach { f ->
                        FilterChip(fund == f, { fund = if (fund == f) null else f }, { Text(f.displayTitle(lang)) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fromText, onValueChange = { fromText = it.take(10) }, singleLine = true, isError = fromBad,
                        label = { Text(str.fromDateLabel) }, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = toText, onValueChange = { toText = it.take(10) }, singleLine = true, isError = toBad,
                        label = { Text(str.toDateLabel) }, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                if (fromBad || toBad) {
                    Text(str.badDateFormat, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(
                        str.entriesCount(results.size, snap.entries.size),
                        Modifier.weight(1f).padding(vertical = 6.dp),
                        color = Ink.copy(alpha = 0.7f), fontSize = 13.sp
                    )
                    if (!filter.isEmpty) {
                        TextButton(onClick = {
                            text = ""; kind = null; method = null; fund = null; fromText = ""; toText = ""
                        }) { Text(str.clearFilters, color = Burgundy) }
                    }
                }
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(results, key = { it.id }) { e ->
                        TransactionRow(e, cancelled = e.id in snap.cancelledIds) { onSelect(e) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}
