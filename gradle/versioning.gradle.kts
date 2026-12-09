import groovy.json.JsonSlurper
import java.io.File

fun runGit(vararg args: String): Pair<Int, String> {
    return try {
        val process = ProcessBuilder(listOf("git") + args.toList())
            .directory(rootProject.projectDir)
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().readText().trim()
        val exitCode = process.waitFor()
        exitCode to output
    } catch (e: Exception) {
        -1 to (e.message ?: "git execution error")
    }
}

@Suppress("UNCHECKED_CAST")
fun parseJsonFile(file: File): Map<String, Any?> {
    if (!file.exists()) {
        throw GradleException("Required metadata file missing: ${file.absolutePath}")
    }
    val parsed = JsonSlurper().parse(file)
    return parsed as? Map<String, Any?>
        ?: throw GradleException("Invalid JSON object in ${file.name}")
}

tasks.register("validateVersionHistory") {
    group = "verification"
    description = "Validates version.json against Git commit history and Git tags to enforce monotonic versionCode and immutable releases."

    doLast {
        val versionFile = rootProject.file("version.json")
        val data = parseJsonFile(versionFile)

        val channelOverride = (project.findProperty("versionChannel") as? String)
            ?: System.getenv("VERSION_CHANNEL")
        val activeChannel = (channelOverride ?: (data["activeChannel"] as? String) ?: "stable").lowercase()
        if (activeChannel !in listOf("stable", "beta")) {
            throw GradleException("Invalid activeChannel '$activeChannel' in version.json. Expected 'stable' or 'beta'.")
        }

        @Suppress("UNCHECKED_CAST")
        val stable = data["stable"] as? Map<String, Any?>
            ?: throw GradleException("Missing 'stable' object in version.json")
        @Suppress("UNCHECKED_CAST")
        val beta = data["beta"] as? Map<String, Any?>
            ?: throw GradleException("Missing 'beta' object in version.json")
        @Suppress("UNCHECKED_CAST")
        val history = data["history"] as? List<Map<String, Any?>> ?: emptyList()

        val stableCode = (stable["versionCode"] as? Number)?.toInt()
            ?: throw GradleException("Missing stable.versionCode in version.json")
        val stableName = stable["versionName"] as? String
            ?: throw GradleException("Missing stable.versionName in version.json")
        val betaCode = (beta["versionCode"] as? Number)?.toInt()
            ?: throw GradleException("Missing beta.versionCode in version.json")
        val betaName = beta["versionName"] as? String
            ?: throw GradleException("Missing beta.versionName in version.json")
        val minSupported = (data["minimumSupportedVersionCode"] as? Number)?.toInt()
            ?: throw GradleException("Missing minimumSupportedVersionCode in version.json")

        val selectedCode = if (activeChannel == "beta") betaCode else stableCode
        val selectedName = if (activeChannel == "beta") betaName else stableName

        if (selectedCode <= 0 || stableCode <= 0 || betaCode <= 0) {
            throw GradleException("versionCode must be positive integers (stable=$stableCode, beta=$betaCode).")
        }
        if (stableCode == betaCode) {
            throw GradleException("stable.versionCode ($stableCode) and beta.versionCode ($betaCode) must be distinct so version codes are never reused across channels.")
        }
        if (minSupported > stableCode) {
            throw GradleException("minimumSupportedVersionCode ($minSupported) cannot exceed stable.versionCode ($stableCode).")
        }
        if (!betaName.contains("beta", ignoreCase = true)) {
            throw GradleException("Beta versionName '$betaName' must include 'beta' identifier so it never collides with Stable.")
        }
        if (stableName.contains("beta", ignoreCase = true)) {
            throw GradleException("Stable versionName '$stableName' cannot contain 'beta'.")
        }

        val strictGit = (project.findProperty("strictGitValidation") as? String)?.toBoolean() == true ||
            System.getenv("CI") == "true"
        val verifyTags = (project.findProperty("verifyReleaseTags") as? String)?.toBoolean() == true ||
            System.getenv("VERIFY_RELEASE_TAGS") == "true"

        // Validate internal history table consistency (no duplicate versionCodes across distinct versionNames)
        val historyCodeToIdentity = mutableMapOf<Int, String>()
        val historyIdentityToCode = mutableMapOf<String, Int>()
        history.forEach { entry ->
            val hCode = (entry["versionCode"] as? Number)?.toInt()
                ?: throw GradleException("History entry missing versionCode: $entry")
            val hName = entry["versionName"] as? String
                ?: throw GradleException("History entry missing versionName: $entry")
            val hChannel = (entry["channel"] as? String)?.lowercase()
                ?: throw GradleException("History entry missing channel: $entry")
            if (hChannel !in listOf("stable", "beta")) {
                throw GradleException("History entry has invalid channel '$hChannel': $entry")
            }
            val identity = "$hChannel:$hName"
            val existingIdentity = historyCodeToIdentity[hCode]
            if (existingIdentity != null && existingIdentity != identity) {
                throw GradleException("Duplicate versionCode $hCode found in version.json history for '$existingIdentity' and '$identity'.")
            }
            val existingCode = historyIdentityToCode[identity]
            if (existingCode != null && existingCode != hCode) {
                throw GradleException("Identity '$identity' changed versionCode from $existingCode to $hCode in version.json history.")
            }
            historyCodeToIdentity[hCode] = identity
            historyIdentityToCode[identity] = hCode
        }

        val gitDir = rootProject.file(".git")
        if (!gitDir.exists()) {
            if (strictGit) {
                throw GradleException("Git repository (.git) is required when strictGitValidation/CI is enabled.")
            } else {
                logger.warn("NexoCloud Versioning: .git directory not present; verified version.json schema/monotonicity locally without git history.")
                return@doLast
            }
        }

        val (shallowCode, shallowOut) = runGit("rev-parse", "--is-shallow-repository")
        if (shallowCode != 0) {
            throw GradleException("Failed to query git repository state: $shallowOut")
        }
        if (shallowOut.equals("true", ignoreCase = true)) {
            throw GradleException("Git repository has shallow history! Full git history (fetch-depth: 0) is required to validate version history.")
        }

        // Inspect all historical commits of version.json
        val (logExit, logOut) = runGit("log", "--reverse", "--format=%H", "--", "version.json")
        if (logExit != 0) {
            throw GradleException("Unable to read git history for version.json: $logOut")
        }

        val commits = logOut.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var highestHistoricalCode = 0
        val highestChannelCode = mutableMapOf("stable" to 0, "beta" to 0)
        val seenHistoricalCodeToIdentity = mutableMapOf<Int, String>()
        val seenHistoricalIdentityToCode = mutableMapOf<String, Int>()

        commits.forEach { commitSha ->
            val (showExit, commitContent) = runGit("show", "$commitSha:version.json")
            if (showExit == 0 && commitContent.isNotBlank()) {
                @Suppress("UNCHECKED_CAST")
                val pastData = JsonSlurper().parseText(commitContent) as? Map<String, Any?> ?: emptyMap()
                listOf("stable", "beta").forEach { ch ->
                    @Suppress("UNCHECKED_CAST")
                    val chObj = pastData[ch] as? Map<String, Any?>
                    if (chObj != null) {
                        val cCode = (chObj["versionCode"] as? Number)?.toInt() ?: 0
                        val cName = chObj["versionName"] as? String ?: ""
                        if (cCode > 0 && cName.isNotEmpty()) {
                            if (cCode > highestHistoricalCode) highestHistoricalCode = cCode
                            if (cCode > (highestChannelCode[ch] ?: 0)) highestChannelCode[ch] = cCode
                            val id = "$ch:$cName"
                            val prevId = seenHistoricalCodeToIdentity[cCode]
                            if (prevId != null && prevId != id) {
                                throw GradleException("Git history violation at $commitSha: versionCode $cCode was assigned to '$prevId' and later reused for '$id'.")
                            }
                            val prevCode = seenHistoricalIdentityToCode[id]
                            if (prevCode != null && prevCode != cCode) {
                                throw GradleException("Git history violation at $commitSha: version '$id' changed versionCode from $prevCode to $cCode.")
                            }
                            seenHistoricalCodeToIdentity[cCode] = id
                            seenHistoricalIdentityToCode[id] = cCode
                        }
                    }
                }
            }
        }

        // Enforce current stable & beta against historical baseline
        listOf(Triple("stable", stableName, stableCode), Triple("beta", betaName, betaCode)).forEach { (ch, name, code) ->
            val id = "$ch:$name"
            val prevCode = seenHistoricalIdentityToCode[id]
            if (prevCode != null && prevCode != code) {
                throw GradleException("Version identity '$id' already existed in git history with versionCode $prevCode; cannot change it to $code.")
            }
            val prevId = seenHistoricalCodeToIdentity[code]
            if (prevId != null && prevId != id) {
                throw GradleException("versionCode $code was already used in git history by '$prevId'; cannot reuse for '$id'.")
            }
            val maxCh = highestChannelCode[ch] ?: 0
            if (code < maxCh) {
                throw GradleException("Current $ch versionCode ($code) is lower than historical $ch max ($maxCh).")
            }
            if (prevCode == null && commits.isNotEmpty() && code <= highestHistoricalCode) {
                throw GradleException("New version '$id' must use a strictly higher versionCode than historical max ($highestHistoricalCode), got $code.")
            }
        }

        // Verify release tags if enabled or for entries specifying commitSha
        if (verifyTags) {
            val (tagExit, tagListRaw) = runGit("tag", "--list")
            if (tagExit != 0) {
                throw GradleException("Failed to list git tags: $tagListRaw")
            }
            val tags = tagListRaw.lines().map { it.trim() }.toSet()
            history.forEach { entry ->
                val tag = entry["tag"] as? String
                val expectedSha = (entry["commitSha"] as? String)?.trim().orEmpty()
                if (!tag.isNullOrBlank()) {
                    if (tag.startsWith("workflow-")) {
                        throw GradleException("App release tag '$tag' cannot use workflow tag prefix 'workflow-'.")
                    }
                    if (!tags.contains(tag)) {
                        throw GradleException("Expected release tag '$tag' does not exist in git repository.")
                    }
                    if (expectedSha.isNotEmpty()) {
                        val (revExit, actualSha) = runGit("rev-list", "-n", "1", tag)
                        if (revExit != 0 || !actualSha.startsWith(expectedSha)) {
                            throw GradleException("Tag '$tag' points to '$actualSha', expected '$expectedSha'.")
                        }
                    }
                }
            }
        }

        logger.lifecycle("NexoCloud Versioning OK: channel=$activeChannel versionName=$selectedName versionCode=$selectedCode (maxHistorical=$highestHistoricalCode)")
    }
}

tasks.register("generateChangelog") {
    group = "documentation"
    description = "Generates CHANGELOG.md from version.json and git metadata with strict Stable and Beta channel separation."

    doLast {
        val versionFile = rootProject.file("version.json")
        val data = parseJsonFile(versionFile)
        @Suppress("UNCHECKED_CAST")
        val history = data["history"] as? List<Map<String, Any?>> ?: emptyList()

        val stableEntries = history.filter { (it["channel"] as? String)?.lowercase() == "stable" }
            .sortedByDescending { (it["versionCode"] as? Number)?.toInt() ?: 0 }
        val betaEntries = history.filter { (it["channel"] as? String)?.lowercase() == "beta" }
            .sortedByDescending { (it["versionCode"] as? Number)?.toInt() ?: 0 }

        val sb = StringBuilder()
        sb.appendLine("# NexoCloud Changelog")
        sb.appendLine()
        sb.appendLine("Generated automatically from `version.json` and Git release history. Stable and Beta channels are tracked independently.")
        sb.appendLine()
        sb.appendLine("## Stable Releases")
        sb.appendLine()
        if (stableEntries.isEmpty()) {
            sb.appendLine("_No stable releases recorded._")
        } else {
            stableEntries.forEach { item ->
                sb.appendLine("### v${item["versionName"]} (code ${item["versionCode"]}) — ${item["releaseDate"]}")
                sb.appendLine("- Channel: `stable` | Tag: `${item["tag"] ?: "untagged"}`")
                sb.appendLine("- ${item["notes"] ?: ""}")
                sb.appendLine()
            }
        }
        sb.appendLine("## Beta Releases")
        sb.appendLine()
        if (betaEntries.isEmpty()) {
            sb.appendLine("_No beta releases recorded._")
        } else {
            betaEntries.forEach { item ->
                sb.appendLine("### v${item["versionName"]} (code ${item["versionCode"]}) — ${item["releaseDate"]}")
                sb.appendLine("- Channel: `beta` | Tag: `${item["tag"] ?: "untagged"}`")
                sb.appendLine("- ${item["notes"] ?: ""}")
                sb.appendLine()
            }
        }

        val changelogFile = rootProject.file("CHANGELOG.md")
        changelogFile.writeText(sb.toString())
        logger.lifecycle("Generated ${changelogFile.name} (stable=${stableEntries.size}, beta=${betaEntries.size})")
    }
}

tasks.register("validateWorkflowGovernance") {
    group = "verification"
    description = "Validates workflow-version.json separation from app tags and verifies CI workflow files exist."

    doLast {
        val wfData = parseJsonFile(rootProject.file("workflow-version.json"))
        val wfVersion = wfData["workflowVersion"] as? String
            ?: throw GradleException("Missing workflowVersion in workflow-version.json")
        val tagPrefix = wfData["tagPrefix"] as? String ?: "workflow-v"
        if (!tagPrefix.startsWith("workflow-")) {
            throw GradleException("Workflow tagPrefix must start with 'workflow-' to stay isolated from app release tags.")
        }
        val workflowsDir = rootProject.file(".github/workflows")
        if (!workflowsDir.exists() || (workflowsDir.listFiles()?.isEmpty() == true)) {
            throw GradleException("Missing .github/workflows directory or workflow files.")
        }
        logger.lifecycle("Workflow governance validated: workflowVersion=$wfVersion, tagPrefix=$tagPrefix")
    }
}
