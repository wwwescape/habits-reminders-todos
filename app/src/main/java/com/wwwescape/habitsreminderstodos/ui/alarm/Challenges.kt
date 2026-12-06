package com.wwwescape.habitsreminderstodos.ui.alarm

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.wwwescape.habitsreminderstodos.R
import com.wwwescape.habitsreminderstodos.data.db.Challenge
import com.wwwescape.habitsreminderstodos.data.db.Subtask
import com.wwwescape.habitsreminderstodos.ui.components.NfcReader
import com.wwwescape.habitsreminderstodos.ui.components.QrScanner
import com.wwwescape.habitsreminderstodos.ui.components.nfcState
import com.wwwescape.habitsreminderstodos.util.challengeLabelRes
import kotlinx.coroutines.launch
import java.io.File
import kotlin.random.Random

/**
 * What Done asks for first. [onPassed] gets the photo's file path for a photo challenge, null
 * otherwise. Closing the dialog just goes back to the reminder, still ringing.
 */
@Composable
fun ChallengeDialog(
    challenge: Challenge,
    title: String,
    subtasks: List<Subtask>,
    expectedKey: String,
    onToggleSubtask: (Subtask, Boolean) -> Unit,
    onPassed: (proof: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(challengeLabelRes(challenge))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (challenge) {
                    Challenge.NONE -> LaunchedEffect(Unit) { onPassed(null) }
                    Challenge.CHECKLIST -> ChecklistChallenge(subtasks, onToggleSubtask) { onPassed(null) }
                    Challenge.HOLD -> HoldChallenge { onPassed(null) }
                    Challenge.TYPE -> TypeChallenge(title) { onPassed(null) }
                    Challenge.MATH -> MathChallenge { onPassed(null) }
                    Challenge.NFC -> NfcChallenge(expectedKey) { onPassed(null) }
                    Challenge.QR -> QrChallenge(expectedKey) { onPassed(null) }
                    Challenge.PHOTO -> PhotoChallenge(onPassed)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ChecklistChallenge(subtasks: List<Subtask>, onToggle: (Subtask, Boolean) -> Unit, onPassed: () -> Unit) {
    Hint(stringResource(R.string.challenge_checklist_hint))
    subtasks.forEach { subtask ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = subtask.done, onCheckedChange = { onToggle(subtask, it) })
            Text(subtask.title)
        }
    }
    val allDone = subtasks.all { it.done }
    Button(onClick = onPassed, enabled = allDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_done)) }
}

/** Press and hold for three seconds; letting go early starts over. */
@Composable
fun HoldChallenge(onPassed: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val label = stringResource(R.string.challenge_hold_hint)
    Hint(label)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.extraLarge)
            .semantics {
                contentDescription = label
                // Screen readers can't hold; a double tap counts.
                onClick { onPassed(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val job = scope.launch {
                        progress.animateTo(1f, tween(durationMillis = ((1f - progress.value) * 3000).toInt(), easing = LinearEasing))
                        onPassed()
                    }
                    tryAwaitRelease()
                    if (progress.value < 1f) {
                        job.cancel()
                        scope.launch { progress.animateTo(0f, tween(250)) }
                    }
                })
            },
    ) {
        Text(stringResource(R.string.challenge_hold_button), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
    LinearProgressIndicator(progress = { progress.value }, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun TypeChallenge(title: String, onPassed: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    Hint(stringResource(R.string.challenge_type_hint))
    Text(title, style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(value = typed, onValueChange = { typed = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
    val matches = typed.trim().equals(title.trim(), ignoreCase = true)
    Button(onClick = onPassed, enabled = matches, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_done)) }
}

private data class Sum(val a: Int, val b: Int, val c: Int) {
    val answer: Int get() = a * b + c
    override fun toString() = "$a × $b + $c"
}

/** Three sums in a row; a wrong answer gets a new sum. */
@Composable
private fun MathChallenge(onPassed: () -> Unit) {
    fun newSum() = Sum(Random.nextInt(3, 13), Random.nextInt(3, 13), Random.nextInt(1, 30))
    var sum by remember { mutableStateOf(newSum()) }
    var solved by remember { mutableIntStateOf(0) }
    var answer by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Hint(stringResource(R.string.challenge_math_hint, solved + 1, 3))
    Text("$sum = ?", style = MaterialTheme.typography.headlineSmall)
    OutlinedTextField(
        value = answer,
        onValueChange = { answer = it.filter(Char::isDigit).take(4); wrong = false },
        singleLine = true,
        isError = wrong,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = {
            if (answer.toIntOrNull() == sum.answer) {
                solved++
                if (solved >= 3) onPassed()
            } else {
                wrong = true
            }
            sum = newSum()
            answer = ""
        },
        enabled = answer.isNotEmpty(),
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.action_check)) }
}

@Composable
private fun NfcChallenge(expected: String, onPassed: () -> Unit) {
    val context = LocalContext.current
    var wrong by remember { mutableStateOf(false) }
    when (nfcState(context)) {
        null -> Hint(stringResource(R.string.nfc_missing))
        false -> Hint(stringResource(R.string.nfc_off))
        true -> {
            Hint(stringResource(R.string.challenge_nfc_hint))
            NfcReader { id -> if (id.equals(expected, ignoreCase = true)) onPassed() else wrong = true }
            if (wrong) Text(stringResource(R.string.challenge_wrong_tag), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun QrChallenge(expected: String, onPassed: () -> Unit) {
    var wrong by remember { mutableStateOf(false) }
    Hint(stringResource(R.string.challenge_qr_hint))
    QrScanner(onCode = { code -> if (code == expected) onPassed() else wrong = true })
    if (wrong) Text(stringResource(R.string.challenge_wrong_code), color = MaterialTheme.colorScheme.error)
}

/** Takes a photo with the camera app into the app's own storage; it never leaves the phone. */
@Composable
private fun PhotoChallenge(onPassed: (String?) -> Unit) {
    val context = LocalContext.current
    val file = remember {
        File(context.filesDir, "proof").apply { mkdirs() }.let { File(it, "proof-${System.currentTimeMillis()}.jpg") }
    }
    val uri: Uri = remember { FileProvider.getUriForFile(context, "${context.packageName}.files", file) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken && file.length() > 0) onPassed(file.absolutePath)
    }
    Hint(stringResource(R.string.challenge_photo_hint))
    Button(onClick = { launcher.launch(uri) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(stringResource(R.string.action_take_photo))
    }
}
