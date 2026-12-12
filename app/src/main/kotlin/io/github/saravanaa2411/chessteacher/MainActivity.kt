package io.github.saravanaa2411.chessteacher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.saravanaa2411.chessteacher.feature.play.EngineTestScreen
import io.github.saravanaa2411.chessteacher.feature.play.PlayScreen
import io.github.saravanaa2411.chessteacher.ui.theme.ChessTeacherTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ChessTeacherTheme {
                var showEngineTest by rememberSaveable { mutableStateOf(false) }
                if (showEngineTest) {
                    Column(Modifier.fillMaxSize()) {
                        TextButton(onClick = { showEngineTest = false }) {
                            Text("Back to play")
                        }
                        EngineTestScreen(Modifier.weight(1f))
                    }
                } else {
                    PlayScreen(onOpenEngineTest = { showEngineTest = true })
                }
            }
        }
    }
}
