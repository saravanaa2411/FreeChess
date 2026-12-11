package io.github.saravanaa2411.chessteacher.feature.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.chessteacher.core.engine.EngineReply
import io.github.saravanaa2411.chessteacher.core.engine.StockfishEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Temporary screen for P1.1. Starts Stockfish and shows what it says.
 * It goes away when the play screen is real.
 */
@Composable
fun EngineTestScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var running by remember { mutableStateOf(false) }
    var reply by remember { mutableStateOf<EngineReply?>(null) }
    var binaryInfo by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Chess Teacher", style = MaterialTheme.typography.headlineSmall)
        Text("Engine test (temporary)", style = MaterialTheme.typography.titleMedium)

        Button(
            enabled = !running,
            onClick = {
                running = true
                reply = null
                val path = context.applicationContext.applicationInfo.nativeLibraryDir +
                    "/libstockfish.so"
                binaryInfo = "Binary: $path"
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        StockfishEngine(path).run(depth = 10)
                    }
                    reply = result
                    binaryInfo = "Binary: $path"
                    running = false
                }
            },
        ) {
            Text(if (running) "Running..." else "Run test")
        }

        Text(binaryInfo, style = MaterialTheme.typography.bodySmall)

        reply?.let { r ->
            Text("Bestmove: ${r.bestMove ?: "(none)"}")
            Text("Time: ${r.elapsedMillis} ms")
            r.error?.let {
                Text("Error", style = MaterialTheme.typography.titleSmall)
                SelectionContainer {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text("Raw replies (${r.lines.size} lines)")
            SelectionContainer {
                Text(r.lines.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
