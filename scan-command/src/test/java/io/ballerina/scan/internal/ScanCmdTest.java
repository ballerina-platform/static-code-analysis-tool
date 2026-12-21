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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.ballerina.cli.launcher.BLauncherException;
import io.ballerina.cli.launcher.LauncherUtils;
import io.ballerina.projects.BuildOptions;
import io.ballerina.projects.DocumentConfig;
import io.ballerina.projects.DocumentId;
import io.ballerina.projects.Module;
import io.ballerina.projects.PackageManifest;
import io.ballerina.projects.Project;
import io.ballerina.projects.buildtools.ToolContext;
import io.ballerina.projects.directory.BuildProject;
import io.ballerina.projects.directory.ProjectLoader;
import io.ballerina.projects.environment.PackageLockingMode;
import io.ballerina.projects.util.ProjectUtils;
import io.ballerina.scan.BaseTest;
import io.ballerina.scan.Issue;
import io.ballerina.scan.LockedPackages;
import io.ballerina.scan.OwaspCoverage;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.Severity;
import io.ballerina.scan.Source;
import io.ballerina.scan.Standards;
import io.ballerina.scan.utils.ScanTomlFile;
import io.ballerina.scan.utils.ScanUtils;
import io.ballerina.tools.diagnostics.DiagnosticFactory;
import io.ballerina.tools.diagnostics.DiagnosticInfo;
import io.ballerina.tools.diagnostics.DiagnosticSeverity;
import io.ballerina.tools.text.TextDocuments;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.AfterTest;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.wso2.ballerinalang.compiler.diagnostic.BLangDiagnosticLocation;
import picocli.CommandLine;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import static io.ballerina.scan.ScanReportTestUtils.readScanReportData;
import static io.ballerina.scan.TestConstants.LINUX_LINE_SEPARATOR;
import static io.ballerina.scan.TestConstants.WINDOWS_LINE_SEPARATOR;
import static io.ballerina.scan.internal.ScanToolConstants.BALLERINAX_ORG;
import static io.ballerina.scan.internal.ScanToolConstants.BALLERINA_ORG;
import static io.ballerina.scan.utils.DiagnosticCode.BUILD_TOOLS_FAILED;
import static io.ballerina.scan.utils.DiagnosticCode.COMPILATION_CONTAINS_ERRORS;
import static io.ballerina.scan.utils.DiagnosticCode.EMPTY_PACKAGE;
import static io.ballerina.scan.utils.DiagnosticCode.MISSING_DEPENDENCIES_TOML;
import static io.ballerina.scan.utils.DiagnosticCode.OUTDATED_DEPENDENCIES_TOML;
import static io.ballerina.scan.utils.DiagnosticCode.UNRESOLVED_DEPENDENCIES;
import static io.ballerina.scan.utils.DiagnosticLog.error;

/**
 * Scan command tests.
 *
 * @since 0.1.0
 */
public class ScanCmdTest extends BaseTest {
    private final Path validBalProject = testResources.resolve("test-resources")
            .resolve("valid-bal-project");

    private static final String RESULTS_DIRECTORY = "results";
    // Serialized as startLine 16, startLineOffset 17, endLine 23, endLineOffset 1.
    private static final BLangDiagnosticLocation REPORT_ISSUE_LOCATION = new BLangDiagnosticLocation("main.bal",
            16, 23, 17, 1, 748, 4);

    @AfterTest
    void cleanup() {
        Path resultsDirectoryPath = validBalProject.resolve(RESULTS_DIRECTORY);
        removeFile(resultsDirectoryPath);
    }

    private void removeFile(Path filePath) {
        if (Files.exists(filePath)) {
            ProjectUtils.deleteDirectory(filePath);
        }
    }

    @Test(description = "test scan command override methods")
    void testScanCommandOverrideMethods() throws IOException {
        ScanCmd scanCmd = new ScanCmd();
        String expected = "scan";
        Assert.assertEquals(scanCmd.getName(), expected);

        StringBuilder usageResult = new StringBuilder();
        scanCmd.printUsage(usageResult);
        Assert.assertEquals(usageResult.toString(), ScanToolConstants.SCAN_DESCRIPTION);

        StringBuilder longDescription = new StringBuilder();
        scanCmd.printLongDesc(longDescription);
        expected = getExpectedOutput("tool-help.txt");
        Assert.assertEquals(longDescription.toString()
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR), expected);
    }

    @Test(description = "test scan command with help flag")
    void testScanCommandWithHelpFlag() throws IOException {
        ScanCmd scanCmd = new ScanCmd(printStream);
        String[] args = {"--help"};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        String expected = getExpectedOutput("tool-help.txt");
        Assert.assertEquals(readOutput(true).trim(), expected);
    }

    @Test(description = "test the help keeps the man-page sections, uses one description everywhere, lists every "
            + "visible option once in alphabetical order and fits in 80 columns")
    void testHelpLayout() {
        StringBuilder help = new StringBuilder();
        new ScanCmd(printStream).printLongDesc(help);
        List<String> lines = help.toString().lines().toList();
        Assert.assertEquals(lines.stream().filter(line -> !line.isEmpty() && !line.startsWith(" ")).toList(),
                List.of("NAME", "SYNOPSIS", "DESCRIPTION", "OPTIONS", "EXAMPLES"));
        lines.forEach(line -> Assert.assertTrue(line.length() <= 80, "Line longer than 80 columns: " + line));

        String description = ScanToolConstants.SCAN_DESCRIPTION;
        Assert.assertEquals(lines.get(lines.indexOf("NAME") + 1).trim(), "ballerina-scan - " + description);
        Assert.assertEquals(ScanCmd.class.getAnnotation(CommandLine.Command.class).description(),
                new String[]{description});

        List<String> optionLines = lines.subList(lines.indexOf("OPTIONS") + 1, lines.indexOf("EXAMPLES") - 1);
        List<String> longNames = new ArrayList<>();
        for (String line : optionLines) {
            String names = line.trim().split(" {2,}")[0];
            Assert.assertTrue(names.contains("--"), "Option line without a long option name: " + line);
            longNames.add(names.substring(names.lastIndexOf("--")).split("[=\\[]")[0]);
        }
        Assert.assertEquals(longNames, longNames.stream().sorted().toList());
        List<String> visibleOptions = new CommandLine(new ScanCmd(printStream)).getCommandSpec().options().stream()
                .filter(option -> !option.hidden())
                .map(CommandLine.Model.OptionSpec::longestName)
                .sorted()
                .toList();
        List<String> listed = longNames.stream().filter(name -> !name.equals("--help")).toList();
        Assert.assertEquals(listed, visibleOptions);
        Assert.assertTrue(optionLines.stream().anyMatch(line -> line.trim().startsWith("-h, --help ")),
                String.join("\n", optionLines));

        List<String> exampleLines = lines.subList(lines.indexOf("EXAMPLES") + 1, lines.size()).stream()
                .filter(line -> !line.isEmpty())
                .toList();
        for (int i = 0; i < exampleLines.size(); i += 2) {
            Assert.assertTrue(exampleLines.get(i).trim().startsWith("# "), "Example without a comment: "
                    + exampleLines.get(i));
            Assert.assertTrue(i + 1 < exampleLines.size(), "Example comment without a command: "
                    + exampleLines.get(i));
            Assert.assertTrue(exampleLines.get(i + 1).trim().startsWith("$ bal scan"), "Example without a command: "
                    + exampleLines.get(i + 1));
        }
    }

    @Test(description = "test '?' is no longer an alias of --help but a path, as it does not start with a dash")
    void testQuestionMarkIsNotHelp() throws IOException {
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        new CommandLine(scanCmd).parseArgs("?");
        scanCmd.execute();
        Assert.assertEquals(readOutput(true).trim(),
                "bal scan: error: not a Ballerina package, workspace or source file: ?");
        Assert.assertEquals(scanCmd.exitCode(), 3);
    }

    @Test(description = "test the usage line printed after a usage error matches the SYNOPSIS of the help")
    void testUsageHintMatchesHelpSynopsis() {
        StringBuilder help = new StringBuilder();
        new ScanCmd(printStream).printLongDesc(help);
        List<String> lines = help.toString().lines().toList();
        int synopsisIndex = lines.indexOf("SYNOPSIS");
        Assert.assertTrue(synopsisIndex >= 0, "SYNOPSIS heading not found in the help");
        String synopsis = lines.get(synopsisIndex + 1).trim();
        Assert.assertEquals("Usage: " + synopsis, ScanFailure.USAGE_HINT.get(0));
    }

    @Test(description = "test scan command with Ballerina project")
    void testScanCommandProject() throws IOException {
        System.setProperty("user.dir", validBalProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String expected = "Running Scans";
        Assert.assertEquals(readOutput(true).trim().split("\n")[0], expected);
    }

    @Test(description = "test scan command with an empty Ballerina project")
    void testScanCommandEmptyProject() throws IOException {
        Path emptyBalProject = testResources.resolve("test-resources").resolve("empty-bal-project");
        // An empty package has no dependencies to lock, so it is reported as empty even without Dependencies.toml
        Files.deleteIfExists(emptyBalProject.resolve("Dependencies.toml"));
        System.setProperty("user.dir", emptyBalProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String expected = "bal scan: error: " + error(EMPTY_PACKAGE);
        String actual = readOutput(true).trim().split("\n")[0];
        Assert.assertEquals(actual, expected);
        Assert.assertEquals(scanCmd.exitCode(), 1);
    }

    @Test(description = "test scan command with Ballerina project with single file as argument")
    void testScanCommandProjectWithArgument() throws IOException {
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        String inputPath = validBalProject.resolve("main.bal").toString();
        String[] args = {inputPath};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        String expected = "bal scan: error: cannot scan a file inside a package: " + inputPath + "; scan the "
                + "package at " + validBalProject.toAbsolutePath().normalize();
        Assert.assertEquals(readOutput(true).trim(), expected);
        Assert.assertEquals(scanCmd.exitCode(), 3);
    }

    @Test(description = "test scan command with a file of a workspace package as argument")
    void testScanCommandWorkspacePackageFileArgument() throws IOException {
        Path projectRoot = testResources.resolve("test-resources").resolve("workspace-project")
                .resolve("bal-project-with-analyzer-configurations");
        String inputPath = projectRoot.resolve("main.bal").toString();
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        String[] args = {inputPath};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        String expected = "bal scan: error: cannot scan a file inside a package: " + inputPath + "; scan the "
                + "package at " + projectRoot.toAbsolutePath().normalize();
        Assert.assertEquals(readOutput(true).trim(), expected);
        Assert.assertEquals(scanCmd.exitCode(), 3);
    }

    @Test(description = "test a module of a package and a file in it are rejected, naming the package for the file")
    void testScanCommandModuleArguments() throws IOException {
        Path packageRoot = Files.createTempDirectory("scan-target");
        Path module = packageRoot.resolve("modules").resolve("util");
        Files.createDirectories(module);
        Files.writeString(packageRoot.resolve("Ballerina.toml"),
                "[package]\norg = \"scan\"\nname = \"target\"\nversion = \"0.1.0\"\n");
        Files.writeString(packageRoot.resolve("main.bal"), "public function main() {}\n");
        Files.writeString(module.resolve("util.bal"), "public function f() {}\n");
        try {
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(module.toString());
            scanCmd.execute();
            Assert.assertEquals(readOutput(true).trim(),
                    "bal scan: error: not a Ballerina package, workspace or source file: " + module);
            Assert.assertEquals(scanCmd.exitCode(), 3);

            String file = module.resolve("util.bal").toString();
            scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(file);
            scanCmd.execute();
            Assert.assertEquals(readOutput(true).trim(), "bal scan: error: cannot scan a file inside a package: "
                    + file + "; scan the package at " + packageRoot.toAbsolutePath().normalize());
            Assert.assertEquals(scanCmd.exitCode(), 3);

            String manifest = packageRoot.resolve("Ballerina.toml").toString();
            scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(manifest);
            scanCmd.execute();
            Assert.assertEquals(readOutput(true).trim(),
                    "bal scan: error: not a Ballerina package, workspace or source file: " + manifest);
            Assert.assertEquals(scanCmd.exitCode(), 3);
        } finally {
            ProjectUtils.deleteDirectory(packageRoot);
        }
    }

    @Test(description = "test a path that cannot be resolved to a real path is compared in its normalized form")
    void testRealPathOfMissingPath() {
        Path missing = Path.of("missing-dir", "..", "missing.bal");
        Assert.assertEquals(ScanCmd.realPath(missing), missing.toAbsolutePath().normalize());
    }

    @Test(description = "test a package with a source file that cannot be read fails to load, and a file in it is "
            + "still a file inside the package")
    void testScanCommandUnreadablePackageSource() throws IOException {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            throw new SkipException("File permissions are POSIX only");
        }
        Path packageRoot = Files.createTempDirectory("scan-target-unreadable");
        Path unreadable = packageRoot.resolve("hidden.bal");
        Files.writeString(packageRoot.resolve("Ballerina.toml"),
                "[package]\norg = \"scan\"\nname = \"unreadable\"\nversion = \"0.1.0\"\n");
        Files.writeString(packageRoot.resolve("main.bal"), "public function main() {}\n");
        Files.writeString(unreadable, "function hidden() {}\n");
        try {
            Files.setPosixFilePermissions(unreadable, Set.of());
            if (Files.isReadable(unreadable)) {
                throw new SkipException("The user can read any file");
            }
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(packageRoot.toString());
            scanCmd.execute();
            String output = readOutput(true).trim();
            Assert.assertTrue(output.startsWith("bal scan: error: failed to load the project at " + packageRoot),
                    output);
            Assert.assertEquals(scanCmd.exitCode(), 1);

            String file = packageRoot.resolve("main.bal").toString();
            scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(file);
            scanCmd.execute();
            Assert.assertEquals(readOutput(true).trim(), "bal scan: error: cannot scan a file inside a package: "
                    + file + "; scan the package at " + packageRoot.toAbsolutePath().normalize());
            Assert.assertEquals(scanCmd.exitCode(), 3);
        } finally {
            Files.setPosixFilePermissions(unreadable, Set.of(PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE));
            ProjectUtils.deleteDirectory(packageRoot);
        }
    }

    @Test(description = "test a bala and a source file in it are not scan targets")
    void testScanCommandBalaArguments() throws IOException {
        Path balaRepository = Path.of(Objects.requireNonNull(System.getProperty("ballerina.home"),
                "the ballerina.home system property must point to the Ballerina distribution"), "repo", "bala");
        Path bala;
        try (Stream<Path> paths = Files.walk(balaRepository, 4)) {
            bala = paths.filter(path -> Files.isRegularFile(path.resolve("bala.json"))).findFirst()
                    .orElseThrow(() -> new IllegalStateException("no bala in " + balaRepository));
        }
        Path source;
        try (Stream<Path> paths = Files.walk(bala.resolve("modules"))) {
            source = paths.filter(path -> path.toString().endsWith(".bal")).findFirst()
                    .orElseThrow(() -> new IllegalStateException("no source file in " + bala));
        }
        for (Path target : List.of(bala, source)) {
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(target.toString());
            scanCmd.execute();
            Assert.assertEquals(readOutput(true).trim(),
                    "bal scan: error: not a Ballerina package, workspace or source file: " + target);
            Assert.assertEquals(scanCmd.exitCode(), 3);
        }
    }

    @Test(description = "test a source file of a bala that cannot be loaded is still not a scan target")
    void testScanCommandBrokenBalaSourceArgument() throws IOException {
        Path balaRepository = Path.of(Objects.requireNonNull(System.getProperty("ballerina.home"),
                "the ballerina.home system property must point to the Ballerina distribution"), "repo", "bala");
        Path bala;
        try (Stream<Path> paths = Files.walk(balaRepository, 4)) {
            bala = paths.filter(path -> Files.isRegularFile(path.resolve("bala.json"))).findFirst()
                    .orElseThrow(() -> new IllegalStateException("no bala in " + balaRepository));
        }
        Path copy = Files.createTempDirectory("scan-target-bala").resolve("bala");
        try {
            try (Stream<Path> paths = Files.walk(bala)) {
                for (Path path : paths.toList()) {
                    Path destination = copy.resolve(bala.relativize(path).toString());
                    if (Files.isDirectory(path)) {
                        Files.createDirectories(destination);
                    } else {
                        Files.copy(path, destination);
                    }
                }
            }
            Files.writeString(copy.resolve("package.json"), "{");
            Path source;
            try (Stream<Path> paths = Files.walk(copy.resolve("modules"))) {
                source = paths.filter(path -> path.toString().endsWith(".bal")).findFirst()
                        .orElseThrow(() -> new IllegalStateException("no source file in " + copy));
            }
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(source.toString());
            scanCmd.execute();
            Assert.assertEquals(readOutput(true).trim(),
                    "bal scan: error: not a Ballerina package, workspace or source file: " + source);
            Assert.assertEquals(scanCmd.exitCode(), 3);
        } finally {
            ProjectUtils.deleteDirectory(copy.getParent());
        }
    }

    @Test(description = "test the root of a workspace package scans only that package, although the loader loads the "
            + "workspace")
    void testScanCommandWorkspacePackageArgument() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-project");
        Path report = workspacePath.resolve("target").resolve("report");
        List<Path> packageReports = List.of(
                workspacePath.resolve("bal-project-with-analyzer-configurations").resolve("target").resolve("report"),
                workspacePath.resolve("bal-project-with-include-rule-configurations").resolve("target")
                        .resolve("report"));
        ProjectUtils.deleteDirectory(report);
        packageReports.forEach(ProjectUtils::deleteDirectory);
        Path packageRoot = workspacePath.resolve("bal-project-with-analyzer-configurations");
        try {
            ScanCmd scanCmd = new ScanCmd(printStream);
            new CommandLine(scanCmd).parseArgs("--include-rules=ballerina:1", packageRoot.toString());
            scanCmd.execute();
            String output = readOutput(true);
            Assert.assertEquals(scanCmd.exitCode(), 0, output);
            Assert.assertTrue(Files.exists(packageReports.get(0).resolve("scan_results.json")), output);
            Assert.assertFalse(Files.exists(packageReports.get(1)), output);
            Assert.assertFalse(Files.exists(report), output);
        } finally {
            ProjectUtils.deleteDirectory(report);
            packageReports.forEach(ProjectUtils::deleteDirectory);
        }
    }

    @Test(description = "test a workspace package that does not load reports its errors, and a file in it is "
            + "still a file inside a package")
    void testScanCommandBrokenWorkspacePackageArguments() throws IOException {
        Path workspace = Files.createTempDirectory("scan-target-workspace");
        Path broken = workspace.resolve("broken");
        Files.createDirectories(broken);
        Files.writeString(workspace.resolve("Ballerina.toml"), "[workspace]\npackages = [\"broken\"]\n");
        Files.writeString(broken.resolve("Ballerina.toml"), "[package\norg = \"scan\"\n");
        Files.writeString(broken.resolve("main.bal"), "public function main() {}\n");
        try {
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(broken.toString());
            scanCmd.execute();
            String output = readOutput(true).trim();
            Assert.assertTrue(output.startsWith("bal scan: error: failed to load the project at " + broken), output);
            Assert.assertEquals(scanCmd.exitCode(), 1);

            String file = broken.resolve("main.bal").toString();
            scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(file);
            scanCmd.execute();
            Assert.assertEquals(readOutput(true).trim(), "bal scan: error: cannot scan a file inside a package: "
                    + file + "; scan the package at " + broken.toAbsolutePath().normalize());
            Assert.assertEquals(scanCmd.exitCode(), 3);
        } finally {
            ProjectUtils.deleteDirectory(workspace);
        }
    }

    @Test(description = "test a source file the loader cannot load outside any package fails to load")
    void testScanCommandUnloadableSourceFile() throws IOException {
        Path workspace = Files.createTempDirectory("scan-target-loose");
        Path member = workspace.resolve("member");
        Files.createDirectories(member);
        Files.writeString(workspace.resolve("Ballerina.toml"), "[workspace]\npackages = [\"member\"]\n");
        Files.writeString(member.resolve("Ballerina.toml"),
                "[package]\norg = \"scan\"\nname = \"member\"\nversion = \"0.1.0\"\n");
        Path file = workspace.resolve("loose.bal");
        Files.writeString(file, "public function main() {}\n");
        try {
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(file.toString());
            scanCmd.execute();
            String output = readOutput(true).trim();
            Assert.assertTrue(output.startsWith("bal scan: error: failed to load the project at " + file), output);
            Assert.assertEquals(scanCmd.exitCode(), 1);
        } finally {
            ProjectUtils.deleteDirectory(workspace);
        }
    }

    @Test(description = "test scan command with single file project with single file as argument")
    void testScanCommandSingleFileProject() throws IOException {
        Path validBalProject = testResources.resolve("test-resources").resolve("valid-single-file-project");
        // A single file is saved in the current directory, so the scan runs in a temporary one
        Path workDir = Files.createTempDirectory("single-file-scan");
        System.setProperty("user.dir", workDir.toString());
        try {
            ScanCmd scanCmd = new ScanCmd(printStream);
            String[] args = {validBalProject.resolve("main.bal").toString()};
            new CommandLine(scanCmd).parseArgs(args);
            scanCmd.execute();
            String expected = "Running Scans";
            Assert.assertEquals(readOutput(true).trim().split("\n")[0], expected);
        } finally {
            System.setProperty("user.dir", userDir);
            ProjectUtils.deleteDirectory(workDir);
        }
    }

    @Test(description = "test scan command with single file project with project directory as argument")
    void testScanCommandSingleFileProjectWithDirectoryAsArgument() throws IOException {
        Path parentDirectory = testResources.resolve("test-resources").toAbsolutePath();
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        String inputPath = parentDirectory.resolve("valid-single-file-project").toString();
        String[] args = {inputPath};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        String expected = "bal scan: error: not a Ballerina package, workspace or source file: " + inputPath;
        Assert.assertEquals(readOutput(true).trim(), expected);
        Assert.assertEquals(scanCmd.exitCode(), 3);
    }

    @Test(description = "test scan command with single file project without arguments")
    void testScanCommandSingleFileProjectWithoutArgument() throws IOException {
        Path validBalProject = testResources.resolve("test-resources").resolve("valid-single-file-project");
        System.setProperty("user.dir", validBalProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String expected = "bal scan: error: not a Ballerina package, workspace or source file: " + validBalProject;
        Assert.assertEquals(readOutput(true).trim(), expected);
        Assert.assertEquals(scanCmd.exitCode(), 3);
    }

    @Test(description = "test scan command with single file project with too many arguments")
    void testScanCommandSingleFileProjectWithTooManyArguments() throws IOException {
        Path validBalProject = testResources.resolve("test-resources").resolve("valid-single-file-project");
        System.setProperty("user.dir", validBalProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream);
        String[] args = {"main.bal", "argument2"};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String expected = String.join(LINUX_LINE_SEPARATOR,
                "bal scan: error: too many arguments: expected one workspace, package or source file, but received 2: "
                        + "main.bal argument2",
                UsageHintTestUtils.usageHint());
        Assert.assertEquals(readOutput(true).trim().replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR),
                expected);
        Assert.assertEquals(scanCmd.exitCode(), 2);
    }

    @Test(description = "test a target that starts with a dash is an unknown option unless it follows --")
    void testDashTargets() throws IOException {
        Path singleFileProject = testResources.resolve("test-resources").resolve("valid-single-file-project");
        System.setProperty("user.dir", singleFileProject.toString());
        try {
            ScanCmd scanCmd = new ScanCmd(printStream);
            new CommandLine(scanCmd).parseArgs("-x", "--", "-x");
            scanCmd.execute();
            Assert.assertEquals(scanCmd.exitCode(), 2);
            Assert.assertTrue(readOutput(true).startsWith("bal scan: error: unknown option '-x'\nUsage: "));

            scanCmd = new ScanCmd(printStream);
            new CommandLine(scanCmd).parseArgs("--", "-x");
            scanCmd.execute();
            Assert.assertEquals(scanCmd.exitCode(), 3);
            Assert.assertTrue(readOutput(true).contains("not a Ballerina package, workspace or source file: -x"));
        } finally {
            System.setProperty("user.dir", userDir);
        }
    }

    @Test(description = "test scan command with method for saving results to file when analysis issues are present")
    void testScanCommandSaveToDirectoryMethodWhenIssuePresent() throws IOException {
        Rule coreRule = RuleFactory.createRule(101, "rule 101", RuleKind.BUG);
        Rule externalRule = RuleFactory.createRule(101, "rule 101", RuleKind.BUG, "exampleOrg",
                "exampleName");
        BLangDiagnosticLocation location = new BLangDiagnosticLocation("main.bal", 16, 23,
                17, 1, 748, 4);
        List<Issue> issues = new ArrayList<>();
        issues.add(new IssueImpl(location, coreRule, Source.BUILT_IN, "main.bal",
                validBalProject.resolve("main.bal").toString()));
        issues.add(new IssueImpl(location, externalRule, Source.EXTERNAL, "main.bal",
                validBalProject.resolve("main.bal").toString()));
        Project project = ProjectLoader.load(validBalProject).project();
        Path resultsFile = ScanUtils.saveToDirectory(issues, project, null);
        String result = Files.readString(resultsFile, StandardCharsets.UTF_8)
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        String expected = getExpectedOutput("issues-report.txt");
        Assert.assertEquals(result, expected);
    }

    @Test(description = "test html analysis report carries every rule metadata field the report UI renders")
    void testScanReportWithFullRuleMetadata() throws IOException {
        Rule coreRule = RuleFactory.createCoreRule(RuleImpl.builder()
                .numericId(101)
                .name("Avoid SQL injection")
                .description("User input reaches a SQL query")
                .details("Untrusted input is concatenated into a SQL query.\nUse parameterized queries instead.")
                .helpUri("https://ballerina.io/learn/scan-rules/#sql-injection")
                .ruleKind(RuleKind.VULNERABILITY)
                .severity(Severity.BLOCKER)
                .tags(List.of("security", "sql"))
                .standards(new Standards(List.of(89, 20), List.of(
                        new OwaspCoverage(2025, List.of(5)),
                        new OwaspCoverage(2021, List.of(3, 4))))));
        Rule externalRule = RuleFactory.createRule(RuleImpl.builder()
                .numericId(7)
                .name("Unused variable")
                .description("Variable is never read")
                .details("Remove the variable or use it.")
                .helpUri("https://example.org/rules/7")
                .ruleKind(RuleKind.CODE_SMELL)
                .severity(Severity.LOW)
                .tags(List.of("maintainability"))
                .standards(new Standards(List.of(563), List.of())), "exampleOrg", "exampleName");

        JsonArray reportIssues = generateSingleFileReportIssues(List.of(
                new IssueImpl(REPORT_ISSUE_LOCATION, coreRule, Source.BUILT_IN, "main.bal", mainBalPath()),
                new IssueImpl(REPORT_ISSUE_LOCATION, externalRule, Source.EXTERNAL, "main.bal", mainBalPath())));
        Assert.assertEquals(reportIssues.size(), 2);

        JsonObject coreIssue = reportIssues.get(0).getAsJsonObject();
        Assert.assertEquals(coreIssue.keySet(), Set.of("ruleID", "name", "ruleKind", "severity", "issueType",
                "message", "details", "helpUri", "tags", "cwe", "owasp", "textRange"));
        Assert.assertEquals(coreIssue.get("ruleID").getAsString(), "ballerina:101");
        Assert.assertEquals(coreIssue.get("name").getAsString(), "Avoid SQL injection");
        Assert.assertEquals(coreIssue.get("ruleKind").getAsString(), "VULNERABILITY");
        Assert.assertEquals(coreIssue.get("severity").getAsString(), "BLOCKER");
        Assert.assertEquals(coreIssue.get("issueType").getAsString(), "BUILT_IN");
        Assert.assertEquals(coreIssue.get("message").getAsString(), "User input reaches a SQL query");
        Assert.assertEquals(coreIssue.get("details").getAsString(),
                "Untrusted input is concatenated into a SQL query.\nUse parameterized queries instead.");
        Assert.assertEquals(coreIssue.get("helpUri").getAsString(),
                "https://ballerina.io/learn/scan-rules/#sql-injection");
        Assert.assertEquals(toStrings(coreIssue.getAsJsonArray("tags")), List.of("security", "sql"));
        Assert.assertEquals(toInts(coreIssue.getAsJsonArray("cwe")), List.of(89, 20));
        JsonArray owasp = coreIssue.getAsJsonArray("owasp");
        Assert.assertEquals(owasp.size(), 2);
        assertOwaspCoverage(owasp.get(0).getAsJsonObject(), 2025, List.of(5));
        assertOwaspCoverage(owasp.get(1).getAsJsonObject(), 2021, List.of(3, 4));
        assertTextRange(coreIssue);

        JsonObject externalIssue = reportIssues.get(1).getAsJsonObject();
        Assert.assertEquals(externalIssue.get("ruleID").getAsString(), "exampleOrg/exampleName:7");
        Assert.assertEquals(externalIssue.get("name").getAsString(), "Unused variable");
        Assert.assertEquals(externalIssue.get("ruleKind").getAsString(), "CODE_SMELL");
        Assert.assertEquals(externalIssue.get("severity").getAsString(), "LOW");
        Assert.assertEquals(externalIssue.get("issueType").getAsString(), "EXTERNAL");
        Assert.assertEquals(externalIssue.get("message").getAsString(), "Variable is never read");
        Assert.assertEquals(externalIssue.get("details").getAsString(), "Remove the variable or use it.");
        Assert.assertEquals(externalIssue.get("helpUri").getAsString(), "https://example.org/rules/7");
        Assert.assertEquals(toStrings(externalIssue.getAsJsonArray("tags")), List.of("maintainability"));
        Assert.assertEquals(toInts(externalIssue.getAsJsonArray("cwe")), List.of(563));
        // An empty OWASP list is left out rather than written as [].
        Assert.assertFalse(externalIssue.has("owasp"), "Empty OWASP coverage should be omitted");
        assertTextRange(externalIssue);
    }

    @Test(description = "test html analysis report omits the rule metadata fields the rule does not define, "
            + "and gives a rule without a severity the one of its kind")
    void testScanReportWithMinimalRuleMetadata() throws IOException {
        Rule coreRule = RuleFactory.createRule(101, "rule 101", RuleKind.BUG);
        Rule externalRule = RuleFactory.createRule(101, "rule 101", RuleKind.BUG, "exampleOrg",
                "exampleName");

        JsonArray reportIssues = generateSingleFileReportIssues(List.of(
                new IssueImpl(REPORT_ISSUE_LOCATION, coreRule, Source.BUILT_IN, "main.bal", mainBalPath()),
                new IssueImpl(REPORT_ISSUE_LOCATION, externalRule, Source.EXTERNAL, "main.bal", mainBalPath())));
        Assert.assertEquals(reportIssues.size(), 2);

        List<String> expectedRuleIds = List.of("ballerina:101", "exampleOrg/exampleName:101");
        List<String> expectedIssueTypes = List.of("BUILT_IN", "EXTERNAL");
        for (int i = 0; i < reportIssues.size(); i++) {
            JsonObject issue = reportIssues.get(i).getAsJsonObject();
            // No help URI, tags or standards, and details/name fall back to the description, so only the
            // always-present fields may appear.
            Assert.assertEquals(issue.keySet(),
                    Set.of("ruleID", "name", "ruleKind", "severity", "issueType", "message", "textRange"));
            Assert.assertEquals(issue.get("ruleID").getAsString(), expectedRuleIds.get(i));
            Assert.assertEquals(issue.get("issueType").getAsString(), expectedIssueTypes.get(i));
            Assert.assertEquals(issue.get("name").getAsString(), "rule 101");
            Assert.assertEquals(issue.get("message").getAsString(), "rule 101");
            Assert.assertEquals(issue.get("ruleKind").getAsString(), "BUG");
            Assert.assertEquals(issue.get("severity").getAsString(), "HIGH");
            assertTextRange(issue);
        }
    }

    @Test(description = "test html analysis report gives each rule kind its severity and keeps a declared one")
    void testScanReportSeverityOfRuleKinds() throws IOException {
        Rule vulnerability = RuleFactory.createRule(1, "rule 1", RuleKind.VULNERABILITY, "exampleOrg", "exampleName");
        Rule codeSmell = RuleFactory.createRule(2, "rule 2", RuleKind.CODE_SMELL, "exampleOrg", "exampleName");
        Rule declared = RuleFactory.createCoreRule(RuleImpl.builder().numericId(3).description("rule 3")
                .ruleKind(RuleKind.BUG).severity(Severity.INFO));

        JsonArray reportIssues = generateSingleFileReportIssues(List.of(
                new IssueImpl(REPORT_ISSUE_LOCATION, vulnerability, Source.EXTERNAL, "main.bal", mainBalPath()),
                new IssueImpl(REPORT_ISSUE_LOCATION, codeSmell, Source.EXTERNAL, "main.bal", mainBalPath()),
                new IssueImpl(REPORT_ISSUE_LOCATION, declared, Source.BUILT_IN, "main.bal", mainBalPath())));
        Map<String, String> severities = new HashMap<>();
        reportIssues.forEach(issue -> severities.put(issue.getAsJsonObject().get("ruleID").getAsString(),
                issue.getAsJsonObject().get("severity").getAsString()));
        Assert.assertEquals(severities, Map.of("exampleOrg/exampleName:1", "MEDIUM", "exampleOrg/exampleName:2",
                "LOW", "ballerina:3", "INFO"));
    }

    @Test(description = "test html analysis report leaves out details that just repeat the description")
    void testScanReportOmitsDetailsSameAsDescription() throws IOException {
        Rule rule = RuleFactory.createCoreRule(RuleImpl.builder()
                .numericId(102)
                .name("Function too long")
                .description("Function exceeds the allowed length")
                .details("Function exceeds the allowed length")
                .ruleKind(RuleKind.CODE_SMELL)
                .severity(Severity.MEDIUM)
                .tags(List.of())
                .standards(new Standards(List.of(), List.of())));

        JsonArray reportIssues = generateSingleFileReportIssues(List.of(
                new IssueImpl(REPORT_ISSUE_LOCATION, rule, Source.BUILT_IN, "main.bal", mainBalPath())));
        Assert.assertEquals(reportIssues.size(), 1);

        JsonObject issue = reportIssues.get(0).getAsJsonObject();
        Assert.assertEquals(issue.keySet(),
                Set.of("ruleID", "name", "ruleKind", "severity", "issueType", "message", "textRange"));
        Assert.assertEquals(issue.get("name").getAsString(), "Function too long");
        Assert.assertEquals(issue.get("message").getAsString(), "Function exceeds the allowed length");
        Assert.assertEquals(issue.get("severity").getAsString(), "MEDIUM");
    }

    @Test(description = "test html analysis report groups issues under the file they were reported in")
    void testScanReportGroupsIssuesByFile() throws IOException {
        Rule rule = RuleFactory.createRule(101, "rule 101", RuleKind.BUG);
        Path otherFile = testResources.resolve("test-resources").resolve("bal-project-with-config-file")
                .resolve("main.bal");
        BLangDiagnosticLocation otherLocation = new BLangDiagnosticLocation("main.bal", 1, 1, 0, 5, 0, 5);
        List<Issue> issues = List.of(
                new IssueImpl(REPORT_ISSUE_LOCATION, rule, Source.BUILT_IN, "main.bal", mainBalPath()),
                new IssueImpl(otherLocation, rule, Source.BUILT_IN, "main.bal", otherFile.toString()),
                new IssueImpl(REPORT_ISSUE_LOCATION, rule, Source.BUILT_IN, "main.bal", mainBalPath()));
        Project project = ProjectLoader.load(validBalProject).project();
        JsonObject scanData = readScanReportData(ScanUtils.generateScanReport(issues, project, null));

        JsonArray scannedFiles = scanData.getAsJsonArray("scannedFiles");
        Assert.assertEquals(scannedFiles.size(), 2);
        JsonObject mainFile = findScannedFile(scannedFiles, validBalProject.resolve("main.bal"));
        JsonObject secondFile = findScannedFile(scannedFiles, otherFile);
        // Files are listed by path, whether they are project documents or known only through issues
        Assert.assertEquals(scannedFiles.get(0).getAsJsonObject(), secondFile);
        Assert.assertEquals(scannedFiles.get(1).getAsJsonObject(), mainFile);
        Assert.assertEquals(mainFile.getAsJsonArray("issues").size(), 2);
        Assert.assertEquals(secondFile.getAsJsonArray("issues").size(), 1);
        Assert.assertEquals(secondFile.get("fileContent").getAsString(),
                Files.readString(otherFile, StandardCharsets.UTF_8));
        JsonObject secondRange = secondFile.getAsJsonArray("issues").get(0).getAsJsonObject()
                .getAsJsonObject("textRange");
        Assert.assertEquals(secondRange.get("startLine").getAsInt(), 1);
        Assert.assertEquals(secondRange.get("startLineOffset").getAsInt(), 0);
        Assert.assertEquals(secondRange.get("endLine").getAsInt(), 1);
        Assert.assertEquals(secondRange.get("endLineOffset").getAsInt(), 5);
    }

    @Test(description = "test html analysis report lists every analyzed workspace file, including files without "
            + "issues, and skips the document generated to import external analyzers")
    void testScanReportInWorkspaceListsAllAnalyzedFiles() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-project");
        System.setProperty("user.dir", workspacePath.toString());
        ScanCmd scanCmd = new ScanCmd(printStream);
        String[] args = {"--scan-report", "--include-rules=ballerina:1"};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);

        JsonObject scanData = readScanReportData(workspacePath.resolve("target").resolve("report")
                .resolve("index.html"));
        Assert.assertEquals(scanData.get("projectName").getAsString(), "workspace-project");
        Assert.assertFalse(scanData.has("projectVersion"), "A workspace has no single version to show");
        Assert.assertEquals(scanData.get("projectKind").getAsString(), "WORKSPACE_PROJECT");
        List<String> packages = scanData.getAsJsonArray("packages").asList().stream()
                .map(JsonElement::getAsJsonObject)
                .map(pkg -> pkg.get("name").getAsString() + "@" + pkg.get("version").getAsString() + ":"
                        + pkg.get("path").getAsString())
                .sorted()
                .toList();
        Assert.assertEquals(packages, List.of(
                "bal_project_with_analyzer_configurations@0.1.0:bal-project-with-analyzer-configurations",
                "bal_project_with_include_rule_configurations@0.1.0:bal-project-with-include-rule-configurations"));
        List<JsonObject> scannedFiles = scanData.getAsJsonArray("scannedFiles").asList().stream()
                .map(JsonElement::getAsJsonObject)
                .sorted(Comparator.comparing(file -> file.get("relativePath").getAsString()))
                .toList();
        Assert.assertEquals(scannedFiles.stream().map(file -> file.get("fileName").getAsString()).toList(), List.of(
                "bal_project_with_analyzer_configurations/main.bal",
                "bal_project_with_include_rule_configurations/main.bal"));
        // Relative paths always use forward slashes so the report can build its folder tree on any OS.
        Assert.assertEquals(scannedFiles.stream().map(file -> file.get("relativePath").getAsString()).toList(),
                List.of("bal-project-with-analyzer-configurations/main.bal",
                        "bal-project-with-include-rule-configurations/main.bal"));
        Assert.assertEquals(scannedFiles.stream().map(file -> file.get("packageName").getAsString()).toList(),
                List.of("bal_project_with_analyzer_configurations", "bal_project_with_include_rule_configurations"));
    }

    private String mainBalPath() {
        return validBalProject.resolve("main.bal").toString();
    }

    // Generates a report for issues that are all in valid-bal-project/main.bal, checks the project and file
    // entries, and returns that file's issues.
    private JsonArray generateSingleFileReportIssues(List<Issue> issues) throws IOException {
        Project project = ProjectLoader.load(validBalProject).project();
        JsonObject scanData = readScanReportData(ScanUtils.generateScanReport(issues, project, null));
        Assert.assertEquals(scanData.get("projectName").getAsString(), "valid_bal_project");

        JsonArray scannedFiles = scanData.getAsJsonArray("scannedFiles");
        Assert.assertEquals(scannedFiles.size(), 1);
        Path mainBal = validBalProject.resolve("main.bal");
        JsonObject scannedFile = findScannedFile(scannedFiles, mainBal);
        Assert.assertEquals(scannedFile.get("fileName").getAsString(), "valid_bal_project/main.bal");
        Assert.assertEquals(scannedFile.get("fileContent").getAsString(),
                Files.readString(mainBal, StandardCharsets.UTF_8));
        return scannedFile.getAsJsonArray("issues");
    }

    // Compares as normalized paths so the check doesn't depend on the OS path separator.
    @Test(description = "test the scan report shows the analyzed source of a document that has no file on disk")
    void testScanReportWithDocumentOnlyInMemory() throws IOException {
        Project project = ProjectLoader.load(validBalProject).project();
        String source = "public function main() {\n}\n";
        Path generated = validBalProject.resolve("generated_only_in_memory.bal");
        Issue issue = new IssueImpl(new BLangDiagnosticLocation("generated_only_in_memory.bal", 0, 0, 0, 6, 0, 6),
                CoreRule.AVOID_CHECKPANIC.rule(), Source.BUILT_IN, "valid_bal_project/generated_only_in_memory.bal",
                generated.toString(), TextDocuments.from(source), null);
        JsonObject scanData = readScanReportData(ScanUtils.generateScanReport(List.of(issue), project, null));
        JsonObject scannedFile = findScannedFile(scanData.getAsJsonArray("scannedFiles"), generated);
        Assert.assertEquals(scannedFile.get("fileContent").getAsString(), source);
    }

    @Test(description = "test the scan report lists a document that has no file on disk and no issues")
    void testScanReportWithIssueFreeDocumentOnlyInMemory() throws IOException {
        Module module = ProjectLoader.load(validBalProject).project().currentPackage().getDefaultModule();
        String source = "public function generated() {\n}\n";
        DocumentConfig document = DocumentConfig.from(DocumentId.create("generated_without_issues.bal",
                module.moduleId()), source, "generated_without_issues.bal");
        Project project = module.modify().addDocument(document).apply().project();
        JsonObject scanData = readScanReportData(ScanUtils.generateScanReport(List.of(), project, null));
        JsonObject scannedFile = findScannedFile(scanData.getAsJsonArray("scannedFiles"),
                validBalProject.resolve("generated_without_issues.bal"));
        Assert.assertEquals(scannedFile.get("fileContent").getAsString(), source);
    }

    @Test(description = "test documents without a file on disk that share a path keep their own snippets")
    void testSnippetsOfDocumentsSharingAPath() {
        BLangDiagnosticLocation location = new BLangDiagnosticLocation("gen.bal", 0, 0, 0, 5, 0, 5);
        Rule rule = CoreRule.AVOID_CHECKPANIC.rule();
        Issue first = new IssueImpl(location, rule, Source.BUILT_IN, "first/gen.bal", "gen.bal",
                TextDocuments.from("first"), null);
        Issue second = new IssueImpl(location, rule, Source.BUILT_IN, "other/gen.bal", "gen.bal",
                TextDocuments.from("other"), null);
        JsonArray issues = JsonParser.parseString(ScanUtils.convertIssuesToJsonString(List.of(first, second), null,
                Map.of())).getAsJsonArray();
        Set<String> snippets = new HashSet<>();
        issues.forEach(issue -> snippets.add(issue.getAsJsonObject().getAsJsonObject("location").get("snippet")
                .getAsString()));
        Assert.assertEquals(snippets, Set.of("first", "other"));
    }

    private static JsonObject findScannedFile(JsonArray scannedFiles, Path filePath) {
        Path expected = filePath.toAbsolutePath().normalize();
        return scannedFiles.asList().stream()
                .map(JsonElement::getAsJsonObject)
                .filter(file -> Path.of(file.get("filePath").getAsString()).toAbsolutePath().normalize()
                        .equals(expected))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Report has no entry for " + expected));
    }

    private static void assertTextRange(JsonObject issue) {
        JsonObject textRange = issue.getAsJsonObject("textRange");
        Assert.assertEquals(textRange.keySet(), Set.of("startLine", "startLineOffset", "endLine", "endLineOffset"));
        Assert.assertEquals(textRange.get("startLine").getAsInt(), 16);
        Assert.assertEquals(textRange.get("startLineOffset").getAsInt(), 17);
        Assert.assertEquals(textRange.get("endLine").getAsInt(), 23);
        Assert.assertEquals(textRange.get("endLineOffset").getAsInt(), 1);
    }

    private static void assertOwaspCoverage(JsonObject coverage, int year, List<Integer> categories) {
        Assert.assertEquals(coverage.get("year").getAsInt(), year);
        Assert.assertEquals(toInts(coverage.getAsJsonArray("categories")), categories);
    }

    private static List<String> toStrings(JsonArray array) {
        return array.asList().stream().map(JsonElement::getAsString).toList();
    }

    private static List<Integer> toInts(JsonArray array) {
        return array.asList().stream().map(JsonElement::getAsInt).toList();
    }

    @Test(description = "test method for printing static code analysis rules to the console")
    void testPrintRulesToConsole() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-config-file");
        Project project = ProjectLoader.load(ballerinaProject).project();
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(project, printStream).orElse(null);
        Assert.assertNotNull(scanTomlFile);
        System.setProperty("user.dir", userDir);
        ProjectAnalyzer projectAnalyzer = new ProjectAnalyzer(project, scanTomlFile);
        Map<String, List<Rule>> externalAnalyzers = projectAnalyzer.getExternalAnalyzers();
        Assert.assertFalse(externalAnalyzers.isEmpty());
        List<Rule> rules = CoreRule.rules();
        externalAnalyzers.values().forEach(rules::addAll);
        ScanUtils.printRulesToConsole(rules, printStream);
        String expected = getExpectedOutput("print-rules-to-console.txt").replace("<ABS_SOURCE_ROOT>",
                ballerinaProject.toAbsolutePath().toString());
        String actual = readOutput(true).trim();
        Assert.assertEquals(actual, expected);
    }

    @Test(description = "test scan command with list rules flag")
    void testScanCommandWithListRulesFlag() throws IOException {
        Path fixture = testResources.resolve("test-resources").resolve("bal-project-with-config-file");
        Path ballerinaProject = Files.createTempDirectory("list-rules").resolve("bal-project-with-config-file");
        try {
            Files.createDirectories(ballerinaProject);
            for (String file : List.of("Ballerina.toml", "Dependencies.toml", "main.bal")) {
                Files.copy(fixture.resolve(file), ballerinaProject.resolve(file));
            }
            // The fixture also has invalid [[analyzer]] entries for the lenient loading tests, which fail --list-rules
            String scanToml = Files.readString(fixture.resolve("Scan.toml"));
            Files.writeString(ballerinaProject.resolve("Scan.toml"),
                    scanToml.substring(0, scanToml.indexOf("# Invalid entries")));
            System.setProperty("user.dir", ballerinaProject.toString());
            ScanCmd scanCmd = new ScanCmd(printStream);
            String[] args = {"--list-rules"};
            new CommandLine(scanCmd).parseArgs(args);
            scanCmd.execute();
        } finally {
            System.setProperty("user.dir", userDir);
            ProjectUtils.deleteDirectory(ballerinaProject.getParent());
        }
        String expected = getExpectedOutput("list-rules-output.txt").replace("<ABS_SOURCE_ROOT>",
                ballerinaProject.toAbsolutePath().toString());
        String actual = readOutput(true).trim();
        Assert.assertEquals(actual, expected);
    }

    @Test(description = "test scan command with list rules flag when the current directory is not a Ballerina project")
    void testScanCommandWithListRulesFlagWithoutArgumentOutsideBallerinaProject() throws IOException {
        Path nonProjectPath = testResources.resolve("test-resources").toAbsolutePath();
        System.setProperty("user.dir", nonProjectPath.toString());
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        String[] args = {"--list-rules"};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String expected = "bal scan: error: not a Ballerina package, workspace or source file: " + nonProjectPath;
        Assert.assertEquals(readOutput(true).trim(), expected);
        Assert.assertEquals(scanCmd.exitCode(), 3);
    }

    @Test(description = "test a relative --target-dir is resolved against the current directory")
    void testRelativeTargetDirFromCurrentDirectory() throws IOException {
        Path workDir = Files.createTempDirectory("target-dir").toRealPath();
        System.setProperty("user.dir", workDir.toString());
        try {
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(validBalProject.toAbsolutePath().toString(), "--target-dir=out");
            scanCmd.execute();
            String output = readOutput(true);
            Assert.assertEquals(scanCmd.exitCode(), 0, output);
            Assert.assertTrue(Files.isRegularFile(workDir.resolve("out").resolve("report")
                    .resolve("scan_results.json")), output);
            Assert.assertFalse(Files.exists(validBalProject.resolve("out")), "not saved in the package: " + output);
        } finally {
            System.setProperty("user.dir", userDir);
            ProjectUtils.deleteDirectory(workDir);
        }
    }

    @Test(description = "test a single file is saved in the report directory of the current directory or --target-dir")
    void testSingleFileReports() throws IOException {
        Path workDir = Files.createTempDirectory("single-file-reports").toRealPath();
        Path singleFile = Files.createDirectories(workDir.resolve("src")).resolve("main.bal");
        Files.writeString(singleFile, """
                public function main() {
                    int value = checkpanic int:fromString("1");
                }
                """);
        String userDir = System.getProperty("user.dir");
        System.setProperty("user.dir", workDir.toString());
        try {
            String output = scanSingleFile(singleFile, "--scan-report");
            Path report = workDir.resolve("report");
            Assert.assertTrue(Files.isRegularFile(report.resolve("scan_results.json")), output);
            Assert.assertTrue(output.contains("View scan results at:\n\t" + report.resolve("scan_results.json")
                    .toUri()), output);
            Assert.assertTrue(output.contains("View scan report at:\n\t" + report.resolve("index.html").toUri()),
                    output);
            JsonArray results = JsonParser.parseString(Files.readString(report.resolve("scan_results.json")))
                    .getAsJsonArray();
            Assert.assertEquals(results.size(), 1, output);
            JsonObject location = results.get(0).getAsJsonObject().getAsJsonObject("location");
            Assert.assertEquals(location.get("filePath").getAsString(), "main.bal", output);
            Assert.assertEquals(location.get("startLine").getAsInt(), 2, output);
            JsonObject scanData = readScanReportData(report.resolve("index.html"));
            Assert.assertEquals(scanData.get("projectName").getAsString(), "main.bal", output);
            JsonObject scannedFile = scanData.getAsJsonArray("scannedFiles").get(0).getAsJsonObject();
            Assert.assertEquals(scannedFile.get("relativePath").getAsString(), "main.bal", output);
            Assert.assertEquals(scannedFile.getAsJsonArray("issues").size(), 1, output);

            output = scanSingleFile(singleFile, "--target-dir=out", "--format=sarif");
            Assert.assertTrue(Files.isRegularFile(workDir.resolve("out").resolve("report")
                    .resolve("scan_results.sarif")), output);
            Assert.assertFalse(Files.exists(singleFile.resolveSibling("out")), output);
        } finally {
            System.setProperty("user.dir", userDir);
            ProjectUtils.deleteDirectory(workDir);
        }
    }

    @Test(description = "test a single file scanned through the API is saved only to a given target directory, "
            + "resolved against the folder of the file")
    void testSingleFileReportsThroughApi() throws IOException {
        Path workDir = Files.createTempDirectory("single-file-api-reports").toRealPath();
        Path singleFile = Files.createDirectories(workDir.resolve("src")).resolve("main.bal");
        Files.writeString(singleFile, """
                public function main() {
                    int value = checkpanic int:fromString("1");
                }
                """);
        String userDir = System.getProperty("user.dir");
        System.setProperty("user.dir", workDir.toString());
        try {
            scanSingleFileThroughApi(singleFile, null);
            Assert.assertFalse(Files.exists(workDir.resolve("report")), readOutput(true));

            scanSingleFileThroughApi(singleFile, "out");
            Assert.assertTrue(Files.isRegularFile(singleFile.resolveSibling("out").resolve("report")
                    .resolve("scan_results.json")), readOutput(true));
        } finally {
            System.setProperty("user.dir", userDir);
            ProjectUtils.deleteDirectory(workDir);
        }
    }

    private void scanSingleFileThroughApi(Path singleFile, String targetDir) throws IOException {
        ScanCmd scanCmd = new ScanCmd(singleFile, printStream, false, false, targetDir, false, null, false,
                List.of(), List.of(), List.of());
        scanCmd.execute();
        Assert.assertEquals(scanCmd.exitCode(), 0, readOutput(true));
    }

    private String scanSingleFile(Path singleFile, String... options) throws IOException {
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        List<String> args = new ArrayList<>(List.of(singleFile.toString()));
        args.addAll(List.of(options));
        new CommandLine(scanCmd).parseArgs(args.toArray(String[]::new));
        scanCmd.execute();
        String output = readOutput(true);
        Assert.assertEquals(scanCmd.exitCode(), 0, output);
        return output;
    }

    @Test(description = "test method for sorting static code analysis rules in specified order",
            dataProvider = "RulesProvider")
    void testSortRules(List<Rule> rules, String[] expectedOrder) {
        ScanUtils.sortRules(rules);
        for (int rule = 0; rule < rules.size(); rule++) {
            Assert.assertEquals(rules.get(rule).id(), expectedOrder[rule]);
        }
    }

    @DataProvider(name = "RulesProvider")
    Object[][] rulesProvider() {
        return new Object[][] {
                {
                    new ArrayList<>(List.of(
                            RuleFactory.createRule(1, "rule 1", RuleKind.CODE_SMELL, BALLERINA_ORG, "exampleModule"),
                            RuleFactory.createRule(3, "rule 3", RuleKind.BUG, BALLERINAX_ORG, "exampleModule"),
                            RuleFactory.createRule(2, "rule 2", RuleKind.VULNERABILITY, "wso2", "exampleModule"),
                            RuleFactory.createRule(3, "rule 3", RuleKind.BUG),
                            RuleFactory.createRule(1, "rule 1", RuleKind.CODE_SMELL, "exampleOrg", "exampleModule"),
                            RuleFactory.createRule(2, "rule 2", RuleKind.VULNERABILITY),
                            RuleFactory.createRule(1, "rule 1", RuleKind.CODE_SMELL, BALLERINAX_ORG, "exampleModule"),
                            RuleFactory.createRule(3, "rule 3", RuleKind.BUG, BALLERINA_ORG, "exampleModule"),
                            RuleFactory.createRule(2, "rule 2", RuleKind.VULNERABILITY, BALLERINAX_ORG,
                                    "exampleModule"),
                            RuleFactory.createRule(1, "rule 1", RuleKind.CODE_SMELL, "wso2", "exampleModule"),
                            RuleFactory.createRule(3, "rule 3", RuleKind.BUG, "exampleOrg", "exampleModule"),
                            RuleFactory.createRule(2, "rule 2", RuleKind.VULNERABILITY, "exampleOrg", "exampleModule"),
                            RuleFactory.createRule(3, "rule 3", RuleKind.BUG, "wso2", "exampleModule"),
                            RuleFactory.createRule(2, "rule 2", RuleKind.VULNERABILITY, BALLERINA_ORG, "exampleModule"),
                            RuleFactory.createRule(1, "rule 1", RuleKind.CODE_SMELL)
                        )),
                        new String[] {
                                "ballerina:1",
                                "ballerina:2",
                                "ballerina:3",
                                "ballerina/exampleModule:1",
                                "ballerina/exampleModule:2",
                                "ballerina/exampleModule:3",
                                "ballerinax/exampleModule:1",
                                "ballerinax/exampleModule:2",
                                "ballerinax/exampleModule:3",
                                "wso2/exampleModule:1",
                                "wso2/exampleModule:2",
                                "wso2/exampleModule:3",
                                "exampleOrg/exampleModule:1",
                                "exampleOrg/exampleModule:2",
                                "exampleOrg/exampleModule:3"
                        }
                }
        };
    }

    @Test(description = "test scan command with include rules flag")
    void testScanCommandWithIncludeRulesFlag() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-analyzer-configurations");
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream);
        String[] args = {"--include-rules=ballerina:1"};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String result = Files.readString(ballerinaProject.resolve("target").resolve("report")
                        .resolve("scan_results.json"), StandardCharsets.UTF_8)
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        String expected = getExpectedOutput("include-rules-issues-report.txt").replace("<ABS_SOURCE_ROOT>",
                ballerinaProject.toAbsolutePath().toString().replace("\\", "\\\\"));
        Assert.assertEquals(result, expected);
    }

    @Test(description = "test scan command in workspace")
    void testScanCommandInWorkspace() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources").resolve("workspace-project");
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream);
        String[] args = {"--include-rules=ballerina:1"};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String result = Files.readString(ballerinaProject.resolve("target").resolve("report")
                        .resolve("scan_results.json"), StandardCharsets.UTF_8)
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        String expected = getExpectedOutput("workspace-issues.txt")
                .replace("<ABS_SOURCE_ROOT>", ballerinaProject.toAbsolutePath().toString()
                        .replace("\\", "\\\\"));
        Assert.assertEquals(result, expected);
    }

    @Test(description = "test scan command in workspace with sarif format")
    void testScanCommandInWorkspaceWithSarif() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-project");
        System.setProperty("user.dir", workspacePath.toString());
        ScanCmd scanCmd = new ScanCmd(printStream);
        String[] args = {"--format=sarif", "--include-rules=ballerina:1"};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);

        Path sarifReport = workspacePath.resolve("target").resolve("report").resolve("scan_results.sarif");
        Assert.assertTrue(Files.exists(sarifReport), "SARIF report should be created at workspace level");

        String content = Files.readString(sarifReport, StandardCharsets.UTF_8)
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        Assert.assertTrue(content.contains("\"version\": \"2.1.0\""), "SARIF should have version 2.1.0");
        Assert.assertTrue(
                content.contains("\"bal-project-with-analyzer-configurations/main.bal\""),
                "SARIF URI should be relative to workspace root for first sub-project");
        Assert.assertTrue(
                content.contains("\"bal-project-with-include-rule-configurations/main.bal\""),
                "SARIF URI should be relative to workspace root for second sub-project");
        Assert.assertTrue(content.contains("\"fullDescription\""), "SARIF rule should have a fullDescription");
        Assert.assertTrue(content.contains("\"ruleKind\": \"CODE_SMELL\""),
                "SARIF rule properties should include ruleKind");
        Assert.assertTrue(content.contains("\"tags\""), "SARIF rule properties should include tags");
        Assert.assertTrue(content.contains("\"external/cwe/cwe-248\""), "SARIF rule properties.tags should " +
                "include a CWE tag generated from standards");
        Assert.assertTrue(content.contains("\"external/owasp/owasp-a10-2025\""), "SARIF rule properties.tags " +
                "should include an OWASP tag generated from standards");
        Assert.assertFalse(content.contains("\"enabled\""), "SARIF defaultConfiguration should no longer " +
                "include enabled");
        Assert.assertTrue(content.contains("\"ruleIndex\": 0"), "SARIF result should include ruleIndex");
        Assert.assertTrue(content.contains("\"snippet\""), "SARIF region should include a source snippet");

        JsonObject run = JsonParser.parseString(content).getAsJsonObject().getAsJsonArray("runs").get(0)
                .getAsJsonObject();
        Assert.assertEquals(run.getAsJsonObject("originalUriBaseIds").getAsJsonObject("%SRCROOT%").get("uri")
                .getAsString(), workspacePath.toAbsolutePath().normalize().toUri().toASCIIString()
                .replaceAll("([^/])$", "$1/"));
        for (JsonElement result : run.getAsJsonArray("results")) {
            JsonObject artifactLocation = result.getAsJsonObject().getAsJsonArray("locations").get(0)
                    .getAsJsonObject().getAsJsonObject("physicalLocation").getAsJsonObject("artifactLocation");
            Assert.assertEquals(artifactLocation.get("uriBaseId").getAsString(), "%SRCROOT%", content);
        }
    }

    @Test(description = "test scan command with exclude rules flag")
    void testScanCommandWithExcludeRulesFlag() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-analyzer-configurations");
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream);
        String[] args = {"--exclude-rules=ballerina:1"};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String result = Files.readString(ballerinaProject.resolve("target").resolve("report")
                        .resolve("scan_results.json"), StandardCharsets.UTF_8)
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        String expected = getExpectedOutput("exclude-rules-issues-report.txt").replace("<ABS_SOURCE_ROOT>",
                ballerinaProject.toAbsolutePath().toString().replace("\\", "\\\\"));
        Assert.assertEquals(result, expected);
    }

    @Test(description = "test scan command with include and exclude rules flag")
    void testScanCommandWithIncludeAndExcludeRulesFlags() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-analyzer-configurations");
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        String[] args = {"--include-rules=ballerina:1", "--exclude-rules=ballerina:1"};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String expected = getExpectedOutput("include-exclude-rules.txt").trim().replace("<ABS_SOURCE_ROOT>",
                ballerinaProject.toAbsolutePath().toString());
        String actual = readOutput(true).trim();
        Assert.assertEquals(actual, expected);
        Assert.assertEquals(scanCmd.exitCode(), 2, "both options on the command line are a usage error");
    }

    @Test(description = "test scan command with include rules Scan.toml configurations")
    void testScanCommandWithIncludeRulesScanTomlConfigurations() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-include-rule-configurations");
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String result = Files.readString(ballerinaProject.resolve("target").resolve("report")
                        .resolve("scan_results.json"), StandardCharsets.UTF_8)
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        String expected = getExpectedOutput("toml-include-rules-issues-report.txt").replace("<ABS_SOURCE_ROOT>",
                ballerinaProject.toAbsolutePath().toString().replace("\\", "\\\\"));
        Assert.assertEquals(result, expected);
    }

    @Test(description = "test scan command with exclude rules Scan.toml configurations")
    void testScanCommandWithExcludeRulesScanTomlConfigurations() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-exclude-rule-configurations");
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream);
        String[] args = {"--exclude-rules=ballerina:1"};
        new CommandLine(scanCmd).parseArgs(args);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String result = Files.readString(ballerinaProject.resolve("target").resolve("report")
                        .resolve("scan_results.json"), StandardCharsets.UTF_8)
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        String expected = getExpectedOutput("toml-exclude-rules-issues-report.txt").replace("<ABS_SOURCE_ROOT>",
                ballerinaProject.toAbsolutePath().toString().replace("\\", "\\\\"));
        Assert.assertEquals(result, expected);
    }

    @Test(description = "test --exclude-rules adds to the exclude rules of Scan.toml instead of replacing them")
    void testExcludeRulesOptionCombinedWithScanToml() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-exclude-rule-configurations");
        Path resultsFile = ballerinaProject.resolve("target").resolve("report").resolve("scan_results.json");
        System.setProperty("user.dir", ballerinaProject.toString());
        try {
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            String[] args = {"--exclude-rules=exampleOrg/example_module_static_code_analyzer:1"};
            new CommandLine(scanCmd).parseArgs(args);
            scanCmd.execute();
            String output = readOutput(true);
            Assert.assertEquals(scanCmd.exitCode(), 0, output);
            Assert.assertFalse(output.contains("overrides [rule] exclude"), output);
            String report = Files.readString(resultsFile, StandardCharsets.UTF_8);
            List<String> ruleIds = new ArrayList<>();
            JsonParser.parseString(report).getAsJsonArray().forEach(issue ->
                    ruleIds.add(issue.getAsJsonObject().getAsJsonObject("rule").get("id").getAsString()));
            Assert.assertEquals(ruleIds.stream().sorted().toList(), List.of(
                    "ballerina/example_module_static_code_analyzer:1",
                    "ballerinax/example_module_static_code_analyzer:1"), "ballerina:1 stays excluded by Scan.toml");
        } finally {
            System.setProperty("user.dir", userDir);
            Files.deleteIfExists(resultsFile);
        }
    }

    @Test(description = "test a provider followed by :* in Scan.toml excludes every rule of that provider")
    void testExcludeAllRulesOfProviderInScanToml() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-exclude-rule-configurations");
        Path scanToml = ballerinaProject.resolve("Scan.toml");
        Path resultsFile = ballerinaProject.resolve("target").resolve("report").resolve("scan_results.json");
        String original = Files.readString(scanToml);
        Files.writeString(scanToml, original.replace("\"ballerina:1\"",
                "\"ballerina:*\", \"ballerinax/example_module_static_code_analyzer:*\""));
        System.setProperty("user.dir", ballerinaProject.toString());
        try {
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            scanCmd.execute();
            String output = readOutput(true);
            Assert.assertEquals(scanCmd.exitCode(), 0, output);
            // ballerina:* names the core rules only, not those of the ballerina org's analyzers
            Assert.assertEquals(reportedRuleIds(resultsFile), List.of(
                    "ballerina/example_module_static_code_analyzer:1",
                    "exampleOrg/example_module_static_code_analyzer:1"));
        } finally {
            System.setProperty("user.dir", userDir);
            Files.writeString(scanToml, original);
            Files.deleteIfExists(resultsFile);
        }
    }

    @Test(description = "test a provider followed by :* in --include-rules includes every rule of that provider")
    void testIncludeAllRulesOfProviderOption() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-analyzer-configurations");
        Path resultsFile = ballerinaProject.resolve("target").resolve("report").resolve("scan_results.json");
        System.setProperty("user.dir", ballerinaProject.toString());
        try {
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs("--include-rules=exampleOrg/example_module_static_code_analyzer:*");
            scanCmd.execute();
            String output = readOutput(true);
            Assert.assertEquals(scanCmd.exitCode(), 0, output);
            Assert.assertEquals(reportedRuleIds(resultsFile),
                    List.of("exampleOrg/example_module_static_code_analyzer:1"));

            scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs("--include-rules=unknownOrg/unknown_analyzer:*");
            scanCmd.execute();
            output = readOutput(true);
            Assert.assertEquals(scanCmd.exitCode(), 2, output);
            Assert.assertTrue(output.contains("unknown rule 'unknownOrg/unknown_analyzer:*'"), output);
        } finally {
            System.setProperty("user.dir", userDir);
            Files.deleteIfExists(resultsFile);
        }
    }

    private static List<String> reportedRuleIds(Path resultsFile) throws IOException {
        List<String> ruleIds = new ArrayList<>();
        JsonParser.parseString(Files.readString(resultsFile, StandardCharsets.UTF_8)).getAsJsonArray()
                .forEach(issue -> ruleIds.add(issue.getAsJsonObject().getAsJsonObject("rule").get("id")
                        .getAsString()));
        return ruleIds.stream().sorted().toList();
    }

    @Test(description = "test scan command with include and exclude rules Scan.toml configurations")
    void testScanCommandWithIncludeAndExcludeRulesScanTomlConfigurations() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-include-exclude-rule-configurations");
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String expected = getExpectedOutput("toml-include-exclude-rules.txt").replace("<ABS_SOURCE_ROOT>",
                ballerinaProject.toAbsolutePath().toString());
        String actual = readOutput(true).trim();
        Assert.assertEquals(actual, expected);
        Assert.assertEquals(scanCmd.exitCode(), 1, "both in Scan.toml is a configuration error");
    }

    @Test(description = "test scan command with platform plugin configurations")
    void testScanCommandWithPlatformPluginConfigurations() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-platform-configurations");
        Path rootProject = Path.of(System.getProperty("user.dir")).getParent();
        Assert.assertNotNull(rootProject);
        Path platformPluginPath = rootProject
                .resolve("test-static-code-analysis-platform-plugins")
                .resolve("exampleOrg-static-code-analysis-platform-plugin")
                .resolve("build")
                .resolve("libs")
                .resolve("exampleOrg-static-code-analysis-platform-plugin.jar");
        Assert.assertNotNull(platformPluginPath);
        String tomlConfigurations = Files.readString(testResources.resolve("test-resources")
                .resolve("platform-plugin-configurations.txt"));
        tomlConfigurations = tomlConfigurations.replace("__platform_name__", "examplePlatform");
        tomlConfigurations = tomlConfigurations.replace("__platform_plugin_path__",
                platformPluginPath.toString().replace("\\", "\\\\"));
        Files.writeString(ballerinaProject.resolve("Scan.toml"), tomlConfigurations,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.CREATE);

        System.setProperty("user.dir", ballerinaProject.toString());
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        ScanCmd scanCmd = new ScanCmd(printStream, new PrintStream(err, true, StandardCharsets.UTF_8));
        new CommandLine(scanCmd).parseArgs("--platforms=examplePlatform");
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        Assert.assertEquals(scanCmd.exitCode(), 0);

        // The results are summarised and saved before the platform runs
        String stderr = err.toString(StandardCharsets.UTF_8).replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        int summaryAt = stderr.indexOf(" issue(s)");
        int resultsAt = stderr.indexOf("View scan results at:");
        int platformAt = stderr.indexOf("Reporting issues to: examplePlatform");
        Assert.assertTrue(summaryAt >= 0 && summaryAt < resultsAt && resultsAt < platformAt, stderr);

        Path result = ballerinaProject.resolve("analysis-issues.json");
        String platformIssuesOutput = Files.readString(result, StandardCharsets.UTF_8)
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        removeFile(result);
        result = ballerinaProject.resolve("platform-arguments.json");
        String platformArgumentsOutput = Files.readString(result, StandardCharsets.UTF_8)
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        removeFile(result);

        String expected = getExpectedOutput("platform-plugin-issue-output.txt").replace("<ABS_SOURCE_ROOT>",
                ballerinaProject.toAbsolutePath().toString().replace("\\", "\\\\"));
        Assert.assertEquals(platformIssuesOutput, expected);

        expected = getExpectedOutput("platform-plugin-arguments-output.txt").replace("<ABS_SOURCE_ROOT>",
                ballerinaProject.toAbsolutePath().toString());
        Assert.assertEquals(platformArgumentsOutput, expected);
    }

    @Test(description = "test a platform-triggered scan reports to the declared platforms when none is named")
    void testPlatformTriggeredScanReportsToDeclaredPlatforms() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-platform-configurations");
        Path rootProject = Path.of(System.getProperty("user.dir")).getParent();
        Assert.assertNotNull(rootProject);
        Path platformPluginPath = rootProject.resolve("test-static-code-analysis-platform-plugins")
                .resolve("exampleOrg-static-code-analysis-platform-plugin").resolve("build").resolve("libs")
                .resolve("exampleOrg-static-code-analysis-platform-plugin.jar");
        String tomlConfigurations = Files.readString(testResources.resolve("test-resources")
                        .resolve("platform-plugin-configurations.txt"))
                .replace("__platform_name__", "examplePlatform")
                .replace("__platform_plugin_path__", platformPluginPath.toString().replace("\\", "\\\\"));
        Files.writeString(ballerinaProject.resolve("Scan.toml"), tomlConfigurations,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.CREATE);

        System.setProperty("user.dir", ballerinaProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        new CommandLine(scanCmd).parseArgs("--platform-triggered");
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String output = readOutput(true);
        Assert.assertEquals(scanCmd.exitCode(), 0, output);
        Assert.assertTrue(output.contains("Reporting issues to: examplePlatform"), output);
        Path result = ballerinaProject.resolve("analysis-issues.json");
        Assert.assertTrue(Files.exists(result), "the declared platform received the issues");
        removeFile(result);
        removeFile(ballerinaProject.resolve("platform-arguments.json"));
    }

    @Test(description = "test scan command with invalid platform plugin configurations")
    void testScanCommandWithInvalidPlatformPluginConfigurations() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-invalid-platform-configurations");
        Path rootProject = Path.of(System.getProperty("user.dir")).getParent();
        Assert.assertNotNull(rootProject);
        Path platformPluginPath = rootProject
                .resolve("test-static-code-analysis-platform-plugins")
                .resolve("exampleOrg-static-code-analysis-platform-plugin")
                .resolve("build")
                .resolve("libs")
                .resolve("exampleOrg-static-code-analysis-platform-plugin.jar");
        String tomlConfigurations = Files.readString(testResources.resolve("test-resources")
                .resolve("platform-plugin-configurations.txt"));
        tomlConfigurations = tomlConfigurations.replace("__platform_name__", "invalidExamplePlatform");
        tomlConfigurations = tomlConfigurations.replace("__platform_plugin_path__",
                platformPluginPath.toString().replace("\\", "\\\\"));
        Files.writeString(ballerinaProject.resolve("Scan.toml"), tomlConfigurations,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.CREATE);

        System.setProperty("user.dir", ballerinaProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        scanCmd.execute();
        String output = readOutput(true).trim();
        Assert.assertEquals(scanCmd.exitCode(), 0, "a declared platform that is not named is never loaded: " + output);
        Assert.assertFalse(output.contains("invalidExamplePlatform"), output);

        scanCmd = new ScanCmd(printStream, printStream);
        new CommandLine(scanCmd).parseArgs("--platforms=invalidExamplePlatform");
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String expected = getExpectedOutput("invalid-platform-plugin-configurations.txt")
                .replace("<ABS_SOURCE_ROOT>", ballerinaProject.toAbsolutePath().toString())
                .replace("<PLUGIN_JAR>", platformPluginPath.toAbsolutePath().toString());
        Assert.assertEquals(readOutput(true).trim(), expected);
        Assert.assertEquals(scanCmd.exitCode(), 1);
    }

    @Test(description = "test a platform named in --platforms must be declared in Scan.toml, checked before the scan")
    void testUndeclaredPlatformFailsBeforeTheScan() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-platform-configurations");
        Files.writeString(ballerinaProject.resolve("Scan.toml"), platformConfiguration(""),
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.CREATE);
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        new CommandLine(scanCmd).parseArgs("--platforms=examplePlatform,unknown");
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String output = readOutput(true);
        Assert.assertEquals(scanCmd.exitCode(), 1, output);
        Assert.assertTrue(output.contains("bal scan: error: platform 'unknown' is not available; add its plugin to "
                + "the [[platform]] table of Scan.toml"), output);
        Assert.assertFalse(output.contains("Running Scans"), output);
        Assert.assertFalse(Files.exists(ballerinaProject.resolve("analysis-issues.json")), output);
    }

    @Test(description = "test --report saves each selected report, and standard output stays JSON")
    void testReportOption() throws IOException {
        Path out = Files.createTempDirectory("reports").toRealPath();
        try {
            String output = scanValidProject(0, "--report=json,SARIF", "--report=html", "--target-dir=" + out);
            Path report = out.resolve("report");
            for (String file : List.of("scan_results.json", "scan_results.sarif", "index.html")) {
                Assert.assertTrue(Files.isRegularFile(report.resolve(file)), file + ": " + output);
            }
            Assert.assertTrue(output.contains("View scan results at:\n\t" + report.resolve("scan_results.json").toUri()
                    + "\n\t" + report.resolve("scan_results.sarif").toUri() + "\n"), output);
            Assert.assertTrue(output.contains("View scan report at:\n\t" + report.resolve("index.html").toUri()),
                    output);
            Assert.assertFalse(output.contains("\"version\": \"2.1.0\""), "standard output is JSON: " + output);
            Assert.assertFalse(output.contains("bal scan: warning:"), output);
        } finally {
            ProjectUtils.deleteDirectory(out);
        }
    }

    @Test(description = "test --report=html saves only the HTML report, and --report=sarif still prints JSON")
    void testHtmlAndSarifReports() throws IOException {
        Path out = Files.createTempDirectory("reports").toRealPath();
        try {
            String output = scanValidProject(0, "--report=html", "--target-dir=" + out);
            Path report = out.resolve("report");
            Assert.assertTrue(Files.isRegularFile(report.resolve("index.html")), output);
            Assert.assertFalse(Files.exists(report.resolve("scan_results.json")), output);
            Assert.assertFalse(Files.exists(report.resolve("scan_results.sarif")), output);
            Assert.assertFalse(output.contains("View scan results at:"), output);

            output = scanValidProject(0, "--report=sarif", "--target-dir=" + out);
            Assert.assertTrue(Files.isRegularFile(report.resolve("scan_results.sarif")), output);
            Assert.assertFalse(output.contains("\"version\": \"2.1.0\""), "standard output is JSON: " + output);
        } finally {
            ProjectUtils.deleteDirectory(out);
        }
    }

    @Test(description = "test the deprecated --format and --scan-report still work, with a warning naming the "
            + "replacement")
    void testDeprecatedReportOptions() throws IOException {
        Path out = Files.createTempDirectory("reports").toRealPath();
        try {
            String output = scanValidProject(0, "--format=SARIF", "--scan-report", "--target-dir=" + out);
            Path report = out.resolve("report");
            Assert.assertTrue(Files.isRegularFile(report.resolve("scan_results.sarif")), output);
            Assert.assertTrue(Files.isRegularFile(report.resolve("index.html")), output);
            Assert.assertFalse(Files.exists(report.resolve("scan_results.json")), output);
            Assert.assertTrue(output.contains("\"version\": \"2.1.0\""), "--format=sarif still prints SARIF: "
                    + output);
            Assert.assertTrue(output.contains("bal scan: warning: --format=SARIF is deprecated and will be removed; "
                    + "use --report=sarif instead\n"), output);
            Assert.assertTrue(output.contains("bal scan: warning: --scan-report is deprecated and will be removed; "
                    + "use --report=sarif,html instead\n"), output);

            output = scanValidProject(0, "--format=ballerina", "--target-dir=" + out);
            Assert.assertTrue(output.contains("bal scan: warning: --format=ballerina is deprecated and will be "
                    + "removed; use --report=json instead\n"), output);
        } finally {
            ProjectUtils.deleteDirectory(out);
        }
    }

    @Test(description = "test invalid report options are usage errors", dataProvider = "invalid-report-options")
    void testInvalidReportOptions(String[] args, String message) throws IOException {
        String output = scanValidProject(2, args);
        Assert.assertEquals(output.trim(), "bal scan: error: " + message + "\n" + UsageHintTestUtils.usageHint());
    }

    @DataProvider(name = "invalid-report-options")
    Object[][] invalidReportOptions() {
        return new Object[][]{
                {new String[]{"--report=xml"}, "invalid value 'xml' for --report; expected json, sarif or html"},
                {new String[]{"--report=json,"}, "invalid value '' for --report; expected json, sarif or html"},
                {new String[]{"--format=xml"}, "invalid value 'xml' for --format; expected json or sarif"},
                {new String[]{"--format=sarif", "--report=sarif"}, "--format is deprecated and cannot be combined "
                        + "with --report; use --report alone"},
        };
    }

    private String scanValidProject(int exitCode, String... args) throws IOException {
        System.setProperty("user.dir", validBalProject.toString());
        try {
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            new CommandLine(scanCmd).parseArgs(args);
            scanCmd.execute();
            String output = readOutput(true);
            Assert.assertEquals(scanCmd.exitCode(), exitCode, output);
            return output;
        } finally {
            System.setProperty("user.dir", userDir);
        }
    }

    @Test(description = "test scan command with a project containing compilation errors")
    void testScanCommandWithCompilationErrors() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-compilation-errors");
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream, printStream);
        scanCmd.execute();
        System.setProperty("user.dir", userDir);
        String output = readOutput(true);
        Assert.assertTrue(output.contains("bal scan: error: " + error(COMPILATION_CONTAINS_ERRORS) + "\n"
                + "main.bal:18:17: error: incompatible types: expected 'int', found 'string'"), output);
        Assert.assertEquals(scanCmd.exitCode(), 1);
        Path jsonReport = ballerinaProject.resolve("target").resolve("report").resolve("scan_results.json");
        Assert.assertFalse(Files.exists(jsonReport),
                "No scan report should be generated when compilation contains errors");
    }

    @Test(description = "test a package whose dependencies are not locked is neither scanned nor has its rules listed")
    void testScanCommandRequiresDependenciesToml() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources").resolve(UNLOCKED_PROJECT);
        Files.deleteIfExists(ballerinaProject.resolve("Dependencies.toml"));
        String message = error(MISSING_DEPENDENCIES_TOML, "ballerina/bal_project_without_dependencies_toml");
        String expected = "bal scan: error: " + message;
        for (String[] args : List.of(new String[0], new String[]{"--list-rules"})) {
            System.setProperty("user.dir", ballerinaProject.toString());
            ScanCmd scanCmd = new ScanCmd(printStream);
            new CommandLine(scanCmd).parseArgs(args);
            scanCmd.execute();
            System.setProperty("user.dir", userDir);
            Assert.assertEquals(scanCmd.exitCode(), 1);
            Assert.assertEquals(readOutput(true).trim(), expected);
        }
        Assert.assertFalse(Files.exists(ballerinaProject.resolve("Dependencies.toml")),
                "The scan should not resolve the dependencies itself");
        Assert.assertFalse(Files.exists(ballerinaProject.resolve("target").resolve("report")));

        JsonObject result = JsonParser.parseString(ScanLanguageServerTool.runScan(
                ballerinaProject.toAbsolutePath().toString(), Map.of())).getAsJsonObject();
        Assert.assertFalse(result.get("success").getAsBoolean());
        Assert.assertEquals(result.get("error").getAsString(), "error: " + message);
    }

    @Test(description = "test a package that imports a module that cannot be resolved is reported as a dependency "
            + "that cannot be resolved, without the errors of the code that uses it")
    void testScanCommandWithUnresolvedDependency() throws IOException {
        Path root = Files.createTempDirectory("scan-unresolved-dependency");
        try {
            Path ballerinaProject = LockedPackages.create(root, "unresolved", true);
            Files.writeString(ballerinaProject.resolve("main.bal"), """
                    import ballerina/lang.regexp;
                    import ballerina/lang.regexp.missing;

                    public function main() returns error? {
                        _ = check regexp:fromString("a");
                        missing:run();
                    }
                    """);
            System.setProperty("user.dir", ballerinaProject.toString());
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            try {
                scanCmd.execute();
            } finally {
                System.setProperty("user.dir", userDir);
            }
            String output = readOutput(true);
            Assert.assertEquals(scanCmd.exitCode(), 1, output);
            Assert.assertTrue(output.endsWith("bal scan: error: " + error(UNRESOLVED_DEPENDENCIES, "demo/unresolved")
                    + "\nmain.bal:2:1: error: cannot resolve module 'ballerina/lang.regexp.missing as missing'\n"),
                    output);
            Assert.assertFalse(Files.exists(ballerinaProject.resolve("target").resolve("report")));
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test an import of a module of the package itself that does not exist is reported as a "
            + "compilation error, not as a dependency that cannot be resolved")
    void testScanCommandWithMissingOwnModule() throws IOException {
        Path root = Files.createTempDirectory("scan-missing-own-module");
        try {
            Path ballerinaProject = LockedPackages.create(root, "own", true);
            Files.writeString(ballerinaProject.resolve("main.bal"), """
                    import ballerina/lang.regexp;
                    import demo/own.typo as _;

                    public function main() returns error? {
                        _ = check regexp:fromString("a");
                    }
                    """);
            System.setProperty("user.dir", ballerinaProject.toString());
            ScanCmd scanCmd = new ScanCmd(printStream, printStream);
            try {
                scanCmd.execute();
            } finally {
                System.setProperty("user.dir", userDir);
            }
            String output = readOutput(true);
            Assert.assertEquals(scanCmd.exitCode(), 1, output);
            Assert.assertTrue(output.endsWith("bal scan: error: " + error(COMPILATION_CONTAINS_ERRORS)
                    + "\nmain.bal:2:1: error: cannot resolve module 'demo/own.typo as _'\n"), output);
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test a package that imports a dependency its Dependencies.toml locks as a transitive "
            + "dependency is neither scanned nor has its rules listed, and Dependencies.toml is not changed")
    void testScanCommandWithOutdatedDependenciesToml() throws IOException {
        Path root = Files.createTempDirectory("scan-outdated-dependencies-toml");
        try {
            Path ballerinaProject = LockedPackages.create(root, "transitive", true);
            // As when the package only depended on lang.regexp through another package before
            Path dependenciesTomlPath = ballerinaProject.resolve("Dependencies.toml");
            Files.writeString(dependenciesTomlPath,
                    Files.readString(dependenciesTomlPath).replace(LockedPackages.ROOT_IMPORTS, ""));
            String dependenciesToml = Files.readString(dependenciesTomlPath);
            String message = error(OUTDATED_DEPENDENCIES_TOML, "demo/transitive", "locks 'ballerina/lang.regexp' "
                    + "as a transitive dependency although the package imports it");
            for (String[] args : List.of(new String[0], new String[]{"--list-rules"})) {
                System.setProperty("user.dir", ballerinaProject.toString());
                ScanCmd scanCmd = new ScanCmd(printStream);
                new CommandLine(scanCmd).parseArgs(args);
                try {
                    scanCmd.execute();
                } finally {
                    System.setProperty("user.dir", userDir);
                }
                Assert.assertEquals(scanCmd.exitCode(), 1);
                Assert.assertEquals(readOutput(true).trim(), "bal scan: error: " + message);
            }
            Assert.assertEquals(Files.readString(ballerinaProject.resolve("Dependencies.toml")), dependenciesToml);
            Assert.assertFalse(Files.exists(ballerinaProject.resolve("target").resolve("report")));

            JsonObject result = JsonParser.parseString(ScanLanguageServerTool.runScan(
                    ballerinaProject.toAbsolutePath().toString(), Map.of())).getAsJsonObject();
            Assert.assertFalse(result.get("success").getAsBoolean());
            Assert.assertEquals(result.get("error").getAsString(), "error: " + message);
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test the message of a launcher exception is read from its messages, or is its class name")
    void testDescribeLauncherException() {
        Assert.assertEquals(ScanFailure.describe(
                LauncherUtils.createLauncherException("build tool execution contains errors")),
                "build tool execution contains errors");
        Assert.assertEquals(ScanFailure.describe(new BLauncherException()), "no error message was given");
        Assert.assertEquals(ScanFailure.describe(new LauncherMessagesException("error: first", "error: second")),
                "first" + System.lineSeparator() + "second");
        // A tool that throws an exception without a message is wrapped as 'error: null'
        Assert.assertEquals(ScanFailure.describe(new LauncherMessagesException("error: null")),
                "no error message was given");
    }

    private static final class LauncherMessagesException extends BLauncherException {
        private final List<String> messages;

        LauncherMessagesException(String... messages) {
            this.messages = List.of(messages);
        }

        @Override
        public List<String> getMessages() {
            return messages;
        }
    }

    @Test(description = "test the build tools of a package run before the scan, and a tool that fails stops it",
            dataProvider = "build-tool-targets")
    void testScanCommandRunsBuildTools(boolean workspace, String header) throws IOException {
        Path root = Files.createTempDirectory("scan-build-tools");
        ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();
        try {
            Path ballerinaProject = LockedPackages.create(root, "tools", true);
            Files.writeString(ballerinaProject.resolve("Ballerina.toml"), """

                    [[tool.nonexistenttool]]
                    id = "generate"
                    targetModule = "tools.generated"
                    """, StandardOpenOption.APPEND);
            if (workspace) {
                Files.writeString(root.resolve("Ballerina.toml"), """
                        [workspace]
                        packages = ["tools"]
                        """);
            }
            System.setProperty("user.dir", (workspace ? root : ballerinaProject).toString());
            // Offline, so that the tool is not looked up in Ballerina Central
            ScanCmd scanCmd = new ScanCmd(printStream) {
                @Override
                BuildOptions buildOptions() {
                    return BuildOptions.builder().setLockingMode(PackageLockingMode.HARD).setOffline(true).build();
                }
            };
            try {
                scanCmd.execute();
            } finally {
                System.setProperty("user.dir", userDir);
            }
            String output = readOutput(true);

            Assert.assertEquals(scanCmd.exitCode(), 1, output);
            Assert.assertTrue(output.startsWith(header), output);
            Assert.assertTrue(output.strip().endsWith("bal scan: error: " + error(BUILD_TOOLS_FAILED, "demo/tools",
                    "build tool execution contains errors")), output);
            Assert.assertSame(Thread.currentThread().getContextClassLoader(), contextClassLoader);
            Assert.assertFalse(Files.exists(ballerinaProject.resolve("target").resolve("report")));
        } finally {
            Thread.currentThread().setContextClassLoader(contextClassLoader);
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test the modules a build tool generates are scanned, and the context class loader the "
            + "tool changes is restored")
    void testScanCommandScansGeneratedModules() throws IOException {
        Path root = Files.createTempDirectory("scan-generated-modules");
        ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();
        try {
            Path ballerinaProject = LockedPackages.create(root, "tools", true);
            Files.writeString(ballerinaProject.resolve("Ballerina.toml"), """

                    [[tool.generator]]
                    id = "generate"
                    targetModule = "tools.gen"
                    """, StandardOpenOption.APPEND);
            Files.writeString(ballerinaProject.resolve("generated.bal"), """
                    import tools.gen;

                    function useGenerated() returns int => gen:value();
                    """);
            List<Path> generatedFor = new ArrayList<>();
            System.setProperty("user.dir", ballerinaProject.toString());
            ScanCmd scanCmd = new ScanCmd(printStream) {
                @Override
                void executeBuildTools(BuildProject buildProject, PrintStream toolStream, boolean workspace) {
                    generatedFor.add(buildProject.sourceRoot());
                    Path module = buildProject.sourceRoot().resolve("generated").resolve("gen");
                    try {
                        Files.createDirectories(module);
                        Files.writeString(module.resolve("value.bal"), "public function value() returns int => 1;\n");
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                    // The task starts with a blank line, which ends with \r\n on Windows
                    toolStream.print("\r\n");
                    toolStream.println("\tgenerator(generate)");
                    Thread.currentThread().setContextClassLoader(ClassLoader.getSystemClassLoader());
                }
            };
            try {
                scanCmd.execute();
            } finally {
                System.setProperty("user.dir", userDir);
            }
            String output = readOutput(true);

            Assert.assertEquals(scanCmd.exitCode(), 0, output);
            Assert.assertEquals(generatedFor, List.of(ballerinaProject));
            Assert.assertTrue(output.startsWith("\tgenerator(generate)\n\nRunning Scans\n"), output);
            Assert.assertSame(Thread.currentThread().getContextClassLoader(), contextClassLoader);
        } finally {
            Thread.currentThread().setContextClassLoader(contextClassLoader);
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test --list-rules does not run the build tools of a package")
    void testListRulesDoesNotRunBuildTools() throws IOException {
        Path root = Files.createTempDirectory("list-rules-build-tools");
        try {
            Path ballerinaProject = createToolPackage(root, "nonexistenttool", true);
            System.setProperty("user.dir", ballerinaProject.toString());
            ScanCmd scanCmd = new ScanCmd(printStream);
            try {
                new CommandLine(scanCmd).parseArgs("--list-rules");
                scanCmd.execute();
            } finally {
                System.setProperty("user.dir", userDir);
            }
            String output = readOutput(true);

            Assert.assertEquals(scanCmd.exitCode(), 0, output);
            Assert.assertFalse(output.contains("Executing Build Tools"), output);
            Assert.assertTrue(output.contains("ballerina:1"), output);
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test a package whose modules are all generated needs Dependencies.toml once they are")
    void testGeneratedPackageRequiresDependenciesToml() throws IOException {
        Path root = Files.createTempDirectory("generated-package");
        try {
            Path ballerinaProject = createToolPackage(root, "generator", false);
            System.setProperty("user.dir", ballerinaProject.toString());
            ScanCmd scanCmd = new ScanCmd(printStream) {
                @Override
                void executeBuildTools(BuildProject buildProject, PrintStream toolStream, boolean workspace) {
                    Path module = buildProject.sourceRoot().resolve("generated").resolve("gen");
                    try {
                        Files.createDirectories(module);
                        Files.writeString(module.resolve("value.bal"), "public function value() returns int => 1;\n");
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
            };
            try {
                scanCmd.execute();
            } finally {
                System.setProperty("user.dir", userDir);
            }
            String output = readOutput(true);

            Assert.assertEquals(scanCmd.exitCode(), 1, output);
            Assert.assertTrue(output.strip().endsWith("bal scan: error: " + error(MISSING_DEPENDENCIES_TOML,
                    "demo/tools")), output);
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test a build tool that fails to load stops the scan with an error that names the package")
    void testBuildToolLinkageError() throws IOException {
        Path root = Files.createTempDirectory("build-tool-linkage-error");
        try {
            Path ballerinaProject = createToolPackage(root, "generator", true);
            System.setProperty("user.dir", ballerinaProject.toString());
            ScanCmd scanCmd = new ScanCmd(printStream) {
                @Override
                void executeBuildTools(BuildProject buildProject, PrintStream toolStream, boolean workspace) {
                    throw new NoClassDefFoundError("io/example/Missing");
                }
            };
            try {
                scanCmd.execute();
            } finally {
                System.setProperty("user.dir", userDir);
            }
            String output = readOutput(true);

            Assert.assertEquals(scanCmd.exitCode(), 1, output);
            Assert.assertTrue(output.strip().endsWith("bal scan: error: " + error(BUILD_TOOLS_FAILED, "demo/tools",
                    "io/example/Missing")), output);
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    // A package with a [[tool]] entry of the given tool for tools.gen; with sources, main.bal and Dependencies.toml
    private static Path createToolPackage(Path root, String tool, boolean withSources) throws IOException {
        Path pkg = Files.createDirectories(root.resolve("tools"));
        Files.writeString(pkg.resolve("Ballerina.toml"), """
                [package]
                org = "demo"
                name = "tools"
                version = "0.1.0"

                [[tool.TOOL]]
                id = "generate"
                targetModule = "tools.gen"
                """.replace("TOOL", tool));
        if (withSources) {
            Files.writeString(pkg.resolve("main.bal"), """
                    public function main() {
                    }
                    """);
            Files.writeString(pkg.resolve("Dependencies.toml"), """
                    [ballerina]
                    dependencies-toml-version = "2"

                    [[package]]
                    org = "demo"
                    name = "tools"
                    version = "0.1.0"
                    modules = [
                    \t{org = "demo", packageName = "tools", moduleName = "tools"}
                    ]
                    """);
        }
        return pkg;
    }

    @Test(description = "test a package whose build tools generate code that imports a dependency its "
            + "Dependencies.toml does not lock is not scanned, after the tool output, and Dependencies.toml is not "
            + "changed")
    void testUnlockedDependenciesOfGeneratedModules() throws IOException {
        Path root = Files.createTempDirectory("generated-unlocked-dependencies");
        try {
            Path ballerinaProject = LockedPackages.create(root, "tools", true);
            Files.writeString(ballerinaProject.resolve("Ballerina.toml"), """

                    [[tool.generator]]
                    id = "generate"
                    targetModule = "tools.gen"
                    """, StandardOpenOption.APPEND);
            // The module an earlier build generated, which imports only dependencies that are locked
            Path module = Files.createDirectories(ballerinaProject.resolve("generated").resolve("gen"));
            Files.writeString(module.resolve("value.bal"), """
                    import ballerina/lang.regexp as _;

                    public function value() returns int => 1;
                    """);
            String dependenciesToml = Files.readString(ballerinaProject.resolve("Dependencies.toml"));
            System.setProperty("user.dir", ballerinaProject.toString());
            ScanCmd scanCmd = new ScanCmd(printStream) {
                @Override
                void executeBuildTools(BuildProject buildProject, PrintStream toolStream, boolean workspace) {
                    try {
                        Files.writeString(module.resolve("value.bal"), """
                                import ballerina/lang.regexp as _;
                                import ballerina/lang.array as _;

                                public function value() returns int => 1;
                                """);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                    toolStream.println("\tgenerator(generate)");
                }
            };
            try {
                scanCmd.execute();
            } finally {
                System.setProperty("user.dir", userDir);
            }
            String output = readOutput(true);

            Assert.assertEquals(scanCmd.exitCode(), 1, output);
            Assert.assertTrue(output.startsWith("\tgenerator(generate)\n\nbal scan: error: cannot scan package "
                    + "'demo/tools': its Dependencies.toml is out of date, as it does not lock "), output);
            String error = output.lines().filter(line -> line.contains("does not lock")).findFirst().orElseThrow();
            Assert.assertTrue(error.contains("'ballerina/lang.array'") && !error.contains("'ballerina/lang.regexp'"),
                    error);
            Assert.assertEquals(Files.readString(ballerinaProject.resolve("Dependencies.toml")), dependenciesToml);
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test generated code that an earlier build left, which imports a dependency that "
            + "Dependencies.toml does not lock, does not fail the scan when the build tools regenerate it without "
            + "that import")
    void testStaleGeneratedModuleIsRegeneratedBeforeTheLockCheck() throws IOException {
        Path root = Files.createTempDirectory("stale-generated-module");
        try {
            Path ballerinaProject = LockedPackages.create(root, "tools", true);
            Files.writeString(ballerinaProject.resolve("Ballerina.toml"), """

                    [[tool.generator]]
                    id = "generate"
                    targetModule = "tools.gen"
                    """, StandardOpenOption.APPEND);
            Path module = Files.createDirectories(ballerinaProject.resolve("generated").resolve("gen"));
            Files.writeString(module.resolve("value.bal"), """
                    import ballerina/lang.array as _;

                    public function value() returns int => 1;
                    """);
            System.setProperty("user.dir", ballerinaProject.toString());
            ScanCmd scanCmd = new ScanCmd(printStream) {
                @Override
                void executeBuildTools(BuildProject buildProject, PrintStream toolStream, boolean workspace) {
                    try {
                        Files.writeString(module.resolve("value.bal"), "public function value() returns int => 1;\n");
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
            };
            try {
                scanCmd.execute();
            } finally {
                System.setProperty("user.dir", userDir);
            }
            String output = readOutput(true);
            Assert.assertEquals(scanCmd.exitCode(), 0, output);
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test a build tool that the task skips for an error, such as invalid options, stops the "
            + "scan instead of leaving the modules an earlier build generated to be scanned")
    void testSkippedBuildToolFailsTheScan() throws IOException {
        Path root = Files.createTempDirectory("skipped-build-tool");
        try {
            Path ballerinaProject = createToolPackage(root, "generator", true);
            // The module an earlier build generated, which the skipped tool would have replaced
            Path module = Files.createDirectories(ballerinaProject.resolve("generated").resolve("gen"));
            Files.writeString(module.resolve("value.bal"), "public function value() returns int => 1;\n");
            System.setProperty("user.dir", ballerinaProject.toString());
            ScanCmd scanCmd = new ScanCmd(printStream) {
                @Override
                void executeBuildTools(BuildProject buildProject, PrintStream toolStream, boolean workspace) {
                    // As the task reports invalid options on the tool's context and skips the tool
                    PackageManifest.Tool tool = buildProject.currentPackage().manifest().tools().getFirst();
                    ToolContext toolContext = ToolContext.from(tool, buildProject.currentPackage(), toolStream);
                    toolContext.reportDiagnostic(DiagnosticFactory.createDiagnostic(new DiagnosticInfo("BCE5303",
                            "tool options validation failed", DiagnosticSeverity.ERROR), tool.type().location()));
                    buildProject.setToolContextMap(Map.of(tool.id(), toolContext));
                }
            };
            try {
                scanCmd.execute();
            } finally {
                System.setProperty("user.dir", userDir);
            }
            String output = readOutput(true);

            Assert.assertEquals(scanCmd.exitCode(), 1, output);
            Assert.assertTrue(output.strip().endsWith("bal scan: error: " + error(BUILD_TOOLS_FAILED, "demo/tools",
                    "build tool execution contains errors")), output);
            Assert.assertFalse(Files.exists(ballerinaProject.resolve("target").resolve("report")));
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @DataProvider(name = "build-tool-targets")
    Object[][] buildToolTargets() {
        return new Object[][]{
                {false, "Executing Build Tools\n"},
                {true, "Executing Build Tools\n\tdemo/tools:0.1.0\n"},
        };
    }

    @Test(description = "test a workspace prints the issues of all its packages as one document on standard output")
    void testScanCommandInWorkspacePrintsOneDocument() {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-project");
        for (String format : List.of("json", "sarif")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            System.setProperty("user.dir", workspacePath.toString());
            ScanCmd scanCmd = new ScanCmd(new PrintStream(out, true, StandardCharsets.UTF_8),
                    new PrintStream(err, true, StandardCharsets.UTF_8));
            new CommandLine(scanCmd).parseArgs("--format=" + format, "--include-rules=ballerina:1");
            scanCmd.execute();
            System.setProperty("user.dir", userDir);

            JsonElement document = JsonParser.parseString(out.toString(StandardCharsets.UTF_8));
            JsonArray issues = format.equals("json") ? document.getAsJsonArray()
                    : document.getAsJsonObject().getAsJsonArray("runs").get(0).getAsJsonObject()
                            .getAsJsonArray("results");
            String stderr = err.toString(StandardCharsets.UTF_8).replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR)
                    .trim();
            String summary = "\n" + issues.size() + " issue(s)\n";
            Assert.assertEquals(stderr.split(" issue\\(s\\)", -1).length, 2, "one summary for the workspace: "
                    + stderr);
            Assert.assertTrue(stderr.contains(summary), stderr);
            Assert.assertTrue(stderr.indexOf(summary) < stderr.indexOf("View scan results at:"), stderr);
            Assert.assertTrue(issues.size() > 1, "the issues of both packages are printed: " + issues);
        }
    }

    @Test(description = "test a workspace reports once, to the platforms of the workspace Scan.toml only")
    void testScanCommandInWorkspaceReportsToWorkspacePlatforms() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-with-platforms");
        String platformConfiguration = platformConfiguration("");
        Path workspaceScanToml = workspacePath.resolve("Scan.toml");
        Path firstScanToml = workspacePath.resolve("first-package").resolve("Scan.toml");
        Path secondScanToml = workspacePath.resolve("second-package").resolve("Scan.toml");
        try {
            Files.writeString(workspaceScanToml, platformConfiguration);
            // A declared platform is not reported to unless it is named
            String[] streams = scanWorkspace(workspacePath);
            Assert.assertFalse(streams[1].contains("Reporting issues to"), streams[1]);

            // The platform gets the issues of both packages in one run, and the issues are still printed
            streams = scanWorkspace(workspacePath, "--platforms=examplePlatform");
            Assert.assertEquals(streams[1].split("Reporting issues to: examplePlatform\n", -1).length - 1, 1,
                    streams[1]);
            Assert.assertFalse(streams[1].contains("warning"), streams[1]);
            int printedIssues = JsonParser.parseString(streams[0]).getAsJsonArray().size();
            Assert.assertEquals(printedIssues, 2, streams[0]);
            Assert.assertEquals(JsonParser.parseString(Files.readString(workspacePath.resolve("analysis-issues.json"),
                    StandardCharsets.UTF_8)).getAsJsonArray().size(), printedIssues);

            // The platforms of the packages' own Scan.toml files are ignored, with a warning for each package
            Files.writeString(firstScanToml, platformConfiguration);
            Files.writeString(secondScanToml, platformConfiguration);
            streams = scanWorkspace(workspacePath, "--platforms=examplePlatform");
            Assert.assertEquals(streams[1].split("Reporting issues to: ", -1).length - 1, 1, streams[1]);
            for (String packageName : List.of("first-package", "second-package")) {
                Assert.assertTrue(streams[1].contains("bal scan: warning: " + packageName + " declares platform "
                        + "'examplePlatform' in " + packageName + "/Scan.toml, which is ignored in a workspace scan; "
                        + "the workspace is reported as one to the platforms of the workspace Scan.toml"),
                        streams[1]);
            }

            // A platform the workspace Scan.toml does not declare fails the scan before it starts, even when the
            // packages declare it
            Files.writeString(workspaceScanToml, "");
            streams = scanWorkspace(workspacePath, "--platforms=examplePlatform");
            Assert.assertTrue(streams[1].contains("bal scan: error: platform 'examplePlatform' is not available"),
                    streams[1]);
            Assert.assertFalse(streams[1].contains("Running scans on"), streams[1]);

            // So does a workspace without a Scan.toml, saying that the packages' platforms are not used
            Files.delete(workspaceScanToml);
            streams = scanWorkspace(workspacePath, "--platforms=examplePlatform");
            Assert.assertTrue(streams[1].contains("bal scan: error: platform 'examplePlatform' is not available; a "
                    + "workspace scan reports only to the platforms of the workspace Scan.toml, and the workspace has "
                    + "none"), streams[1]);
            Assert.assertFalse(streams[1].contains("Running scans on"), streams[1]);
        } finally {
            Files.deleteIfExists(workspaceScanToml);
            Files.deleteIfExists(firstScanToml);
            Files.deleteIfExists(secondScanToml);
            Files.deleteIfExists(workspacePath.resolve("analysis-issues.json"));
            Files.deleteIfExists(workspacePath.resolve("platform-arguments.json"));
        }
    }

    @Test(description = "test the root of a workspace package scans only that package, as bal build builds it, and "
            + "reports it to the platforms of its own Scan.toml")
    void testWorkspacePackageRootScansOnlyThatPackage() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-with-platforms");
        Path packageRoot = workspacePath.resolve("first-package").toAbsolutePath();
        Path packageScanToml = packageRoot.resolve("Scan.toml");
        Path workspaceScanToml = workspacePath.resolve("Scan.toml");
        Path packageReport = packageRoot.resolve("target").resolve("report");
        Path workspaceReport = workspacePath.resolve("target").resolve("report");
        ProjectUtils.deleteDirectory(packageReport);
        ProjectUtils.deleteDirectory(workspaceReport);
        try {
            Files.writeString(packageScanToml, platformConfiguration(""));
            String[] streams = scanWorkspace(packageRoot, "--platforms=examplePlatform");
            Assert.assertFalse(streams[1].contains("error"), streams[1]);
            Assert.assertEquals(streams[1].split("Reporting issues to: examplePlatform\n", -1).length - 1, 1,
                    streams[1]);
            JsonArray printed = JsonParser.parseString(streams[0]).getAsJsonArray();
            Assert.assertFalse(printed.isEmpty(), streams[0]);
            Assert.assertFalse(streams[0].contains("second-package"), streams[0]);
            Assert.assertEquals(JsonParser.parseString(Files.readString(packageRoot.resolve("analysis-issues.json"),
                    StandardCharsets.UTF_8)).getAsJsonArray().size(), printed.size());
            Assert.assertTrue(Files.exists(packageReport.resolve("scan_results.json")), streams[1]);
            Assert.assertFalse(Files.exists(workspaceReport), streams[1]);

            // Without a Scan.toml of its own, the package uses the workspace one, whose platforms hold the whole
            // workspace, as when the package is scanned on its own
            Files.delete(packageScanToml);
            Files.writeString(workspaceScanToml, platformConfiguration(""));
            streams = scanWorkspace(packageRoot, "--platforms=examplePlatform");
            Assert.assertTrue(streams[1].contains(workspacePlatformsInPackageScan(workspaceScanToml)), streams[1]);
            Assert.assertFalse(streams[1].contains("Reporting issues to"), streams[1]);
        } finally {
            Files.deleteIfExists(packageScanToml);
            Files.deleteIfExists(workspaceScanToml);
            Files.deleteIfExists(packageRoot.resolve("analysis-issues.json"));
            Files.deleteIfExists(packageRoot.resolve("platform-arguments.json"));
            ProjectUtils.deleteDirectory(packageReport);
        }
    }

    @Test(description = "test a workspace platform receives the issues in the order of the reports, not of the "
            + "packages")
    void testWorkspacePlatformReceivesIssuesInReportOrder() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-with-platforms");
        Path firstMainBal = workspacePath.resolve("first-package").resolve("main.bal");
        Path firstDependenciesToml = workspacePath.resolve("first-package").resolve("Dependencies.toml");
        Path workspaceScanToml = workspacePath.resolve("Scan.toml");
        String mainBal = Files.readString(firstMainBal);
        try {
            // Importing second-package makes it scanned first, the reverse of the order of the file paths
            Files.writeString(firstMainBal, "import ballerina/second_package as _;\n\n" + mainBal);
            Files.deleteIfExists(firstDependenciesToml);
            lockDependencies(workspacePath);
            Files.writeString(workspaceScanToml, platformConfiguration(""));
            String[] streams = scanWorkspace(workspacePath, "--platforms=examplePlatform");
            Assert.assertTrue(streams[1].indexOf("second-package") < streams[1].indexOf("first-package"), streams[1]);
            Assert.assertTrue(streams[1].contains("Reporting issues to: examplePlatform"), streams[1]);

            List<String> printedPaths = new ArrayList<>();
            JsonParser.parseString(streams[0]).getAsJsonArray().forEach(issue ->
                    printedPaths.add(issue.getAsJsonObject().get("location").getAsJsonObject()
                            .get("filePath").getAsString()));
            List<String> platformPaths = new ArrayList<>();
            JsonParser.parseString(Files.readString(workspacePath.resolve("analysis-issues.json"),
                    StandardCharsets.UTF_8)).getAsJsonArray().forEach(issue -> platformPaths.add(
                    workspacePath.toAbsolutePath().normalize().relativize(Path.of(issue.getAsJsonObject()
                            .get("filePath").getAsString())).toString().replace("\\", "/")));
            Assert.assertEquals(printedPaths, List.of("first-package/main.bal", "second-package/main.bal"),
                    streams[0]);
            Assert.assertEquals(platformPaths, printedPaths);
        } finally {
            Files.writeString(firstMainBal, mainBal);
            Files.deleteIfExists(firstDependenciesToml);
            lockDependencies(workspacePath);
            Files.deleteIfExists(workspaceScanToml);
            Files.deleteIfExists(workspacePath.resolve("analysis-issues.json"));
            Files.deleteIfExists(workspacePath.resolve("platform-arguments.json"));
        }
    }

    @Test(description = "test a package scanned on its own is not reported to the platforms of its workspace")
    void testPackageScanIgnoresWorkspacePlatforms() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-with-platforms");
        Path workspaceScanToml = workspacePath.resolve("Scan.toml");
        Path packageRoot = workspacePath.resolve("first-package").toAbsolutePath();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        System.setProperty("user.dir", packageRoot.toString());
        try {
            Files.writeString(workspaceScanToml, platformConfiguration(""));
            ScanCmd scanCmd = new ScanCmd(printStream, new PrintStream(err, true, StandardCharsets.UTF_8));
            new CommandLine(scanCmd).parseArgs("--platforms=examplePlatform");
            ScanFailure failure = Assert.expectThrows(ScanFailure.class,
                    () -> scanCmd.executeProject(BuildProject.load(packageRoot)));
            Assert.assertEquals(failure.reportLines().get(0), workspacePlatformsInPackageScan(workspaceScanToml));
            Assert.assertFalse(err.toString(StandardCharsets.UTF_8).contains("Reporting issues to"));
        } finally {
            System.setProperty("user.dir", userDir);
            Files.deleteIfExists(workspaceScanToml);
            Files.deleteIfExists(workspacePath.resolve("first-package").resolve("analysis-issues.json"));
            Files.deleteIfExists(workspacePath.resolve("first-package").resolve("platform-arguments.json"));
        }
    }

    @Test(description = "test a package whose configPath names its workspace Scan.toml is not reported to its "
            + "platforms when scanned on its own")
    void testPackageConfigPathToWorkspaceFileIgnoresWorkspacePlatforms() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-with-platforms");
        Path workspaceScanToml = workspacePath.resolve("Scan.toml");
        Path packageRoot = workspacePath.resolve("first-package").toAbsolutePath();
        Path ballerinaToml = packageRoot.resolve("Ballerina.toml");
        String originalBallerinaToml = Files.readString(ballerinaToml);
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        System.setProperty("user.dir", packageRoot.toString());
        try {
            Files.writeString(workspaceScanToml, platformConfiguration(""));
            Files.writeString(ballerinaToml, originalBallerinaToml + """

                    [scan]
                    configPath = "../Scan.toml"
                    """);
            ScanCmd scanCmd = new ScanCmd(printStream, new PrintStream(err, true, StandardCharsets.UTF_8));
            new CommandLine(scanCmd).parseArgs("--platforms=examplePlatform");
            ScanFailure failure = Assert.expectThrows(ScanFailure.class,
                    () -> scanCmd.executeProject(BuildProject.load(packageRoot)));
            Assert.assertEquals(failure.reportLines().get(0), workspacePlatformsInPackageScan(workspaceScanToml));
            Assert.assertFalse(err.toString(StandardCharsets.UTF_8).contains("Reporting issues to"));
        } finally {
            System.setProperty("user.dir", userDir);
            Files.writeString(ballerinaToml, originalBallerinaToml);
            Files.deleteIfExists(workspaceScanToml);
            Files.deleteIfExists(packageRoot.resolve("analysis-issues.json"));
            Files.deleteIfExists(packageRoot.resolve("platform-arguments.json"));
        }
    }

    @Test(description = "test a platform-triggered scan of a package whose configPath names its workspace "
            + "Scan.toml warns that the workspace's platforms are not reported to")
    void testPlatformTriggeredPackageScanWarnsAboutWorkspacePlatforms() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-with-platforms");
        Path workspaceScanToml = workspacePath.resolve("Scan.toml");
        Path packageRoot = workspacePath.resolve("first-package").toAbsolutePath();
        Path ballerinaToml = packageRoot.resolve("Ballerina.toml");
        String originalBallerinaToml = Files.readString(ballerinaToml);
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        System.setProperty("user.dir", packageRoot.toString());
        try {
            Files.writeString(workspaceScanToml, platformConfiguration(""));
            Files.writeString(ballerinaToml, originalBallerinaToml + """

                    [scan]
                    configPath = "../Scan.toml"
                    """);
            ScanCmd scanCmd = new ScanCmd(printStream, new PrintStream(err, true, StandardCharsets.UTF_8));
            new CommandLine(scanCmd).parseArgs("--platform-triggered");
            scanCmd.executeProject(BuildProject.load(packageRoot));
            String stderr = err.toString(StandardCharsets.UTF_8);
            Assert.assertTrue(stderr.contains("bal scan: warning: the platforms of "
                    + workspaceScanToml.toAbsolutePath().normalize() + " are not reported to: it is the workspace "
                    + "Scan.toml, whose platforms only a workspace scan reports to; scan the workspace instead"),
                    stderr);
            Assert.assertFalse(stderr.contains("Reporting issues to"), stderr);
        } finally {
            System.setProperty("user.dir", userDir);
            Files.writeString(ballerinaToml, originalBallerinaToml);
            Files.deleteIfExists(workspaceScanToml);
            Files.deleteIfExists(packageRoot.resolve("analysis-issues.json"));
            Files.deleteIfExists(packageRoot.resolve("platform-arguments.json"));
        }
    }

    @Test(description = "test a package whose configPath URL is the workspace's is not reported to the workspace's "
            + "platforms when scanned on its own")
    void testPackageRemoteConfigPathToWorkspaceFileIgnoresWorkspacePlatforms() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-with-platforms")
                .toAbsolutePath();
        Path packageRoot = workspacePath.resolve("first-package");
        Path workspaceBallerinaToml = workspacePath.resolve("Ballerina.toml");
        Path packageBallerinaToml = packageRoot.resolve("Ballerina.toml");
        String originalWorkspaceToml = Files.readString(workspaceBallerinaToml);
        String originalPackageToml = Files.readString(packageBallerinaToml);
        String url = "https://example.invalid/Scan.toml";
        String scanSection = System.lineSeparator() + "[scan]" + System.lineSeparator() + "configPath = \"" + url
                + "\"" + System.lineSeparator();
        // The remote file is read from its cache, so that the test does not need the network
        String cacheName = Integer.toHexString(url.hashCode()) + "-Scan.toml";
        List<Path> targetDirs = List.of(packageRoot.resolve("target"), workspacePath.resolve("target"));
        List<Path> caches = targetDirs.stream().map(targetDir -> targetDir.resolve(cacheName)).toList();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        System.setProperty("user.dir", packageRoot.toString());
        try {
            Files.writeString(workspaceBallerinaToml, originalWorkspaceToml + scanSection);
            Files.writeString(packageBallerinaToml, originalPackageToml + scanSection);
            for (Path targetDir : targetDirs) {
                Files.createDirectories(targetDir);
                Files.writeString(targetDir.resolve(cacheName), platformConfiguration(""));
            }
            ScanCmd scanCmd = new ScanCmd(printStream, new PrintStream(err, true, StandardCharsets.UTF_8));
            new CommandLine(scanCmd).parseArgs("--platforms=examplePlatform");
            ScanFailure failure = Assert.expectThrows(ScanFailure.class,
                    () -> scanCmd.executeProject(BuildProject.load(packageRoot)));
            Assert.assertEquals(failure.reportLines().get(0), "bal scan: error: cannot report to platform "
                    + "'examplePlatform': this package uses " + url + ", the workspace Scan.toml, whose platforms "
                    + "only a workspace scan reports to; scan the workspace instead");
            Assert.assertFalse(err.toString(StandardCharsets.UTF_8).contains("Reporting issues to"));
        } finally {
            System.setProperty("user.dir", userDir);
            Files.writeString(workspaceBallerinaToml, originalWorkspaceToml);
            Files.writeString(packageBallerinaToml, originalPackageToml);
            for (Path cache : caches) {
                Files.deleteIfExists(cache);
            }
            Files.deleteIfExists(packageRoot.resolve("analysis-issues.json"));
            Files.deleteIfExists(packageRoot.resolve("platform-arguments.json"));
        }
    }

    @Test(description = "test a workspace package whose configPath names the workspace Scan.toml is not warned that "
            + "its platforms are ignored, as they are the workspace's")
    void testWorkspacePackageConfigPathToWorkspaceFileIsNotWarned() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-with-platforms");
        Path workspaceScanToml = workspacePath.resolve("Scan.toml");
        Path ballerinaToml = workspacePath.resolve("first-package").resolve("Ballerina.toml");
        String originalBallerinaToml = Files.readString(ballerinaToml);
        try {
            Files.writeString(workspaceScanToml, platformConfiguration(""));
            Files.writeString(ballerinaToml, originalBallerinaToml + """

                    [scan]
                    configPath = "../Scan.toml"
                    """);
            String[] streams = scanWorkspace(workspacePath, "--platforms=examplePlatform");
            Assert.assertFalse(streams[1].contains("is ignored in a workspace scan"), streams[1]);
            Assert.assertEquals(streams[1].split("Reporting issues to: examplePlatform\n", -1).length - 1, 1,
                    streams[1]);
        } finally {
            Files.writeString(ballerinaToml, originalBallerinaToml);
            Files.deleteIfExists(workspaceScanToml);
            Files.deleteIfExists(workspacePath.resolve("analysis-issues.json"));
            Files.deleteIfExists(workspacePath.resolve("platform-arguments.json"));
        }
    }

    @Test(description = "test a workspace [[platform]] without a path fails the scan before it starts")
    void testWorkspacePlatformWithoutPath() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-with-platforms");
        Path workspaceScanToml = workspacePath.resolve("Scan.toml");
        try {
            Files.writeString(workspaceScanToml, """
                    [[platform]]
                    name = "examplePlatform"
                    """);
            String[] streams = scanWorkspace(workspacePath, "--platforms=examplePlatform");
            Assert.assertTrue(streams[1].contains("bal scan: error: platform 'examplePlatform' has no 'path' in the "
                    + "[[platform]] table of Scan.toml; set it to the plugin JAR"), streams[1]);
            Assert.assertFalse(streams[1].contains("Running scans on"), streams[1]);

            // A platform that is not declared is reported in the same run as one declared without a path
            streams = scanWorkspace(workspacePath, "--platforms=examplePlatform,otherPlatform");
            Assert.assertTrue(streams[1].contains("bal scan: error: platform 'otherPlatform' is not available; add "
                    + "its plugin to the [[platform]] table of Scan.toml\nbal scan: error: platform 'examplePlatform' "
                    + "has no 'path' in the [[platform]] table of Scan.toml; set it to the plugin JAR"), streams[1]);
        } finally {
            Files.deleteIfExists(workspaceScanToml);
        }
    }

    @Test(description = "test a failed platform fails the scan after the results are saved, naming the failure")
    void testPlatformFailureFailsTheScan() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-with-platforms");
        Path workspaceScanToml = workspacePath.resolve("Scan.toml");
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        try {
            Files.writeString(workspaceScanToml, platformConfiguration(""));
            System.setProperty("user.dir", workspacePath.toString());
            ScanCmd scanCmd = new ScanCmd(printStream, new PrintStream(err, true, StandardCharsets.UTF_8));
            new CommandLine(scanCmd).parseArgs("--platforms=examplePlatform", "--fail-on-count=1");
            // The test platform writes to the working directory, so a missing one makes it fail
            System.setProperty("user.dir", workspacePath.resolve("missing-directory").toString());
            scanCmd.execute();
            Assert.assertEquals(scanCmd.exitCode(), 1);
        } finally {
            System.setProperty("user.dir", userDir);
            Files.deleteIfExists(workspaceScanToml);
        }
        String stderr = err.toString(StandardCharsets.UTF_8).replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        Assert.assertTrue(stderr.contains("View scan results at:"), "the results are saved first: " + stderr);
        Assert.assertTrue(stderr.contains("bal scan: error: 1 platform failed to report the issues\n"), stderr);
        Assert.assertTrue(stderr.contains("error: platform 'examplePlatform' failed: Error occurred while writing "
                + "platform arguments to file"), stderr);
        Assert.assertFalse(stderr.contains("failed the gate"), "a failed platform wins over the gate: " + stderr);
    }

    @Test(description = "test platform paths are resolved relative to the Scan.toml file that sets them")
    void testPlatformPathsRelativeToScanToml() throws IOException {
        Path workspacePath = testResources.resolve("test-resources").resolve("workspace-with-platforms")
                .toAbsolutePath();
        Path scanToml = workspacePath.resolve("Scan.toml");
        String relativeJarPath = workspacePath.relativize(platformPluginPath()).toString().replace("\\", "/");
        try {
            Files.writeString(scanToml, """
                    [[platform]]
                    name = "examplePlatform"
                    path = "__relative_path__"
                    propertiesPath = "Ballerina.toml"
                    """.replace("__relative_path__", relativeJarPath));
            String[] streams = scanWorkspace(workspacePath, "--platforms=examplePlatform");
            Assert.assertTrue(streams[1].contains("Reporting issues to: examplePlatform"), streams[1]);
            String platformArguments = Files.readString(workspacePath.resolve("platform-arguments.json"),
                    StandardCharsets.UTF_8);
            Assert.assertEquals(JsonParser.parseString(platformArguments).getAsJsonObject().get("propertiesPath")
                    .getAsString(), workspacePath.resolve("Ballerina.toml").normalize().toString());

            Files.writeString(scanToml, platformConfiguration("""
                    outputPath = "out/report.json"
                    rulesPath = "https://example.com/rules.json"
                    contextPath = "/api"
                    """));
            streams = scanWorkspace(workspacePath, "--platforms=examplePlatform");
            Assert.assertTrue(streams[1].contains("Reporting issues to: examplePlatform"), streams[1]);
            JsonObject arguments = JsonParser.parseString(Files.readString(
                    workspacePath.resolve("platform-arguments.json"), StandardCharsets.UTF_8)).getAsJsonObject();
            Assert.assertEquals(arguments.get("outputPath").getAsString(), "out/report.json");
            Assert.assertEquals(arguments.get("rulesPath").getAsString(), "https://example.com/rules.json");
            Assert.assertEquals(arguments.get("contextPath").getAsString(), "/api");
        } finally {
            Files.deleteIfExists(scanToml);
            Files.deleteIfExists(workspacePath.resolve("analysis-issues.json"));
            Files.deleteIfExists(workspacePath.resolve("platform-arguments.json"));
        }
    }

    private Path platformPluginPath() {
        Path rootProject = Path.of(System.getProperty("user.dir")).toAbsolutePath().getParent();
        Assert.assertNotNull(rootProject);
        return rootProject.resolve("test-static-code-analysis-platform-plugins")
                .resolve("exampleOrg-static-code-analysis-platform-plugin").resolve("build").resolve("libs")
                .resolve("exampleOrg-static-code-analysis-platform-plugin.jar");
    }

    private static String workspacePlatformsInPackageScan(Path workspaceScanToml) {
        return "bal scan: error: cannot report to platform 'examplePlatform': this package uses "
                + workspaceScanToml.toAbsolutePath().normalize() + ", the workspace Scan.toml, whose platforms only a "
                + "workspace scan reports to; scan the workspace instead";
    }

    private String platformConfiguration(String extraArgument) throws IOException {
        return Files.readString(testResources.resolve("test-resources").resolve("platform-plugin-configurations.txt"))
                .replace("__platform_name__", "examplePlatform")
                .replace("__platform_plugin_path__", platformPluginPath().toString().replace("\\", "\\\\"))
                + System.lineSeparator() + extraArgument + System.lineSeparator();
    }

    // Runs a scan of the workspace and returns its standard output and standard error
    private String[] scanWorkspace(Path workspacePath, String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        System.setProperty("user.dir", workspacePath.toString());
        try {
            ScanCmd scanCmd = new ScanCmd(new PrintStream(out, true, StandardCharsets.UTF_8),
                    new PrintStream(err, true, StandardCharsets.UTF_8));
            new CommandLine(scanCmd).parseArgs(args);
            scanCmd.execute();
        } finally {
            System.setProperty("user.dir", userDir);
        }
        return new String[]{out.toString(StandardCharsets.UTF_8),
                err.toString(StandardCharsets.UTF_8).replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR)};
    }

    @Test(description = "test scan command default format behavior")
    void testScanCommandDefaultFormatBehavior() throws IOException {
        System.setProperty("user.dir", validBalProject.toString());
        ScanCmd scanCmd = new ScanCmd(printStream);
        scanCmd.execute();

        System.setProperty("user.dir", userDir);
        String expected = "Running Scans";
        Assert.assertEquals(readOutput(true).trim().split("\n")[0], expected);
        Path jsonReport = validBalProject.resolve("target").resolve("report").resolve("scan_results.json");
        Assert.assertTrue(Files.exists(jsonReport), "JSON report file should be created by default");
    }
}
