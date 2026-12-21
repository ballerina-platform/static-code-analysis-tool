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

package io.ballerina.scan.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.ballerina.cli.launcher.BLauncherException;
import io.ballerina.projects.BuildOptions;
import io.ballerina.projects.Document;
import io.ballerina.projects.Module;
import io.ballerina.projects.Package;
import io.ballerina.projects.Project;
import io.ballerina.projects.directory.ProjectLoader;
import io.ballerina.projects.environment.PackageLockingMode;
import io.ballerina.projects.util.ProjectUtils;
import io.ballerina.scan.BaseTest;
import io.ballerina.scan.Issue;
import io.ballerina.scan.LockedPackages;
import io.ballerina.scan.internal.ReporterImpl;
import org.testng.Assert;
import org.testng.annotations.AfterTest;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static io.ballerina.projects.util.ProjectConstants.LOCAL_REPOSITORY_NAME;
import static io.ballerina.scan.ScanReportTestUtils.readScanReportData;
import static io.ballerina.scan.TestConstants.LINUX_LINE_SEPARATOR;
import static io.ballerina.scan.TestConstants.WINDOWS_LINE_SEPARATOR;

/**
 * Scan utilities tests.
 *
 * @since 0.1.0
 */
public class ScanUtilsTest extends BaseTest {
    private final Path validBalProject = testResources.resolve("test-resources")
            .resolve("valid-bal-project");
    private static final String RESULTS_DIRECTORY = "results";
    private static final String UNWRITABLE_RESULTS_DIRECTORY = "unwritable-results";

    @AfterTest
    void cleanup() {
        for (String directory : List.of(RESULTS_DIRECTORY, UNWRITABLE_RESULTS_DIRECTORY)) {
            Path resultsDirectoryPath = validBalProject.resolve(directory);
            if (Files.exists(resultsDirectoryPath)) {
                ProjectUtils.deleteDirectory(resultsDirectoryPath);
            }
        }
    }

    @Test(description = "test method for printing results to console")
    void testPrintToConsole() throws IOException {
        List<Issue> issues = new ArrayList<>();
        ScanUtils.printToConsole(issues, printStream);
        String expected = "[]";
        Assert.assertEquals(readOutput(true).trim(), expected);
    }

    @Test(description = "test method for saving results to file when no directory is provided")
    void testSaveToDirectory() throws IOException {
        List<Issue> issues = new ArrayList<>();
        Project project = ProjectLoader.load(validBalProject).project();
        Path resultsFile = ScanUtils.saveToDirectory(issues, project, null);
        String result = Files.readString(resultsFile, StandardCharsets.UTF_8)
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        String expected = "[]";
        Assert.assertEquals(result, expected);
    }

    @Test(description = "test method for saving results to file when directory is provided")
    void testSaveToProvidedDirectory() throws IOException {
        List<Issue> issues = new ArrayList<>();
        Project project = ProjectLoader.load(validBalProject).project();
        Path resultsFile = ScanUtils.saveToDirectory(issues, project, RESULTS_DIRECTORY);
        String result = Files.readString(resultsFile, StandardCharsets.UTF_8)
                .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        String expected = "[]";
        Assert.assertEquals(result, expected);
    }

    @Test(description = "test the JSON and SARIF reports fail with an error when they cannot be written")
    void testSaveToDirectoryFailsToWriteReport() throws IOException {
        Project project = ProjectLoader.load(validBalProject).project();
        Path reportDirectory = validBalProject.resolve(UNWRITABLE_RESULTS_DIRECTORY).resolve("report");
        Files.createDirectories(reportDirectory.resolve(Constants.RESULTS_JSON_FILE));
        Files.createDirectories(reportDirectory.resolve(Constants.RESULTS_SARIF_FILE));

        ScanToolException jsonException = Assert.expectThrows(ScanToolException.class,
                () -> ScanUtils.saveToDirectory(List.of(), project, UNWRITABLE_RESULTS_DIRECTORY));
        Assert.assertTrue(jsonException.getMessage().startsWith(
                "failed to write the report " + Constants.RESULTS_JSON_FILE + ": "), jsonException.getMessage());
        ScanToolException sarifException = Assert.expectThrows(ScanToolException.class,
                () -> ScanUtils.saveSarifToDirectory(List.of(), project, UNWRITABLE_RESULTS_DIRECTORY));
        Assert.assertTrue(sarifException.getMessage().startsWith(
                "failed to write the report " + Constants.RESULTS_SARIF_FILE + ": "), sarifException.getMessage());
    }

    @Test(description = "test method for creating html analysis report from analysis results")
    void testGenerateScanReport() throws IOException {
        List<Issue> issues = new ArrayList<>();
        Project project = ProjectLoader.load(validBalProject).project();
        Path scanReportPath = ScanUtils.generateScanReport(issues, project, null);
        assertEmptyScanReport(scanReportPath);
    }

    @Test(description =
            "test method for creating html analysis report from analysis results when directory is provided")
    void testGenerateScanReportToProvidedDirectory() throws IOException {
        List<Issue> issues = new ArrayList<>();
        Project project = ProjectLoader.load(validBalProject).project();
        Path scanReportPath = ScanUtils.generateScanReport(issues, project, RESULTS_DIRECTORY);
        Assert.assertTrue(scanReportPath.toAbsolutePath().normalize()
                        .startsWith(validBalProject.resolve(RESULTS_DIRECTORY).toAbsolutePath().normalize()),
                "Report was not written to the provided directory: " + scanReportPath);
        assertEmptyScanReport(scanReportPath);
    }

    // Files are listed even when they have no issues, so a clean project still shows every analyzed file.
    private void assertEmptyScanReport(Path scanReportPath) throws IOException {
        JsonObject scanData = readScanReportData(scanReportPath);
        Assert.assertEquals(scanData.get("projectName").getAsString(), "valid_bal_project");
        Assert.assertEquals(scanData.get("projectVersion").getAsString(), "0.1.0");
        Assert.assertEquals(scanData.get("projectKind").getAsString(), "BUILD_PROJECT");
        JsonArray packages = scanData.getAsJsonArray("packages");
        Assert.assertEquals(packages.size(), 1);
        JsonObject scannedPackage = packages.get(0).getAsJsonObject();
        Assert.assertEquals(scannedPackage.get("org").getAsString(), "ballerina");
        Assert.assertEquals(scannedPackage.get("name").getAsString(), "valid_bal_project");
        Assert.assertEquals(scannedPackage.get("version").getAsString(), "0.1.0");
        Assert.assertEquals(scannedPackage.get("path").getAsString(), "");
        JsonArray scannedFiles = scanData.getAsJsonArray("scannedFiles");
        Assert.assertEquals(scannedFiles.size(), 1);
        JsonObject scannedFile = scannedFiles.get(0).getAsJsonObject();
        Assert.assertEquals(scannedFile.get("fileName").getAsString(), "valid_bal_project/main.bal");
        Assert.assertEquals(scannedFile.get("relativePath").getAsString(), "main.bal");
        Assert.assertEquals(scannedFile.get("packageName").getAsString(), "valid_bal_project");
        Assert.assertEquals(scannedFile.get("fileContent").getAsString(),
                Files.readString(validBalProject.resolve("main.bal"), StandardCharsets.UTF_8));
        Assert.assertTrue(scannedFile.getAsJsonArray("issues").isEmpty());
    }

    @Test(description =
            "test method for loading configurations from a Scan.toml file in a Ballerina single file project")
    void testLoadScanTomlConfigurationsForSingleFileProject() {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("single-file-project-with-config-file").resolve("main.bal");
        Project project = ProjectLoader.load(ballerinaProject).project();
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(project, printStream).orElse(null);
        System.setProperty("user.dir", userDir);
        Assert.assertNotNull(scanTomlFile);
    }

    @Test(description = "test method for loading configurations from a Scan.toml file")
    void testloadScanTomlConfigurations() {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-config-file");
        Project project = ProjectLoader.load(ballerinaProject).project();
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(project, printStream).orElse(null);
        System.setProperty("user.dir", userDir);
        Assert.assertNotNull(scanTomlFile);;
        Set<ScanTomlFile.Analyzer> analyzers = scanTomlFile.getAnalyzers();
        List<ScanTomlFile.Analyzer> analyzerList = new ArrayList<>(analyzers);
        Assert.assertEquals(analyzerList.size(), 4);
        ScanTomlFile.Analyzer analyzer = analyzerList.get(0);
        assertAnalyzer(analyzer, "exampleOrg", "example_module_static_code_analyzer", null, null);
        analyzer = analyzerList.get(1);
        assertAnalyzer(analyzer, "ballerina", "example_module_static_code_analyzer", "0.1.0", null);
        analyzer = analyzerList.get(2);
        assertAnalyzer(analyzer, "ballerinax", "example_module_static_code_analyzer", "0.1.0", LOCAL_REPOSITORY_NAME);
        Set<ScanTomlFile.RuleToFilter> rulesToInclude = scanTomlFile.getRulesToInclude();
        List<ScanTomlFile.RuleToFilter> ruleToIncludeList = new ArrayList<>(rulesToInclude);
        Assert.assertEquals(ruleToIncludeList.size(), 4);
        ScanTomlFile.RuleToFilter ruleToInclude = ruleToIncludeList.get(0);
        Assert.assertEquals(ruleToInclude.id(), "ballerina:1");
        ruleToInclude = ruleToIncludeList.get(1);
        Assert.assertEquals(ruleToInclude.id(), "exampleOrg/example_module_static_code_analyzer:1");
        ruleToInclude = ruleToIncludeList.get(2);
        Assert.assertEquals(ruleToInclude.id(), "ballerina/example_module_static_code_analyzer:1");
        ruleToInclude = ruleToIncludeList.get(3);
        Assert.assertEquals(ruleToInclude.id(), "ballerinax/example_module_static_code_analyzer:1");
        Set<ScanTomlFile.RuleToFilter> rulesToExclude = scanTomlFile.getRulesToExclude();
        Assert.assertTrue(rulesToExclude.isEmpty());
        Set<ScanTomlFile.Platform> platforms = scanTomlFile.getPlatforms();
        Assert.assertEquals(platforms.size(), 0);
    }

    @Test(description =
            "test method for loading configurations from a Scan.toml file with invalid platform JAR")
    void testloadInvalidPlatformJAR() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-invalid-platform-jar");
        Project project = ProjectLoader.load(ballerinaProject).project();
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(project, printStream).orElse(null);
        System.setProperty("user.dir", userDir);
        // The JAR is downloaded only when the platform is selected, so loading Scan.toml succeeds
        Assert.assertNotNull(scanTomlFile);
        ScanTomlFile.Platform platform = scanTomlFile.getPlatforms().iterator().next();
        Assert.assertEquals(platform.path(), "https://example.com/example-platform-analyzer-1.0.jar");
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> ScanUtils.resolvePlatformJar(platform, project.targetDir(), printStream));
        Assert.assertEquals(exception.getMessage(), "failed to download remote jar file: 'examplePlatform.jar'");
    }

    @Test(description = "test a platform path that is neither a file nor a URL fails only when the platform is used")
    void testloadInvalidPlatformScanTomlConfigurations() {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-invalid-platform-config-file");
        Project project = ProjectLoader.load(ballerinaProject).project();
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(project, printStream).orElse(null);
        Assert.assertNotNull(scanTomlFile);
        ScanTomlFile.Platform platform = scanTomlFile.getPlatforms().iterator().next();
        String jarPath = ballerinaProject.toAbsolutePath().resolve("www.example.com/example-platform-analyzer-1.0.jar")
                .normalize().toString();
        Assert.assertEquals(platform.path(), jarPath);
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> ScanUtils.resolvePlatformJar(platform, project.targetDir(), printStream));
        Assert.assertEquals(exception.getMessage(), DiagnosticLog.error(DiagnosticCode.PLATFORM_FILE_NOT_FOUND,
                "examplePlatform", "path", jarPath));
    }

    @Test(description =
            "test method for loading configurations from a Scan.toml file with invalid Ballerina.toml configuration")
    void testloadScanTomlConfigurationsWithInvalidBallerinaTomlConfiguration() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-invalid-file-configuration");
        Project project = ProjectLoader.load(ballerinaProject).project();
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(project, printStream).orElse(null);
        System.setProperty("user.dir", userDir);
        Assert.assertNull(scanTomlFile);
        String expected = DiagnosticLog.error(DiagnosticCode.MISSING_CONFIG_FIELD);
        Assert.assertEquals(readOutput(true).trim(), expected);
    }

    @Test(description = "test method for loading a Scan.toml file with a suppression setting that is not a boolean")
    void testLoadScanTomlConfigurationsWithNonBooleanSuppressionSetting() {
        assertSuppressionError("bal-project-with-invalid-suppression-settings", "Scan.toml:2:17: error: "
                + DiagnosticLog.error(DiagnosticCode.INVALID_SUPPRESSION_SETTING, "requireReason"));
    }

    @Test(description = "test method for loading a Scan.toml file whose suppression settings are not a table")
    void testLoadScanTomlConfigurationsWithSuppressionTableArray() {
        assertSuppressionError("bal-project-with-suppression-table-array", "Scan.toml:1:1: error: "
                + DiagnosticLog.error(DiagnosticCode.INVALID_SUPPRESSION_TABLE));
    }

    @Test(description = "test method for loading a Scan.toml file with an unknown suppression setting")
    void testLoadScanTomlConfigurationsWithUnknownSuppressionSetting() {
        assertSuppressionError("bal-project-with-unknown-suppression-setting", "Scan.toml:2:1: error: "
                + DiagnosticLog.error(DiagnosticCode.UNKNOWN_SUPPRESSION_SETTING, "requireReasons"));
    }

    // bal scan reports the error at its position with the other errors of the file, and the editor ignores it
    private void assertSuppressionError(String projectName, String expectedError) {
        Path ballerinaProject = testResources.resolve("test-resources").resolve(projectName);
        Project project = ProjectLoader.load(ballerinaProject).project();
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> ScanUtils.readScanTomlConfigurations(project, printStream));
        Assert.assertEquals(exception.getMessage(),
                DiagnosticLog.error(DiagnosticCode.CONFIG_FILE_HAS_ERRORS, "Scan.toml", 1));
        Assert.assertEquals(exception.diagnostics(), List.of(expectedError));
        Assert.assertTrue(ScanUtils.loadScanTomlConfigurations(project, printStream).isPresent());
    }

    @Test(description = "test method for loading configurations from an external configuration file")
    void testloadExternalScanTomlConfigurations() {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-external-config-file");
        Project project = ProjectLoader.load(ballerinaProject).project();
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(project, printStream).orElse(null);
        System.setProperty("user.dir", userDir);
        Assert.assertNotNull(scanTomlFile);
        Set<ScanTomlFile.Analyzer> analyzers = scanTomlFile.getAnalyzers();
        List<ScanTomlFile.Analyzer> analyzerList = new ArrayList<>(analyzers);
        Assert.assertEquals(analyzerList.size(), 4);
        ScanTomlFile.Analyzer analyzer = analyzerList.get(0);
        assertAnalyzer(analyzer, "exampleOrg", "example_module_static_code_analyzer", null, null);
        analyzer = analyzerList.get(1);
        assertAnalyzer(analyzer, "ballerina", "example_module_static_code_analyzer", "0.1.0", null);
        analyzer = analyzerList.get(2);
        assertAnalyzer(analyzer, "ballerinax", "example_module_static_code_analyzer", "0.1.0", LOCAL_REPOSITORY_NAME);
        Set<ScanTomlFile.RuleToFilter> rulesToInclude = scanTomlFile.getRulesToInclude();
        List<ScanTomlFile.RuleToFilter> ruleToIncludeList = new ArrayList<>(rulesToInclude);
        Assert.assertEquals(ruleToIncludeList.size(), 4);
        ScanTomlFile.RuleToFilter ruleToInclude = ruleToIncludeList.get(0);
        Assert.assertEquals(ruleToInclude.id(), "ballerina:1");
        ruleToInclude = ruleToIncludeList.get(1);
        Assert.assertEquals(ruleToInclude.id(), "exampleOrg/example_module_static_code_analyzer:1");
        ruleToInclude = ruleToIncludeList.get(2);
        Assert.assertEquals(ruleToInclude.id(), "ballerina/example_module_static_code_analyzer:1");
        ruleToInclude = ruleToIncludeList.get(3);
        Assert.assertEquals(ruleToInclude.id(), "ballerinax/example_module_static_code_analyzer:1");
        Set<ScanTomlFile.RuleToFilter> rulesToExclude = scanTomlFile.getRulesToExclude();
        List<ScanTomlFile.RuleToFilter> ruleToExcludeList = new ArrayList<>(rulesToExclude);
        Assert.assertEquals(ruleToExcludeList.size(), 1);
        ScanTomlFile.RuleToFilter ruleToExclude = ruleToExcludeList.get(0);
        Assert.assertEquals(ruleToExclude.id(), "ballerina:1");
        Set<ScanTomlFile.Platform> platforms = scanTomlFile.getPlatforms();
        Assert.assertEquals(platforms.size(), 0);
    }

    @Test(description = "test method for loading configurations from an invalid external configuration file")
    void testloadInvalidExternalScanTomlConfigurations() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-invalid-external-config-file");
        Project project = ProjectLoader.load(ballerinaProject).project();
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(project, printStream).orElse(null);
        System.setProperty("user.dir", userDir);
        String expected = DiagnosticLog.error(DiagnosticCode.LOADING_REMOTE_CONFIG_FILE, "no protocol: ./Config.toml");
        Assert.assertNull(scanTomlFile);
        Assert.assertEquals(readOutput(true).trim(), expected);
    }

    @Test(enabled = false, // the remote toml location is not available due to the missing bot account
            description = "test method for loading configurations from a remote configuration file")
    void testLoadRemoteScanTomlConfigurations() {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-remote-config-file");
        Project project = ProjectLoader.load(ballerinaProject).project();
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(project, printStream).orElse(null);
        System.setProperty("user.dir", userDir);
        Assert.assertNotNull(scanTomlFile);
        Set<ScanTomlFile.Analyzer> analyzers = scanTomlFile.getAnalyzers();
        List<ScanTomlFile.Analyzer> analyzerList = new ArrayList<>(analyzers);
        Assert.assertEquals(analyzerList.size(), 4);
        ScanTomlFile.Analyzer analyzer = analyzerList.get(0);
        assertAnalyzer(analyzer, "exampleOrg", "example_module_static_code_analyzer", null, null);
        analyzer = analyzerList.get(1);
        assertAnalyzer(analyzer, "ballerina", "example_module_static_code_analyzer", "0.1.0", null);
        analyzer = analyzerList.get(2);
        assertAnalyzer(analyzer, "ballerinax", "example_module_static_code_analyzer", "0.1.0", LOCAL_REPOSITORY_NAME);
        Set<ScanTomlFile.RuleToFilter> rulesToInclude = scanTomlFile.getRulesToInclude();
        List<ScanTomlFile.RuleToFilter> ruleToIncludeList = new ArrayList<>(rulesToInclude);
        Assert.assertEquals(ruleToIncludeList.size(), 4);
        ScanTomlFile.RuleToFilter ruleToInclude = ruleToIncludeList.get(0);
        Assert.assertEquals(ruleToInclude.id(), "ballerina:1");
        ruleToInclude = ruleToIncludeList.get(1);
        Assert.assertEquals(ruleToInclude.id(), "exampleOrg/example_module_static_code_analyzer:1");
        ruleToInclude = ruleToIncludeList.get(2);
        Assert.assertEquals(ruleToInclude.id(), "ballerina/example_module_static_code_analyzer:1");
        ruleToInclude = ruleToIncludeList.get(3);
        Assert.assertEquals(ruleToInclude.id(), "ballerinax/example_module_static_code_analyzer:1");
        Set<ScanTomlFile.RuleToFilter> rulesToExclude = scanTomlFile.getRulesToExclude();
        List<ScanTomlFile.RuleToFilter> ruleToExcludeList = new ArrayList<>(rulesToExclude);
        Assert.assertEquals(ruleToExcludeList.size(), 1);
        ScanTomlFile.RuleToFilter ruleToExclude = ruleToExcludeList.get(0);
        Assert.assertEquals(ruleToExclude.id(), "ballerina:1");
        Set<ScanTomlFile.Platform> platforms = scanTomlFile.getPlatforms();
        Assert.assertEquals(platforms.size(), 0);
    }

    @Test(description = "test method for loading configurations from an invalid remote configuration file")
    void testLoadInvalidRemoteScanTomlConfigurations() throws IOException {
        Path ballerinaProject = testResources.resolve("test-resources")
                .resolve("bal-project-with-invalid-remote-config-file");
        Project project = ProjectLoader.load(ballerinaProject).project();
        System.setProperty("user.dir", ballerinaProject.toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(project, printStream).orElse(null);
        System.setProperty("user.dir", userDir);
        String expected = DiagnosticLog.error(DiagnosticCode.LOADING_REMOTE_CONFIG_FILE,
                "no protocol: www.example.com/Config.toml");
        Assert.assertNull(scanTomlFile);
        Assert.assertEquals(readOutput(true).trim(), expected);
    }

    @Test(description = "test items are joined as a list in prose")
    void testJoinWith() {
        Assert.assertEquals(ScanUtils.joinWith(List.of(), "and"), "");
        Assert.assertEquals(ScanUtils.joinWith(List.of("a"), "and"), "a");
        Assert.assertEquals(ScanUtils.joinWith(List.of("a", "b"), "and"), "a and b");
        Assert.assertEquals(ScanUtils.joinWith(List.of("a", "b", "c"), "or"), "a, b or c");
    }

    @Test(description = "test a package whose Dependencies.toml locks every dependency can be scanned")
    void testRequireLockedDependenciesWithLockedPackage() throws IOException {
        Path root = Files.createTempDirectory("locked-dependencies");
        try {
            ScanUtils.requireLockedDependencies(loadLocked(LockedPackages.create(root, "locked", true)));
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test a package that uses a dependency its Dependencies.toml does not lock is not scanned, "
            + "and every such dependency is named")
    void testRequireLockedDependenciesWithUnlockedDependencies() throws IOException {
        Path root = Files.createTempDirectory("unlocked-dependencies");
        try {
            Path pkg = LockedPackages.create(root, "unlocked", false);
            Files.writeString(pkg.resolve("main.bal"), """
                    import ballerina/lang.array;
                    import ballerina/lang.regexp;

                    public function main() returns error? {
                        _ = check regexp:fromString("a");
                        _ = array:length([1]);
                    }
                    """);
            String dependenciesToml = Files.readString(pkg.resolve("Dependencies.toml"));

            // lang.array brings its own dependencies, which Dependencies.toml does not lock either
            assertOutdated(loadLocked(pkg), "demo/unlocked", "does not lock 'ballerina/lang.__internal', "
                    + "'ballerina/lang.array', 'ballerina/lang.object' and 'ballerina/lang.regexp'");
            Assert.assertEquals(Files.readString(pkg.resolve("Dependencies.toml")), dependenciesToml);
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test a package that imports a dependency its Dependencies.toml locks as a transitive "
            + "dependency is not scanned, since bal build would look for a newer version of it")
    void testRequireLockedDependenciesWithTransitiveLock() throws IOException {
        Path root = Files.createTempDirectory("transitive-lock");
        try {
            Path pkg = LockedPackages.create(root, "transitive", true);
            String dependenciesToml = editDependenciesToml(pkg, LockedPackages.ROOT_IMPORTS, "");

            assertOutdated(loadLocked(pkg), "demo/transitive", "locks 'ballerina/lang.regexp' as a transitive "
                    + "dependency although the package imports it");
            Assert.assertEquals(Files.readString(pkg.resolve("Dependencies.toml")), dependenciesToml);
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test every direct import locked as a transitive dependency is named")
    void testRequireLockedDependenciesWithTransitiveLocks() throws IOException {
        Path root = Files.createTempDirectory("transitive-locks");
        try {
            Path pkg = LockedPackages.create(root, "transitive", true);
            Files.writeString(pkg.resolve("main.bal"), """
                    import ballerina/lang.array;
                    import ballerina/lang.regexp;

                    public function main() returns error? {
                        _ = check regexp:fromString("a");
                        _ = array:length([1]);
                    }
                    """);
            lockDependencies(pkg);
            // Drops the direct dependencies from the entry of the package, as bal build wrote it before the imports
            Path dependenciesToml = pkg.resolve("Dependencies.toml");
            String locked = Files.readString(dependenciesToml);
            String transitive = locked.replaceFirst(
                    "(name = \"transitive\"\nversion = \"0.1.0\"\n)dependencies = \\[[^\\]]*\\]\n", "$1");
            Assert.assertNotEquals(transitive, locked);
            Files.writeString(dependenciesToml, transitive);

            assertOutdated(loadLocked(pkg), "demo/transitive", "locks 'ballerina/lang.array' and "
                    + "'ballerina/lang.regexp' as transitive dependencies although the package imports them");
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test a package whose dependency resolves to another major version than the locked one is not "
            + "scanned")
    void testRequireLockedDependenciesWithOtherVersion() throws IOException {
        Path root = Files.createTempDirectory("other-version");
        try {
            Path pkg = LockedPackages.create(root, "versioned", true);
            editDependenciesToml(pkg, "name = \"lang.regexp\"\nversion = \"0.0.0\"",
                    "name = \"lang.regexp\"\nversion = \"1.0.0\"");

            assertOutdated(loadLocked(pkg), "demo/versioned",
                    "locks 'ballerina/lang.regexp' at version 1.0.0 instead of 0.0.0");
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test a package whose dependency resolves to an older version of the same major than the "
            + "locked one is scanned, as HARD locking can resolve one that bal build does not write",
            dataProvider = "olderLockedVersions")
    void testRequireLockedDependenciesWithOlderResolvedVersion(String lockedVersion) throws IOException {
        Path root = Files.createTempDirectory("older-version");
        try {
            Path pkg = LockedPackages.create(root, "older", true);
            editDependenciesToml(pkg, "name = \"lang.regexp\"\nversion = \"0.0.0\"",
                    "name = \"lang.regexp\"\nversion = \"" + lockedVersion + "\"");

            ScanUtils.requireLockedDependencies(loadLocked(pkg));
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @DataProvider
    Object[][] olderLockedVersions() {
        // A newer patch, and a newer minor, which is an incompatible version of an initial 0.x release
        return new Object[][]{{"0.0.1"}, {"0.1.0"}};
    }

    @Test(description = "test a package that uses a dependency from its sources that its Dependencies.toml locks for "
            + "tests only is not scanned")
    void testRequireLockedDependenciesWithOtherScope() throws IOException {
        Path root = Files.createTempDirectory("other-scope");
        try {
            Path pkg = LockedPackages.create(root, "scoped", true);
            editDependenciesToml(pkg, "name = \"lang.regexp\"\nversion = \"0.0.0\"\n",
                    "name = \"lang.regexp\"\nversion = \"0.0.0\"\nscope = \"testOnly\"\n");

            assertOutdated(loadLocked(pkg), "demo/scoped",
                    "locks 'ballerina/lang.regexp' with scope 'testOnly' instead of 'default'");
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test a package that Dependencies.toml does not lock itself, as after the package is renamed, "
            + "is not scanned, without naming its imports")
    void testRequireLockedDependenciesWithRenamedPackage() throws IOException {
        Path root = Files.createTempDirectory("renamed-package");
        try {
            Path pkg = LockedPackages.create(root, "renamed", true);
            editDependenciesToml(pkg, "org = \"demo\"\nname = \"renamed\"", "org = \"demo\"\nname = \"original\"");

            assertOutdated(loadLocked(pkg), "demo/renamed", "does not lock the package itself");
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test each difference between the resolved dependencies and Dependencies.toml is named")
    void testRequireLockedDependenciesWithSeveralChanges() throws IOException {
        Path root = Files.createTempDirectory("several-changes");
        try {
            Path pkg = LockedPackages.create(root, "changed", true);
            Files.writeString(pkg.resolve("main.bal"), """
                    import ballerina/lang.array;
                    import ballerina/lang.regexp;

                    public function main() returns error? {
                        _ = check regexp:fromString("a");
                        _ = array:length([1]);
                    }
                    """);
            editDependenciesToml(pkg, "name = \"lang.regexp\"\nversion = \"0.0.0\"",
                    "name = \"lang.regexp\"\nversion = \"1.0.0\"");
            editDependenciesToml(pkg, LockedPackages.ROOT_IMPORTS, "");

            assertOutdated(loadLocked(pkg), "demo/changed", "does not lock 'ballerina/lang.__internal', "
                    + "'ballerina/lang.array' and 'ballerina/lang.object', locks 'ballerina/lang.regexp' as a "
                    + "transitive dependency although the package imports it and locks 'ballerina/lang.regexp' at "
                    + "version 1.0.0 instead of 0.0.0");
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test a workspace fails on the package whose Dependencies.toml does not lock a dependency")
    void testRequireLockedDependenciesInWorkspace() throws IOException {
        Path root = Files.createTempDirectory("unlocked-workspace");
        try {
            Files.writeString(root.resolve("Ballerina.toml"), """
                    [workspace]
                    packages = ["locked", "unlocked"]
                    """);
            LockedPackages.create(root, "locked", true);
            LockedPackages.create(root, "unlocked", false);

            assertOutdated(loadLocked(root), "demo/unlocked", "does not lock 'ballerina/lang.regexp'");
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    @Test(description = "test a workspace package that imports another package of the workspace, which "
            + "Dependencies.toml does not lock, can be scanned")
    void testRequireLockedDependenciesWithWorkspacePackageImport() throws IOException {
        Path root = Files.createTempDirectory("workspace-sibling");
        try {
            Files.writeString(root.resolve("Ballerina.toml"), """
                    [workspace]
                    packages = ["locked", "user"]
                    """);
            LockedPackages.create(root, "locked", true);
            Path user = LockedPackages.create(root, "user", true);
            Files.writeString(user.resolve("main.bal"), """
                    import demo/locked as _;
                    import ballerina/lang.regexp;

                    public function main() returns error? {
                        _ = check regexp:fromString("a");
                    }
                    """);

            ScanUtils.requireLockedDependencies(loadLocked(root));
        } finally {
            ProjectUtils.deleteDirectory(root);
        }
    }

    // Replaces a part of the Dependencies.toml of a package, and returns the new content
    private static String editDependenciesToml(Path pkg, String target, String replacement) throws IOException {
        Path dependenciesToml = pkg.resolve("Dependencies.toml");
        String content = Files.readString(dependenciesToml);
        Assert.assertTrue(content.contains(target), content);
        String edited = content.replace(target, replacement);
        Files.writeString(dependenciesToml, edited);
        return edited;
    }

    private static Project loadLocked(Path path) {
        return ProjectLoader.load(path, BuildOptions.builder().setLockingMode(PackageLockingMode.HARD).build())
                .project();
    }

    private static void assertOutdated(Project project, String packageName, String dependencies) {
        try {
            ScanUtils.requireLockedDependencies(project);
            Assert.fail("expected the scan to fail for " + packageName);
        } catch (BLauncherException ex) {
            Assert.assertEquals(ex.getMessages(), List.of("error: " + DiagnosticLog.error(
                    DiagnosticCode.OUTDATED_DEPENDENCIES_TOML, packageName, dependencies)));
        }
    }

    private void assertAnalyzer(ScanTomlFile.Analyzer analyzer, String org, String name, String version,
                                String repository) {
        Assert.assertEquals(analyzer.org(), org);
        Assert.assertEquals(analyzer.name(), name);
        Assert.assertEquals(analyzer.version(), version);
        Assert.assertEquals(analyzer.repository(), repository);
    }

    @Test(description = "A document of a package is named with its module, and a single file with its file name")
    void testReportFileName() {
        Package currentPackage = ProjectLoader.load(testResources.resolve("test-resources")
                .resolve("bal-project-with-secret-tracing")).project().currentPackage();
        Set<String> names = new TreeSet<>();
        currentPackage.moduleIds().forEach(moduleId -> {
            Module module = currentPackage.module(moduleId);
            module.documentIds().forEach(documentId -> {
                Document document = module.document(documentId);
                Assert.assertEquals(ReporterImpl.reportFileName(document), ScanUtils.getReportFileName(document));
                names.add(ScanUtils.getReportFileName(document));
            });
        });
        Assert.assertEquals(names, Set.of("secret_tracing/main.bal", "secret_tracing/rotation.bal",
                "secret_tracing.vault/vault.bal"));

        Package singleFile = ProjectLoader.load(testResources.resolve("test-resources")
                .resolve("valid-single-file-project").resolve("main.bal")).project().currentPackage();
        Module module = singleFile.getDefaultModule();
        Document document = module.document(module.documentIds().iterator().next());
        Assert.assertEquals(ScanUtils.getReportFileName(document), "main.bal");
    }

    @Test(description = "A URL with characters a URI does not allow is encoded, and the escapes it has are kept")
    void testToUrl() throws MalformedURLException {
        Assert.assertEquals(ScanUtils.toUrl("https://example.com/My%20Dir/Scan Configs/Scan.toml").toString(),
                "https://example.com/My%20Dir/Scan%20Configs/Scan.toml");
        Assert.assertEquals(ScanUtils.toUrl("https://example.com/configs/Scan.toml").toString(),
                "https://example.com/configs/Scan.toml");
        Assert.assertEquals(ScanUtils.toUrl("https://example.com/plugins/plugin[1].jar").toString(),
                "https://example.com/plugins/plugin%5B1%5D.jar");
        Assert.assertEquals(ScanUtils.toUrl("http://[::1]:8080/my plugins/plugin.jar").toString(),
                "http://[::1]:8080/my%20plugins/plugin.jar");
        Assert.expectThrows(MalformedURLException.class, () -> ScanUtils.toUrl("configs/Scan.toml"));
    }
}
