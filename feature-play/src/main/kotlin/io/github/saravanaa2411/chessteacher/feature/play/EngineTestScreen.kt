package io.github.saravanaa2411.chessteacher.feature.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.chessteacher.core.engine.BestMoveResult
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.SearchLimits
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScores
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Temporary screen for M1. Starts Stockfish through [EngineManager] and shows
 * the result. It goes away when the play screen is real.
 */
@Composable
fun EngineTestScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val binaryPath = remember {
        context.applicationContext.applicationInfo.nativeLibraryDir + "/libstockfish.so"
    }
    val manager = remember { EngineManager(binaryPath) }

    DisposableEffect(manager) {
        onDispose {
            // Best effort: the screen is gone, so stop the engine on a new scope.
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { manager.stop() }
        }
    }

    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Not started") }
    var moveText by remember { mutableStateOf("") }
    var evalText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun runTest() {
        running = true
        errorText = null
        moveText = ""
        evalText = ""
        scope.launch {
            try {
                status = "Starting the engine..."
                manager.start()

                status = "Searching at depth 10..."
                val startedAt = System.currentTimeMillis()
                val result = manager.bestMove("startpos", SearchLimits(depth = 10))
                val elapsed = System.currentTimeMillis() - startedAt
                when (result) {
                    is BestMoveResult.Move -> {
                        val ponder = result.ponder?.let { " (ponder $it)" } ?: ""
                        moveText = "Bestmove: ${result.move}$ponder\nTime: $elapsed ms"
                    }

                    BestMoveResult.NoMove -> moveText = "Bestmove: none"
                    is BestMoveResult.Failure -> {
                        errorText = result.message
                        status = "Failed"
                    }
                }

                if (errorText == null) {
                    status = "Analyzing..."
                    val infos = manager.analyze("startpos", depth = 10, multiPv = 1).toList()
                    val last = infos.lastOrNull()
                    if (last != null) {
                        val cp = UciScores.whiteCentipawns(last.score, whiteToMove = true)
                        val percent = cp?.let {
                            (UciScores.winProbabilityForWhite(it) * 100).roundToInt()
                        }
                        evalText = buildString {
                            append("Eval: ")
                            append(cp ?: "no score")
                            append(" cp from White")
                            if (percent != null) append(" (White wins $percent%)")
                            append("\nPV: ")
                            append(last.pv.joinToString(" "))
                            append("\nInfo lines: ")
                            append(infos.size)
                        }
                    }
                    manager.stop()
                    status = "Done (engine stopped)"
                } else {
                    manager.stop()
                }
            } catch (e: Exception) {
                errorText = e.stackTraceToString()
                status = "Failed"
            } finally {
                running = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Chess Teacher", style = MaterialTheme.typography.headlineSmall)
        Text("Engine test (temporary)", style = MaterialTheme.typography.titleMedium)

        Button(enabled = !running, onClick = ::runTest) {
            Text(if (running) "Running..." else "Run test")
        }

        Text("Status: $status", style = MaterialTheme.typography.bodyMedium)
        Text("Binary: $binaryPath", style = MaterialTheme.typography.bodySmall)

        if (moveText.isNotEmpty()) {
            Text(moveText, style = MaterialTheme.typography.bodyMedium)
        }
        if (evalText.isNotEmpty()) {
            Text(evalText, style = MaterialTheme.typography.bodyMedium)
        }

        errorText?.let { text ->
            Text("Error", style = MaterialTheme.typography.titleSmall)
            SelectionContainer {
                Text(text, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
