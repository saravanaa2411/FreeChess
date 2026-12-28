package io.github.saravanaa2411.kuttyknight.feature.play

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
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.data.bot.Bot
import io.github.saravanaa2411.kuttyknight.core.engine.BestMoveResult
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.EngineProcessCounter
import io.github.saravanaa2411.kuttyknight.core.engine.SearchLimits
import io.github.saravanaa2411.kuttyknight.core.engine.uci.UciScores
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Temporary screen for M1. Runs Stockfish through the [manager] of the caller and shows the
 * result. The caller stops that engine when the screen goes away, so only one engine runs.
 * In a debug build it also shows how many engine programs are alive.
 */
@Composable
fun EngineTestScreen(
    manager: EngineManager?,
    bots: List<Bot> = emptyList(),
    modifier: Modifier = Modifier,
    /** Debug-only content with the review benchmark; null hides it. */
    benchmark: (@Composable (enabled: Boolean, onRunningChange: (Boolean) -> Unit) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val binaryPath = remember {
        context.applicationContext.applicationInfo.nativeLibraryDir + "/libstockfish.so"
    }
    val debuggable = remember {
        (context.applicationContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }
    var engineCount by remember { mutableStateOf(EngineProcessCounter.count) }

    LaunchedEffect(debuggable) {
        if (!debuggable) return@LaunchedEffect
        while (true) {
            engineCount = EngineProcessCounter.count
            delay(1_000)
        }
    }

    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Not started") }
    var moveText by remember { mutableStateOf("") }
    var evalText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var smokeRunning by remember { mutableStateOf(false) }
    var smokeText by remember { mutableStateOf("") }
    var benchmarkRunning by remember { mutableStateOf(false) }

    fun runBotSmoke() {
        val engine = manager
        if (engine == null) {
            errorText = "The test engine is not ready. Go back and open this screen again."
            return
        }
        val bot = bots.firstOrNull { it.id == BotSmoke.SAMPLE_BOT_ID } ?: bots.firstOrNull()
        if (bot == null) {
            errorText = "No bots loaded."
            return
        }
        smokeRunning = true
        errorText = null
        smokeText = ""
        scope.launch {
            try {
                engine.start()
                val moves = BotSmoke.run(engine, bot)
                val lines = moves.joinToString("\n") { move ->
                    "Move ${move.index}: ${move.uci} from ${move.source} in ${move.elapsedMs} ms"
                }
                smokeText = "Bot ${bot.name}:\n$lines"
                for (move in moves) {
                    Log.d(
                        "BotSmoke",
                        "Bot ${bot.name} move ${move.index}: ${move.uci} from ${move.source} in ${move.elapsedMs} ms",
                    )
                }
                Log.d("BotSmoke", "Done: ${moves.size} moves")
                engine.stop()
            } catch (e: Exception) {
                errorText = e.stackTraceToString()
                runCatching { engine.stop() }
            } finally {
                smokeRunning = false
            }
        }
    }

    fun runTest() {
        val engine = manager
        if (engine == null) {
            errorText = "The test engine is not ready. Go back and open this screen again."
            status = "Failed"
            return
        }
        running = true
        errorText = null
        moveText = ""
        evalText = ""
        scope.launch {
            try {
                status = "Starting the engine..."
                engine.start()

                status = "Searching at depth 10..."
                val startedAt = System.currentTimeMillis()
                val result = engine.bestMove("startpos", SearchLimits(depth = 10))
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
                    val infos = engine.analyze("startpos", depth = 10, multiPv = 1).toList()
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
                    engine.stop()
                    status = "Done (engine stopped)"
                } else {
                    engine.stop()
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
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
        Text("Engine test (temporary)", style = MaterialTheme.typography.titleMedium)

        Button(enabled = !running && !smokeRunning && !benchmarkRunning, onClick = ::runTest) {
            Text(if (running) "Running..." else "Run test")
        }

        if (debuggable) {
            Text(
                text = stringResource(R.string.bot_smoke_hint),
                style = MaterialTheme.typography.bodySmall,
            )
            Button(enabled = !running && !smokeRunning && !benchmarkRunning && manager != null, onClick = ::runBotSmoke) {
                Text(
                    if (smokeRunning) {
                        stringResource(R.string.bot_smoke_running)
                    } else {
                        stringResource(R.string.bot_smoke_button)
                    },
                )
            }
            if (smokeText.isNotEmpty()) {
                Text(stringResource(R.string.bot_smoke_title), style = MaterialTheme.typography.titleSmall)
                SelectionContainer {
                    Text(smokeText, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (benchmark != null) {
                benchmark(!running && !smokeRunning) { value -> benchmarkRunning = value }
            }
        }

        Text("Status: $status", style = MaterialTheme.typography.bodyMedium)
        if (debuggable) {
            Text(
                "Engine programs alive: $engineCount",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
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
