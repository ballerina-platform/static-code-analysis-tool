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
import io.ballerina.projects.DependencyGraph;
import io.ballerina.projects.Package;
import io.ballerina.projects.PackageManifest;
import io.ballerina.projects.Project;
import io.ballerina.projects.ProjectKind;
import io.ballerina.projects.ProjectLoadResult;
import io.ballerina.projects.buildtools.ToolContext;
import io.ballerina.projects.directory.BuildProject;
import io.ballerina.projects.directory.ProjectLoader;
import io.ballerina.projects.directory.WorkspaceProject;
import io.ballerina.projects.environment.PackageLockingMode;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static io.ballerina.scan.internal.ScanToolConstants.BALLERINA_RULE_PREFIX;
import static io.ballerina.scan.internal.ScanToolConstants.COMBINING_RESULTS_LOG;
import static io.ballerina.scan.internal.ScanToolConstants.EXECUTING_BUILD_TOOLS_LOG;
import static io.ballerina.scan.internal.ScanToolConstants.LOADING_CONFIGURATIONS_LOG;
import static io.ballerina.scan.internal.ScanToolConstants.RESOLVING_PACKAGE_SCAN_RULES_LOG;
import static io.ballerina.scan.internal.ScanToolConstants.RESOLVING_WORKSPACE_DEPENDENCIES_LOG;
import static io.ballerina.scan.internal.ScanToolConstants.RESOLVING_WORKSPACE_SCAN_RULES_LOG;
import static io.ballerina.scan.internal.ScanToolConstants.RUNNING_PACKAGE_SCANS_LOG;
import static io.ballerina.scan.internal.ScanToolConstants.RUNNING_SCANS_LOG;
import static io.ballerina.scan.internal.ScanToolConstants.SCAN_COMMAND;
import static io.ballerina.scan.internal.ScanToolConstants.SCAN_DESCRIPTION;
import static io.ballerina.scan.internal.ScanToolConstants.WORKSPACE_CONFIGURATIONS_LOG;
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
    private static final String EXTERNAL_PACKAGES_DIR = "_external";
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
    // is resolved against the root of a package or workspace, and against the folder of a single file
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

    // Written alone, the option means true; a value overrides [analysis] excludeTests either way. Validated when the
    // command runs, so that an invalid value exits as a usage error. The bal launcher runs on picocli 4.0.1, so only
    // its API may be used here; resolveOptions gives back a target that the option took as its value
    @CommandLine.Option(names = EXCLUDE_TESTS_OPTION, arity = "0..1", fallbackValue = "true",
            description = "Leave the test sources out of the scan (true/false). Default is false")
    private String excludeTestsOption;
    private Boolean excludeTests;

    private final List<Rule> allRules = new ArrayList<>();
    private final Set<String> allRuleIds = new HashSet<>();
    private final List<Issue> allIssues;
    private final Map<Issue, SuppressedIssue> allSuppressions = new IdentityHashMap<>();
    private final List<Issue> workspaceConsoleIssues = new ArrayList<>();
    private boolean printWorkspaceIssues;
    private boolean scanningWorkspace;
    // The format of the issues printed to standard output: JSON, or SARIF only with the deprecated --format=sarif
    private ReportFormat reportFormat = ReportFormat.JSON;
    // The reports saved in the report directory, kept in the order of Report whatever the order --report gives
    private final Set<Report> reports = new TreeSet<>();
    private GateSeverity gateSeverity;
    private Integer gateCount;
    // The defaults of the packages of a workspace, read once for all of them; null when the workspace has none
    private ScanTomlFile workspaceDefaults;
    // Whether loading a package found an error of the workspace Scan.toml, which stops the run at that package
    private boolean workspaceFileFailed;
    // The rules of each workspace package that uses the workspace Scan.toml, in scan order
    private final Map<Project, List<Rule>> workspaceFileUsers = new LinkedHashMap<>();
    private boolean workspaceDefaultsRead;
    private final Set<String> printedWarnings = new HashSet<>();
    // The sources each package is scanned with, keyed by its root, for the workspace HTML report
    private final Map<Path, AnalyzedSources> packageSources = new HashMap<>();
    // The directory of each workspace package's results under --target-dir, keyed by its root
    private final Map<Path, Path> packageReportDirs = new HashMap<>();
    // Each platform JAR is downloaded and loaded once for every package, and its loader is closed at the end
    private final Map<String, Path> platformJars = new HashMap<>();
    private final Map<Path, URLClassLoader> platformLoaders = new LinkedHashMap<>();
    // In a workspace the files are read quietly, so that each loading line can name the package it is for
    private final PrintStream quietStream = new PrintStream(OutputStream.nullOutputStream(), false,
            StandardCharsets.UTF_8);
    private boolean packageScansStarted;
    private final ConsoleLayout layout = new ConsoleLayout();
    // Warnings are held until the next section, so that the configuration of every package is loaded as one block
    private final List<String> pendingWarnings = new ArrayList<>();
    // A workspace is reported as one, to the platforms of the workspace Scan.toml only
    private List<SelectedPlatform> workspacePlatforms = List.of();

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
        this.allIssues = new ArrayList<>();
    }

    /**
     * Creates a scan command for test runners. The quality gate is off, so the issues of a fixture can be inspected
     * whatever its {@code [gate]} settings, and a failure is thrown as a {@link ScanToolException}, carrying the
     * problems that caused it in {@link ScanToolException#diagnostics()}, instead of exiting the JVM.
     * Before 0.13.0, failures were thrown as {@code BLauncherException}.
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
        this.reportFormat = format == ReportFormat.SARIF ? ReportFormat.SARIF : ReportFormat.JSON;
        this.reports.add(this.reportFormat == ReportFormat.SARIF ? Report.SARIF : Report.JSON);
        if (scanReport) {
            this.reports.add(Report.HTML);
        }
        this.listRules = listRules;
        this.includeRules.addAll(includeRules.stream().map(Rule::id).toList());
        this.excludeRules.addAll(excludeRules.stream().map(Rule::id).toList());
        this.platforms.addAll(platforms);
        this.allIssues = new ArrayList<>();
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

    @Override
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
     * Starts a section of the console output. The held warnings are printed first, except while the configurations
     * are loaded or the packages are scanned, so that those lines stay together.
     */
    private void section(Section section) {
        boolean continuesBlock = section == Section.LOADING || section == Section.BUILD_TOOLS
                || (section == Section.RUNNING && layout.current() == Section.RUNNING);
        if (!continuesBlock) {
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
     * Prints a warning unless it was already printed, since packages of a workspace can share a setting.
     */
    private void warnOnce(String message) {
        if (printedWarnings.add(message)) {
            warn(message);
        }
    }

    /**
     * Loads the target and scans it as a workspace, a package or a single file.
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
        if (project.kind() == ProjectKind.WORKSPACE_PROJECT) {
            executeWorkspace((WorkspaceProject) project);
            return;
        }
        if (ProjectUtils.isProjectEmpty(project)) {
            throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.EMPTY_PACKAGE));
        }
        executeProject(project);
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
            if (!excludeTestsOption.equalsIgnoreCase("true") && !excludeTestsOption.equalsIgnoreCase("false")) {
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
                legacyFormat = ReportFormat.fromString(format);
            } catch (IllegalArgumentException ex) {
                throw ScanFailure.usage(DiagnosticLog.error(DiagnosticCode.INVALID_FORMAT, format));
            }
            boolean sarif = legacyFormat == ReportFormat.SARIF;
            reportFormat = sarif ? ReportFormat.SARIF : ReportFormat.JSON;
            reports.add(sarif ? Report.SARIF : Report.JSON);
            warnOnce(DiagnosticLog.warning(DiagnosticCode.DEPRECATED_OPTION, "--format=" + format,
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
            warnOnce(DiagnosticLog.warning(DiagnosticCode.DEPRECATED_OPTION, "--scan-report",
                    REPORT_OPTION + "=" + String.join(",", reports.stream().map(Report::value).toList())));
        }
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

    /**
     * Scans every package of a workspace. Every package's configuration is resolved before any is scanned, each
     * package's analyzers are loaded only while it is scanned, nothing is reported until all of them are scanned, and
     * each package is gated on its own issues.
     */
    private void executeWorkspace(WorkspaceProject workspaceProject) {
        section(Section.RESOLVING);
        errorStream.println(listRules ? RESOLVING_WORKSPACE_SCAN_RULES_LOG : RESOLVING_WORKSPACE_DEPENDENCIES_LOG);
        scanningWorkspace = true;
        // Read before the packages, so that an error in it is reported once instead of for every package
        ScanTomlFile workspaceFile = workspaceDefaults(workspaceProject);
        if (!listRules && workspaceFile == null) {
            failOnNamedPlatforms(DiagnosticCode.NO_WORKSPACE_PLATFORMS);
        } else if (!listRules) {
            workspacePlatforms = selectPlatforms(workspaceFile, workspaceProject.sourceRoot(),
                    workspaceProject.targetDir());
        }

        Map<BuildProject, ScanFailure> failures = new LinkedHashMap<>();
        Deque<PackageScan> packageScans = new ArrayDeque<>();
        for (BuildProject buildProject : workspaceProject.getResolution().dependencyGraph()
                .toTopologicallySortedList()) {
            if (ProjectUtils.isProjectEmpty(buildProject)) {
                warn(DiagnosticLog.warning(DiagnosticCode.EMPTY_PACKAGE_SKIPPED,
                        packageLabel(workspaceProject, buildProject)));
                continue;
            }
            try {
                packageScans.add(preparePackage(buildProject));
            } catch (RuntimeException ex) {
                ScanFailure failure = ScanFailure.from(ex);
                // A conflict with a command-line option fails the run once, before any package is scanned
                if (failure.exitCode() == ExitCode.USAGE_ERROR) {
                    throw failure;
                }
                failures.put(buildProject, failure);
            }
        }
        if (listRules) {
            listWorkspaceRules(workspaceProject, packageScans, failures);
            return;
        }
        // The analyzer rules are known only once each package is loaded, so only core rule IDs are checked up front
        addRules(CoreRule.rules());
        failOnUnknownRuleOptions(true);
        // The run fails anyway, so the other packages are not compiled and scanned
        failOnPackageFailures(workspaceProject, failures);
        resolvePackageReportDirs(workspaceProject, packageScans);

        // Each package's analyzers are loaded just before it is scanned and released after it, and its result once it
        // is reported
        Deque<PackageResult> results = new ArrayDeque<>();
        boolean allRulesLoaded = true;
        while (!packageScans.isEmpty()) {
            PackageScan packageScan = packageScans.poll();
            BuildProject buildProject = (BuildProject) packageScan.project();
            PackageRules rules;
            try {
                printRunningScans(buildProject);
                rules = loadRules(packageScan);
            } catch (RuntimeException ex) {
                failures.put(buildProject, ScanFailure.from(ex));
                stopOnWorkspaceFileFailure(workspaceProject, failures);
                allRulesLoaded = false;
                continue;
            }
            try {
                failOnUnknownTomlRules(packageScan, rules);
                PackageResult result = scanPackage(packageScan, rules);
                results.add(result);
                if (result.suppressionFailure() != null) {
                    failures.put(buildProject, result.suppressionFailure());
                }
            } catch (RuntimeException ex) {
                failures.put(buildProject, ScanFailure.from(ex));
            }
        }
        // A package that failed to load has no rules, so the analyzer rule IDs are complete only when every package
        // loaded; a command-line usage error then wins over the packages' errors
        if (allRulesLoaded) {
            failOnUnknownRuleOptions(false);
            failOnUnknownWorkspaceRules(workspaceProject);
        }
        // Nothing is reported until every package is scanned without an error
        failOnPackageFailures(workspaceProject, failures);
        section(Section.COMBINING);
        errorStream.println(COMBINING_RESULTS_LOG + results.size() + (results.size() == 1 ? " package" : " packages"));

        int activeIssueCount = 0;
        List<String> gateFailures = new ArrayList<>();
        List<Issue> workspaceActiveIssues = new ArrayList<>();
        while (!results.isEmpty()) {
            PackageResult result = results.poll();
            Project packageProject = result.project();
            try {
                report(result);
            } catch (RuntimeException ex) {
                failures.put((BuildProject) packageProject, ScanFailure.from(ex));
            }
            workspaceActiveIssues.addAll(result.activeIssues());
            activeIssueCount += result.activeIssues().size();
            // Each package is gated on its own issues; errors win over the gate, so a failure is thrown last
            result.gate().evaluate(result.activeIssues())
                    .ifPresent(message -> gateFailures.add(packageError(workspaceProject, packageProject, message)));
        }
        // The packages' issues are printed as one document, so that standard output stays valid JSON
        if (printWorkspaceIssues) {
            printIssues(workspaceConsoleIssues, workspaceProject);
        }
        printSummary(activeIssueCount, allSuppressions.size());
        List<Path> resultsPaths = List.of();
        try {
            resultsPaths = writeWorkspaceReports(workspaceProject);
        } catch (RuntimeException ex) {
            if (failures.isEmpty()) {
                throw ScanFailure.from(ex);
            }
            // The packages' failures are still reported, so a failed workspace report does not hide them
            section(Section.FAILURE);
            ScanFailure.from(ex).reportLines().forEach(errorStream::println);
            failOnPackageFailures(workspaceProject, failures);
        }
        failOnPackageFailures(workspaceProject, failures);
        // The platforms run after all the results are saved and before the gate, each once for the whole workspace,
        // and receive the issues of every package in the order the combined reports list them
        reportToPlatforms(workspacePlatforms, new CompletedScanImpl(ScanUtils.inReportOrder(workspaceActiveIssues),
                workspaceProject.sourceRoot().toAbsolutePath().normalize(), savedReports(resultsPaths)));

        if (!gateFailures.isEmpty()) {
            throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.PACKAGES_FAILED_GATE, gateFailures.size()),
                    gateFailures);
        }
    }

    /**
     * Lists the rules of every package of a workspace, loading and releasing the analyzers of one package at a time.
     */
    private void listWorkspaceRules(WorkspaceProject workspaceProject, Deque<PackageScan> packageScans,
                                    Map<BuildProject, ScanFailure> failures) {
        while (!packageScans.isEmpty()) {
            PackageScan packageScan = packageScans.poll();
            try {
                loadRules(packageScan);
            } catch (RuntimeException ex) {
                failures.put((BuildProject) packageScan.project(), ScanFailure.from(ex));
                stopOnWorkspaceFileFailure(workspaceProject, failures);
            }
        }
        if (!allRules.isEmpty()) {
            section(Section.RULES);
            ScanUtils.printRulesToConsole(allRules, outputStream);
        }
        failOnPackageFailures(workspaceProject, failures);
    }

    /**
     * Stops at an error of the workspace Scan.toml, which the remaining packages would repeat, reporting it for the
     * package it was found in along with the failures of the packages before it.
     */
    private void stopOnWorkspaceFileFailure(WorkspaceProject workspaceProject,
                                            Map<BuildProject, ScanFailure> failures) {
        if (workspaceFileFailed) {
            failOnPackageFailures(workspaceProject, failures);
        }
    }

    /**
     * Returns the workspace Scan.toml file, read once for every package, or null when the workspace has none.
     */
    private ScanTomlFile workspaceDefaults(WorkspaceProject workspaceProject) {
        if (!workspaceDefaultsRead) {
            workspaceDefaultsRead = true;
            section(Section.LOADING);
            workspaceDefaults = ScanUtils.readWorkspaceScanToml(workspaceProject, quietStream, listRules).orElse(null);
            if (workspaceDefaults != null) {
                errorStream.println(LOADING_CONFIGURATIONS_LOG + "the workspace from "
                        + workspaceDefaults.getDisplayPath(workspaceProject.sourceRoot()).orElse(Constants.SCAN_FILE));
                if (!listRules) {
                    failOnUnknownCoreRules(workspaceDefaults, workspaceProject.sourceRoot());
                }
            }
        }
        return workspaceDefaults;
    }

    /**
     * Writes the combined results of a workspace, and its HTML report when asked for.
     */
    private List<Path> writeWorkspaceReports(WorkspaceProject workspaceProject) {
        List<Path> resultsPaths = accumulateWorkspaceReports(workspaceProject);
        printResultsLocation(resultsPaths);
        if (reports.contains(Report.HTML)) {
            printScanReportLocation(ScanUtils.generateScanReport(allIssues, workspaceProject, targetDir,
                    allSuppressions, this::analyzedSources));
        }
        return resultsPaths;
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

    /**
     * Prints issues to standard output as one JSON or SARIF document.
     */
    private void printIssues(List<Issue> issues, Project project) {
        section(Section.RESULTS);
        outputStream.println(ReportFormat.SARIF.equals(reportFormat)
                ? convertIssuesToSarifString(issues, project) : convertIssuesToJsonString(issues, project, Map.of()));
        outputStream.flush();
    }

    private AnalyzedSources analyzedSources(Package analyzedPackage) {
        return packageSources.getOrDefault(packageKey(analyzedPackage.project()), AnalyzedSources.of(false));
    }

    private static Path packageKey(Project project) {
        return project.sourceRoot().toAbsolutePath().normalize();
    }

    /**
     * Fails the scan with the errors of every package that failed. Errors win over the gate, so this runs before the
     * gate is evaluated.
     */
    private static void failOnPackageFailures(WorkspaceProject workspaceProject,
                                              Map<BuildProject, ScanFailure> failures) {
        if (failures.isEmpty()) {
            return;
        }
        List<String> diagnostics = new ArrayList<>();
        ExitCode exitCode = ExitCode.RUNTIME_ERROR;
        for (Map.Entry<BuildProject, ScanFailure> entry : failures.entrySet()) {
            ScanFailure failure = entry.getValue();
            diagnostics.add(packageError(workspaceProject, entry.getKey(), failure.getMessage()));
            diagnostics.addAll(failure.details());
            if (failure.exitCode() == ExitCode.INVALID_TARGET) {
                exitCode = ExitCode.INVALID_TARGET;
            }
        }
        throw ScanFailure.of(exitCode, DiagnosticLog.error(DiagnosticCode.PACKAGES_FAILED, failures.size()),
                diagnostics);
    }

    private static String packageError(WorkspaceProject workspaceProject, Project packageProject, String message) {
        return packageLabel(workspaceProject, packageProject) + ": error: " + message;
    }

    private static String packageLabel(WorkspaceProject workspaceProject, Project packageProject) {
        return ScanUtils.displayPath(workspaceProject.sourceRoot(), packageProject.sourceRoot());
    }

    /**
     * Writes the issues of every package of a workspace to one file of each selected results format, and returns their
     * paths.
     */
    private List<Path> accumulateWorkspaceReports(WorkspaceProject workspaceProject) {
        List<Path> resultsPaths = new ArrayList<>();
        for (Report report : reports) {
            if (report == Report.HTML) {
                continue;
            }
            boolean sarif = report == Report.SARIF;
            String reportFileName = sarif ? Constants.RESULTS_SARIF_FILE : Constants.RESULTS_JSON_FILE;
            try {
                Path reportPath = ScanUtils.getTargetPath(workspaceProject, targetDir).getReportPath()
                        .resolve(reportFileName);
                Files.writeString(reportPath, sarif
                        ? convertIssuesToSarifString(allIssues, workspaceProject, allSuppressions)
                        : convertIssuesToJsonString(allIssues, workspaceProject, allSuppressions));
                resultsPaths.add(reportPath);
            } catch (IOException e) {
                throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.FAILED_TO_WRITE_REPORT, reportFileName,
                        e.getMessage()));
            }
        }
        return resultsPaths;
    }

    /**
     * Scans a package or a single file, and fails the scan on an error or a tripped gate.
     *
     * @param project the package or single file project
     */
    public void executeProject(Project project) {
        PackageScan packageScan = preparePackage(project);
        PackageRules rules = loadRules(packageScan);
        failOnUnknownRuleOptions(false);
        failOnUnknownTomlRules(packageScan, rules);
        if (listRules) {
            section(Section.RULES);
            ScanUtils.printRulesToConsole(allRules, outputStream);
            return;
        }

        printRunningScans(project);
        PackageResult result = scanPackage(packageScan, rules);
        // Nothing is reported until the package meets the suppression requirements
        if (result.suppressionFailure() != null) {
            throw result.suppressionFailure();
        }
        Optional<List<Path>> resultsPaths = report(result);
        printSummary(result.activeIssues().size(), result.suppressions().size());
        resultsPaths.ifPresent(this::printResultsLocation);
        if (resultsPaths.isPresent() && reports.contains(Report.HTML)) {
            printScanReportLocation(ScanUtils.generateScanReport(result.issues(), project, packageTargetDir(project),
                    result.suppressions(), this::analyzedSources));
        }
        // The results are saved before the platforms run, and a failed platform wins over the gate
        reportToPlatforms(result.platforms(), new CompletedScanImpl(result.activeIssues(),
                project.sourceRoot().toAbsolutePath().normalize(), savedReports(resultsPaths.orElse(List.of()))));
        result.gate().evaluate(result.activeIssues()).ifPresent(message -> {
            throw ScanFailure.runtime(message);
        });
    }

    /**
     * Prepares a package for scanning: resolves its configuration and selects its platforms. Its analyzers are loaded
     * separately, by {@link #loadRules}, so that a workspace holds the analyzers of one package at a time.
     *
     * @param project the package or single file project
     * @return the prepared package
     */
    private PackageScan preparePackage(Project project) {
        section(Section.LOADING);
        ScanTomlFile scanTomlFile = chooseScanToml(project);
        // A package's own file is checked in full once its analyzers are loaded, still before it is analyzed
        if (!listRules && !usesWorkspaceFile(scanTomlFile) && !isOwnScanToml(project, scanTomlFile)) {
            failOnUnknownCoreRules(scanTomlFile, displayRoot(project));
        }
        PackageConfig config = resolveConfig(project, scanTomlFile);
        packageSources.put(packageKey(project), config.analyzedSources());

        if (project.kind() == ProjectKind.SINGLE_FILE_PROJECT && !listRules) {
            printUnsupportedSingleFileFlagWarnings();
        }
        List<SelectedPlatform> selectedPlatforms = List.of();
        if (scanningWorkspace && !listRules) {
            warnIgnoredPackagePlatforms(project, scanTomlFile);
        } else if (!listRules && isEnclosingWorkspaceFile(project, scanTomlFile)) {
            rejectWorkspacePlatforms(project, scanTomlFile);
        } else if (!listRules) {
            selectedPlatforms = selectPlatforms(scanTomlFile, project.sourceRoot(), project.targetDir());
        }
        return new PackageScan(project, scanTomlFile, config, selectedPlatforms);
    }

    private static boolean isEnclosingWorkspaceFile(Project project, ScanTomlFile scanTomlFile) {
        return project.kind() == ProjectKind.BUILD_PROJECT
                && ScanUtils.isEnclosingWorkspaceScanToml(project.sourceRoot(), scanTomlFile);
    }

    /**
     * Keeps a package scanned on its own from reporting to the platforms of the workspace Scan.toml it uses, as those
     * hold the whole workspace: a named platform fails the scan, and a platform-triggered scan warns that the
     * declared platforms are not reported to.
     */
    private void rejectWorkspacePlatforms(Project project, ScanTomlFile scanTomlFile) {
        String file = scanTomlFile.isRemote() ? scanTomlFile.getDisplayPath(project.sourceRoot()).orElseThrow()
                : scanTomlFile.getPath().map(path -> path.toAbsolutePath().normalize().toString())
                .orElse(Constants.SCAN_FILE);
        failOnNamedPlatforms(DiagnosticCode.WORKSPACE_PLATFORMS_IN_PACKAGE_SCAN, file);
        if (platformTriggered && (!scanTomlFile.getPlatforms().isEmpty()
                || !scanTomlFile.getPlatformsWithoutPath().isEmpty())) {
            warn(DiagnosticLog.warning(DiagnosticCode.WORKSPACE_PLATFORMS_NOT_REPORTED, file));
        }
    }

    // Fails the scan with every platform named in --platforms, as none of them can be reported to
    private void failOnNamedPlatforms(DiagnosticCode code, Object... arguments) {
        List<String> named = quoted(platforms.stream().distinct().toList());
        if (named.isEmpty()) {
            return;
        }
        List<Object> messageArguments = new ArrayList<>(List.of(named.size(), joinWith(named, "and")));
        messageArguments.addAll(List.of(arguments));
        throw ScanFailure.runtime(DiagnosticLog.error(code, messageArguments.toArray()));
    }

    /**
     * Loads the analyzers of a package and adds their rules, with the core rules, to the rules of the scan.
     *
     * @param packageScan the prepared package
     * @return the analyzer and rules of the package
     */
    private PackageRules loadRules(PackageScan packageScan) {
        Project project = packageScan.project();
        ScanTomlFile scanTomlFile = packageScan.scanTomlFile();
        if (listRules && project.kind() == ProjectKind.BUILD_PROJECT && !scanningWorkspace) {
            section(Section.RESOLVING);
            errorStream.println(RESOLVING_PACKAGE_SCAN_RULES_LOG);
        }

        ProjectAnalyzer projectAnalyzer = getProjectAnalyzer(project, scanTomlFile,
                packageScan.config().analyzedSources());
        List<Rule> coreRules = CoreRule.rules();
        Map<String, List<Rule>> externalAnalyzers = projectAnalyzer.getExternalAnalyzers();
        failOnUnresolvedAnalyzers(project, scanTomlFile, projectAnalyzer.getUnresolvedAnalyzers(),
                usesWorkspaceFile(scanTomlFile));
        addRules(coreRules);
        externalAnalyzers.values().forEach(this::addRules);
        if (!listRules && usesWorkspaceFile(scanTomlFile)) {
            workspaceFileUsers.put(project, ProjectAnalyzer.rules(coreRules, externalAnalyzers));
        }
        return new PackageRules(projectAnalyzer, coreRules, externalAnalyzers);
    }

    // A package of a workspace scan that reads the workspace Scan.toml, also through a configPath to it
    private boolean usesWorkspaceFile(ScanTomlFile scanTomlFile) {
        return scanningWorkspace && workspaceDefaults != null && scanTomlFile.getPath().isPresent()
                && scanTomlFile.getPath().equals(workspaceDefaults.getPath());
    }

    /**
     * Checks the rule IDs of the [rule] table of the Scan.toml file a package uses against the rules of the package.
     * Its own Scan.toml must name only rules it has. A file shared with other packages, such as a remote one or a
     * configPath outside the package, may name an analyzer that only some of them use, so a rule the package lacks is
     * a warning. The workspace file of a workspace scan is checked once all the packages are loaded, by
     * {@link #failOnUnknownWorkspaceRules}.
     */
    private void failOnUnknownTomlRules(PackageScan packageScan, PackageRules rules) {
        ScanTomlFile scanTomlFile = packageScan.scanTomlFile();
        if (listRules || usesWorkspaceFile(scanTomlFile)) {
            return;
        }
        Project project = packageScan.project();
        Set<String> packageRuleIds = ruleIds(ProjectAnalyzer.rules(rules.coreRules(), rules.externalAnalyzers()));
        if (isOwnScanToml(project, scanTomlFile)) {
            failOnUnknownTomlRules(scanTomlFile, displayRoot(project),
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

    private Path displayRoot(Project project) {
        return scanningWorkspace ? project.workspaceProject().orElseThrow().sourceRoot() : project.sourceRoot();
    }

    /**
     * Fails on a rule ID of the [rule] table of a shared Scan.toml file that is not a core rule, as every package has
     * the same core rules. Done before any package is compiled, so that a typo does not wait for the scan.
     */
    private static void failOnUnknownCoreRules(ScanTomlFile scanTomlFile, Path root) {
        Set<String> coreRuleIds = ruleIds(CoreRule.rules());
        failOnUnknownTomlRules(scanTomlFile, root,
                ruleId -> ruleId.startsWith(BALLERINA_RULE_PREFIX)
                        && !RuleSelection.matchesAnyRule(ruleId, coreRuleIds), 2);
    }

    /**
     * Fails with each [[analyzer]] of the Scan.toml file that could not be resolved, as a Scan.toml error at its
     * position, since leaving it out would give a clean-looking scan without its rules. An analyzer of the workspace
     * Scan.toml stops the run at the package it failed for, so that it is reported once instead of for every package.
     */
    private void failOnUnresolvedAnalyzers(Project project, ScanTomlFile scanTomlFile,
                                           Map<ScanTomlFile.Analyzer, String> unresolvedAnalyzers,
                                           boolean usesWorkspaceFile) {
        if (unresolvedAnalyzers.isEmpty()) {
            return;
        }
        Path root = scanningWorkspace ? project.workspaceProject().orElseThrow().sourceRoot() : project.sourceRoot();
        String displayPath = scanTomlFile.getDisplayPath(root).orElse(Constants.SCAN_FILE);
        List<String> errors = new ArrayList<>();
        unresolvedAnalyzers.forEach((analyzer, reason) -> {
            String id = analyzer.org() + "/" + analyzer.name()
                    + (analyzer.version() == null ? "" : ":" + analyzer.version())
                    + (analyzer.repository() == null ? "" : " from the " + analyzer.repository() + " repository");
            errors.add(DiagnosticLog.fileError(displayPath, scanTomlFile.getAnalyzerLocation(analyzer).orElseThrow(),
                    DiagnosticLog.error(DiagnosticCode.ANALYZER_NOT_RESOLVED, id, reason.isEmpty() ? "" : ": "
                            + reason)));
        });
        workspaceFileFailed = usesWorkspaceFile;
        throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.CONFIG_FILE_HAS_ERRORS, displayPath,
                errors.size()), errors);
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
        Path root = scanningWorkspace ? project.workspaceProject().orElseThrow().sourceRoot() : project.sourceRoot();
        String scanTomlLabel = scanTomlFile.getDisplayPath(root).orElse(Constants.SCAN_FILE);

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

    /**
     * Returns the Scan.toml file a package uses: its own file as a whole, or the workspace one when it has none. The
     * two are never merged.
     */
    private ScanTomlFile chooseScanToml(Project project) {
        if (!scanningWorkspace) {
            ScanTomlFile packageFile = ScanUtils.readScanTomlConfigurations(project, errorStream, listRules);
            // A workspace package scanned on its own uses the workspace file too, as it does in the editor
            if (packageFile.getPath().isEmpty()) {
                return ScanUtils.readEnclosingWorkspaceScanToml(project, errorStream, listRules).orElse(packageFile);
            }
            return packageFile;
        }
        WorkspaceProject workspace = project.workspaceProject().orElseThrow();
        String label = packageLabel(workspace, project);
        ScanTomlFile packageFile = ScanUtils.readScanTomlConfigurations(project, quietStream, listRules);
        ScanTomlFile workspaceFile = workspaceDefaults(workspace);
        if (packageFile.getPath().isPresent()) {
            errorStream.println(LOADING_CONFIGURATIONS_LOG + label + " from "
                    + packageFile.getDisplayPath(workspace.sourceRoot()).orElse(Constants.SCAN_FILE));
        } else if (workspaceFile != null) {
            errorStream.println(WORKSPACE_CONFIGURATIONS_LOG + label);
        }
        if (workspaceFile == null) {
            return packageFile;
        }
        if (packageFile.getPath().isEmpty()) {
            return workspaceFile;
        }
        if (!listRules && !packageFile.getPath().equals(workspaceFile.getPath())) {
            warnWorkspaceFileOverridden(workspace, project, packageFile, workspaceFile);
        }
        return packageFile;
    }

    /**
     * Warns about each workspace setting that a package's own Scan.toml leaves out, since the package file replaces the
     * workspace one as a whole.
     */
    private void warnWorkspaceFileOverridden(WorkspaceProject workspaceProject, Project project,
                                             ScanTomlFile packageFile, ScanTomlFile workspaceFile) {
        // A setting the package writes itself is overridden on purpose, so only the ones it leaves out are listed
        Map<String, String> packageSettings = packageFile.getWrittenSettings();
        List<String> notApplied = workspaceFile.getWrittenSettings().entrySet().stream()
                .filter(setting -> !packageSettings.containsKey(setting.getKey()))
                .map(setting -> setting.getValue().isEmpty() ? setting.getKey()
                        : setting.getKey() + " = " + setting.getValue())
                .toList();
        if (notApplied.isEmpty()) {
            return;
        }
        Path root = workspaceProject.sourceRoot();
        warn(DiagnosticLog.warning(DiagnosticCode.SCAN_FILE_OVERRIDDEN,
                packageFile.getDisplayPath(root).orElse(Constants.SCAN_FILE),
                workspaceFile.getDisplayPath(root).orElse(Constants.SCAN_FILE),
                packageLabel(workspaceProject, project), String.join(", ", notApplied)));
    }

    // Stage 2: an option replaces one field, and warns only when the chosen file writes that field differently
    private void warnOverride(ScanTomlFile scanTomlFile, String setting, String option, String value,
                              String scanTomlLabel) {
        scanTomlFile.getWrittenValue(setting)
                .filter(writtenValue -> !writtenValue.equals(value))
                .ifPresent(writtenValue -> warnOnce(DiagnosticLog.warning(DiagnosticCode.SETTING_OVERRIDDEN, option,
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
     * Fails the scan when a rule ID of the workspace [rule] table is not a rule of any package that reads the file. One
     * that only some of them provide is valid, and each package that lacks it is warned about instead.
     */
    private void failOnUnknownWorkspaceRules(WorkspaceProject workspaceProject) {
        if (workspaceFileUsers.isEmpty()) {
            return;
        }
        Set<String> userRuleIds = new HashSet<>();
        workspaceFileUsers.values().forEach(rules -> userRuleIds.addAll(ruleIds(rules)));
        failOnUnknownTomlRules(workspaceDefaults, workspaceProject.sourceRoot(),
                ruleId -> !RuleSelection.matchesAnyRule(ruleId, userRuleIds), 1);
        workspaceFileUsers.forEach((project, rules) -> warnUnavailableRules(project, workspaceDefaults,
                ruleIds(rules)));
    }

    /**
     * Fails the scan with an error at each rule ID of the [rule] table of a Scan.toml file that is unknown, as an
     * unknown rule on the command line is. The scope says what does not provide it: 0 the package, 1 the packages of
     * the workspace, 2 the scan tool.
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

    private static Set<String> ruleIds(List<Rule> rules) {
        Set<String> ruleIds = new HashSet<>();
        rules.forEach(rule -> ruleIds.add(rule.id()));
        return ruleIds;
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
        String packageName = scanningWorkspace ? packageLabel(project.workspaceProject().orElseThrow(), project)
                : project.currentPackage().packageOrg().value() + "/" + project.currentPackage().packageName().value();
        warn(DiagnosticLog.warning(DiagnosticCode.WORKSPACE_RULE_NOT_AVAILABLE, joinWith(unavailableRules, "and"),
                scanTomlFile.getDisplayPath(displayRoot(project)).orElse(Constants.SCAN_FILE),
                unavailableRules.size(), packageName));
    }

    /**
     * Finds the plugins of the platforms named in {@code --platforms} that a Scan.toml file declares, failing the scan
     * when one is not declared or has no path. A platform is never reported to unless it is named on the command
     * line, or the scan is triggered by a platform.
     *
     * @param scanTomlFile the file that declares the platforms
     * @param root         the root of the package or workspace scanned
     * @param targetDir    the target directory a remote plugin JAR is downloaded to
     */
    private List<SelectedPlatform> selectPlatforms(ScanTomlFile scanTomlFile, Path root, Path targetDir) {
        Map<String, ScanTomlFile.Platform> declared = new LinkedHashMap<>();
        Set<String> withoutPath = scanTomlFile.getPlatformsWithoutPath();
        scanTomlFile.getPlatforms().forEach(platform -> declared.putIfAbsent(platform.name(), platform));
        Set<String> declaredNames = new LinkedHashSet<>(declared.keySet());
        declaredNames.addAll(withoutPath);
        List<String> requested = requestedPlatforms(declaredNames);
        if (requested.isEmpty()) {
            return List.of();
        }
        Map<Boolean, List<String>> missing = requested.stream().filter(name -> !declared.containsKey(name))
                .collect(Collectors.partitioningBy(withoutPath::contains));
        failOnMissingPlatforms(quoted(missing.get(false)), quoted(missing.get(true)),
                scanTomlFile.getDisplayPath(root).orElse(Constants.SCAN_FILE));
        List<ScanTomlFile.Platform> selected = requested.stream().map(declared::get).toList();

        // Each JAR is loaded on its own, so that a broken one is blamed on the platform that names it
        Map<Path, Map<String, StaticCodeAnalysisPlatformPlugin>> pluginsByJar = new HashMap<>();
        List<SelectedPlatform> selectedPlatforms = new ArrayList<>();
        for (ScanTomlFile.Platform platform : selected) {
            Path jarPath = platformJars.get(platform.path());
            if (jarPath == null) {
                jarPath = ScanUtils.resolvePlatformJar(platform, targetDir, errorStream);
                platformJars.put(platform.path(), jarPath);
            }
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
     * Returns the platforms the scan reports to: those named in {@code --platforms}, or, when a platform triggers the
     * scan without naming any, every declared one.
     */
    private List<String> requestedPlatforms(Collection<String> declared) {
        return platforms.isEmpty() && platformTriggered ? List.copyOf(declared)
                : platforms.stream().distinct().toList();
    }

    /**
     * Warns that the platforms a workspace package declares in its own Scan.toml are not reported to, as a workspace
     * scan reports only to the platforms of the workspace Scan.toml.
     */
    private void warnIgnoredPackagePlatforms(Project project, ScanTomlFile scanTomlFile) {
        if (isEnclosingWorkspaceFile(project, scanTomlFile)) {
            return;
        }
        Set<String> declared = new LinkedHashSet<>();
        scanTomlFile.getPlatforms().forEach(platform -> declared.add(platform.name()));
        declared.addAll(scanTomlFile.getPlatformsWithoutPath());
        List<String> ignored = quoted(requestedPlatforms(declared).stream().filter(declared::contains).toList());
        if (!ignored.isEmpty()) {
            WorkspaceProject workspaceProject = project.workspaceProject().orElseThrow();
            warn(DiagnosticLog.warning(DiagnosticCode.PACKAGE_PLATFORMS_IGNORED,
                    packageLabel(workspaceProject, project), ignored.size(), joinWith(ignored, "and"),
                    scanTomlFile.getDisplayPath(workspaceProject.sourceRoot()).orElse(Constants.SCAN_FILE)));
        }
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
     * Reports the scan to every selected platform, one after another. Each failure is
     * collected, so that one failing platform does not hide another.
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
     * Fails the scan when a rule named on the command line is not a rule of any scanned package. With coreRulesOnly,
     * only the core rule IDs are checked, as the rules of a package that failed to prepare are not known.
     */
    private void failOnUnknownRuleOptions(boolean coreRulesOnly) {
        if (listRules) {
            return;
        }
        List<String> unknownRules = quoted(Stream.concat(includeRules.stream(), excludeRules.stream())
                .filter(ruleId -> !RuleSelection.matchesAnyRule(ruleId, allRuleIds))
                .filter(ruleId -> !coreRulesOnly || ruleId.startsWith(BALLERINA_RULE_PREFIX))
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
            warnOnce(DiagnosticLog.warning(DiagnosticCode.GATE_COUNT_IGNORED, FAIL_ON_COUNT_OPTION + "=" + gateCount,
                    turnedOffBy));
        }
        return QualityGate.of(severity, count);
    }

    private void printRunningScans(Project project) {
        section(Section.RUNNING);
        if (!packageScansStarted) {
            packageScansStarted = true;
            errorStream.println(RUNNING_SCANS_LOG);
        }
        if (scanningWorkspace) {
            errorStream.println(RUNNING_PACKAGE_SCANS_LOG
                    + packageLabel(project.workspaceProject().orElseThrow(), project));
        }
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
     * Prints the active issues of a package and saves its results, unless a platform triggered the scan. A workspace
     * prints the issues of all its packages together.
     *
     * @return the results files of a package or a single file, or empty when its results are not saved
     */
    private Optional<List<Path>> report(PackageResult result) {
        Project project = result.project();
        Map<Issue, SuppressedIssue> suppressions = result.suppressions();
        allIssues.addAll(result.issues());
        allSuppressions.putAll(suppressions);

        // A platform-triggered scan neither prints nor saves; otherwise the results are printed and saved even when
        // they are also sent to platforms
        if (platformTriggered) {
            return Optional.empty();
        }
        if (scanningWorkspace) {
            workspaceConsoleIssues.addAll(result.activeIssues());
            printWorkspaceIssues = true;
        } else {
            printIssues(result.activeIssues(), project);
        }
        if (project.kind() != ProjectKind.BUILD_PROJECT && project.kind() != ProjectKind.SINGLE_FILE_PROJECT) {
            return Optional.empty();
        }
        // Through the API, such as an analyzer's test runner, a single file is saved only to a given directory, so
        // that a test suite does not write report/ into its working directory
        if (project.kind() == ProjectKind.SINGLE_FILE_PROJECT && targetDir == null && !targetDirFromCommandLine) {
            return Optional.empty();
        }
        String reportDir = packageTargetDir(project);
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
    private String packageTargetDir(Project project) {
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
        if (targetDir == null || !scanningWorkspace) {
            return targetDir;
        }
        return packageReportDirs.get(packageKey(project)).toString();
    }

    /**
     * Chooses the directory of each workspace package's results under --target-dir, which names one directory for the
     * whole workspace, as it does for {@code bal build}. A package is saved under its path from the workspace root,
     * and a package outside the root under {@code _external/<org>/<name>}, as a ../ path would leave the directory.
     * Fails before any package is scanned when two packages would share a directory, so that neither is overwritten.
     */
    private void resolvePackageReportDirs(WorkspaceProject workspaceProject, Collection<PackageScan> packageScans) {
        if (targetDir == null || platformTriggered) {
            return;
        }
        Path workspaceRoot = workspaceProject.sourceRoot().toAbsolutePath().normalize();
        Path reportRoot = workspaceRoot.resolve(targetDir).normalize();
        // Keyed without case, as packages whose paths differ only in case share a folder on macOS and Windows
        Map<String, Project> owners = new HashMap<>();
        for (PackageScan packageScan : packageScans) {
            Project project = packageScan.project();
            Path packageRoot = project.sourceRoot().toAbsolutePath().normalize();
            Path reportDir = reportRoot.resolve(packageRoot.startsWith(workspaceRoot)
                    ? workspaceRoot.relativize(packageRoot)
                    : Path.of(EXTERNAL_PACKAGES_DIR, project.currentPackage().packageOrg().value(),
                    project.currentPackage().packageName().value())).normalize();
            Project owner = owners.putIfAbsent(reportDir.toString().toLowerCase(Locale.ROOT), project);
            if (owner != null) {
                throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.REPORT_DIR_CONFLICT,
                        packageLabel(workspaceProject, owner), packageLabel(workspaceProject, project), reportDir));
            }
            packageReportDirs.put(packageKey(project), reportDir);
        }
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
     * Loads the project to scan.
     *
     * @return the project
     * @throws RuntimeException if the path is not a valid Ballerina project, which exits as an invalid target, or
     *                          if the dependencies of a package are not locked
     */
    protected Project getProject() {
        Project project = loadProject();
        // Listing the rules does not need the generated modules, so it does not write them
        List<BuildProject> withTools = listRules ? List.of() : packagesWithBuildTools(project);
        if (withTools.isEmpty()) {
            requireLockedDependencies(project);
            return project;
        }
        // Generated code that an earlier build left can import dependencies the tools no longer do, so the lock file
        // is compared with the dependencies only after the tools ran; a missing one fails before they write anything
        packagesToBuild(project).forEach(ScanUtils::requireDependenciesToml);
        runBuildTools(withTools, project.kind() == ProjectKind.WORKSPACE_PROJECT
                || project.workspaceProject().isPresent());
        // Loaded again, so that the generated modules and the dependencies they import are read
        project = loadProject();
        // A package whose modules are all generated was empty before, so its lock file was not required
        requireLockedDependencies(project);
        return project;
    }

    // Every package is checked for a Dependencies.toml before any lock file is compared, as for a whole workspace
    private static void requireLockedDependencies(Project project) {
        List<BuildProject> packages = packagesToBuild(project);
        packages.forEach(ScanUtils::requireDependenciesToml);
        packages.forEach(ScanUtils::requireLockedDependencies);
    }

    private static List<BuildProject> packagesWithBuildTools(Project project) {
        return packagesToBuild(project).stream()
                .filter(buildProject -> !buildProject.currentPackage().manifest().tools().isEmpty())
                .toList();
    }

    /**
     * Returns the packages that compiling the project builds from source: every package of a workspace, or a package
     * and the packages of its workspace that it imports, dependencies first, as {@code bal build} builds them.
     */
    private static List<BuildProject> packagesToBuild(Project project) {
        return switch (project) {
            case WorkspaceProject workspaceProject -> List.copyOf(workspaceProject.projects());
            case BuildProject buildProject when buildProject.workspaceProject().isPresent() -> {
                DependencyGraph<BuildProject> graph = buildProject.workspaceProject().get().getResolution()
                        .dependencyGraph();
                Collection<BuildProject> dependencies = graph.getAllDependencies(buildProject);
                yield graph.toTopologicallySortedList().stream()
                        .filter(node -> node == buildProject || dependencies.contains(node))
                        .toList();
            }
            case BuildProject buildProject -> List.of(buildProject);
            default -> List.of();
        };
    }

    /**
     * Runs the build tools of each package, the {@code [[tool]]} entries of its Ballerina.toml, as {@code bal build}
     * does, so that the modules they generate exist on a clean checkout. Resolving the tools can look them up in
     * Ballerina Central and pull them, as {@code bal build} does.
     */
    private void runBuildTools(List<BuildProject> withTools, boolean workspace) {
        section(Section.BUILD_TOOLS);
        // The task starts with a blank line of its own, which the layout adds where needed
        PrintStream toolStream = new PrintStream(new LeadingLineFeedFilter(errorStream), true,
                errorStream.charset());
        if (workspace) {
            toolStream.println(EXECUTING_BUILD_TOOLS_LOG);
        }
        // The task sets the context class loader of the thread to the system class loader when it finishes
        ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();
        try {
            for (BuildProject buildProject : withTools) {
                try {
                    executeBuildTools(buildProject, toolStream, workspace);
                    failOnSkippedBuildTools(buildProject);
                } catch (RuntimeException | ServiceConfigurationError | LinkageError ex) {
                    // A tool jar built for another distribution fails to load with an error
                    Package currentPackage = buildProject.currentPackage();
                    throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.BUILD_TOOLS_FAILED,
                            currentPackage.packageOrg().value() + "/" + currentPackage.packageName().value(),
                            ScanFailure.describe(ex)));
                }
            }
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
    void executeBuildTools(BuildProject buildProject, PrintStream toolStream, boolean workspace) {
        new RunBuildToolsTask(toolStream, false, new ArrayList<>(), workspace).execute(buildProject);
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
     * Returns the build options the scan loads projects with. Tests add offline resolution, so that the build tools
     * are not looked up in Ballerina Central.
     */
    BuildOptions buildOptions() {
        // The scan never updates Dependencies.toml, so it uses the locked versions instead of looking for newer ones
        // in Central after every source change.
        return BuildOptions.builder().setLockingMode(PackageLockingMode.HARD).build();
    }

    /**
     * Loads the package, workspace or file to scan. The project loader decides what the target is; only a directory
     * with a Ballerina.toml or a source file is loaded, so that other paths are rejected without loading anything.
     */
    private Project loadProject() {
        Path target = realPath(projectPath);
        boolean sourceFile = Files.isRegularFile(projectPath)
                && projectPath.toString().endsWith(ProjectConstants.BLANG_SOURCE_EXT);
        if (sourceFile ? isInBala(target) : !Files.isRegularFile(target.resolve(ProjectConstants.BALLERINA_TOML))) {
            throw invalidTarget();
        }
        ProjectLoadResult loadResult;
        try {
            loadResult = ProjectLoader.load(projectPath, buildOptions());
        } catch (RuntimeException ex) {
            Optional<Path> packageRoot = sourceFile ? enclosingPackageRoot(target, List.of()) : Optional.empty();
            if (packageRoot.isPresent()) {
                throw fileInPackage(packageRoot.get());
            }
            throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.PROJECT_LOAD_FAILED, projectPath),
                    List.of("error: " + ScanFailure.describe(ex)));
        }
        Project project = loadResult.project();
        if (sourceFile && project.kind() != ProjectKind.SINGLE_FILE_PROJECT) {
            throw enclosingPackageRoot(target, packageRoots(project)).map(this::fileInPackage)
                    .orElseGet(this::invalidTarget);
        }
        if (!sourceFile && !target.equals(realPath(project.sourceRoot()))
                && packageRoots(project).stream().noneMatch(root -> target.equals(realPath(root)))) {
            throw invalidTarget();
        }
        if (loadResult.diagnostics().hasErrors()) {
            throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.PROJECT_LOAD_FAILED, projectPath),
                    loadResult.diagnostics().errors().stream().map(ScanCmd::formatDiagnostic).toList());
        }
        // The root of a workspace package is loaded as its workspace; like bal build, only that package is scanned,
        // with the workspace resolving its imports of the other packages
        if (project instanceof WorkspaceProject workspaceProject && !target.equals(realPath(project.sourceRoot()))) {
            return workspaceProject.projects().stream()
                    .filter(buildProject -> target.equals(realPath(buildProject.sourceRoot())))
                    .findFirst().orElseThrow(this::invalidTarget);
        }
        return project;
    }

    // The loader loads the root of a workspace package as its workspace; the manifest also lists packages that
    // failed to load
    private static List<Path> packageRoots(Project project) {
        return project instanceof WorkspaceProject workspaceProject
                ? workspaceProject.manifest().packages().stream().map(workspaceProject.sourceRoot()::resolve).toList()
                : List.of(project.sourceRoot());
    }

    // A file the loader cannot load has no loaded roots, so its package root is found from the path
    private Optional<Path> enclosingPackageRoot(Path file, List<Path> loadedRoots) {
        // Roots are matched and ranked by their real paths, but named as the loader gives them, like the target
        Optional<Path> loadedRoot = loadedRoots.stream()
                .filter(root -> file.startsWith(realPath(root)))
                .max(Comparator.comparingInt(root -> realPath(root).getNameCount()));
        if (loadedRoot.isPresent()) {
            return loadedRoot;
        }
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

    // The loader may report a root through a link, so paths are compared as real paths
    static Path realPath(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException ex) {
            return path.toAbsolutePath().normalize();
        }
    }

    /**
     * Creates the analyzer of a package.
     *
     * @param project         the package or single file project
     * @param scanTomlFile    the Scan.toml file the package uses
     * @param analyzedSources the sources to analyze, with the command-line options applied
     * @return the analyzer
     * @since 0.13.0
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
            // Each package gets its own plugin instances, so that a plugin can keep state for the package it reports
            ServiceLoader.load(StaticCodeAnalysisPlatformPlugin.class, classLoader)
                    .forEach(plugin -> plugins.putIfAbsent(plugin.platform(), plugin));
        } catch (MalformedURLException | ServiceConfigurationError | LinkageError | RuntimeException ex) {
            throw ScanFailure.runtime(DiagnosticLog.error(DiagnosticCode.PLATFORM_FAILED, platformName,
                    ScanFailure.describe(ex)));
        }
        return plugins;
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

    // Holds the project, not the PackageScan, so that the analyzer and rules can be released after the scan
    private record PackageResult(Project project, List<Issue> issues, List<Issue> activeIssues,
                                 Map<Issue, SuppressedIssue> suppressions, List<SelectedPlatform> platforms,
                                 QualityGate gate, ScanFailure suppressionFailure) {
    }

    private record SelectedPlatform(String name, StaticCodeAnalysisPlatformPlugin plugin,
                                    PlatformPluginContext context) {
    }

    /**
     * Returns whether {@code --exclude-tests} was written without an attached value, in which case picocli takes the
     * next argument as its value even when it is the target, so that {@code --exclude-tests main.bal} must still scan
     * {@code main.bal}.
     */
    private boolean isExcludeTestsWrittenAlone() {
        return originalArgs().contains(EXCLUDE_TESTS_OPTION);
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
            if (args.get(i).equals(targets.get(position))) {
                position++;
            }
        }
        return position;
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
