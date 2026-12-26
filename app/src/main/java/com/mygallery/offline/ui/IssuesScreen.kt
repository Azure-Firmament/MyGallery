package com.mygallery.offline.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mygallery.offline.data.BackupIssue
import com.mygallery.offline.data.IssueKind
import java.io.File

/** Settings > Back-up issues. */
@Composable
fun IssuesScreen(
    issues: List<BackupIssue>,
    busy: Boolean,
    colors: BackupColors,
    onResolve: (List<BackupIssue>) -> Unit,
    onDismiss: (List<BackupIssue>) -> Unit,
    onLocate: (BackupIssue, File, Boolean) -> Unit,
    onClose: () -> Unit,
    showHidden: Boolean = false,
) {
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var locating by remember { mutableStateOf<Pair<BackupIssue, Boolean>?>(null) }
    BackHandler(onBack = onClose)
    val chosen = issues.filter { it.id in selected }
    Box(Modifier.fillMaxSize().background(colors.bg).pointerInput(Unit) { detectTapGestures { } }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = colors.text) }
                Text("Back-up issues", color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                if (issues.isNotEmpty()) TextButton(onClick = { selected = if (chosen.size == issues.size) emptySet() else issues.map { it.id }.toSet() }) {
                    Text(if (chosen.size == issues.size) "Clear" else "Select all", color = colors.accent)
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accent)
            if (issues.isEmpty() && !busy) Text("Nothing to resolve", color = colors.muted, modifier = Modifier.padding(16.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(issues, key = { it.id }) { issue ->
                    val toggle = { selected = if (issue.id in selected) selected - issue.id else selected + issue.id }
                    Row(Modifier.fillMaxWidth().clickable { toggle() }.padding(horizontal = 6.dp, vertical = 6.dp)) {
                        Checkbox(checked = issue.id in selected, onCheckedChange = { toggle() }, colors = CheckboxDefaults.colors(checkedColor = colors.accent))
                        Column(Modifier.weight(1f).padding(top = 10.dp)) {
                            Text(issue.title, color = colors.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(issue.detail, color = colors.muted, fontSize = 13.sp)
                            Row {
                                @Composable
                                fun action(label: String, run: () -> Unit) {
                                    TextButton(enabled = !busy, onClick = run) { Text(label, color = colors.accent) }
                                }
                                if (issue.kind == IssueKind.FILE_MISSING) {
                                    action("Locate") { locating = issue to false }
                                    if (issue.paused) action("Locate & Reconnect") { locating = issue to true }
                                } else if (issue.resolvable) {
                                    action(
                                        when (issue.kind) {
                                            IssueKind.PAUSED -> "Reconnect"
                                            IssueKind.NOT_IN_BACKUP -> "Back up"
                                            IssueKind.LEFT_OUT -> "Add back"
                                            else -> "Recover"
                                        },
                                    ) { onResolve(listOf(issue)) }
                                }
                                action("Dismiss") { onDismiss(listOf(issue)) }
                            }
                        }
                    }
                }
            }
            if (chosen.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(enabled = !busy, onClick = { onDismiss(chosen); selected = emptySet() }, modifier = Modifier.weight(1f)) {
                    Text("Dismiss ${chosen.size}", color = colors.accent)
                }
                val fixable = chosen.filter { it.resolvable && it.kind != IssueKind.FILE_MISSING }
                Button(
                    enabled = !busy && fixable.isNotEmpty(), onClick = { onResolve(fixable); selected = emptySet() },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White),
                    modifier = Modifier.weight(1f),
                ) { Text("Resolve ${fixable.size}") }
            }
        }
        SlideUp(visible = locating != null) {
            FolderPicker(
                "Locate back-up", "", 0, colors, onBack = { locating = null }, onClose = { locating = null }, showHidden = showHidden,
                pickFile = { found ->
                    locating?.let { (issue, resume) -> onLocate(issue, found, resume) }
                    locating = null
                },
            )
        }
    }
}
