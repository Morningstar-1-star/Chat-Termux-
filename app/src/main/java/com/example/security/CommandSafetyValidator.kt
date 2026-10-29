package com.example.security

enum class SafetyRiskLevel {
    SAFE,
    REQUIRES_CONFIRMATION,
    HIGH_RISK_WARNING
}

data class SafetyAssessment(
    val riskLevel: SafetyRiskLevel,
    val title: String,
    val explanation: String,
    val matchedRules: List<String> = emptyList()
)

object CommandSafetyValidator {

    private val highRiskPatterns = listOf(
        Regex("""\brm\s+(-[a-zA-Z]*r[a-zA-Z]*f|-[a-zA-Z]*f[a-zA-Z]*r)\b""") to
            "Recursive forced deletion (rm -rf) can permanently destroy workspace or user files.",
        Regex("""(curl|wget)\s+[^|]+\|\s*(sh|bash|zsh|python)""") to
            "Piping remote web scripts directly into a shell executes untrusted code without inspection.",
        Regex("""\b(mkfs|dd\s+if=|fdisk|reboot|shutdown)\b""") to
            "Low-level block or system power command detected.",
        Regex("""\b(su|sudo|magisk|tsu)\b""") to
            "Root escalation command detected. NOVA operates strictly without root privileges.",
        Regex("""\bchmod\s+(-R\s+)?777\b""") to
            "Overly permissive file mode (chmod 777) exposes files to unauthorized access."
    )

    private val confirmationPatterns = listOf(
        Regex("""\b(pkg|apt|apt-get|pip|pip3|npm|yarn|cargo)\s+(install|remove|uninstall|upgrade|dist-upgrade|purge)\b""") to
            "Installing, updating, or removing packages modifies your Linux environment and consumes storage/bandwidth.",
        Regex("""\brm\s+""") to
            "File deletion command requires confirmation before removing data.",
        Regex("""\b(mv|cp)\s+-f\b""") to
            "Force move/copy may overwrite existing files.",
        Regex("""\bgit\s+(reset\s+--hard|clean\s+-fd|push\s+--force|clone)\b""") to
            "Git operation clones external code or discards uncommitted working tree changes.",
        Regex("""\bffmpeg\b.*-y\b""") to
            "FFmpeg with -y overwrites output media files without prompting."
    )

    fun analyzeCommand(
        command: String,
        requireShellApprovalByDefault: Boolean = false,
        requirePackageApproval: Boolean = true
    ): SafetyAssessment {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            return SafetyAssessment(
                riskLevel = SafetyRiskLevel.SAFE,
                title = "Empty command",
                explanation = "No command to execute."
            )
        }

        val highRiskMatches = highRiskPatterns.mapNotNull { (regex, reason) ->
            if (regex.containsMatchIn(trimmed)) reason else null
        }
        if (highRiskMatches.isNotEmpty()) {
            return SafetyAssessment(
                riskLevel = SafetyRiskLevel.HIGH_RISK_WARNING,
                title = "High-Risk Command Detected",
                explanation = highRiskMatches.joinToString(" "),
                matchedRules = highRiskMatches
            )
        }

        val confirmationMatches = confirmationPatterns.mapNotNull { (regex, reason) ->
            if (regex.containsMatchIn(trimmed)) reason else null
        }
        if (confirmationMatches.isNotEmpty() && requirePackageApproval) {
            return SafetyAssessment(
                riskLevel = SafetyRiskLevel.REQUIRES_CONFIRMATION,
                title = "Confirmation Required",
                explanation = confirmationMatches.joinToString(" "),
                matchedRules = confirmationMatches
            )
        }

        if (requireShellApprovalByDefault) {
            return SafetyAssessment(
                riskLevel = SafetyRiskLevel.REQUIRES_CONFIRMATION,
                title = "Shell Command Approval",
                explanation = "Your security settings require confirmation before running shell commands.",
                matchedRules = listOf("Global shell confirmation policy")
            )
        }

        return SafetyAssessment(
            riskLevel = SafetyRiskLevel.SAFE,
            title = "Verified Safe Inspection Command",
            explanation = "Read-only or harmless workspace command."
        )
    }

    fun isPathInsideWorkspace(targetPath: String, workspaceRoot: String): Boolean {
        return try {
            val canonicalRoot = java.io.File(workspaceRoot).canonicalPath
            val canonicalTarget = java.io.File(targetPath).canonicalPath
            canonicalTarget.startsWith(canonicalRoot) ||
                canonicalTarget.startsWith("/data/data/com.termux/files")
        } catch (_: Exception) {
            false
        }
    }
}
