package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.files.WorkspaceFileManager
import com.example.security.CommandSafetyValidator
import com.example.security.SafetyRiskLevel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `verify NOVA app name and command safety validator and workspace seeding`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("NOVA", appName)

        // Verify CommandSafetyValidator risk classification
        val safeCheck = CommandSafetyValidator.analyzeCommand("uname -a")
        assertEquals(SafetyRiskLevel.SAFE, safeCheck.riskLevel)

        val pkgCheck = CommandSafetyValidator.analyzeCommand("pkg install ffmpeg")
        assertEquals(SafetyRiskLevel.REQUIRES_CONFIRMATION, pkgCheck.riskLevel)

        val highRiskCheck = CommandSafetyValidator.analyzeCommand("rm -rf /")
        assertEquals(SafetyRiskLevel.HIGH_RISK_WARNING, highRiskCheck.riskLevel)

        // Verify WorkspaceFileManager seeds starter project and computes unified diffs
        val fileManager = WorkspaceFileManager(context)
        val htmlResult = fileManager.readFileText("nova-web-starter/index.html")
        assertTrue(htmlResult.isSuccess)
        val diff = fileManager.computeUnifiedDiff("index.html", "line1", "line1_fixed")
        assertTrue(diff.contains("- 1: line1"))
        assertTrue(diff.contains("+ 1: line1_fixed"))
    }
}
