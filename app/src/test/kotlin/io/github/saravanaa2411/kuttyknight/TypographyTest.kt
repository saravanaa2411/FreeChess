package io.github.saravanaa2411.kuttyknight

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import io.github.saravanaa2411.kuttyknight.ui.theme.NunitoFontFamily
import io.github.saravanaa2411.kuttyknight.ui.theme.ThemeStyle
import io.github.saravanaa2411.kuttyknight.ui.theme.appTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The Kids text styles use the bundled Nunito font; the Adult text styles use the system font. */
class TypographyTest {

    private fun styles(typography: Typography): List<TextStyle> = listOf(
        typography.displayLarge,
        typography.displayMedium,
        typography.displaySmall,
        typography.headlineLarge,
        typography.headlineMedium,
        typography.headlineSmall,
        typography.titleLarge,
        typography.titleMedium,
        typography.titleSmall,
        typography.bodyLarge,
        typography.bodyMedium,
        typography.bodySmall,
        typography.labelLarge,
        typography.labelMedium,
        typography.labelSmall,
    )

    @Test
    fun kidsTextUsesNunitoForEveryStyle() {
        val kids = styles(appTypography(ThemeStyle.KIDS))
        assertEquals(15, kids.size)
        for (style in kids) {
            assertEquals(NunitoFontFamily, style.fontFamily)
        }
    }

    @Test
    fun adultTextKeepsTheSystemFont() {
        val adult = styles(appTypography(ThemeStyle.ADULT))
        val plain = styles(Typography())
        assertEquals(plain, adult)
        for (style in adult) {
            assertNotEquals(NunitoFontFamily, style.fontFamily)
        }
    }
}
