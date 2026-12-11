package io.github.saravanaa2411.chessteacher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.saravanaa2411.chessteacher.feature.play.PlayScreen
import io.github.saravanaa2411.chessteacher.ui.theme.ChessTeacherTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ChessTeacherTheme {
                PlayScreen()
            }
        }
    }
}
