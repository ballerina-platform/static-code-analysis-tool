/*
 *  Copyright (c) 2026, WSO2 LLC. (https://www.wso2.com).
 *
 *  WSO2 LLC. licenses this file to you under the Apache License,
 *  Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing,
 *  software distributed under the License is distributed on an
 *  "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *  KIND, either express or implied. See the License for the
 *  specific language governing permissions and limitations
 *  under the License.
 */

package io.ballerina.scan.internal;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.ballerina.cli.launcher.BLauncherException;
import io.ballerina.projects.BuildOptions;
import io.ballerina.projects.DependencyGraph;
import io.ballerina.projects.Project;
import io.ballerina.projects.ProjectKind;
import io.ballerina.projects.ProjectLoadResult;
import io.ballerina.projects.directory.BuildProject;
import io.ballerina.projects.directory.ProjectLoader;
import io.ballerina.projects.directory.WorkspaceProject;
import io.ballerina.projects.environment.PackageLockingMode;
import io.ballerina.projects.util.ProjectPaths;
import io.ballerina.scan.ExcludedIssue;
import io.ballerina.scan.Issue;
import io.ballerina.scan.Rule;
import io.ballerina.scan.ScanResult;
import io.ballerina.scan.SuppressedIssue;
import io.ballerina.scan.utils.Constants;
import io.ballerina.scan.utils.ScanTomlFile;
import io.ballerina.scan.utils.ScanTomlWriter;
import io.ballerina.scan.utils.ScanUtils;
import io.ballerina.tools.text.LineRange;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * {@code ScanTool} LANGUAGE SERVER ENTRY POINT
 * The core tool that executes and manages the security analysis.
 *
 * @since 0.11.1
 */
public class ScanLanguageServerTool {
    private static final Gson GSON = new Gson();
    private static final String REMOTE_SCAN_FILE_MESSAGE = "The " + Constants.SCAN_FILE + " file of this package "
            + "is a URL set by 'configPath' in Ballerina.toml, so the rule cannot be changed from the editor";

    /**
     * Runs a scan for the given project path.
     *
     * @param projectPathStr project path
     * @param buildOptionsMap build options
     * @return scan result as JSON
     */
    public static String runScan(String projectPathStr,
                                 Map<String, Boolean> buildOptionsMap) {
        try {
            Path projectPath = Paths.get(projectPathStr);
            Project project = loadProjectForLs(projectPath, buildOptionsMap);

            // Run the scanner
            LsScanResult lsResult = runLsScan(project);
            ScanResult result = lsResult.result();

            // Check dependent workspace packages for issues
            boolean dependentPackageIssuesFound;
            try {
                dependentPackageIssuesFound = hasDependentPackageIssues(project, projectPath, buildOptionsMap);
            } catch (Throwable e) {
                String errorMsg;
                if (e instanceof BLauncherException launcherException) {
                    errorMsg = launcherMessage(launcherException);
                } else if (e.getCause() != null) {
                    errorMsg = e.getCause().getClass().getName() + ": " + e.getCause().getMessage();
                } else {
                    errorMsg = e.getClass().getName() + ": " + e.getMessage();
                }
                JsonObject errorObject = new JsonObject();
                errorObject.addProperty("success", false);
                errorObject.addProperty("error", "Dependent Package Scan Error: " + errorMsg);
                addEmptyIssueArrays(errorObject);
                return GSON.toJson(errorObject);
            }

            // Convert to JSON
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty("success", true);
            jsonObject.add("activeIssues", issuesToJsonArray(result.activeIssues()));
            jsonObject.add("excludedIssues", excludedIssuesToJsonArray(result.excludedIssues()));
            jsonObject.add("suppressedIssues", suppressedIssuesToJsonArray(result.suppressedIssues()));
            jsonObject.add("suppressionDiagnostics", suppressionDiagnosticsToJsonArray(lsResult.diagnostics()));
            jsonObject.addProperty("dependentPackageIssuesFound", dependentPackageIssuesFound);
            return GSON.toJson(jsonObject);

        } catch (Exception e) {
            JsonObject errorObject = new JsonObject();
            errorObject.addProperty("success", false);
            String errorMsg = e instanceof BLauncherException launcherException
                    ? launcherMessage(launcherException) : e.getMessage();
            errorObject.addProperty("error", errorMsg != null && !errorMsg.trim().isEmpty() ? errorMsg : e.toString());
            addEmptyIssueArrays(errorObject);
            return GSON.toJson(errorObject);
        }
    }


    // A launcher exception, such as from an invalid Scan.toml, carries its message in its message list
    private static String launcherMessage(BLauncherException exception) {
        return String.join(System.lineSeparator(), exception.getMessages());
    }

    /**
     * Adds a rule ID to the global {@code [rule]} section in {@link Constants#SCAN_FILE}.
     *
     * @param projectPathStr project path
     * @param ruleId rule identifier
     * @return operation result as JSON
     */
    public static String addGlobalExclusion(String projectPathStr, String ruleId) {
        // Validate and normalize ruleId
        String normalizedRuleId = ruleId == null ? "" : ruleId.trim();
        if (normalizedRuleId.isEmpty()) {
            return GSON.toJson(new ScanMutationResponse(false, null,
                    "Invalid ruleId: must be a non-empty string"));
        }

        try {
            Path projectPath = Paths.get(projectPathStr);
            Optional<Path> scanTomlPath = ScanUtils.packageScanTomlPath(projectPath);
            if (scanTomlPath.isEmpty()) {
                return GSON.toJson(new ScanMutationResponse(false, null, REMOTE_SCAN_FILE_MESSAGE));
            }
            copyWorkspaceScanToml(projectPath, scanTomlPath.get(), workspaceFile -> true);
            ScanTomlWriter.addGlobalExclusion(scanTomlPath.get(), normalizedRuleId);

            return GSON.toJson(new ScanMutationResponse(true, normalizedRuleId,
                    "Global exclusion added successfully for rule '" + normalizedRuleId + "'"));
        } catch (IOException e) {
            return GSON.toJson(new ScanMutationResponse(false, null,
                    "Failed to write global exclusion to " + Constants.SCAN_FILE + ": " + e.getMessage()));
        } catch (Exception e) {
            return GSON.toJson(new ScanMutationResponse(false, null,
                    "Failed to add global exclusion: " + e.getMessage()));
        }
    }


    /**
     * Removes a rule ID from the global {@code [rule]} section in {@link Constants#SCAN_FILE}.
     *
     * @param projectPathStr project path
     * @param ruleId rule identifier
     * @return operation result as JSON
     */
    public static String removeGlobalExclusion(String projectPathStr, String ruleId) {
        // Validate and normalize ruleId
        String normalizedRuleId = ruleId == null ? "" : ruleId.trim();
        if (normalizedRuleId.isEmpty()) {
            return GSON.toJson(new ScanMutationResponse(false, null,
                    "Invalid ruleId: must be a non-empty string"));
        }

        try {
            Path projectPath = Paths.get(projectPathStr);
            Optional<Path> scanTomlPath = ScanUtils.packageScanTomlPath(projectPath);
            if (scanTomlPath.isEmpty()) {
                return GSON.toJson(new ScanMutationResponse(false, null, REMOTE_SCAN_FILE_MESSAGE));
            }
            ScanTomlFile.RuleToFilter rule = new ScanTomlFile.RuleToFilter(normalizedRuleId);
            copyWorkspaceScanToml(projectPath, scanTomlPath.get(),
                    workspaceFile -> workspaceFile.getRulesToExclude().contains(rule));
            ScanTomlWriter.removeGlobalExclusion(scanTomlPath.get(), normalizedRuleId);
            Optional<String> providerExclusion = providerExclusion(projectPath, scanTomlPath.get(), normalizedRuleId);
            if (providerExclusion.isPresent()) {
                return GSON.toJson(new ScanMutationResponse(false, normalizedRuleId, "Rule '" + normalizedRuleId
                        + "' is still excluded by '" + providerExclusion.get() + "' in " + Constants.SCAN_FILE));
            }

            return GSON.toJson(new ScanMutationResponse(true, normalizedRuleId,
                    "Global exclusion removed successfully."));
        } catch (IOException e) {
            return GSON.toJson(new ScanMutationResponse(false, null,
                    "Failed to remove global exclusion: " + e.getMessage()));
        } catch (Exception e) {
            return GSON.toJson(new ScanMutationResponse(false, null,
                    "Failed to remove global exclusion due to unexpected error: " + e.getMessage()));
        }
    }

    /**
     * Returns the entry, such as {@code ballerina:*}, that excludes every rule of the provider of a rule in the
     * Scan.toml file that applies to a package: its own file, or else the file of its workspace.
     *
     * @param projectPath  the root of the package
     * @param scanTomlPath the Scan.toml file of the package
     * @param ruleId       the ID of the rule
     * @return the entry, or empty if no such entry excludes the rule
     * @throws IOException if the Scan.toml file of the package cannot be read
     */
    private static Optional<String> providerExclusion(Path projectPath, Path scanTomlPath, String ruleId)
            throws IOException {
        String providerEntry = RuleSelection.allRulesOfProvider(ruleId);
        if (providerEntry == null || providerEntry.equals(ruleId)) {
            return Optional.empty();
        }
        ScanTomlFile.RuleToFilter providerRule = new ScanTomlFile.RuleToFilter(providerEntry);
        boolean excluded = Files.exists(scanTomlPath)
                ? ScanTomlWriter.excludes(scanTomlPath, providerEntry)
                : ScanUtils.readEnclosingWorkspaceScanToml(projectPath)
                        .map(workspaceFile -> workspaceFile.getRulesToExclude().contains(providerRule))
                        .orElse(false);
        return excluded ? Optional.of(providerEntry) : Optional.empty();
    }

    /**
     * Copies the workspace Scan.toml file to a package that has none of its own, before the package file is written.
     * A package file replaces the workspace file as a whole, so writing a new one alone would drop every workspace
     * setting the package used.
     *
     * @param projectPath  the root of the package
     * @param scanTomlPath the Scan.toml file of the package
     * @param needed       whether the change needs the workspace file, given its settings
     * @throws IOException if the workspace file cannot be copied
     */
    private static void copyWorkspaceScanToml(Path projectPath, Path scanTomlPath, Predicate<ScanTomlFile> needed)
            throws IOException {
        if (Files.exists(scanTomlPath)) {
            return;
        }
        Optional<ScanTomlFile> workspaceFile = ScanUtils.readEnclosingWorkspaceScanToml(projectPath);
        if (workspaceFile.isEmpty() || workspaceFile.get().getPath().isEmpty() || !needed.test(workspaceFile.get())) {
            return;
        }
        Path parent = scanTomlPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.copy(workspaceFile.get().getPath().get(), scanTomlPath);
    }

    // ===================================================================================
    // CORE SCANNING LOGIC
    // ===================================================================================

    private static Project loadProjectForLs(Path projectPath, Map<String, Boolean> buildOptionsMap) {
        boolean isOffline = buildOptionsMap != null && Boolean.TRUE.equals(buildOptionsMap.get("offline"));
        boolean isSkipTests = buildOptionsMap != null && Boolean.TRUE.equals(buildOptionsMap.get("skipTests"));

        BuildOptions buildOptions = BuildOptions.builder()
                .setOffline(isOffline)
                .setSkipTests(isSkipTests)
                .setLockingMode(PackageLockingMode.HARD)
                .build();

        ProjectLoadResult loadResult = ProjectLoader.load(projectPath, buildOptions);
        Project project = loadResult.project();

        if (project.kind() == ProjectKind.WORKSPACE_PROJECT) {
            WorkspaceProject workspaceProject = (WorkspaceProject) project;
            for (BuildProject bp : workspaceProject.projects()) {
                if (bp.sourceRoot().equals(projectPath)) {
                    return bp;
                }
            }
        }

        // If the loaded project is a BuildProject without workspace context, try to find the
        // workspace root and load it to get proper workspace resolution
        Optional<Path> wsRoot = ProjectPaths.workspaceRoot(projectPath);
        if (wsRoot.isPresent()) {
            ProjectLoadResult wsResult = ProjectLoader.load(wsRoot.get(), buildOptions);
            if (wsResult.project().kind() == ProjectKind.WORKSPACE_PROJECT) {
                WorkspaceProject workspaceProject = (WorkspaceProject) wsResult.project();
                for (BuildProject bp : workspaceProject.projects()) {
                    if (bp.sourceRoot().equals(projectPath)) {
                        return bp;
                    }
                }
            }
        }
        return project;
    }

    private static boolean hasDependentPackageIssues(Project project, Path projectPath,
                                                     Map<String, Boolean> buildOptionsMap) throws IOException {
        // Try to get workspace from the project first
        Optional<WorkspaceProject> wsOpt = project.workspaceProject();

        // If not available, try to find workspace from the path
        if (wsOpt.isEmpty()) {
            Optional<Path> wsRoot = ProjectPaths.workspaceRoot(projectPath);
            if (wsRoot.isPresent()) {
                boolean isOffline = buildOptionsMap != null && Boolean.TRUE.equals(buildOptionsMap.get("offline"));
                boolean isSkipTests = buildOptionsMap != null && Boolean.TRUE.equals(buildOptionsMap.get("skipTests"));
                BuildOptions wsBuildOptions = BuildOptions.builder()
                        .setOffline(isOffline)
                        .setSkipTests(isSkipTests)
                        .setLockingMode(PackageLockingMode.HARD)
                        .build();
                ProjectLoadResult wsResult = ProjectLoader.load(wsRoot.get(), wsBuildOptions);
                if (wsResult.project().kind() == ProjectKind.WORKSPACE_PROJECT) {
                    WorkspaceProject wsProject = (WorkspaceProject) wsResult.project();
                    for (BuildProject bp : wsProject.projects()) {
                        if (bp.sourceRoot().equals(projectPath)) {
                            project = bp;
                            wsOpt = Optional.of(wsProject);
                            break;
                        }
                    }
                }
            }
        }

        if (wsOpt.isEmpty()) {
            return false;
        }
        WorkspaceProject workspaceProject = wsOpt.get();
        if (workspaceProject.projects().size() <= 1) {
            return false;
        }
        DependencyGraph<BuildProject> depGraph = workspaceProject.getResolution().dependencyGraph();
        Collection<BuildProject> dependencies = depGraph.getAllDependencies((BuildProject) project);
        for (BuildProject bp : dependencies) {
            ScanResult depResult = runScan(bp);
            if (!depResult.activeIssues().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static ScanResult runScan(Project project) throws IOException {
        return runLsScan(project).result();
    }

    private static LsScanResult runLsScan(Project project) throws IOException {
        ScanUtils.requireLockedDependencies(project);
        // Load Constants.SCAN_FILE configurations
        Optional<ScanTomlFile> scanToml = ScanUtils.loadScanTomlConfigurations(project, System.err);

        // An empty result indicates an invalid Scan.toml configuration, not a missing file.
        if (scanToml.isEmpty()) {
            throw new IOException("Failed to load Scan.toml: invalid configuration. " +
                    "Check for malformed content, missing required 'scan.configPath', " +
                    "or failures while loading referenced configuration.");
        }

        ProjectAnalyzer analyzer = new ProjectAnalyzer(project, scanToml.get());

        // Execute
        return execute(project, analyzer, scanToml.get());
    }

    /**
    * Executes scanning with include/exclude filters resolved from Constants.SCAN_FILE.
     *
     * @throws IllegalArgumentException when both include and exclude rule filters are configured,
     *                                  since they are mutually exclusive.
     */
    private static LsScanResult execute(Project project, ProjectAnalyzer projectAnalyzer,
                                        ScanTomlFile scanToml) {
        // Gather all available Rules
        List<Rule> coreRules = CoreRule.rules();
        Map<String, List<Rule>> externalAnalyzers = projectAnalyzer.getExternalAnalyzers();

        // Prepare Filter Lists
        List<String> includeRules = new ArrayList<>();
        List<String> excludeRules = new ArrayList<>();

        scanToml.getRulesToInclude().stream()
                .map(ScanTomlFile.RuleToFilter::id)
                .forEach(includeRules::add);
        scanToml.getRulesToExclude().stream()
                .map(ScanTomlFile.RuleToFilter::id)
                .forEach(excludeRules::add);

        if (!includeRules.isEmpty() && !excludeRules.isEmpty()) {
            throw new IllegalArgumentException("Invalid " + Constants.SCAN_FILE
                    + " configuration: both include and exclude rule "
                    + "filters are set. Configure only one of [rule.include] or [rule.exclude].");
        }

        // Run Analysis
        List<Issue> issues = projectAnalyzer.analyze(coreRules);

        if (!externalAnalyzers.isEmpty()) {
            issues.addAll(projectAnalyzer.runExternalAnalyzers(externalAnalyzers));
        }

        List<Issue> activeIssues = new ArrayList<>();
        List<ExcludedIssue> excludedIssues = new ArrayList<>();
        RuleSelection ruleSelection = new RuleSelection(includeRules, excludeRules);
        for (Issue issue : issues) {
            String ruleId = issue.rule() != null ? issue.rule().id() : "";
            if (ruleSelection.selects(ruleId)) {
                activeIssues.add(issue);
                continue;
            }
            String issueFileName = issue.location() != null && issue.location().lineRange() != null
                    ? issue.location().lineRange().fileName() : "";
            excludedIssues.add(new ExcludedIssue(issue, ruleId, issueFileName, true));
        }

        // The same suppression filter as the command line, applied after rule selection as it is there
        SuppressionOutcome suppressionOutcome = SuppressionFilter.apply(project, activeIssues,
                ProjectAnalyzer.rules(coreRules, externalAnalyzers), ruleSelection,
                SuppressionOptions.of(scanToml, projectAnalyzer.analyzedSources(), false, false, false));
        return new LsScanResult(new ScanResult(suppressionOutcome.activeIssues(), excludedIssues,
                suppressionOutcome.suppressedIssues()), suppressionOutcome.diagnostics());
    }

    // ===================================================================================
    // HELPER METHODS & SERIALIZATION
    // ===================================================================================

    private static JsonArray issuesToJsonArray(List<Issue> issues) {
        JsonArray jsonArray = new JsonArray();
        for (Issue issue : issues) {
            jsonArray.add(issueToJsonObject(issue));
        }
        return jsonArray;
    }

    private static JsonArray excludedIssuesToJsonArray(List<ExcludedIssue> excludedIssues) {
        JsonArray jsonArray = new JsonArray();
        for (ExcludedIssue ex : excludedIssues) {
            JsonObject obj = new JsonObject();
            obj.addProperty("filePath", ex.filePath());
            obj.addProperty("ruleId", ex.ruleId());
            obj.addProperty("isGlobalExclusion", ex.isGlobalExclusion());
            obj.add("issueContext", issueToJsonObject(ex.issue()));
            jsonArray.add(obj);
        }
        return jsonArray;
    }

    private static void addEmptyIssueArrays(JsonObject errorObject) {
        errorObject.add("activeIssues", new JsonArray());
        errorObject.add("excludedIssues", new JsonArray());
        errorObject.add("suppressedIssues", new JsonArray());
        errorObject.add("suppressionDiagnostics", new JsonArray());
    }

    private static JsonArray suppressedIssuesToJsonArray(List<SuppressedIssue> suppressedIssues) {
        JsonArray jsonArray = new JsonArray();
        for (SuppressedIssue suppressed : suppressedIssues) {
            JsonObject obj = new JsonObject();
            obj.addProperty("ruleId", suppressed.issue().rule().id());
            suppressed.justification().ifPresent(reason -> obj.addProperty("justification", reason));
            JsonArray rules = new JsonArray();
            suppressed.rules().forEach(rules::add);
            obj.add("suppressionRules", rules);
            obj.add("issueContext", issueToJsonObject(suppressed.issue()));
            jsonArray.add(obj);
        }
        return jsonArray;
    }

    private static JsonArray suppressionDiagnosticsToJsonArray(List<SuppressionDiagnostic> diagnostics) {
        JsonArray jsonArray = new JsonArray();
        for (SuppressionDiagnostic diagnostic : diagnostics) {
            JsonObject obj = new JsonObject();
            obj.addProperty("severity", diagnostic.severity().toString());
            obj.addProperty("message", diagnostic.message());
            LineRange range = diagnostic.location();
            // The document name, as issues report it; fileName() carries the module prefix of a workspace
            obj.addProperty("filePath", range.fileName());
            obj.addProperty("startLine", range.startLine().line());
            obj.addProperty("startColumn", range.startLine().offset());
            obj.addProperty("endLine", range.endLine().line());
            obj.addProperty("endColumn", range.endLine().offset());
            jsonArray.add(obj);
        }
        return jsonArray;
    }

    static JsonObject issueToJsonObject(Issue issue) {
        JsonObject obj = new JsonObject();
        if (issue.rule() != null) {
            obj.addProperty("ruleId", issue.rule().id());
            obj.addProperty("message", issue.rule().name());
            obj.addProperty("issueMessage", issue.message());
            if (issue.hint() != null) {
                obj.addProperty("issueHint", issue.hint());
            }
            String ruleKind = issue.rule().kind() != null ? issue.rule().kind().name() : "UNKNOWN";
            obj.addProperty("severity", issue.rule().kind() != null ? issue.rule().kind().toString() : "MEDIUM");
            obj.addProperty("ruleKind", ruleKind);
        } else {
            obj.addProperty("ruleId", "UNKNOWN");
            obj.addProperty("message", "Unknown Issue Rule");
            obj.addProperty("severity", "MEDIUM");
            obj.addProperty("ruleKind", "UNKNOWN");
        }

        if (issue.location() != null) {
            LineRange range = issue.location().lineRange();
            if (range != null) {
                if (range.fileName() != null) {
                    obj.addProperty("filePath", range.fileName());
                }
                if (range.startLine() != null) {
                    obj.addProperty("startLine", range.startLine().line());
                    obj.addProperty("startColumn", range.startLine().offset());
                }
                if (range.endLine() != null) {
                    obj.addProperty("endLine", range.endLine().line());
                    obj.addProperty("endColumn", range.endLine().offset());
                }
            }
        }
        return obj;
    }

    private record ScanMutationResponse(boolean success, String ruleId, String message) { }

    private record LsScanResult(ScanResult result, List<SuppressionDiagnostic> diagnostics) { }
}
