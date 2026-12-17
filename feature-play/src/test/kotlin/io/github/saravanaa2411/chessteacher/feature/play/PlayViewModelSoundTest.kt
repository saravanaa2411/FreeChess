package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Square
import io.github.saravanaa2411.chessteacher.core.data.game.FakeGameRepository
import io.github.saravanaa2411.chessteacher.core.data.game.GameOutcome
import io.github.saravanaa2411.chessteacher.core.data.game.GameRecord
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.FakeEngineProcess
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The sounds and the short vibration of a game. */
class PlayViewModelSoundTest {

    private fun square(name: String) = Square.of(name)!!

    private class FakeSoundPlayer : SoundPlayer {
        val events = mutableListOf<SoundEvent>()
        val volumes = mutableListOf<Float>()

        override fun play(event: SoundEvent, volume: Float) {
            events += event
            volumes += volume
        }

        override fun release() = Unit
    }

    private class FakeHaptics : Haptics {
        var ticks = 0

        override fun onMove() {
            ticks++
        }
    }

    /** The view model with its fake engine, its fake sounds and a way to wait. */
    private class Harness(
        private val initialSound: Boolean = true,
        initialHaptics: Boolean = false,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
    ) {
        val fake = FakeEngineProcess()
        val repository = FakeGameRepository()
        val settings = FakeSettings(initialSound = initialSound, initialHaptics = initialHaptics)
        val sounds = FakeSoundPlayer()
        val haptics = FakeHaptics()
        private val manager = EngineManager(
            createProcess = { fake },
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val viewModel = PlayViewModel(
            createEngine = { manager },
            repository = repository,
            settingsRepository = settings,
            dispatcher = dispatcher,
            soundPlayer = sounds,
            haptics = haptics,
        )

        init {
            replyWith("e7e5")
        }

        /** Makes the fake answer its searches with [move]. */
        fun replyWith(move: String) {
            fake.bestMoveLine = "bestmove $move"
            fake.infoLines = listOf(
                "info depth 1 seldepth 1 multipv 1 score cp 20 nodes 10 nps 1000 hashfull 0 " +
                    "tbhits 0 time 1 pv $move",
            )
        }

        fun startEngine() {
            viewModel.startSession()
            await("the engine is ready") { viewModel.uiState.value.engineReady }
            // The settings arrive on a background thread.
            await("the settings are read") {
                viewModel.uiState.value.soundEnabled == initialSound
            }
        }

        fun play(level: Int = 10, color: ColorChoice = ColorChoice.WHITE) {
            viewModel.onLevelChange(level)
            viewModel.onColorChoice(color)
            viewModel.startGame()
        }

        fun await(what: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
            val deadline = System.currentTimeMillis() + timeoutMillis
            while (System.currentTimeMillis() < deadline) {
                if (condition()) return
                Thread.sleep(10)
            }
            fail("Timed out waiting until $what")
        }
    }

    @Test
    fun theHumanMoveAndTheEngineAnswerMakeOneSoundEach() {
        val harness = Harness()
        harness.startEngine()
        harness.play()

        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))

        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        assertEquals(listOf(SoundEvent.MOVE, SoundEvent.MOVE), harness.sounds.events)
        harness.viewModel.close()
    }

    @Test
    fun theSoundFollowsTheMoveForBothSides() {
        val harness = Harness()
        harness.replyWith("e2e4")
        harness.startEngine()
        harness.play(color = ColorChoice.BLACK)
        harness.await("the engine moved first") {
            harness.viewModel.uiState.value.moveHistory.size == 1
        }

        harness.replyWith("e4d5")
        harness.viewModel.onDrop(square("d7"), square("d5"))

        harness.await("the capture came back") {
            harness.viewModel.uiState.value.moveHistory.size == 3
        }
        assertEquals(
            listOf(SoundEvent.MOVE, SoundEvent.MOVE, SoundEvent.CAPTURE),
            harness.sounds.events,
        )
        harness.viewModel.close()
    }

    @Test
    fun nothingIsPlayedWhenTheSoundIsOff() {
        val harness = Harness(initialSound = false)
        harness.startEngine()
        assertFalse(harness.viewModel.uiState.value.soundEnabled)
        harness.play()

        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))

        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        assertTrue("No sound may play", harness.sounds.events.isEmpty())
        harness.viewModel.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theMuteSwitchStopsTheSoundAndIsStored() {
        val dispatcher = UnconfinedTestDispatcher()
        val harness = Harness(dispatcher = dispatcher)
        harness.startEngine()
        harness.play()

        harness.viewModel.onSoundEnabledChange(false)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(false, harness.settings.storedSound)
        assertFalse(harness.viewModel.uiState.value.soundEnabled)

        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))

        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        assertTrue("No sound may play after the mute", harness.sounds.events.isEmpty())
        harness.viewModel.close()
    }

    @Test
    fun aResumedGameMakesNoSoundForItsOldMoves() {
        val harness = Harness()
        runBlocking {
            val game = GameState.startPosition()
            game.makeMoveUci("e2e4")
            harness.repository.save(
                null,
                GameRecord(500L, game.toPgn(), game.toFen(), Color.WHITE, 12, GameOutcome.ONGOING),
            )
        }
        harness.viewModel.loadSavedGame()
        harness.await("the resume prompt shows") { harness.viewModel.uiState.value.resumeGame != null }

        harness.viewModel.startSession()
        harness.viewModel.resumeSavedGame()
        harness.await("the engine answered the new move") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }

        // Only the new move of the engine makes a sound. The resumed e4 does not.
        assertEquals(listOf(SoundEvent.MOVE), harness.sounds.events)
        harness.viewModel.close()
    }

    @Test
    fun resigningPlaysTheGameOverSound() {
        val harness = Harness()
        harness.startEngine()
        harness.play()

        harness.viewModel.resign()

        assertEquals(listOf(SoundEvent.GAME_OVER), harness.sounds.events)
        harness.viewModel.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theVibrationIsOffUntilTheSettingIsOn() {
        val dispatcher = UnconfinedTestDispatcher()
        val harness = Harness(dispatcher = dispatcher)
        harness.startEngine()
        harness.play()

        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        assertEquals("The vibration is off by default", 0, harness.haptics.ticks)

        harness.viewModel.onHapticsEnabledChange(true)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(true, harness.settings.storedHaptics)

        harness.viewModel.onSquareTap(square("g1"))
        harness.viewModel.onSquareTap(square("f3"))
        harness.await("the human moved") {
            harness.viewModel.uiState.value.moveHistory.size >= 3
        }
        assertTrue("The move must tick once", harness.haptics.ticks >= 1)
        harness.viewModel.close()
    }

}
