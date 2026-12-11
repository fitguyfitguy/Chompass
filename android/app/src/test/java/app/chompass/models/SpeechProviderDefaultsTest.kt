package app.chompass.models

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechProviderDefaultsTest {
    @Test
    fun openAiUsesGptTranscribe() {
        assertEquals("gpt-transcribe", SpeechProvider.OPENAI.defaultModel)
    }

    @Test
    fun assemblyAiUsesUniversal36Pro() {
        assertEquals("universal-3-6-pro", SpeechProvider.ASSEMBLY_AI.defaultModel)
    }
}
