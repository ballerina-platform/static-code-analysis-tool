/*
 *  Copyright (c) 2024, WSO2 LLC. (https://www.wso2.com).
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

import io.ballerina.cli.BLauncherCmd;
import io.ballerina.cli.launcher.LauncherUtils;
import io.ballerina.cli.task.RunBuildToolsTask;
import io.ballerina.projects.BuildOptions;
import io.ballerina.projects.Package;
import io.ballerina.projects.PackageManifest;
import io.ballerina.projects.Project;
import io.ballerina.projects.ProjectKind;
import io.ballerina.projects.buildtools.ToolContext;
import io.ballerina.projects.directory.BuildProject;
import io.ballerina.projects.directory.ProjectLoader;
import io.ballerina.projects.util.ProjectConstants;
import io.ballerina.projects.util.ProjectPaths;
import io.ballerina.projects.util.ProjectUtils;
import io.ballerina.scan.Issue;
import io.ballerina.scan.PlatformPluginContext;
import io.ballerina.scan.ReportFormat;
import io.ballerina.scan.Rule;
import io.ballerina.scan.StaticCodeAnalysisPlatformPlugin;
import io.ballerina.scan.SuppressedIssue;
import io.ballerina.scan.internal.ConsoleLayout.Section;
import io.ballerina.scan.utils.AnalyzedSources;
import io.ballerina.scan.utils.Constants;
import io.ballerina.scan.utils.DiagnosticCode;
import io.ballerina.scan.utils.DiagnosticLog;
import io.ballerina.scan.utils.GateSeverity;
import io.ballerina.scan.utils.ScanTomlFile;
import io.ballerina.scan.utils.ScanToolException;
import io.ballerina.scan.utils.ScanUtils;
import io.ballerina.tools.diagnostics.Diagnostic;
import io.ballerina.tools.diagnostics.DiagnosticSeverity;
import io.ballerina.tools.diagnostics.Location;
import io.ballerina.tools.text.LineRange;
import picocli.CommandLine;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static io.ballerina.scan.internal.ScanToolConstants.BALLERINA_RULE_PREFIX;
import static io.ballerina.scan.internal.ScanToolConstants.RESOLVING_PACKAGE_SCAN_RULES_LOG;
import static io.ballerina.scan.internal.ScanToolConstants.RUNNING_SCANS_LOG;
import static io.ballerina.scan.internal.ScanToolConstants.SCAN_COMMAND;
import static io.ballerina.scan.internal.ScanToolConstants.SCAN_DESCRIPTION;
import static io.ballerina.scan.utils.ScanUtils.convertIssuesToJsonString;
import static io.ballerina.scan.utils.ScanUtils.convertIssuesToSarifString;
import static io.ballerina.scan.utils.ScanUtils.joinWith;

/**
 * Represents the "bal scan" command.
 *
 * @since 0.1.0
 */
@CommandLine.Command(name = SCAN_COMMAND, description = SCAN_DESCRIPTION)
public class ScanCmd implements BLauncherCmd {
    private static final String FAIL_ON_SEVERITY_OPTION = "--fail-on-severity";
    private static final String FAIL_ON_COUNT_OPTION = "--fail-on-count";
    private static final String EXCLUDE_TESTS_OPTION = "--exclude-tests";
    private static final String REPORT_OPTION = "--report";
    private static final String LIST_RULES_HINT = "  Run 'bal scan --list-rules' to see the available rules.";
    // The JSON report has been named both json and ballerina, and --help documents json
    private static final String JSON_FORMAT = "json";
    // The value an option gets when it is written without one; a command-line argument cannot hold a NUL character
    private static final String MISSING_VALUE = "\0";
    private static final String RULE_IDS = "a comma-separated list of rule IDs";

    private final PrintStream outputStream;
    private final PrintStream errorStream;
    // Records the exit code instead of exiting, so that tests can assert it
    private Consumer<ScanFailure> exitHandler = this::recordExitCode;
    private int exitCode;
    // Rule tests run through the test runner inspect the issues, so a gate in their fixtures must not fail them
    private boolean gateEnabled = true;

    // Collects every positional argument, so that extra ones exit as a usage error instead of a launcher error
    @CommandLine.Parameters
    private List<String> targets = new ArrayList<>();

    // Collects unknown options, so that they exit as a usage error instead of a launcher error. An option that takes a
    // value has an optional arity with MISSING_VALUE as its fallback for the same reason.
    @CommandLine.Unmatched
    private List<String> unmatchedArgs = new ArrayList<>();

    @CommandLine.Spec
    private CommandLine.Model.CommandSpec spec;

    private Path projectPath;

    @CommandLine.Option(names = { "--help", "-h" }, hidden = true)
    private boolean helpFlag;

    @CommandLine.Option(names = "--platform-triggered",
            description = "Specify whether the scan command is triggered from an external analysis platform tool",
            hidden = true)
    private boolean platformTriggered;

    @CommandLine.Option(names = "--target-dir", arity = "0..1", fallbackValue = MISSING_VALUE,
            description = "Target directory path")
    private String targetDir;
    // A --target-dir on the command line is resolved against the current directory. One given to the API constructor
    // is resolved against the root of a package, and against the folder of a single file
    private boolean targetDirFromCommandLine = true;

    // Validated when the command runs, so that an invalid value exits as a usage error
    @CommandLine.Option(names = REPORT_OPTION, arity = "0..1", fallbackValue = MISSING_VALUE,
            converter = StringToListConverter.class,
            description = "Specify the comma separated list of reports to save (json/sarif/html). Default is json")
    private List<String> reportOptions = new ArrayList<>();

    // Deprecated for --report=html, and hidden from the help
    @CommandLine.Option(names = "--scan-report", hidden = true, description = "Enable HTML scan report generation")
    private boolean scanReport;

    // Deprecated for --report, and hidden from the help
    @CommandLine.Option(names = "--format", hidden = true, arity = "0..1", fallbackValue = MISSING_VALUE,
            description = "Specify the format of the report (json/sarif). Default is json")
    private String format;

    @CommandLine.Option(names = "--list-rules", description = "List the rules available in the Ballerina scan tool")
    private boolean listRules;

    @CommandLine.Option(names = "--include-rules", arity = "0..1", fallbackValue = MISSING_VALUE,
            converter = StringToListConverter.class,
            description = "Specify the comma separated list of rules to include specific analysis issues")
    private List<String> includeRules = new ArrayList<>();

    @CommandLine.Option(names = "--exclude-rules", arity = "0..1", fallbackValue = MISSING_VALUE,
            converter = StringToListConverter.class,
            description = "Specify the comma separated list of rules to exclude specific analysis issues")
    private List<String> excludeRules = new ArrayList<>();

    @CommandLine.Option(names = "--platforms", arity = "0..1", fallbackValue = MISSING_VALUE,
            converter = StringToListConverter.class,
            description = "Specify the comma separated list of static code analysis platforms to report issues")
    private List<String> platforms = new ArrayList<>();

    @CommandLine.Option(names = "--ignore-suppressions",
            description = "Disregard @scan:Suppress annotations and report every issue")
    private boolean ignoreSuppressions;

    @CommandLine.Option(names = "--require-suppression-reason",
            description = "Fail the scan when a @scan:Suppress annotation gives no reason")
    private boolean requireSuppressionReason;

    @CommandLine.Option(names = "--require-suppression-rule-id",
            description = "Fail the scan when a @scan:Suppress annotation names no rule")
    private boolean requireSuppressionRuleId;

    @CommandLine.Option(names = FAIL_ON_SEVERITY_OPTION, arity = "0..1", fallbackValue = MISSING_VALUE,
            description = "Fail the scan on issues at or above the severity (BLOCKER/HIGH/MEDIUM/LOW/INFO/NONE)")
    private String failOnSeverity;

    @CommandLine.Option(names = FAIL_ON_COUNT_OPTION, arity = "0..1", fallbackValue = MISSING_VALUE,
            description = "Fail the scan when the number of issues at or above --fail-on-severity reaches the count")
    private String failOnCount;

    // A String, as the bal launcher's picocli 4.0.1 would let a Boolean swallow a target; resolveOptions validates
    // the value and gives back a target the option took as its value
    @CommandLine.Option(names = EXCLUDE_TESTS_OPTION, arity = "0..1", fallbackValue = "true",
            description = "Leave the test sources out of the scan (true/false). Default is false")
    private String excludeTestsOption;
    private Boolean excludeTests;

    private final List<Rule> allRules = new ArrayList<>();
    private final Set<String> allRuleIds = new HashSet<>();
    // The format of the issues printed to standard output: JSON, or SARIF only with the deprecated --format=sarif
    private ReportFormat reportFormat = ReportFormat.BALLERINA;
    // The reports saved in the report directory, kept in the order of Report whatever the order --report gives
    private final Set<Report> reports = new TreeSet<>();
    private GateSeverity gateSeverity;
    private Integer gateCount;
    // Each platform JAR is loaded once, and its loader is closed at the end
    private final Map<Path, URLClassLoader> platformLoaders = new LinkedHashMap<>();
    private final ConsoleLayout layout = new ConsoleLayout();
    // Warnings are held until the next section, so that the configuration lines are printed as one block
    private final List<String> pendingWarnings = new ArrayList<>();

    public ScanCmd() {
        this(System.out, System.err);
        this.exitHandler = failure -> Runtime.getRuntime().exit(failure.exitCode().code());
    }

    ScanCmd(PrintStream outputStream) {
        this(outputStream, outputStream);
    }

    /**
     * Creates a scan command that writes to the given streams. When they are the same stream, they are tracked as one,
     * so that the console layout counts their lines together.
     */
    ScanCmd(PrintStream outputStream, PrintStream errorStream) {
        this.projectPath = Paths.get(System.getProperty(ProjectConstants.USER_DIR));
        this.outputStream = layout.track(outputStream);
        this.errorStream = errorStream == outputStream ? this.outputStream : layout.track(errorStream);
        // Standard output holds only the results, so that it can be redirected to a file
        layout.separateWith(errorStream);
    }

    /**
     * Creates a scan command for test runners. The quality gate is off, so the issues of a fixture can be inspected
     * whatever its {@code [gate]} settings, and a failure is thrown as a {@link ScanToolException}, carrying the
     * problems that caused it in {@link ScanToolException#diagnostics()}, instead of exiting the JVM.
     */
    protected ScanCmd(
            Path projectPath,
            PrintStream outputStream,
            boolean helpFlag,
            boolean platformTriggered,
            String targetDir,
            boolean scanReport,
            ReportFormat format,
            boolean listRules,
            List<Rule> includeRules,
            List<Rule> excludeRules,
            List<String> platforms) {
        this.projectPath = projectPath;
        this.outputStream = layout.track(Objects.requireNonNull(outputStream, "outputStream"));
        this.errorStream = this.outputStream;
        this.helpFlag = helpFlag;
        this.platformTriggered = platformTriggered;
        this.targetDir = targetDir;
        this.targetDirFromCommandLine = false;
        this.reportFormat = format == ReportFormat.SARIF ? ReportFormat.SARIF : ReportFormat.BALLERINA;
        this.reports.add(this.reportFormat == ReportFormat.SARIF ? Report.SARIF : Report.JSON);
        if (scanReport) {
            this.reports.add(Report.HTML);
        }
        this.listRules = listRules;
        this.includeRules.addAll(includeRules.stream().map(Rule::id).toList());
        this.excludeRules.addAll(excludeRules.stream().map(Rule::id).toList());
        this.platforms.addAll(platforms);
        this.gateEnabled = false;
        // Test runners run the scan in their own JVM, so a failure is thrown instead of exiting it
        this.exitHandler = failure -> {
            throw new ScanToolException(failure.getMessage(), failure.details());
        };
    }

    @Override
    public String getName() {
        return SCAN_COMMAND;
    }

    @Override
    public void printLongDesc(StringBuilder out) {
        StringBuilder builder = helpMessage();
        out.append(builder);
    }

    // Deprecated in BLauncherCmd but still abstract there, so it must be implemented
    @Override
    @SuppressWarnings("deprecation")
    public void printUsage(StringBuilder out) {
        out.append(SCAN_DESCRIPTION);
    }

    @Override
    public void setParentCmdParser(CommandLine parentCmdParser) {
        // As there are no sub-commands for the scan command, this method is left empty
    }

    /**
     * Runs the scan, reports a failure with its exit code, and releases the platform plugins.
     */
    @Override
    public void execute() {
        // Standard output holds only the results. Anything else printed to System.out, such as by a compiler plugin
        // while the package compiles, is sent to standard error. With one stream for both, as in the test runner,
        // System.out is left to the caller. System.err already goes to standard error.
        PrintStream systemOut = System.out;
        boolean redirectSystemOut = errorStream != outputStream;
        if (redirectSystemOut) {
            System.setOut(errorStream);
        }
        try {
            run();
        } catch (RuntimeException ex) {
            fail(ScanFailure.from(ex));
        } finally {
            // An Error, such as a LinkageError from a plugin, skips the failure report, so the warnings are printed
            // here, as they are often the context for it
            flushWarnings();
            closePlatformLoaders();
            if (redirectSystemOut) {
                errorStream.flush();
                System.setOut(systemOut);
            }
        }
    }

    /**
     * Closes the class loaders of the platform plugins. A loader keeps its JAR open, which on Windows locks the file
     * until the loader is closed.
     */
    private void closePlatformLoaders() {
        for (URLClassLoader loader : platformLoaders.values()) {
            try {
                loader.close();
            } catch (IOException ex) {
                // The scan is already over, and the JAR is released when the JVM exits
            }
        }
        platformLoaders.clear();
    }

    int exitCode() {
        return exitCode;
    }

    private void recordExitCode(ScanFailure failure) {
        exitCode = failure.exitCode().code();
    }

    private void fail(ScanFailure failure) {
        outputStream.flush();
        section(Section.FAILURE);
        failure.reportLines().forEach(errorStream::println);
        errorStream.flush();
        exitHandler.accept(failure);
    }

    private void warn(String message) {
        pendingWarnings.add(ScanFailure.warning(message));
    }

    /**
     * Starts a section of the console output. The held warnings are printed first, except while the configuration is
     * loaded, so that those lines stay together.
     */
    private void section(Section section) {
        if (section != Section.LOADING && section != Section.BUILD_TOOLS) {
            flushWarnings();
        }
        layout.enter(section);
    }

    /**
     * Prints the held warnings as a section of their own.
     */
    private void flushWarnings() {
        if (pendingWarnings.isEmpty()) {
            return;
        }
        layout.enter(Section.WARNINGS);
        pendingWarnings.forEach(errorStream::println);
        pendingWarnings.clear();
    }

    /**
     * Loads the target and scans it as a package or a single file.
     */
    private void run() {
        // An unknown option or a missing value is a usage error even with --help, as the launcher made it before
        failOnInvalidArguments();
        if (helpFlag) {
            StringBuilder builder = helpMessage();
            outputStream.println(builder);
            return;
        }

        resolveOptions();
        Project project = getProject();
        if (ProjectUtils.isProjectEmpty(project)) {
            throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.EMPTY_PACKAGE));
        }
        ScanUtils.requireLockedDependencies(project);
        executeProject(project);
    }

    /**
     * Runs the build tools of the package, the {@code [[tool]]} entries of its Ballerina.toml, as {@code bal build}
     * does, so that the modules they generate exist on a clean checkout. Resolving the tools can look them up in
     * Ballerina Central and pull them, as {@code bal build} does.
     */
    private void runBuildTools(BuildProject buildProject) {
        section(Section.BUILD_TOOLS);
        // The task starts with a blank line of its own, which the layout adds where needed
        PrintStream toolStream = new PrintStream(new LeadingLineFeedFilter(errorStream), true,
                errorStream.charset());
        ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();
        try {
            executeBuildTools(buildProject, toolStream);
            failOnSkippedBuildTools(buildProject);
        } catch (RuntimeException | ServiceConfigurationError | LinkageError ex) {
            // A tool jar built for another distribution fails to load with an error
            Package currentPackage = buildProject.currentPackage();
            throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.BUILD_TOOLS_FAILED,
                    currentPackage.packageOrg().value() + "/" + currentPackage.packageName().value(),
                    ScanFailure.describe(ex)));
        } finally {
            Thread.currentThread().setContextClassLoader(contextClassLoader);
            toolStream.flush();
        }
    }

    /**
     * Fails when a build tool of the package was skipped for an error, such as invalid options or a command that the
     * tool does not have. The task reports those errors on the tool's context and goes on, so the scan would read the
     * modules that an earlier build generated instead.
     */
    private static void failOnSkippedBuildTools(BuildProject buildProject) {
        Map<PackageManifest.Tool.Field, ToolContext> toolContexts = buildProject.getToolContextMap();
        if (toolContexts != null && toolContexts.values().stream()
                .flatMap(toolContext -> toolContext.diagnostics().stream())
                .anyMatch(diagnostic -> diagnostic.diagnosticInfo().severity() == DiagnosticSeverity.ERROR)) {
            throw LauncherUtils.createLauncherException("build tool execution contains errors");
        }
    }

    /**
     * Runs the build tools of a package with the task that {@code bal build} uses. Tests replace it, since a build
     * tool cannot be installed for them.
     */
    void executeBuildTools(BuildProject buildProject, PrintStream toolStream) {
        new RunBuildToolsTask(toolStream).execute(buildProject);
    }

    /**
     * Drops the line feeds written before the first other character.
     */
    private static final class LeadingLineFeedFilter extends OutputStream {
        private final OutputStream target;
        private boolean started;

        LeadingLineFeedFilter(OutputStream target) {
            this.target = target;
        }

        @Override
        public void write(int b) throws IOException {
            if (!started && (b == '\n' || b == '\r')) {
                return;
            }
            started = true;
            target.write(b);
        }

        @Override
        public void flush() throws IOException {
            target.flush();
        }
    }

    /**
     * Validates the command-line arguments, so that invalid input exits as a usage error before anything is loaded.
     */
    private void resolveOptions() {
        if (targets.size() > 1) {
            throw ScanFailure.usage(DiagnosticLog.error(DiagnosticCode.INVALID_NUMBER_OF_ARGUMENTS, targets.size(),
                    String.join(" ", targets)));
        }
        if (!targets.isEmpty()) {
            try {
                projectPath = Paths.get(targets.get(0));
            } catch (InvalidPathException ex) {
                throw ScanFailure.invalidTarget(DiagnosticLog.error(DiagnosticCode.INVALID_PROJECT_PATH,
                        targets.get(0)), List.of());
            }
        }
        // The other options do not change the rules, so their values are not checked when listing them
        if (listRules) {
            return;
        }
        if (!platforms.isEmpty() && isStandaloneBalFile()) {
            throw ScanFailure.usage(DiagnosticLog.error(DiagnosticCode.PLATFORMS_NOT_SUPPORTED));
        }
        if (targetDir != null && targetDirFromCommandLine) {
            try {
                targetDir = Paths.get(System.getProperty(ProjectConstants.USER_DIR)).resolve(targetDir)
                        .toAbsolutePath().normalize().toString();
            } catch (InvalidPathException ex) {
                throw ScanFailure.usage(DiagnosticLog.error(DiagnosticCode.INVALID_OPTION_VALUE, targetDir,
                        "--target-dir", "a directory path"));
            }
        }
        if (excludeTestsOption != null) {
            if (!isBoolean(excludeTestsOption)) {
                throw ScanFailure.usage(DiagnosticLog.error(DiagnosticCode.INVALID_OPTION_VALUE, excludeTestsOption,
                        EXCLUDE_TESTS_OPTION, "true or false"));
            }
            excludeTests = Boolean.parseBoolean(excludeTestsOption);
        }
        resolveReports();
        if (!includeRules.isEmpty() && !excludeRules.isEmpty()) {
            throw ScanFailure.usage(DiagnosticLog.error(DiagnosticCode.ATTEMPT_TO_INCLUDE_AND_EXCLUDE));
        }
        if (failOnSeverity != null) {
            gateSeverity = GateSeverity.parse(failOnSeverity).orElseThrow(() -> ScanFailure.usage(
                    DiagnosticLog.error(DiagnosticCode.INVALID_OPTION_VALUE, failOnSeverity, FAIL_ON_SEVERITY_OPTION,
                            GateSeverity.VALUES)));
        }
        if (failOnCount != null) {
            gateCount = ScanUtils.parseGateCount(failOnCount).orElseThrow(() -> ScanFailure.usage(
                    isPositiveWholeNumber(failOnCount)
                            ? DiagnosticLog.error(DiagnosticCode.NUMBER_TOO_LARGE, failOnCount, FAIL_ON_COUNT_OPTION,
                            Integer.MAX_VALUE)
                            : DiagnosticLog.error(DiagnosticCode.INVALID_OPTION_VALUE, failOnCount,
                            FAIL_ON_COUNT_OPTION, ScanUtils.GATE_COUNT_VALUES)));
        }
    }

    /**
     * Selects the reports to save. The deprecated --format and --scan-report are mapped to --report, with a warning
     * that names the replacement; --format=sarif still prints SARIF to standard output until it is removed.
     */
    private void resolveReports() {
        if (format != null) {
            if (!reportOptions.isEmpty()) {
                throw ScanFailure.usage(DiagnosticLog.error(DiagnosticCode.DEPRECATED_OPTION_CONFLICT, "--format",
                        REPORT_OPTION));
            }
            ReportFormat legacyFormat;
            try {
                legacyFormat = JSON_FORMAT.equalsIgnoreCase(format) ? ReportFormat.BALLERINA
                        : ReportFormat.fromString(format);
            } catch (IllegalArgumentException ex) {
                throw ScanFailure.usage(DiagnosticLog.error(DiagnosticCode.INVALID_FORMAT, format));
            }
            boolean sarif = legacyFormat == ReportFormat.SARIF;
            reportFormat = sarif ? ReportFormat.SARIF : ReportFormat.BALLERINA;
            reports.add(sarif ? Report.SARIF : Report.JSON);
            warn(DiagnosticLog.warning(DiagnosticCode.DEPRECATED_OPTION, "--format=" + format,
                    REPORT_OPTION + "=" + (sarif ? "sarif" : "json")));
        }
        for (String value : reportOptions) {
            reports.add(Report.parse(value).orElseThrow(() -> ScanFailure.usage(DiagnosticLog.error(
                    DiagnosticCode.INVALID_OPTION_VALUE, value, REPORT_OPTION, Report.VALUES))));
        }
        if (reports.isEmpty()) {
            reports.add(Report.JSON);
        }
        if (scanReport) {
            reports.add(Report.HTML);
            warn(DiagnosticLog.warning(DiagnosticCode.DEPRECATED_OPTION, "--scan-report",
                    REPORT_OPTION + "=" + String.join(",", reports.stream().map(Report::value).toList())));
        }
    }

    /**
     * Scans a package or a single file, and fails the scan on an error or a tripped gate.
     *
     * @param project the package or single file project
     */
    private void executeProject(Project project) {
        PackageScan packageScan = preparePackage(project);
        if (listRules) {
            if (project.kind() == ProjectKind.BUILD_PROJECT) {
                section(Section.RESOLVING);
                errorStream.println(RESOLVING_PACKAGE_SCAN_RULES_LOG);
            }
            PackageRules rules = loadRules(packageScan);
            rules.analyzer().runExternalAnalyzers(rules.externalAnalyzers());
            failOnCompilationErrors(project, rules.analyzer());
            section(Section.RULES);
            ScanUtils.printRulesToConsole(allRules, outputStream);
            return;
        }
        PackageRules rules = loadRules(packageScan);
        failOnUnknownRuleOptions();
        failOnUnknownTomlRules(packageScan, rules);

        printRunningScans();
        PackageResult result = scanPackage(packageScan, rules);
        // Nothing is reported until the package meets the suppression requirements
        if (result.suppressionFailure() != null) {
            throw result.suppressionFailure();
        }
        Optional<List<Path>> resultsPaths = report(result);
        printSummary(result.activeIssues().size(), result.suppressions().size());
        resultsPaths.ifPresent(this::printResultsLocation);
        if (resultsPaths.isPresent() && reports.contains(Report.HTML)) {
            printScanReportLocation(ScanUtils.generateScanReport(result.issues(), project, reportDir(project),
                    result.suppressions(), packageScan.config().analyzedSources()));
        }
        // The results are saved before the platforms run, and a failed platform wins over the gate
        reportToPlatforms(result.platforms(), new CompletedScanImpl(result.activeIssues(),
                project.sourceRoot().toAbsolutePath().normalize(), savedReports(resultsPaths.orElse(List.of()))));
        result.gate().evaluate(result.activeIssues()).ifPresent(message -> {
            throw ScanFailure.runtime(message);
        });
    }

    /**
     * Prepares a package for scanning: resolves its configuration and selects its platforms.
     *
     * @param project the package or single file project
     * @return the prepared package
     */
    private PackageScan preparePackage(Project project) {
        section(Section.LOADING);
        ScanTomlFile scanTomlFile = ScanUtils.readScanTomlConfigurations(project, errorStream, listRules);
        // A package's own file is checked in full once its analyzers are loaded, still before it is analyzed
        if (!listRules && !isOwnScanToml(project, scanTomlFile)) {
            failOnUnknownCoreRules(scanTomlFile, project.sourceRoot());
        }
        PackageConfig config = resolveConfig(project, scanTomlFile);

        if (project.kind() == ProjectKind.SINGLE_FILE_PROJECT && !listRules) {
            printUnsupportedSingleFileFlagWarnings();
        }
        List<SelectedPlatform> selectedPlatforms = listRules ? List.of() : selectPlatforms(project, scanTomlFile);
        return new PackageScan(project, scanTomlFile, config, selectedPlatforms);
    }

    /**
     * Loads the analyzers of a package and adds their rules, with the core rules, to the rules of the scan.
     *
     * @param packageScan the prepared package
     * @return the analyzer and rules of the package
     */
    private PackageRules loadRules(PackageScan packageScan) {
        ProjectAnalyzer projectAnalyzer = getProjectAnalyzer(packageScan.project(), packageScan.scanTomlFile(),
                packageScan.config().analyzedSources());
        List<Rule> coreRules = CoreRule.rules();
        Map<String, List<Rule>> externalAnalyzers = projectAnalyzer.getExternalAnalyzers();
        failOnUnresolvedAnalyzers(packageScan.project(), packageScan.scanTomlFile(),
                projectAnalyzer.getUnresolvedAnalyzers());
        addRules(coreRules);
        externalAnalyzers.values().forEach(this::addRules);
        return new PackageRules(projectAnalyzer, coreRules, externalAnalyzers);
    }

    /**
     * Fails with each [[analyzer]] of the Scan.toml file that could not be resolved, as a Scan.toml error at its
     * position, since leaving it out would give a clean-looking scan without its rules.
     */
    private static void failOnUnresolvedAnalyzers(Project project, ScanTomlFile scanTomlFile,
                                                  Map<ScanTomlFile.Analyzer, String> unresolvedAnalyzers) {
        if (unresolvedAnalyzers.isEmpty()) {
            return;
        }
        String displayPath = scanTomlFile.getDisplayPath(project.sourceRoot()).orElse(Constants.SCAN_FILE);
        List<String> errors = new ArrayList<>();
        unresolvedAnalyzers.forEach((analyzer, reason) -> {
            String id = analyzer.org() + "/" + analyzer.name()
                    + (analyzer.version() == null ? "" : ":" + analyzer.version())
                    + (analyzer.repository() == null ? "" : " from the " + analyzer.repository() + " repository");
            errors.add(DiagnosticLog.fileError(displayPath, scanTomlFile.getAnalyzerLocation(analyzer).orElseThrow(),
                    DiagnosticLog.error(DiagnosticCode.ANALYZER_NOT_RESOLVED, id, reason.isEmpty() ? "" : ": "
                            + reason)));
        });
        throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.CONFIG_FILE_HAS_ERRORS, displayPath,
                errors.size()), errors);
    }

    /**
     * Checks the rule IDs of the [rule] table of the Scan.toml file a package uses against the rules of the package.
     * Its own Scan.toml must name only rules it has. A file shared with other packages, such as a remote one or a
     * configPath outside the package, may name an analyzer that only some of them use, so a rule the package lacks is
     * a warning.
     */
    private void failOnUnknownTomlRules(PackageScan packageScan, PackageRules rules) {
        ScanTomlFile scanTomlFile = packageScan.scanTomlFile();
        Project project = packageScan.project();
        Set<String> packageRuleIds = ruleIds(ProjectAnalyzer.rules(rules.coreRules(), rules.externalAnalyzers()));
        if (isOwnScanToml(project, scanTomlFile)) {
            failOnUnknownTomlRules(scanTomlFile, project.sourceRoot(),
                    ruleId -> !RuleSelection.matchesAnyRule(ruleId, packageRuleIds), 0);
        } else {
            warnUnavailableRules(project, scanTomlFile, packageRuleIds);
        }
    }

    // A Scan.toml in the folder of the package, or of a single file, rather than one it shares with other packages; a
    // remote file is shared wherever its cached copy is
    private static boolean isOwnScanToml(Project project, ScanTomlFile scanTomlFile) {
        Path root = project.sourceRoot().toAbsolutePath().normalize();
        Path packageRoot = project.kind() == ProjectKind.SINGLE_FILE_PROJECT ? root.getParent() : root;
        return packageRoot != null && !scanTomlFile.isRemote() && scanTomlFile.getPath()
                .map(path -> path.toAbsolutePath().normalize().startsWith(packageRoot))
                .orElse(false);
    }

    /**
     * Fails on a rule ID of the [rule] table of a shared Scan.toml file that is not a core rule, as every package has
     * the same core rules. Done before the package is compiled, so that a typo does not wait for the scan.
     */
    private static void failOnUnknownCoreRules(ScanTomlFile scanTomlFile, Path root) {
        Set<String> coreRuleIds = ruleIds(CoreRule.rules());
        failOnUnknownTomlRules(scanTomlFile, root,
                ruleId -> ruleId.startsWith(BALLERINA_RULE_PREFIX)
                        && !RuleSelection.matchesAnyRule(ruleId, coreRuleIds), 2);
    }

    /**
     * Warns about the rules of the [rule] table of a shared Scan.toml file that a package does not provide, since they
     * may come from an analyzer that only some of the packages use.
     */
    private void warnUnavailableRules(Project project, ScanTomlFile scanTomlFile, Set<String> packageRuleIds) {
        List<String> unavailableRules = quoted(Stream.concat(scanTomlFile.getRulesToInclude().stream(),
                        scanTomlFile.getRulesToExclude().stream())
                .map(ScanTomlFile.RuleToFilter::id)
                .filter(ruleId -> !RuleSelection.matchesAnyRule(ruleId, packageRuleIds))
                .distinct()
                .toList());
        if (unavailableRules.isEmpty()) {
            return;
        }
        warn(DiagnosticLog.warning(DiagnosticCode.WORKSPACE_RULE_NOT_AVAILABLE, joinWith(unavailableRules, "and"),
                scanTomlFile.getDisplayPath(project.sourceRoot()).orElse(Constants.SCAN_FILE),
                unavailableRules.size(), project.currentPackage().packageOrg().value() + "/"
                        + project.currentPackage().packageName().value()));
    }

    private static Set<String> ruleIds(List<Rule> rules) {
        Set<String> ruleIds = new HashSet<>();
        rules.forEach(rule -> ruleIds.add(rule.id()));
        return ruleIds;
    }

    /**
     * Applies the command-line options to the Scan.toml file a package uses, once, warning about each setting an
     * option overrides. The analysis, suppressions, reports and gate of the package all use the result.
     *
     * @param project      the package or single file project
     * @param scanTomlFile the Scan.toml file the package uses
     * @return the effective configuration of the package
     */
    private PackageConfig resolveConfig(Project project, ScanTomlFile scanTomlFile) {
        String scanTomlLabel = scanTomlFile.getDisplayPath(project.sourceRoot()).orElse(Constants.SCAN_FILE);

        if (!listRules && excludeTests != null) {
            warnOverride(scanTomlFile, ScanTomlFile.ANALYSIS_EXCLUDE_TESTS_SETTING,
                    EXCLUDE_TESTS_OPTION + "=" + excludeTests, String.valueOf(excludeTests), scanTomlLabel);
        }
        AnalyzedSources analyzedSources = AnalyzedSources.of(excludeTests != null ? excludeTests
                : scanTomlFile.isExcludeTests());
        if (!listRules) {
            warnSuppressionOverrides(scanTomlFile, scanTomlLabel);
        }
        SuppressionOptions suppressionOptions = SuppressionOptions.of(scanTomlFile, analyzedSources,
                ignoreSuppressions, requireSuppressionReason, requireSuppressionRuleId);
        RuleSelection ruleSelection = resolveRules(scanTomlFile, scanTomlLabel);
        QualityGate gate = listRules ? QualityGate.OFF : resolveGate(scanTomlFile, scanTomlLabel);
        return new PackageConfig(analyzedSources, ruleSelection, suppressionOptions, gate);
    }

    // An option replaces one setting, and warns only when the file writes that setting differently
    private void warnOverride(ScanTomlFile scanTomlFile, String setting, String option, String value,
                              String scanTomlLabel) {
        scanTomlFile.getWrittenValue(setting)
                .filter(writtenValue -> !writtenValue.equals(value))
                .ifPresent(writtenValue -> warn(DiagnosticLog.warning(DiagnosticCode.SETTING_OVERRIDDEN, option,
                        setting + " = " + writtenValue, scanTomlLabel)));
    }

    /**
     * Warns about each suppression setting of the Scan.toml file that a command-line option overrides.
     */
    private void warnSuppressionOverrides(ScanTomlFile scanTomlFile, String scanTomlLabel) {
        if (ignoreSuppressions) {
            warnOverride(scanTomlFile, ScanTomlFile.SUPPRESSION_ENABLED_SETTING, "--ignore-suppressions", "false",
                    scanTomlLabel);
        }
        if (requireSuppressionReason) {
            warnOverride(scanTomlFile, ScanTomlFile.SUPPRESSION_REQUIRE_REASON_SETTING,
                    "--require-suppression-reason", "true", scanTomlLabel);
        }
        if (requireSuppressionRuleId) {
            warnOverride(scanTomlFile, ScanTomlFile.SUPPRESSION_REQUIRE_RULE_ID_SETTING,
                    "--require-suppression-rule-id", "true", scanTomlLabel);
        }
    }

    /**
     * Selects the rules of a package. The rules of each option are added to its own setting of the file, so an option
     * and the other setting of the file can conflict.
     */
    private RuleSelection resolveRules(ScanTomlFile scanTomlFile, String scanTomlLabel) {
        List<String> tomlIncludeRules = scanTomlFile.getRulesToInclude().stream()
                .map(ScanTomlFile.RuleToFilter::id).toList();
        List<String> tomlExcludeRules = scanTomlFile.getRulesToExclude().stream()
                .map(ScanTomlFile.RuleToFilter::id).toList();
        List<String> include = Stream.concat(tomlIncludeRules.stream(), includeRules.stream()).distinct().toList();
        List<String> exclude = Stream.concat(tomlExcludeRules.stream(), excludeRules.stream()).distinct().toList();
        // Both from the command line is caught earlier, and both from the file is a configuration error
        if (!listRules && !include.isEmpty() && !exclude.isEmpty()) {
            String conflict = includeRules.isEmpty()
                    ? DiagnosticLog.error(DiagnosticCode.RULE_OPTION_CONFLICT,
                    "--exclude-rules=" + String.join(",", excludeRules),
                    ScanTomlFile.RULE_INCLUDE_SETTING + " = " + ScanTomlFile.quotedList(tomlIncludeRules),
                    scanTomlLabel)
                    : DiagnosticLog.error(DiagnosticCode.RULE_OPTION_CONFLICT,
                    "--include-rules=" + String.join(",", includeRules),
                    ScanTomlFile.RULE_EXCLUDE_SETTING + " = " + ScanTomlFile.quotedList(tomlExcludeRules),
                    scanTomlLabel);
            throw ScanFailure.usage(conflict);
        }
        return new RuleSelection(new ArrayList<>(include), new ArrayList<>(exclude));
    }

    /**
     * Finds the plugins of the platforms named in {@code --platforms} that the package's Scan.toml declares. A
     * platform is never reported to unless it is named on the command line, or the scan is triggered by a platform.
     */
    private List<SelectedPlatform> selectPlatforms(Project project, ScanTomlFile scanTomlFile) {
        Map<String, ScanTomlFile.Platform> declared = new LinkedHashMap<>();
        scanTomlFile.getPlatforms().forEach(platform -> declared.putIfAbsent(platform.name(), platform));
        // A platform that triggers the scan reports to the platforms the package declares, unless it names some
        List<String> requested = platforms.isEmpty() && platformTriggered ? List.copyOf(declared.keySet())
                : platforms.stream().distinct().toList();
        if (requested.isEmpty()) {
            return List.of();
        }
        Map<Boolean, List<String>> missing = requested.stream().filter(name -> !declared.containsKey(name))
                .collect(Collectors.partitioningBy(scanTomlFile.getPlatformsWithoutPath()::contains));
        String scanTomlLabel = scanTomlFile.getDisplayPath(project.sourceRoot()).orElse(Constants.SCAN_FILE);
        failOnMissingPlatforms(quoted(missing.get(false)), quoted(missing.get(true)), scanTomlLabel);
        List<ScanTomlFile.Platform> selected = requested.stream().map(declared::get).toList();

        // Each JAR is loaded on its own, so that a broken one is blamed on the platform that names it
        Map<Path, Map<String, StaticCodeAnalysisPlatformPlugin>> pluginsByJar = new HashMap<>();
        List<SelectedPlatform> selectedPlatforms = new ArrayList<>();
        for (ScanTomlFile.Platform platform : selected) {
            Path jarPath = ScanUtils.resolvePlatformJar(platform, project.targetDir(), errorStream);
            Map<String, StaticCodeAnalysisPlatformPlugin> plugins = pluginsByJar.get(jarPath);
            if (plugins == null) {
                plugins = loadPlatformPlugins(platform.name(), jarPath);
                pluginsByJar.put(jarPath, plugins);
            }
            StaticCodeAnalysisPlatformPlugin plugin = plugins.get(platform.name());
            if (plugin == null) {
                throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.PLATFORM_NOT_PROVIDED, platform.name(),
                        jarPath));
            }
            Map<String, String> platformArgs = new HashMap<>();
            platform.arguments().forEach((key, value) -> platformArgs.put(key, value.toString()));
            selectedPlatforms.add(new SelectedPlatform(platform.name(), plugin,
                    new PlatformPluginContextImpl(platformArgs, platformTriggered)));
        }
        return selectedPlatforms;
    }

    /**
     * Fails the scan with every named platform that is not declared and every one declared without a path, in one
     * failure, so that all of them are reported in the same run.
     */
    private static void failOnMissingPlatforms(List<String> undeclared, List<String> withoutPath,
                                               String scanTomlLabel) {
        List<String> messages = new ArrayList<>();
        if (!undeclared.isEmpty()) {
            messages.add(DiagnosticLog.error(DiagnosticCode.PLATFORM_NOT_AVAILABLE, undeclared.size(),
                    joinWith(undeclared, "and"), scanTomlLabel));
        }
        if (!withoutPath.isEmpty()) {
            messages.add(DiagnosticLog.error(DiagnosticCode.PLATFORM_PATH_MISSING, withoutPath.size(),
                    joinWith(withoutPath, "and"), scanTomlLabel));
        }
        if (!messages.isEmpty()) {
            throw ScanFailure.runtime(messages.get(0),
                    messages.subList(1, messages.size()).stream().map(ScanFailure::error).toList());
        }
    }

    private static List<String> quoted(List<String> names) {
        return names.stream().map(name -> "'" + name + "'").toList();
    }

    /**
     * Returns the JSON and SARIF results files among the saved results, by format.
     */
    private static Map<ReportFormat, Path> savedReports(List<Path> resultsPaths) {
        Map<ReportFormat, Path> savedReports = new EnumMap<>(ReportFormat.class);
        for (Path resultsPath : resultsPaths) {
            String fileName = String.valueOf(resultsPath.getFileName());
            if (fileName.equals(Constants.RESULTS_SARIF_FILE)) {
                savedReports.put(ReportFormat.SARIF, resultsPath.toAbsolutePath().normalize());
            } else if (fileName.equals(Constants.RESULTS_JSON_FILE)) {
                savedReports.put(ReportFormat.JSON, resultsPath.toAbsolutePath().normalize());
            }
        }
        return savedReports;
    }

    /**
     * Reports the scan to every selected platform, one after another. Each failure is collected, so that one
     * failing platform does not hide another.
     */
    private void reportToPlatforms(List<SelectedPlatform> runs, CompletedScanImpl completedScan) {
        if (runs.isEmpty()) {
            return;
        }
        section(Section.PLATFORMS);
        runs.forEach(run -> errorStream.println("Reporting issues to: " + run.name()));
        section(Section.PLATFORM_OUTPUT);
        // The plugins print to the system streams, which execute already routes to standard error when it is separate.
        // They are routed here too for a command with one stream, so that the layout still counts their lines.
        PrintStream systemOut = System.out;
        PrintStream systemErr = System.err;
        List<Optional<String>> outcomes;
        try {
            System.setOut(errorStream);
            System.setErr(errorStream);
            outcomes = PlatformRunner.runAll(runs.stream()
                    .map(run -> new PlatformRunner.Task(run.plugin(), run.context(), completedScan))
                    .toList());
        } finally {
            outputStream.flush();
            errorStream.flush();
            System.setOut(systemOut);
            System.setErr(systemErr);
        }
        List<String> errors = new ArrayList<>();
        for (int i = 0; i < runs.size(); i++) {
            String name = runs.get(i).name();
            outcomes.get(i).ifPresent(reason -> errors.add("error: "
                    + DiagnosticLog.error(DiagnosticCode.PLATFORM_FAILED, name, reason)));
        }
        if (!errors.isEmpty()) {
            throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.PLATFORMS_FAILED, errors.size()), errors);
        }
    }

    /**
     * Fails the scan with an error at each rule ID of the [rule] table of a Scan.toml file that is unknown, as an
     * unknown rule on the command line is. The scope says what does not provide it: 0 the package, 2 the scan tool.
     */
    private static void failOnUnknownTomlRules(ScanTomlFile scanTomlFile, Path root, Predicate<String> isUnknown,
                                               int scope) {
        String displayPath = scanTomlFile.getDisplayPath(root).orElse(Constants.SCAN_FILE);
        List<String> errors = new ArrayList<>(Stream.concat(scanTomlFile.getRulesToInclude().stream(),
                        scanTomlFile.getRulesToExclude().stream())
                .map(ScanTomlFile.RuleToFilter::id)
                .filter(isUnknown)
                .distinct()
                .map(ruleId -> Map.entry(ruleId, scanTomlFile.getRuleLocation(ruleId).orElseThrow()))
                .sorted(Comparator.comparing((Map.Entry<String, LineRange> rule) -> rule.getValue().startLine().line())
                        .thenComparing(rule -> rule.getValue().startLine().offset()))
                .map(rule -> DiagnosticLog.fileError(displayPath, rule.getValue(),
                        DiagnosticLog.error(DiagnosticCode.UNKNOWN_CONFIG_RULE, rule.getKey(), scope)))
                .toList());
        if (errors.isEmpty()) {
            return;
        }
        int errorCount = errors.size();
        errors.add(LIST_RULES_HINT);
        throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.CONFIG_FILE_HAS_ERRORS, displayPath,
                errorCount), errors);
    }

    /**
     * Fails the scan when a rule named on the command line is not a rule of the scanned package.
     */
    private void failOnUnknownRuleOptions() {
        List<String> unknownRules = quoted(Stream.concat(includeRules.stream(), excludeRules.stream())
                .filter(ruleId -> !RuleSelection.matchesAnyRule(ruleId, allRuleIds))
                .distinct()
                .toList());
        if (!unknownRules.isEmpty()) {
            throw ScanFailure.usage(DiagnosticLog.error(DiagnosticCode.UNKNOWN_RULE_OPTION,
                    joinWith(unknownRules, "and"), unknownRules.size()), LIST_RULES_HINT);
        }
    }

    /**
     * Returns the gate of a package. Each gate option replaces its own setting, and the gate is off when a platform
     * triggers the scan, since the platform applies its own quality gate.
     */
    private QualityGate resolveGate(ScanTomlFile scanTomlFile, String scanTomlLabel) {
        if (platformTriggered || !gateEnabled) {
            return QualityGate.OFF;
        }
        if (gateSeverity != null) {
            warnOverride(scanTomlFile, ScanTomlFile.GATE_FAIL_ON_SEVERITY_SETTING,
                    FAIL_ON_SEVERITY_OPTION + "=" + gateSeverity, "\"" + gateSeverity + "\"", scanTomlLabel);
        }
        if (gateCount != null) {
            warnOverride(scanTomlFile, ScanTomlFile.GATE_FAIL_ON_COUNT_SETTING, FAIL_ON_COUNT_OPTION + "=" + gateCount,
                    String.valueOf(gateCount), scanTomlLabel);
        }
        GateSeverity severity = gateSeverity != null ? gateSeverity : scanTomlFile.getFailOnSeverity().orElse(null);
        Integer count = gateCount != null ? gateCount : scanTomlFile.getFailOnCount().orElse(null);
        if (gateCount != null && severity == GateSeverity.NONE) {
            String turnedOffBy = gateSeverity != null ? FAIL_ON_SEVERITY_OPTION + "=" + gateSeverity
                    : ScanTomlFile.GATE_FAIL_ON_SEVERITY_SETTING + " = \"" + severity + "\" in " + scanTomlLabel;
            warn(DiagnosticLog.warning(DiagnosticCode.GATE_COUNT_IGNORED, FAIL_ON_COUNT_OPTION + "=" + gateCount,
                    turnedOffBy));
        }
        return QualityGate.of(severity, count);
    }

    /**
     * Runs the analyzers on a prepared package, and applies its rule selection and suppressions.
     */
    private PackageResult scanPackage(PackageScan packageScan, PackageRules rules) {
        Project project = packageScan.project();
        ProjectAnalyzer projectAnalyzer = rules.analyzer();
        List<Issue> externalIssues = projectAnalyzer.runExternalAnalyzers(rules.externalAnalyzers());
        failOnCompilationErrors(project, projectAnalyzer);

        List<Issue> foundIssues = projectAnalyzer.analyze(rules.coreRules());
        foundIssues.addAll(externalIssues);
        // Before rule selection and suppressions, so that leaving out an issue does not renumber the others
        Fingerprints.assign(project, foundIssues);

        PackageConfig config = packageScan.config();
        RuleSelection ruleSelection = config.ruleSelection();
        foundIssues.removeIf(issue -> !ruleSelection.selects(issue.rule().id()));
        // Platforms receive the issues in the order the reports list them
        List<Issue> issues = ScanUtils.inReportOrder(foundIssues);

        SuppressionOutcome suppressionOutcome = SuppressionFilter.apply(project, issues,
                ProjectAnalyzer.rules(rules.coreRules(), rules.externalAnalyzers()), ruleSelection,
                config.suppressionOptions());
        printSuppressionWarnings(suppressionOutcome.diagnostics());
        return new PackageResult(project, issues, suppressionOutcome.activeIssues(),
                suppressionOutcome.suppressionsByIssue(), packageScan.platforms(), config.gate(),
                suppressionFailure(suppressionOutcome));
    }

    /**
     * Prints the active issues of a package and saves its results, unless a platform triggered the scan.
     *
     * @return the results files of the package, or empty when none was saved
     */
    private Optional<List<Path>> report(PackageResult result) {
        // A platform-triggered scan neither prints nor saves; otherwise the results are printed and saved even when
        // they are also sent to platforms
        if (platformTriggered) {
            return Optional.empty();
        }
        Project project = result.project();
        Map<Issue, SuppressedIssue> suppressions = result.suppressions();
        printIssues(result.activeIssues(), project);
        if (project.kind() != ProjectKind.BUILD_PROJECT && project.kind() != ProjectKind.SINGLE_FILE_PROJECT) {
            return Optional.empty();
        }
        // Through the API, such as an analyzer's test runner, a single file is saved only to a given directory, so
        // that a test suite does not write report/ into its working directory
        if (project.kind() == ProjectKind.SINGLE_FILE_PROJECT && targetDir == null && !targetDirFromCommandLine) {
            return Optional.empty();
        }
        String reportDir = reportDir(project);
        List<Path> resultsPaths = new ArrayList<>();
        if (reports.contains(Report.JSON)) {
            resultsPaths.add(ScanUtils.saveToDirectory(result.issues(), project, reportDir, suppressions));
        }
        if (reports.contains(Report.SARIF)) {
            resultsPaths.add(ScanUtils.saveSarifToDirectory(result.issues(), project, reportDir, suppressions));
        }
        return Optional.of(resultsPaths);
    }

    /**
     * Returns the directory the results of a package or a single file are saved in, or null for the target directory
     * of the package.
     */
    private String reportDir(Project project) {
        if (project.kind() == ProjectKind.SINGLE_FILE_PROJECT) {
            if (targetDir == null) {
                // A single file has only a temporary target directory, so it is saved where the scan runs, as bal
                // build saves the executable of a single file
                return Paths.get(System.getProperty(ProjectConstants.USER_DIR)).toAbsolutePath().normalize()
                        .toString();
            }
            // The root of a single file project is the file, so a relative directory from the API is resolved against
            // the folder of the file
            return project.sourceRoot().toAbsolutePath().normalize().resolveSibling(targetDir).normalize().toString();
        }
        return targetDir;
    }

    /**
     * Prints issues to standard output as one JSON or SARIF document.
     */
    private void printIssues(List<Issue> issues, Project project) {
        section(Section.RESULTS);
        outputStream.println(ReportFormat.SARIF.equals(reportFormat)
                ? convertIssuesToSarifString(issues, project) : convertIssuesToJsonString(issues, project, Map.of()));
        outputStream.flush();
    }

    private void printResultsLocation(List<Path> resultsPaths) {
        if (resultsPaths.isEmpty()) {
            return;
        }
        section(Section.RESULTS_FILE);
        errorStream.println("View scan results at:");
        resultsPaths.forEach(resultsPath -> errorStream.println("\t" + resultsPath.toUri()));
    }

    private void printScanReportLocation(Path scanReportPath) {
        section(Section.SCAN_REPORT);
        errorStream.println("View scan report at:");
        errorStream.println("\t" + scanReportPath.toUri());
    }

    private void printRunningScans() {
        section(Section.RUNNING);
        errorStream.println(RUNNING_SCANS_LOG);
    }

    /**
     * Fails the scan when the package does not compile, as its issues would not be reliable. Dependencies that cannot
     * be resolved are reported on their own, without the errors they cause in the code that uses them.
     */
    private static void failOnCompilationErrors(Project project, ProjectAnalyzer projectAnalyzer) {
        List<Diagnostic> dependencyErrors = projectAnalyzer.getDependencyErrors();
        if (!dependencyErrors.isEmpty()) {
            Package currentPackage = project.currentPackage();
            throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.UNRESOLVED_DEPENDENCIES,
                            currentPackage.packageOrg().value() + "/" + currentPackage.packageName().value()),
                    dependencyErrors.stream().map(ScanCmd::formatDiagnostic).toList());
        }
        List<Diagnostic> compilationErrors = projectAnalyzer.getCompilationErrors();
        if (compilationErrors.isEmpty()) {
            return;
        }
        throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.COMPILATION_CONTAINS_ERRORS),
                compilationErrors.stream().map(ScanCmd::formatDiagnostic).toList());
    }

    /**
     * Returns the failure for the suppressions that do not meet the requirements, or null when every suppression meets
     * them.
     */
    private static ScanFailure suppressionFailure(SuppressionOutcome suppressionOutcome) {
        long invalidSuppressionCount = suppressionOutcome.invalidSuppressionCount();
        if (invalidSuppressionCount == 0) {
            return null;
        }
        List<String> diagnostics = suppressionOutcome.diagnostics().stream()
                .filter(SuppressionDiagnostic::isError)
                .map(diagnostic -> DiagnosticLog.fileError(diagnostic.fileName(), diagnostic.location(),
                        diagnostic.message()))
                .toList();
        return ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.SUPPRESSION_REQUIREMENTS_NOT_MET,
                invalidSuppressionCount), diagnostics);
    }

    /**
     * Formats a compiler diagnostic with its file and position, when it has them.
     */
    private static String formatDiagnostic(Diagnostic diagnostic) {
        Location location = diagnostic.location();
        LineRange lineRange = location == null ? null : location.lineRange();
        if (lineRange == null || lineRange.fileName() == null || lineRange.fileName().isEmpty()) {
            return "error: " + diagnostic.message();
        }
        return DiagnosticLog.fileError(lineRange.fileName(), lineRange, diagnostic.message());
    }

    private void printSuppressionWarnings(List<SuppressionDiagnostic> diagnostics) {
        diagnostics.stream()
                .filter(diagnostic -> !diagnostic.isError())
                .map(diagnostic -> DiagnosticLog.fileWarning(diagnostic.fileName(), diagnostic.location(),
                        diagnostic.message()))
                .forEach(pendingWarnings::add);
    }

    private void printSummary(int activeIssueCount, int suppressedIssueCount) {
        section(Section.SUMMARY);
        errorStream.println(suppressedIssueCount == 0 ? activeIssueCount + " issue(s)"
                : activeIssueCount + " issue(s), " + suppressedIssueCount + " suppressed");
    }

    /**
     * Warns about each option that has no effect on a single Ballerina file.
     */
    private void printUnsupportedSingleFileFlagWarnings() {
        if (Boolean.TRUE.equals(excludeTests)) {
            warn(DiagnosticLog.warning(DiagnosticCode.EXCLUDE_TESTS_NOT_SUPPORTED));
        }
    }

    private StringBuilder helpMessage() {
        InputStream inputStream = ScanCmd.class.getResourceAsStream("/cli-help/ballerina-scan.help");
        StringBuilder builder = new StringBuilder();
        if (inputStream != null) {
            try (
                    InputStreamReader inputStreamReader = new InputStreamReader(inputStream, StandardCharsets.UTF_8);
                    BufferedReader br = new BufferedReader(inputStreamReader)) {
                String content = br.readLine();
                builder.append(content);
                while ((content = br.readLine()) != null) {
                    builder.append(System.lineSeparator()).append(content);
                }
            } catch (IOException ex) {
                throw new IllegalStateException(ex);
            }
        }
        return builder;
    }

    /**
     * Loads the project to scan, after running the build tools of the package unless the rules are listed.
     *
     * @return the project
     * @throws RuntimeException if the path is not a package or source file, which exits as an invalid target, or if
     *                          it cannot be loaded, which exits as a runtime error
     */
    protected Project getProject() {
        Project project = loadTarget();
        // Listing the rules does not need the generated modules, so it does not write them
        if (!listRules && project instanceof BuildProject buildProject
                && !buildProject.currentPackage().manifest().tools().isEmpty()) {
            // Generated code that an earlier build left can import dependencies the tools no longer do, so run
            // compares the lock file with the dependencies only after the tools ran; a missing one fails before
            // they write anything
            if (!ProjectUtils.isProjectEmpty(project)) {
                ScanUtils.requireDependenciesToml(project);
            }
            runBuildTools(buildProject);
            // Loaded again, so that the generated modules and the dependencies they import are read
            project = loadTarget();
        }
        return project;
    }

    /**
     * Loads the package or source file to scan. A directory with a Ballerina.toml is loaded as that package; the
     * project loader decides whether a source file stands alone, and any other path is rejected without loading.
     */
    private Project loadTarget() {
        boolean sourceFile = Files.isRegularFile(projectPath)
                && projectPath.toString().endsWith(ProjectConstants.BLANG_SOURCE_EXT);
        // A relative path such as '.' has no parent to find the package root from
        Path target = projectPath.toAbsolutePath().normalize();
        if (!sourceFile) {
            if (!Files.isRegularFile(target.resolve(ProjectConstants.BALLERINA_TOML))) {
                throw invalidTarget();
            }
            // The loader would load an enclosing package for a package inside a modules or generated directory
            return loadProject(() -> BuildProject.load(target, buildOptions()));
        }
        if (isInBala(target)) {
            throw invalidTarget();
        }
        Project project;
        try {
            project = ProjectLoader.loadProject(target);
        } catch (RuntimeException ex) {
            Optional<Path> packageRoot = enclosingPackageRoot();
            if (packageRoot.isPresent()) {
                throw fileInPackage(packageRoot.get());
            }
            throw loadFailure(ex);
        }
        return switch (project.kind()) {
            case SINGLE_FILE_PROJECT -> project;
            case BUILD_PROJECT -> throw fileInPackage(project.sourceRoot());
            default -> throw invalidTarget();
        };
    }

    /**
     * Returns the build options the scan loads packages with. Tests add offline resolution, so that the build tools
     * are not looked up in Ballerina Central.
     */
    BuildOptions buildOptions() {
        // The scan never updates Dependencies.toml, so it keeps the locked versions instead of looking for newer ones
        return BuildOptions.builder().setSticky(true).build();
    }

    private Project loadProject(Supplier<Project> loader) {
        try {
            return loader.get();
        } catch (RuntimeException ex) {
            throw loadFailure(ex);
        }
    }

    private ScanFailure loadFailure(RuntimeException ex) {
        return ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.PROJECT_LOAD_FAILED, projectPath),
                List.of("error: " + ScanFailure.describe(ex)));
    }

    // A file the loader cannot load has no project, so its package root is found from the path
    private Optional<Path> enclosingPackageRoot() {
        try {
            return Optional.of(ProjectPaths.packageRoot(projectPath.toAbsolutePath().normalize()));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    // A source file of a bala is not a target, even when the bala is damaged and loads as a single file; the
    // search stops at the nearest package, so a bala.json further up does not reject the files of a package
    private static boolean isInBala(Path file) {
        for (Path directory = file.getParent(); directory != null; directory = directory.getParent()) {
            if (Files.isRegularFile(directory.resolve(ProjectConstants.BALLERINA_TOML))) {
                return false;
            }
            if (Files.isRegularFile(directory.resolve(ProjectConstants.BALA_JSON))) {
                return true;
            }
        }
        return false;
    }

    private ScanFailure fileInPackage(Path packageRoot) {
        return ScanFailure.invalidTarget(DiagnosticLog.error(DiagnosticCode.FILE_IN_PACKAGE, projectPath,
                packageRoot.toAbsolutePath().normalize()), List.of());
    }

    private ScanFailure invalidTarget() {
        return ScanFailure.invalidTarget(DiagnosticLog.error(DiagnosticCode.INVALID_PROJECT_PATH, projectPath),
                List.of());
    }

    /**
     * Creates the analyzer of a package.
     *
     * @param project         the package or single file project
     * @param scanTomlFile    the Scan.toml file the package uses
     * @param analyzedSources the sources to analyze, with the command-line options applied
     * @return the analyzer
     * @since 0.11.1
     */
    protected ProjectAnalyzer getProjectAnalyzer(Project project, ScanTomlFile scanTomlFile,
                                                 AnalyzedSources analyzedSources) {
        return new ProjectAnalyzer(project, scanTomlFile, analyzedSources);
    }

    /**
     * Get the list of all rules available for the given project.
     *
     * @return an unmodifiable list of all rules
     */
    public List<Rule> getAllRules() {
        return Collections.unmodifiableList(allRules);
    }

    private void addRules(List<Rule> rules) {
        for (Rule rule : rules) {
            if (allRuleIds.add(rule.id())) {
                allRules.add(rule);
            }
        }
    }

    /**
     * Loads the platform plugins a JAR provides, keyed by the platform each one reports to.
     *
     * @param platformName the platform that names the JAR, which a failure is reported for
     * @param jarPath      the local JAR
     * @return the plugins of the JAR
     */
    private Map<String, StaticCodeAnalysisPlatformPlugin> loadPlatformPlugins(String platformName, Path jarPath) {
        Map<String, StaticCodeAnalysisPlatformPlugin> plugins = new HashMap<>();
        try {
            URLClassLoader classLoader = platformLoaders.get(jarPath);
            if (classLoader == null) {
                classLoader = new URLClassLoader(new URL[]{jarPath.toUri().toURL()}, getClass().getClassLoader());
                platformLoaders.put(jarPath, classLoader);
            }
            ServiceLoader.load(StaticCodeAnalysisPlatformPlugin.class, classLoader)
                    .forEach(plugin -> plugins.putIfAbsent(plugin.platform(), plugin));
        } catch (MalformedURLException | ServiceConfigurationError | LinkageError | RuntimeException ex) {
            throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.PLATFORM_FAILED, platformName,
                    ScanFailure.describe(ex)));
        }
        return plugins;
    }

    /**
     * Returns whether {@code --exclude-tests} was written without an attached value, in which case picocli takes the
     * next argument as its value even when it is the target, so that {@code --exclude-tests main.bal} must still scan
     * {@code main.bal}.
     */
    private boolean isExcludeTestsWrittenAlone() {
        return originalArgs().contains(EXCLUDE_TESTS_OPTION);
    }

    private record PackageScan(Project project, ScanTomlFile scanTomlFile, PackageConfig config,
                               List<SelectedPlatform> platforms) {
    }

    private record PackageRules(ProjectAnalyzer analyzer, List<Rule> coreRules,
                                Map<String, List<Rule>> externalAnalyzers) {
    }

    /**
     * The effective configuration of a package: the Scan.toml file it uses with the command-line options applied.
     *
     * @param analyzedSources    the sources to analyze
     * @param ruleSelection      the rules to report
     * @param suppressionOptions how suppressions are applied
     * @param gate               the gate the package's issues are checked against
     */
    private record PackageConfig(AnalyzedSources analyzedSources, RuleSelection ruleSelection,
                                 SuppressionOptions suppressionOptions, QualityGate gate) {
    }

    private record PackageResult(Project project, List<Issue> issues, List<Issue> activeIssues,
                                 Map<Issue, SuppressedIssue> suppressions, List<SelectedPlatform> platforms,
                                 QualityGate gate, ScanFailure suppressionFailure) {
    }

    private record SelectedPlatform(String name, StaticCodeAnalysisPlatformPlugin plugin,
                                    PlatformPluginContext context) {
    }

    /**
     * Returns where the value that {@code --exclude-tests} took belongs among the targets, so that they keep the order
     * they were written in.
     */
    private int excludeTestsValuePosition() {
        List<String> args = originalArgs();
        int optionIndex = args.indexOf(EXCLUDE_TESTS_OPTION);
        int position = 0;
        for (int i = 0; i < optionIndex && position < targets.size(); i++) {
            String arg = args.get(i);
            if (arg.startsWith("-")) {
                // An option value written as a separate argument is not a target
                if (!arg.contains("=") && takesValue(arg)) {
                    i++;
                }
            } else if (arg.equals(targets.get(position))) {
                position++;
            }
        }
        return position;
    }

    private boolean takesValue(String option) {
        CommandLine.Model.OptionSpec optionSpec = spec.findOption(option);
        return optionSpec != null && optionSpec.arity().max > 0;
    }

    /**
     * Fails on the arguments picocli could not give to an option: an unknown option, or an option without its value.
     */
    private void failOnInvalidArguments() {
        if (excludeTestsOption != null && !isBoolean(excludeTestsOption) && isExcludeTestsWrittenAlone()) {
            // picocli takes an unknown option after --exclude-tests as its value, so it is reported here instead
            if (excludeTestsOption.length() > 1 && excludeTestsOption.startsWith("-")) {
                unmatchedArgs.add(excludeTestsOption);
            } else {
                targets.add(excludeTestsValuePosition(), excludeTestsOption);
            }
            excludeTestsOption = "true";
        }
        failOnUnknownOptions();
        failOnMissingValues();
    }

    /**
     * Fails on the options the command does not have, in the order they were written. picocli gives an unknown option
     * that starts with a single dash, such as {@code -x}, as a target, so a target that looks like an option is one
     * unless it was written after {@code --}. The targets after {@code --} are the last ones, so they are matched from
     * the end.
     */
    private void failOnUnknownOptions() {
        List<String> args = originalArgs();
        int endOfOptions = args.indexOf("--");
        int pathCount = endOfOptions < 0 ? 0 : args.size() - endOfOptions - 1;
        List<String> unknownOptions = new ArrayList<>(unmatchedArgs);
        for (int i = 0; i < targets.size() - pathCount; i++) {
            String target = targets.get(i);
            if (target.length() > 1 && target.startsWith("-")) {
                unknownOptions.add(target);
            }
        }
        unknownOptions.addAll(unknownOptionsTakenAsValues(args, endOfOptions < 0 ? args.size() : endOfOptions));
        if (!unknownOptions.isEmpty()) {
            List<String> inOrder = unknownOptions.stream().distinct()
                    .sorted(Comparator.comparingInt(option -> writtenAt(args, option)))
                    .toList();
            throw ScanFailure.usage(DiagnosticLog.error(DiagnosticCode.UNKNOWN_OPTION,
                    joinWith(quoted(inOrder), "and"), inOrder.size()));
        }
    }

    /**
     * Returns the unknown long options written right after an option that takes a value, which picocli gives to that
     * option as its value, such as {@code --bogus} in {@code --target-dir --bogus}. A value that starts with a single
     * dash, such as {@code -1}, stays a value, and one written with {@code =} is always a value.
     */
    private List<String> unknownOptionsTakenAsValues(List<String> args, int endOfOptions) {
        List<String> unknownOptions = new ArrayList<>();
        for (int i = 0; i < endOfOptions - 1; i++) {
            CommandLine.Model.OptionSpec option = spec.findOption(args.get(i));
            String next = args.get(i + 1);
            if (option != null && option.arity().max() > 0 && !EXCLUDE_TESTS_OPTION.equals(args.get(i))
                    && next.startsWith("--") && spec.findOption(next.split("=", 2)[0]) == null) {
                unknownOptions.add(next);
            }
        }
        return unknownOptions;
    }

    private static int writtenAt(List<String> args, String argument) {
        int index = args.indexOf(argument);
        return index < 0 ? Integer.MAX_VALUE : index;
    }

    /**
     * Fails on the first option written without its value.
     */
    private void failOnMissingValues() {
        Map<String, String> missing = new LinkedHashMap<>();
        addIfMissing(missing, MISSING_VALUE.equals(targetDir), "--target-dir", "a directory path");
        addIfMissing(missing, MISSING_VALUE.equals(format), "--format", "json or sarif");
        addIfMissing(missing, reportOptions.contains(MISSING_VALUE), REPORT_OPTION, Report.VALUES);
        addIfMissing(missing, includeRules.contains(MISSING_VALUE), "--include-rules", RULE_IDS);
        addIfMissing(missing, excludeRules.contains(MISSING_VALUE), "--exclude-rules", RULE_IDS);
        addIfMissing(missing, platforms.contains(MISSING_VALUE), "--platforms",
                "a comma-separated list of platform names");
        addIfMissing(missing, MISSING_VALUE.equals(failOnSeverity), FAIL_ON_SEVERITY_OPTION, GateSeverity.VALUES);
        addIfMissing(missing, MISSING_VALUE.equals(failOnCount), FAIL_ON_COUNT_OPTION, ScanUtils.GATE_COUNT_VALUES);
        List<String> args = originalArgs();
        missing.entrySet().stream()
                .min(Comparator.comparingInt(entry -> writtenAt(args, entry.getKey())))
                .ifPresent(entry -> {
                    throw ScanFailure.usage(DiagnosticLog.error(DiagnosticCode.MISSING_OPTION_VALUE, entry.getKey(),
                            entry.getValue()));
                });
    }

    private static void addIfMissing(Map<String, String> missing, boolean isMissing, String option,
                                     String expected) {
        if (isMissing) {
            missing.put(option, expected);
        }
    }

    // A positive whole number that parseGateCount rejects does not fit in an int
    private static boolean isPositiveWholeNumber(String value) {
        return value.trim().matches("\\+?0*[1-9]\\d*");
    }

    private List<String> originalArgs() {
        CommandLine.ParseResult parseResult = spec == null ? null : spec.commandLine().getParseResult();
        return parseResult == null ? List.of() : parseResult.originalArgs();
    }

    private boolean isStandaloneBalFile() {
        try {
            return ProjectPaths.isStandaloneBalFile(projectPath);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private static boolean isBoolean(String value) {
        return "true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value);
    }

    /**
     * A report saved in the report directory. The reports are saved and listed in the order of the constants.
     */
    private enum Report {
        JSON("json"),
        SARIF("sarif"),
        HTML("html");

        static final String VALUES = "json, sarif or html";
        private final String value;

        Report(String value) {
            this.value = value;
        }

        String value() {
            return value;
        }

        static Optional<Report> parse(String value) {
            return Arrays.stream(values()).filter(report -> report.value.equalsIgnoreCase(value)).findFirst();
        }
    }

    private static class StringToListConverter implements CommandLine.ITypeConverter<List<String>> {
        @Override
        public List<String> convert(String value) {
            if (MISSING_VALUE.equals(value)) {
                return List.of(MISSING_VALUE);
            }
            return Arrays.stream(value.split(",", -1)).map(String::trim).toList();
        }
    }
}
