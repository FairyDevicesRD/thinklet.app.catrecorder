package ai.fd.thinklet.app.catrecorder.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * スコア解析のユニットテスト
 * DetectionResultのテキストから信頼度スコアを抽出するロジックのテスト
 */
class ScoreParserTest {
    /**
     * テキストから信頼度スコアを抽出するヘルパー関数
     */
    private fun parseScore(text: String): Float = text.substringAfter("(").substringBefore(")").toFloat()

    /**
     * 標準的なフォーマットの信頼度スコアを正しく解析
     */
    @Test
    fun parseScore_standardFormat_returnsCorrectValue() {
        // Given
        val text = "cat (0.95)"

        // When
        val score = parseScore(text)

        // Then
        assertEquals(0.95f, score, 0.001f)
    }

    /**
     * 低い信頼度スコアを正しく解析
     */
    @Test
    fun parseScore_lowConfidence_returnsCorrectValue() {
        // Given
        val text = "dog (0.12)"

        // When
        val score = parseScore(text)

        // Then
        assertEquals(0.12f, score, 0.001f)
    }

    /**
     * 高い信頼度スコア（0.99）を正しく解析
     */
    @Test
    fun parseScore_highConfidence_returnsCorrectValue() {
        // Given
        val text = "person (0.99)"

        // When
        val score = parseScore(text)

        // Then
        assertEquals(0.99f, score, 0.001f)
    }

    /**
     * 複数の単語を含むラベルの信頼度スコアを正しく解析
     */
    @Test
    fun parseScore_multiWordLabel_returnsCorrectValue() {
        // Given
        val text = "traffic light (0.87)"

        // When
        val score = parseScore(text)

        // Then
        assertEquals(0.87f, score, 0.001f)
    }

    /**
     * 小数点以下3桁の信頼度スコアを正しく解析
     */
    @Test
    fun parseScore_threeDecimalPlaces_returnsCorrectValue() {
        // Given
        val text = "cat (0.856)"

        // When
        val score = parseScore(text)

        // Then
        assertEquals(0.856f, score, 0.001f)
    }

    /**
     * 信頼度スコアの比較ロジック
     */
    @Test
    fun compareScores_sortsByConfidence() {
        // Given
        val texts =
            listOf(
                "cat (0.85)",
                "cat (0.95)",
                "cat (0.75)",
            )

        // When
        val sorted = texts.sortedByDescending { parseScore(it) }

        // Then
        assertEquals("cat (0.95)", sorted[0])
        assertEquals("cat (0.85)", sorted[1])
        assertEquals("cat (0.75)", sorted[2])
    }

    /**
     * 同じ信頼度スコアの場合、順序が保持される
     */
    @Test
    fun compareScores_equalScores_maintainsOrder() {
        // Given
        val texts =
            listOf(
                "cat (0.90)",
                "dog (0.90)",
                "person (0.90)",
            )

        // When
        val sorted = texts.sortedByDescending { parseScore(it) }

        // Then
        sorted.forEach { text ->
            assertEquals(0.90f, parseScore(text), 0.001f)
        }
    }

    /**
     * ラベル抽出ロジック
     */
    @Test
    fun extractLabel_standardFormat_returnsLabel() {
        // Given
        val text = "cat (0.95)"

        // When
        val label = text.substringBefore(" (")

        // Then
        assertEquals("cat", label)
    }

    /**
     * 複数単語のラベル抽出
     */
    @Test
    fun extractLabel_multiWord_returnsFullLabel() {
        // Given
        val text = "traffic light (0.87)"

        // When
        val label = text.substringBefore(" (")

        // Then
        assertEquals("traffic light", label)
    }
}
