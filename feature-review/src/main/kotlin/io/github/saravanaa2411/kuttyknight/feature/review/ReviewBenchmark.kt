package io.github.saravanaa2411.kuttyknight.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.engine.EngineException
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.EngineMemory
import io.github.saravanaa2411.kuttyknight.core.engine.EngineOptions
import io.github.saravanaa2411.kuttyknight.core.engine.EngineProcessCounter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The built-in benchmark game: 40 moves, 80 plies, so 81 searches. It is a fixed game and is
 * never saved to My games or to the saved reviews.
 */
internal const val BENCHMARK_GAME_PGN =
    "1. f4 e5 2. a4 Ne7 3. h3 Ng8 4. e3 Qh4+ 5. Ke2 Bd6 6. Na3 Bf8 7. Nb5 Nh6 8. e4 Ke7 " +
        "9. Nxc7 a5 10. Nd5+ Kd8 11. g3 Qe7 12. Kf3 g5 13. Be2 f5 14. Ra3 Qf7 15. Ne7 Bxe7 " +
        "16. g4 gxf4 17. b4 axb4 18. Bd3 fxg4+ 19. Kg2 g3 20. h4 Bg5 21. Rh3 Qf5 22. Qg4 Qg6 " +
        "23. Qd1 Rxa4 24. c3 Nf7 25. Qf1 f3+ 26. Qxf3 Qg7 27. Bb2 Qg8 28. Ba6 b6 29. Bc1 Nd6 " +
        "30. d4 Rxa3 31. Bf4 Qf7 32. cxb4 Rf8 33. Bxg3 Ra2+ 34. Kf1 Rh8 35. Bd3 Nf5 36. Ba6 Ne3+ " +
        "37. Ke1 Qc4 38. Qf8+ Rxf8 39. Bxc8 exd4 40. Bh2 Ng2+ *"

/** What the benchmark panel shows. */
data class BenchmarkUiState(
    val running: Boolean = false,
    val speed: ReviewSpeed = ReviewSpeed.NORMAL,
    /** True to run with 1 thread, like a weaker phone. */
    val singleThread: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val keepScreenOn: Boolean = false,
    val report: String? = null,
    val failed: Boolean = false,
)

/**
 * Runs the review benchmark on the built-in game: Quick, Normal or Deep, with the normal
 * review threads or 1 thread. It never reads or writes saved reviews or My games, puts the
 * engine options back afterwards, and stops the engine.
 */
internal class ReviewBenchmarkController(
    private val manager: EngineManager?,
    private val environment: ReviewReportEnvironment,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockNanos: () -> Long = System::nanoTime,
    private val newStallMonitor: () -> StallMonitor = { NoStallMonitor },
    private val engineMemoryReader: (Long?) -> Long? = { pid -> pid?.let(EngineMemory::residentBytes) },
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var job: Job? = null
    private var monitor: StallMonitor? = null

    private val _uiState = MutableStateFlow(BenchmarkUiState())
    val uiState: StateFlow<BenchmarkUiState> = _uiState.asStateFlow()

    fun selectSpeed(speed: ReviewSpeed) {
        if (_uiState.value.running) return
        _uiState.update { it.copy(speed = speed) }
    }

    fun setSingleThread(single: Boolean) {
        if (_uiState.value.running) return
        _uiState.update { it.copy(singleThread = single) }
    }

    /** Starts the benchmark with the chosen speed and thread count. */
    fun start() {
        if (_uiState.value.running) return
        val engine = manager
        val speed = _uiState.value.speed
        val single = _uiState.value.singleThread
        val baseOptions = EngineOptions(
            hashMb = EngineMemory.hashMbFor(environment.ramBytes),
            threads = EngineMemory.PLAY_THREADS,
        )
        val runThreads = if (single) 1 else EngineMemory.reviewThreads(environment.cores)
        val hashMb = baseOptions.hashMb
        val positions = reviewPositions(BENCHMARK_GAME_PGN)
        val total = positions?.moveCount ?: 0
        val tracker = ReviewTimingTracker(
            positionsTotal = if (positions == null) 0 else total + 1,
            timeCapMs = speed.moveTimeMs,
            clockNanos = clockNanos,
        )
        val stall = newStallMonitor()
        monitor = stall
        stall.start()
        _uiState.update {
            it.copy(running = true, keepScreenOn = true, report = null, failed = false, done = 0, total = total)
        }
        job = scope.launch {
            var status = STATUS_DONE
            var error: String? = null
            try {
                if (engine == null) throw EngineException(ENGINE_NOT_READY)
                if (positions == null) throw EngineException(BAD_GAME)
                // Baseline first: the play options of this phone, which are put back at the end.
                engine.start()
                engine.applyOptions(baseOptions)
                if (runThreads != baseOptions.threads) engine.setThreads(runThreads)
                for (position in 0..total) {
                    currentCoroutineContext().ensureActive()
                    val result = reviewSearch(engine, positions.fens[position], speed.limits, clockNanos)
                    tracker.onSearch(position, result)
                    _uiState.update { it.copy(done = position.coerceAtMost(total)) }
                }
                _uiState.update { it.copy(done = total) }
            } catch (e: CancellationException) {
                status = STATUS_CANCELLED
            } catch (e: Exception) {
                status = STATUS_FAILED
                error = e.message
            } finally {
                val summary = runCatching { monitor?.stop() }.getOrNull() ?: StallSummary()
                monitor = null
                tracker.addStallSummary(summary)
                withContext(NonCancellable) {
                    val memory = runCatching { engineMemoryReader(engine?.pid) }.getOrNull()
                    // Put the engine options back, then stop the engine.
                    runCatching { engine?.applyOptions(baseOptions) }
                    runCatching { engine?.stop() }
                    val text = tracker.finish().toText(
                        environment = environment,
                        speed = speed,
                        threads = runThreads,
                        hashMb = hashMb,
                        benchmark = true,
                        status = status,
                        error = error,
                        engineMemoryBytes = memory,
                        aliveEngines = EngineProcessCounter.count,
                    )
                    _uiState.update {
                        it.copy(
                            running = false,
                            keepScreenOn = false,
                            report = text,
                            failed = status == STATUS_FAILED,
                        )
                    }
                }
                job = null
            }
        }
    }

    /** Stops the benchmark. The engine stops and the report shows the work done so far. */
    fun cancel() {
        if (!_uiState.value.running) return
        job?.cancel()
    }

    /** The screen closed: stops the run and the engine and releases the screen-on flag. */
    fun close() {
        job?.cancel()
        job = null
        monitor?.stop()
        monitor = null
        scope.cancel()
        _uiState.update { it.copy(running = false, keepScreenOn = false) }
    }

    private companion object {
        const val STATUS_DONE = "done"
        const val STATUS_CANCELLED = "cancelled"
        const val STATUS_FAILED = "failed"
        const val ENGINE_NOT_READY = "The test engine is not ready."
        const val BAD_GAME = "The benchmark game cannot be read."
    }
}

/**
 * The debug-only "Review benchmark" panel on the Engine test screen: speed and thread choice,
 * progress, Cancel and the timing report. It shows only when the caller passes it (debug builds).
 */
@Composable
fun ReviewBenchmarkPanel(
    manager: EngineManager?,
    environment: ReviewReportEnvironment,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    newStallMonitor: () -> StallMonitor = { NoStallMonitor },
    onRunningChange: (Boolean) -> Unit = {},
) {
    val controller = remember(manager, environment) {
        ReviewBenchmarkController(
            manager = manager,
            environment = environment,
            newStallMonitor = newStallMonitor,
        )
    }
    val state by controller.uiState.collectAsState()
    DisposableEffect(controller) {
        onDispose { controller.close() }
    }
    LaunchedEffect(state.running) {
        onRunningChange(state.running)
    }
    KeepScreenOn(state.keepScreenOn)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.benchmark_title),
            style = MaterialTheme.typography.titleSmall,
        )
        if (!state.running) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                ReviewSpeed.entries.forEach { speed ->
                    val selected = speed == state.speed
                    TextButton(onClick = { controller.selectSpeed(speed) }) {
                        Text(
                            text = stringResource(benchmarkSpeedLabel(speed)),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                val normal = !state.singleThread
                TextButton(onClick = { controller.setSingleThread(false) }) {
                    Text(
                        text = stringResource(R.string.benchmark_threads_normal),
                        fontWeight = if (normal) FontWeight.Bold else FontWeight.Normal,
                        color = if (normal) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
                TextButton(onClick = { controller.setSingleThread(true) }) {
                    Text(
                        text = stringResource(R.string.benchmark_threads_single),
                        fontWeight = if (!normal) FontWeight.Bold else FontWeight.Normal,
                        color = if (!normal) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
            Button(enabled = enabled, onClick = controller::start) {
                Text(stringResource(R.string.benchmark_start))
            }
            if (state.failed) {
                Text(
                    text = stringResource(R.string.benchmark_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        } else {
            val total = state.total.coerceAtLeast(1)
            LinearProgressIndicator(
                progress = { (state.done.toFloat() / total).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.benchmark_progress, state.done, state.total),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = controller::cancel) {
                    Text(stringResource(R.string.review_cancel))
                }
            }
        }
        state.report?.let { report ->
            TimingReportCard(report, Modifier.fillMaxWidth())
        }
    }
}

private fun benchmarkSpeedLabel(speed: ReviewSpeed): Int = when (speed) {
    ReviewSpeed.QUICK -> R.string.review_quick
    ReviewSpeed.NORMAL -> R.string.review_normal
    ReviewSpeed.DEEP -> R.string.review_deep
}
