package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.engine.uci.UciInfo
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciMessage
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciParser
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One Stockfish process, used safely from coroutines.
 *
 * - All engine input and output runs on [ioDispatcher].
 * - One search at a time. A new search asks the old one to stop first.
 * - When the caller is cancelled, "stop" goes out and the manager waits for
 *   "bestmove", so the engine is ready for the next search.
 */
class EngineManager(
    private val createProcess: () -> EngineProcess,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val handshakeTimeoutMillis: Long = DEFAULT_HANDSHAKE_TIMEOUT_MILLIS,
    private val searchTimeoutMillis: Long = DEFAULT_SEARCH_TIMEOUT_MILLIS,
    private val progressMinIntervalMillis: Long = DEFAULT_PROGRESS_MIN_INTERVAL_MILLIS,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /** Starts the engine at [binaryPath]. */
    constructor(binaryPath: String) : this({ StockfishProcess(binaryPath) })

    private val lifecycle = Mutex()
    private val searchLock = Mutex()

    @Volatile
    private var process: EngineProcess? = null

    @Volatile
    private var searching: Boolean = false

    /** The strength options the engine uses now. Analysis puts these back afterwards. */
    @Volatile
    private var strengthState: StrengthState = StrengthState()

    /** True after [start] and before [stop]. */
    val isRunning: Boolean
        get() = process != null

    /** The process id of the running engine, or null. */
    val pid: Long?
        get() = process?.pid

    /** Starts the engine and finishes the UCI handshake. */
    suspend fun start() {
        lifecycle.withLock {
            if (process != null) return@withLock
            val candidate = createProcess()
            try {
                withContext(ioDispatcher) { candidate.start() }
                send(candidate, "uci")
                awaitMessage(candidate, now() + handshakeTimeoutMillis) { it is UciMessage.UciOk }
                    ?: throw EngineException("No \"uciok\" from the engine within $handshakeTimeoutMillis ms")
                send(candidate, "isready")
                awaitMessage(candidate, now() + handshakeTimeoutMillis) { it is UciMessage.ReadyOk }
                    ?: throw EngineException("No \"readyok\" from the engine within $handshakeTimeoutMillis ms")
                process = candidate
            } catch (e: CancellationException) {
                discard(candidate)
                throw e
            } catch (e: Exception) {
                discard(candidate)
                throw EngineException("Cannot start the engine: ${e.message}", e)
            }
        }
    }

    /** Sends "quit", then lets the process kill itself after a 2 second wait. */
    suspend fun stop() {
        lifecycle.withLock {
            val running = process ?: return@withLock
            process = null
            withContext(ioDispatcher + NonCancellable) {
                runCatching { running.writeLine("quit") }
                runCatching { running.stop() }
            }
        }
    }

    /**
     * Searches [fen] once. [fen] may be "startpos" or a full FEN string.
     * A search that is still running is stopped first.
     */
    suspend fun bestMove(fen: String, limits: SearchLimits): BestMoveResult {
        val running = process ?: return BestMoveResult.Failure(NOT_STARTED)
        requestStop(running)
        return searchLock.withLock {
            val engine = process ?: return@withLock BestMoveResult.Failure(NOT_STARTED)
            runSearch(engine, fen, limits)
        }
    }

    /**
     * Searches [fen] and emits every "info" line as it arrives.
     * The flow ends after "bestmove". Collecting again starts a new search.
     */
    fun analyze(fen: String, depth: Int, multiPv: Int = 1): Flow<UciInfo> = flow {
        val running = process ?: throw EngineException(NOT_STARTED)
        requestStop(running)
        searchLock.withLock {
            val engine = process ?: throw EngineException(NOT_STARTED)
            try {
                send(engine, "setoption name MultiPV value ${multiPv.coerceAtLeast(1)}")
                send(engine, "isready")
                awaitMessage(engine, now() + handshakeTimeoutMillis) { it is UciMessage.ReadyOk }
                    ?: throw EngineException("No \"readyok\" from the engine within $handshakeTimeoutMillis ms")
                send(engine, positionCommand(fen))
                send(engine, "go depth ${depth.coerceAtLeast(1)}")
                // The search is on only after "go". Before that there is nothing to stop.
                searching = true

                val deadline = now() + searchTimeoutMillis
                while (true) {
                    val line = nextLine(engine, deadline) ?: run {
                        markDeadIfNeeded(engine)
                        throw EngineException(failureText(engine, "bestmove", searchTimeoutMillis))
                    }
                    when (val message = UciParser.parse(line)) {
                        is UciMessage.Info -> emit(message.info)
                        is UciMessage.BestMove -> return@withLock
                        else -> Unit
                    }
                }
            } catch (e: CancellationException) {
                if (searching) withContext(ioDispatcher + NonCancellable) { stopAndDrain(engine) }
                throw e
            } finally {
                searching = false
            }
        }
    }

    /**
     * Searches [fen] with [multiPv] top lines and returns them, best first.
     *
     * MultiPV goes back to 1 afterwards, also after a cancel or a failure, so the next
     * search sees the engine as usual. Throws [EngineException] when the search fails.
     */
    suspend fun candidateMoves(fen: String, limits: SearchLimits, multiPv: Int): List<CandidateMove> {
        val running = process ?: throw EngineException(NOT_STARTED)
        requestStop(running)
        val lines = sortedMapOf<Int, UciInfo>()
        try {
            searchLock.withLock {
                val engine = process ?: throw EngineException(NOT_STARTED)
                try {
                    send(engine, "setoption name $OPTION_MULTI_PV value ${multiPv.coerceAtLeast(1)}")
                    send(engine, "isready")
                    awaitMessage(engine, now() + handshakeTimeoutMillis) { it is UciMessage.ReadyOk }
                        ?: throw EngineException("No \"readyok\" from the engine within $handshakeTimeoutMillis ms")
                    send(engine, positionCommand(fen))
                    send(engine, limits.toGoCommand())
                    searching = true

                    val deadline = now() + searchTimeoutMillis
                    while (true) {
                        val line = nextLine(engine, deadline) ?: run {
                            markDeadIfNeeded(engine)
                            throw EngineException(failureText(engine, "bestmove", searchTimeoutMillis))
                        }
                        when (val message = UciParser.parse(line)) {
                            is UciMessage.Info -> {
                                val info = message.info
                                // The last line for a MultiPV index is the deepest one.
                                if (info.pv.isNotEmpty()) {
                                    lines[(info.multipv ?: 1).coerceAtLeast(1)] = info
                                }
                            }

                            is UciMessage.BestMove -> break
                            else -> Unit
                        }
                    }
                } catch (e: CancellationException) {
                    if (searching) withContext(ioDispatcher + NonCancellable) { stopAndDrain(engine) }
                    throw e
                } catch (e: EngineException) {
                    markDeadIfNeeded(engine)
                    throw e
                } finally {
                    searching = false
                }
            }
        } finally {
            // The next search must not keep MultiPV, also after a cancel or a failure.
            withContext(NonCancellable) {
                runCatching { setOption(OPTION_MULTI_PV, "1") }
            }
        }
        return lines.values.mapNotNull { info ->
            val uci = info.pv.firstOrNull() ?: return@mapNotNull null
            val score = info.score
            CandidateMove(
                uci = uci,
                scoreCp = (score as? UciScore.Centipawns)?.value,
                mateIn = (score as? UciScore.Mate)?.moves,
                depth = info.depth ?: 0,
                pv = info.pv,
            )
        }.sortedByDescending { it.strength }
    }

    /**
     * Analyses one position and emits updates as the engine works.
     *
     * - The search uses full strength and up to [AnalysisRequest.lines] top lines.
     * - The first [AnalysisUpdate.Progress] comes at once, then at most every
     *   [progressMinIntervalMillis].
     * - The previous strength and MultiPV 1 come back afterwards, also after a cancel or a
     *   failure. A bot game keeps its settings.
     * - Cancelling the collection sends "stop", waits for "bestmove" and leaves the engine
     *   clean for the next search. No update arrives after the cancel.
     * - A checkmate or stalemate position gives [AnalysisUpdate.Done] with no lines and no
     *   search. A position with one legal move gives that move, flagged as forced.
     */
    fun analyzePosition(request: AnalysisRequest): Flow<AnalysisUpdate> = flow {
        when (val probe = probePosition(request.fen)) {
            PositionProbe.BadFen -> emit(AnalysisUpdate.Failed("Bad FEN: ${request.fen}"))
            is PositionProbe.Terminal -> emit(AnalysisUpdate.Done(emptyList(), null, probe.flag))
            is PositionProbe.Forced -> emit(forcedDone(probe.move))
            is PositionProbe.Search -> searchPosition(request, probe.whiteToMove)
        }
    }

    /** One analysis search. Always runs at full strength, then puts the old settings back. */
    private suspend fun FlowCollector<AnalysisUpdate>.searchPosition(
        request: AnalysisRequest,
        whiteToMove: Boolean,
    ) {
        val running = process
        if (running == null) {
            emit(AnalysisUpdate.Failed(NOT_STARTED))
            return
        }
        requestStop(running)
        var previous: StrengthState? = null
        try {
            searchLock.withLock {
                val engine = process ?: throw EngineException(NOT_STARTED)
                previous = strengthState
                try {
                    send(engine, "setoption name $OPTION_LIMIT_STRENGTH value false")
                    send(engine, "setoption name $OPTION_SKILL_LEVEL value $FULL_SKILL_LEVEL")
                    send(engine, "setoption name $OPTION_MULTI_PV value ${request.lines}")
                    send(engine, "isready")
                    awaitMessage(engine, now() + handshakeTimeoutMillis) { it is UciMessage.ReadyOk }
                        ?: throw EngineException("No \"readyok\" from the engine within $handshakeTimeoutMillis ms")
                    send(engine, positionCommand(request.fen))
                    // Writing "go" and marking the search as on must be one step: a cancel
                    // that lands right after "go" must still send "stop".
                    withContext(ioDispatcher) {
                        engine.writeLine(request.limits.toGoCommand())
                        searching = true
                    }
                    searchLines(engine, request, whiteToMove)
                } catch (e: CancellationException) {
                    if (searching) withContext(ioDispatcher + NonCancellable) { stopAndDrain(engine) }
                    throw e
                } catch (e: EngineException) {
                    if (searching && engine.isAlive) {
                        withContext(ioDispatcher + NonCancellable) { stopAndDrain(engine) }
                    }
                    markDeadIfNeeded(engine)
                    emit(AnalysisUpdate.Failed(e.message ?: ENGINE_FAILED))
                } finally {
                    searching = false
                }
            }
        } finally {
            // The next search, and the next bot move, must see the old settings.
            val restore = previous
            withContext(NonCancellable) {
                if (restore != null) runCatching { restoreStrength(restore) }
                runCatching { setOption(OPTION_MULTI_PV, "1") }
            }
        }
    }

    /** Reads engine lines until "bestmove" and emits progress and the final result. */
    private suspend fun FlowCollector<AnalysisUpdate>.searchLines(
        engine: EngineProcess,
        request: AnalysisRequest,
        whiteToMove: Boolean,
    ) {
        val collector = AnalysisCollector(whiteToMove, request.lines)
        val throttle = ProgressThrottle(progressMinIntervalMillis, clock)
        val deadline = now() + searchTimeoutMillis
        while (true) {
            val line = nextLine(engine, deadline) ?: run {
                markDeadIfNeeded(engine)
                throw EngineException(failureText(engine, "bestmove", searchTimeoutMillis))
            }
            when (val message = UciParser.parse(line)) {
                is UciMessage.Info -> {
                    val info = message.info
                    val lines = collector.accept(info)
                    if (lines != null && throttle.shouldEmit()) {
                        emit(
                            AnalysisUpdate.Progress(
                                depth = info.depth ?: 0,
                                nodes = info.nodes ?: 0,
                                nodesPerSecond = info.nps ?: 0,
                                lines = lines,
                            ),
                        )
                    }
                }

                is UciMessage.BestMove -> {
                    emit(AnalysisUpdate.Done(collector.lines(), message.move))
                    return
                }

                else -> Unit
            }
        }
    }

    private fun forcedDone(move: String): AnalysisUpdate.Done {
        val line = AnalysisLine(
            rank = 1,
            firstMove = move,
            pv = listOf(move),
            score = null,
            depth = 0,
        )
        return AnalysisUpdate.Done(listOf(line), move, PositionFlag.FORCED)
    }

    /**
     * Sets one engine option and waits until the engine is ready again. A failure marks the
     * process dead, so the caller knows to start a new one.
     */
    suspend fun setOption(name: String, value: String?) {
        val command = if (value == null) "setoption name $name" else "setoption name $name value $value"
        searchLock.withLock {
            val engine = process ?: throw EngineException(NOT_STARTED)
            try {
                send(engine, command)
                send(engine, "isready")
                awaitMessage(engine, now() + handshakeTimeoutMillis) { it is UciMessage.ReadyOk }
                    ?: throw EngineException("No \"readyok\" after setting $name")
                recordOption(name, value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                markDeadIfNeeded(engine)
                throw e
            }
        }
    }

    /**
     * Sets the memory and thread options of the engine. Call it after [start], because a new
     * process starts with the engine defaults.
     */
    suspend fun applyOptions(options: EngineOptions) {
        setOption(OPTION_HASH, options.hashMb.toString())
        setThreads(options.threads)
    }

    /** Sets the number of search threads, at least one. */
    suspend fun setThreads(threads: Int) {
        setOption(OPTION_THREADS, threads.coerceAtLeast(1).toString())
    }

    /**
     * Limits the engine strength to about [elo] Elo, clamped to the range the
     * engine supports. Null means full strength.
     */
    suspend fun setStrength(elo: Int?) {
        if (elo == null) {
            setOption(OPTION_LIMIT_STRENGTH, "false")
        } else {
            setOption(OPTION_LIMIT_STRENGTH, "true")
            setOption(OPTION_ELO, elo.coerceIn(MIN_ELO, MAX_ELO).toString())
        }
    }

    private suspend fun runSearch(engine: EngineProcess, fen: String, limits: SearchLimits): BestMoveResult {
        try {
            send(engine, positionCommand(fen))
            send(engine, limits.toGoCommand())
            // The search is on only after "go". Before that there is nothing to stop.
            searching = true

            val deadline = now() + searchTimeoutMillis
            while (true) {
                val line = nextLine(engine, deadline) ?: run {
                    markDeadIfNeeded(engine)
                    return BestMoveResult.Failure(failureText(engine, "bestmove", searchTimeoutMillis))
                }
                when (val message = UciParser.parse(line)) {
                    is UciMessage.BestMove -> return if (message.move == null) {
                        BestMoveResult.NoMove
                    } else {
                        BestMoveResult.Move(message.move, message.ponder)
                    }

                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            if (searching) withContext(ioDispatcher + NonCancellable) { stopAndDrain(engine) }
            throw e
        } catch (e: EngineException) {
            markDeadIfNeeded(engine)
            return BestMoveResult.Failure(e.message ?: "The engine stopped.")
        } finally {
            searching = false
        }
    }

    /** Asks a running search to stop, so the next one can start at once. */
    private suspend fun requestStop(engine: EngineProcess) {
        if (!searching) return
        runCatching { send(engine, "stop") }
    }

    /** Sends "stop" and reads lines until "bestmove". Runs without cancellation. */
    private fun stopAndDrain(engine: EngineProcess) {
        runCatching { engine.writeLine("stop") }
        val deadline = now() + searchTimeoutMillis
        while (now() < deadline) {
            val left = deadline - now()
            val line = engine.readLine(left.coerceAtMost(POLL_SLICE_MILLIS))
            if (line == null) {
                if (!engine.isAlive) return
                continue
            }
            if (UciParser.parse(line) is UciMessage.BestMove) return
        }
    }

    /** Reads one line, checking for cancellation between short waits. */
    private suspend fun nextLine(engine: EngineProcess, deadline: Long): String? {
        while (true) {
            currentCoroutineContext().ensureActive()
            val left = deadline - now()
            if (left <= 0) return null
            val line = read(engine, left.coerceAtMost(POLL_SLICE_MILLIS))
            if (line != null) return line
            if (!engine.isAlive) return null
        }
    }

    private suspend fun awaitMessage(
        engine: EngineProcess,
        deadline: Long,
        matches: (UciMessage) -> Boolean,
    ): UciMessage? {
        while (true) {
            val line = nextLine(engine, deadline) ?: return null
            val message = UciParser.parse(line)
            if (matches(message)) return message
        }
    }

    private suspend fun send(engine: EngineProcess, line: String) {
        withContext(ioDispatcher) { engine.writeLine(line) }
    }

    private suspend fun read(engine: EngineProcess, timeoutMillis: Long): String? =
        withContext(ioDispatcher) { engine.readLine(timeoutMillis) }

    /** Drops a dead process, so [start] can make a new one. */
    private suspend fun markDeadIfNeeded(engine: EngineProcess) {
        if (engine.isAlive) return
        if (process === engine) process = null
        withContext(ioDispatcher + NonCancellable) { runCatching { engine.stop() } }
    }

    private suspend fun discard(engine: EngineProcess) {
        if (process === engine) process = null
        withContext(ioDispatcher + NonCancellable) { runCatching { engine.stop() } }
    }

    private fun failureText(engine: EngineProcess, what: String, timeoutMillis: Long): String =
        if (engine.isAlive) {
            "The engine did not send \"$what\" within $timeoutMillis ms."
        } else {
            "The engine stopped before it sent \"$what\". Call start() again."
        }

    /** Remembers a strength option the engine now uses, so analysis can put it back. */
    private fun recordOption(name: String, value: String?) {
        val current = strengthState
        strengthState = when (name) {
            OPTION_LIMIT_STRENGTH ->
                current.copy(limitStrength = value?.equals("true", ignoreCase = true) == true)
            OPTION_ELO -> current.copy(elo = value?.toIntOrNull() ?: current.elo)
            OPTION_SKILL_LEVEL -> current.copy(skillLevel = value?.toIntOrNull() ?: current.skillLevel)
            else -> current
        }
    }

    /** Puts the strength options back to [state]. */
    private suspend fun restoreStrength(state: StrengthState) {
        setOption(OPTION_LIMIT_STRENGTH, state.limitStrength.toString())
        setOption(OPTION_ELO, state.elo.toString())
        setOption(OPTION_SKILL_LEVEL, state.skillLevel.toString())
    }

    private data class StrengthState(
        val limitStrength: Boolean = false,
        val elo: Int = MIN_ELO,
        val skillLevel: Int = FULL_SKILL_LEVEL,
    )

    private fun positionCommand(fen: String): String {
        val trimmed = fen.trim()
        return if (trimmed == "startpos" || trimmed.startsWith("startpos ")) {
            "position $trimmed"
        } else {
            "position fen $trimmed"
        }
    }

    private fun now(): Long = clock()

    companion object {
        /** Lowest Elo the engine accepts for [setStrength]. */
        const val MIN_ELO: Int = 1320

        /** Highest Elo the engine accepts for [setStrength]. */
        const val MAX_ELO: Int = 3190

        const val DEFAULT_HANDSHAKE_TIMEOUT_MILLIS: Long = 10_000
        const val DEFAULT_SEARCH_TIMEOUT_MILLIS: Long = 60_000

        /** Progress updates go out at most about 10 times per second. */
        const val DEFAULT_PROGRESS_MIN_INTERVAL_MILLIS: Long = 100

        private const val POLL_SLICE_MILLIS = 50L
        private const val NOT_STARTED = "The engine is not started. Call start() first."
        private const val ENGINE_FAILED = "The analysis failed."
        private const val FULL_SKILL_LEVEL = 20
        private const val OPTION_LIMIT_STRENGTH = "UCI_LimitStrength"
        private const val OPTION_ELO = "UCI_Elo"
        private const val OPTION_SKILL_LEVEL = "Skill Level"
        private const val OPTION_HASH = "Hash"
        private const val OPTION_THREADS = "Threads"
        private const val OPTION_MULTI_PV = "MultiPV"
    }
}
