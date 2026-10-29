package com.example.files

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class WorkspaceFileCategory {
    CODE_OR_TEXT,
    HTML,
    IMAGE,
    VIDEO,
    AUDIO,
    BINARY,
    DIRECTORY
}

data class WorkspaceFileItem(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val extension: String,
    val category: WorkspaceFileCategory
)

data class StorageStatsReport(
    val totalBytes: Long,
    val availableBytes: Long,
    val usedBytes: Long,
    val workspaceBytes: Long,
    val workspaceFileCount: Int,
    val backupFileCount: Int
)

data class ProjectDiagnosticIssue(
    val file: String,
    val line: Int,
    val severity: String, // "ERROR", "WARNING", "INFO"
    val message: String
)

class WorkspaceFileManager(private val context: Context) {

    val workspaceRoot: File = File(context.filesDir, "workspace").apply {
        if (!exists()) mkdirs()
    }

    val backupsRoot: File = File(context.filesDir, "backups").apply {
        if (!exists()) mkdirs()
    }

    init {
        seedStarterWorkspaceIfNeeded()
    }

    private fun seedStarterWorkspaceIfNeeded() {
        val marker = File(workspaceRoot, ".seeded_v1")
        if (marker.exists()) return

        val demoProject = File(workspaceRoot, "nova-web-starter").apply { mkdirs() }

        File(demoProject, "index.html").writeText(
            """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>NOVA Diagnostics Demo</title>
              <link rel="stylesheet" href="styles.css" />
            </head>
            <body>
              <main class="container">
                <h1>NOVA Interactive Workspace</h1>
                <p id="status-text">System status: Initializing...</p>
                <!-- Intentional bug: unclosed button tag and mismatched onclick handler name -->
                <button id="action-btn" onclick="runDiagnostc()">Run System Check
              </main>
              <script src="app.js"></script>
            </body>
            </html>
            """.trimIndent()
        )

        File(demoProject, "styles.css").writeText(
            """
            body {
              background: #0B0C12;
              color: #F3F4F8;
              font-family: system-ui, -apple-system, sans-serif;
              margin: 0;
              padding: 24px;
            }
            .container {
              max-width: 540px;
              margin: 0 auto;
              background: #131520;
              border: 1px solid #2D3248;
              border-radius: 14px;
              padding: 20px;
            }
            button {
              background: #8B5CF6;
              color: #FFFFFF;
              border: none;
              border-radius: 8px;
              padding: 10px 16px;
              font-weight: 600;
              cursor: pointer;
            }
            """.trimIndent()
        )

        File(demoProject, "app.js").writeText(
            """
            function runDiagnostic() {
              const statusEl = document.getElementById('status-text');
              if (statusEl) {
                statusEl.textContent = 'System status: All checks passed at ' + new Date().toLocaleTimeString();
              }
            }
            console.log('NOVA starter script loaded.');
            """.trimIndent()
        )

        File(demoProject, "project.json").writeText(
            """
            {
              "name": "nova-web-starter",
              "version": "1.0.0",
              "entry": "index.html",
              "scripts": {
                "validate": "HTML/CSS/JS static diagnostic check"
              }
            }
            """.trimIndent()
        )

        File(workspaceRoot, "notes.md").writeText(
            """
            # NOVA Command Center Workspace
            
            Welcome to your local workspace at `${workspaceRoot.absolutePath}`.
            
            ## Example Prompts to Try in Chat:
            - "Open my HTML file in `nova-web-starter/index.html`, find the problem, fix it, and save a corrected copy."
            - "Inspect my `nova-web-starter` project, identify build errors, and run validation."
            - "Inspect device storage and workspace usage."
            - "Open https://example.com in the browser and summarize the page."
            """.trimIndent()
        )

        marker.writeText(System.currentTimeMillis().toString())
    }

    fun classifyFile(file: File): WorkspaceFileCategory {
        if (file.isDirectory) return WorkspaceFileCategory.DIRECTORY
        return classifyExtension(file.extension.lowercase(Locale.ROOT))
    }

    fun classifyExtension(ext: String): WorkspaceFileCategory {
        return when (ext.lowercase(Locale.ROOT)) {
            "html", "htm" -> WorkspaceFileCategory.HTML
            "txt", "md", "json", "js", "ts", "css", "kt", "kts", "gradle",
            "xml", "yaml", "yml", "sh", "py", "log", "properties", "csv", "toml", "java", "c", "cpp" ->
                WorkspaceFileCategory.CODE_OR_TEXT
            "png", "jpg", "jpeg", "webp", "gif", "bmp", "svg" -> WorkspaceFileCategory.IMAGE
            "mp4", "mkv", "webm", "mov", "avi" -> WorkspaceFileCategory.VIDEO
            "mp3", "wav", "ogg", "m4a", "flac" -> WorkspaceFileCategory.AUDIO
            else -> WorkspaceFileCategory.BINARY
        }
    }

    suspend fun listDirectory(dirPath: String = workspaceRoot.absolutePath): List<WorkspaceFileItem> =
        withContext(Dispatchers.IO) {
            val dir = File(dirPath).let { if (it.exists() && it.isDirectory) it else workspaceRoot }
            val children = dir.listFiles().orEmpty()
            children.sortedWith(
                compareByDescending<File> { it.isDirectory }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            ).map { f ->
                WorkspaceFileItem(
                    name = f.name,
                    path = f.absolutePath,
                    isDirectory = f.isDirectory,
                    sizeBytes = if (f.isDirectory) (f.listFiles()?.size?.toLong() ?: 0L) else f.length(),
                    lastModified = f.lastModified(),
                    extension = f.extension.lowercase(Locale.ROOT),
                    category = classifyFile(f)
                )
            }
        }

    suspend fun listAllFilesRecursive(rootDir: File = workspaceRoot): List<WorkspaceFileItem> =
        withContext(Dispatchers.IO) {
            rootDir.walkTopDown()
                .filter { it != rootDir && !it.name.startsWith(".seeded") }
                .map { f ->
                    WorkspaceFileItem(
                        name = f.relativeTo(workspaceRoot).path,
                        path = f.absolutePath,
                        isDirectory = f.isDirectory,
                        sizeBytes = if (f.isDirectory) 0L else f.length(),
                        lastModified = f.lastModified(),
                        extension = f.extension.lowercase(Locale.ROOT),
                        category = classifyFile(f)
                    )
                }
                .toList()
        }

    fun resolveWorkspaceFile(relativeOrAbsolutePath: String): File {
        val trimmed = relativeOrAbsolutePath.trim()
        val candidate = File(trimmed)
        return if (candidate.isAbsolute && candidate.exists()) {
            candidate
        } else {
            File(workspaceRoot, trimmed.removePrefix("/"))
        }
    }

    suspend fun readFileText(path: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolveWorkspaceFile(path)
            if (!file.exists()) {
                throw IllegalArgumentException("File not found: $path")
            }
            if (file.isDirectory) {
                throw IllegalArgumentException("Path is a directory, not a file: $path")
            }
            if (file.length() > 2 * 1024 * 1024) {
                throw IllegalArgumentException("File exceeds 2 MB text editor limit (${file.length()} bytes).")
            }
            file.readText(Charsets.UTF_8)
        }
    }

    suspend fun writeFileText(
        path: String,
        content: String,
        keepBackup: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val file = resolveWorkspaceFile(path)
            file.parentFile?.mkdirs()
            if (file.exists() && keepBackup) {
                createBackup(file)
            }
            file.writeText(content, Charsets.UTF_8)
            file
        }
    }

    fun createBackup(file: File): File? {
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val backupFile = File(backupsRoot, "${file.name}.$stamp.bak")
            file.copyTo(backupFile, overwrite = true)
            backupFile
        }.getOrNull()
    }

    suspend fun createNewFileOrFolder(
        parentDirPath: String,
        name: String,
        isDirectory: Boolean,
        initialContent: String = ""
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            require(cleanName.isNotEmpty() && !cleanName.contains("..")) {
                "Invalid file or folder name."
            }
            val parent = File(parentDirPath).let { if (it.exists() && it.isDirectory) it else workspaceRoot }
            val target = File(parent, cleanName)
            if (isDirectory) {
                target.mkdirs()
            } else {
                target.parentFile?.mkdirs()
                target.writeText(initialContent, Charsets.UTF_8)
            }
            target
        }
    }

    suspend fun renameFile(path: String, newName: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val source = resolveWorkspaceFile(path)
            require(source.exists()) { "Source file does not exist." }
            val target = File(source.parentFile, newName.trim())
            require(source.renameTo(target)) { "Failed to rename ${source.name} to $newName" }
            target
        }
    }

    suspend fun deleteFileOrFolder(path: String): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val target = resolveWorkspaceFile(path)
            require(target.exists()) { "File not found." }
            if (target.isFile) {
                createBackup(target)
            }
            target.deleteRecursively()
        }
    }

    /**
     * Imports a user-selected Android SAF document URI into the workspace so it can be
     * edited, inspected, or processed with full backup protection.
     */
    suspend fun importSafUriToWorkspace(uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "imported_file_${System.currentTimeMillis()}"
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    displayName = cursor.getString(nameIndex) ?: displayName
                }
            }
            val targetFile = File(workspaceRoot, displayName)
            resolver.openInputStream(uri)?.use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Could not open input stream for selected URI.")
            targetFile
        }
    }

    suspend fun saveTextToSafUri(uri: Uri, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            } ?: throw IllegalStateException("Unable to open destination URI for writing.")
        }
    }

    /**
     * Computes a human-readable line-by-line unified diff between original and proposed text.
     */
    fun computeUnifiedDiff(
        fileName: String,
        original: String,
        proposed: String
    ): String {
        val oldLines = original.lines()
        val newLines = proposed.lines()
        val sb = StringBuilder()
        sb.appendLine("--- a/$fileName")
        sb.appendLine("+++ b/$fileName")

        val maxLen = maxOf(oldLines.size, newLines.size)
        var changesCount = 0
        for (i in 0 until maxLen) {
            val oldLine = oldLines.getOrNull(i)
            val newLine = newLines.getOrNull(i)
            when {
                oldLine == newLine && oldLine != null -> {
                    sb.appendLine("  ${i + 1}: $oldLine")
                }
                oldLine != null && newLine != null -> {
                    sb.appendLine("- ${i + 1}: $oldLine")
                    sb.appendLine("+ ${i + 1}: $newLine")
                    changesCount++
                }
                oldLine != null -> {
                    sb.appendLine("- ${i + 1}: $oldLine")
                    changesCount++
                }
                newLine != null -> {
                    sb.appendLine("+ ${i + 1}: $newLine")
                    changesCount++
                }
            }
        }
        if (changesCount == 0) {
            return "No differences detected."
        }
        return sb.toString().trimEnd()
    }

    /**
     * Runs genuine static diagnostics across a project folder in the workspace,
     * checking HTML tag balance, JSON validity, CSS brace balance, and JS handler references.
     */
    suspend fun runProjectDiagnostics(projectPath: String): List<ProjectDiagnosticIssue> =
        withContext(Dispatchers.IO) {
            val dir = resolveWorkspaceFile(projectPath).let {
                if (it.isDirectory) it else it.parentFile ?: workspaceRoot
            }
            val issues = mutableListOf<ProjectDiagnosticIssue>()
            val files = dir.walkTopDown().filter { it.isFile }.toList()

            val jsFunctionNames = mutableSetOf<String>()
            files.filter { it.extension.equals("js", ignoreCase = true) }.forEach { jsFile ->
                val text = runCatching { jsFile.readText() }.getOrDefault("")
                Regex("""function\s+([a-zA-Z0-9_]+)\s*\(""").findAll(text).forEach { match ->
                    jsFunctionNames.add(match.groupValues[1])
                }
                val openBraces = text.count { it == '{' }
                val closeBraces = text.count { it == '}' }
                if (openBraces != closeBraces) {
                    issues.add(
                        ProjectDiagnosticIssue(
                            file = jsFile.name,
                            line = 1,
                            severity = "ERROR",
                            message = "Unbalanced curly braces in JavaScript: $openBraces '{' vs $closeBraces '}'."
                        )
                    )
                }
            }

            files.forEach { file ->
                val ext = file.extension.lowercase(Locale.ROOT)
                val lines = runCatching { file.readLines() }.getOrDefault(emptyList())
                val fullText = lines.joinToString("\n")

                when (ext) {
                    "html", "htm" -> {
                        lines.forEachIndexed { idx, line ->
                            if (line.contains("<button") && !line.contains("</button>") &&
                                !fullText.substringAfter(line).contains("</button>")
                            ) {
                                issues.add(
                                    ProjectDiagnosticIssue(
                                        file = file.name,
                                        line = idx + 1,
                                        severity = "ERROR",
                                        message = "Unclosed <button> element detected."
                                    )
                                )
                            }
                            val onclickMatch = Regex("""onclick=["']([a-zA-Z0-9_]+)\(""").find(line)
                            if (onclickMatch != null && jsFunctionNames.isNotEmpty()) {
                                val calledFn = onclickMatch.groupValues[1]
                                if (calledFn !in jsFunctionNames) {
                                    issues.add(
                                        ProjectDiagnosticIssue(
                                            file = file.name,
                                            line = idx + 1,
                                            severity = "ERROR",
                                            message = "onclick handler calls '$calledFn()', which is not defined in project JS files (available: ${jsFunctionNames.joinToString()})."
                                        )
                                    )
                                }
                            }
                        }
                    }
                    "json" -> {
                        try {
                            val trimmed = fullText.trim()
                            if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
                        } catch (e: Exception) {
                            issues.add(
                                ProjectDiagnosticIssue(
                                    file = file.name,
                                    line = 1,
                                    severity = "ERROR",
                                    message = "Invalid JSON syntax: ${e.localizedMessage}"
                                )
                            )
                        }
                    }
                    "css" -> {
                        val open = fullText.count { it == '{' }
                        val close = fullText.count { it == '}' }
                        if (open != close) {
                            issues.add(
                                ProjectDiagnosticIssue(
                                    file = file.name,
                                    line = 1,
                                    severity = "ERROR",
                                    message = "Unbalanced CSS blocks: $open '{' vs $close '}'."
                                )
                            )
                        }
                    }
                }
            }
            issues
        }

    fun getStorageStats(): StorageStatsReport {
        val statFs = StatFs(Environment.getDataDirectory().path)
        val total = statFs.totalBytes
        val avail = statFs.availableBytes
        val used = (total - avail).coerceAtLeast(0L)

        val wsFiles = workspaceRoot.walkTopDown().filter { it.isFile }.toList()
        val wsBytes = wsFiles.sumOf { it.length() }
        val backupCount = backupsRoot.listFiles()?.size ?: 0

        return StorageStatsReport(
            totalBytes = total,
            availableBytes = avail,
            usedBytes = used,
            workspaceBytes = wsBytes,
            workspaceFileCount = wsFiles.size,
            backupFileCount = backupCount
        )
    }
}
