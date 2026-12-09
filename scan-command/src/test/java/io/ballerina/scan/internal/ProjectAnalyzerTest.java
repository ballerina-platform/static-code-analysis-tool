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

import io.ballerina.projects.BallerinaToml;
import io.ballerina.projects.Document;
import io.ballerina.projects.DocumentId;
import io.ballerina.projects.Module;
import io.ballerina.projects.Project;
import io.ballerina.projects.directory.ProjectLoader;
import io.ballerina.scan.BaseTest;
import io.ballerina.scan.Issue;
import io.ballerina.scan.Reporter;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.ScannerContext;
import io.ballerina.scan.Source;
import io.ballerina.scan.utils.ScanTomlFile;
import io.ballerina.scan.utils.ScanToolException;
import io.ballerina.scan.utils.ScanUtils;
import io.ballerina.tools.diagnostics.Diagnostic;
import io.ballerina.tools.diagnostics.Location;
import io.ballerina.tools.text.LineRange;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static io.ballerina.scan.TestConstants.LINUX_LINE_SEPARATOR;
import static io.ballerina.scan.TestConstants.WINDOWS_LINE_SEPARATOR;
import static io.ballerina.scan.utils.Constants.IMPORT_GENERATOR_FILE;

/**
 * Project analyzer tests.
 *
 * @since 0.1.0
 */
public class ProjectAnalyzerTest extends BaseTest {
    private final Project project = ProjectLoader.load(testResources.resolve("test-resources")
            .resolve("bal-project-with-config-file")).project();
    private ProjectAnalyzer projectAnalyzer = null;
    private ScanTomlFile scanTomlFile = null;

    @BeforeMethod
    void initializeMethod() {
        System.setProperty("user.dir", project.sourceRoot().toString());
        Optional<ScanTomlFile> loaded = ScanUtils.loadScanTomlConfigurations(project, printStream);
        System.setProperty("user.dir", userDir);
        if (loaded.isEmpty()) {
            throw new IllegalStateException("Failed to load scan toml file!");
        }
        scanTomlFile = loaded.get();
        projectAnalyzer = new ProjectAnalyzer(project, scanTomlFile);
    }

    @Test(description = "Test analyzing project with core analyzer")
    void testAnalyzingProjectWithCoreAnalyzer() {
        List<Issue> issues = projectAnalyzer.analyze(List.of(CoreRule.AVOID_CHECKPANIC.rule()));
        Assert.assertEquals(issues.size(), 1);
        Issue issue = issues.get(0);
        Assert.assertEquals(issue.source(), Source.BUILT_IN);
        LineRange location = issue.location().lineRange();
        Assert.assertEquals(location.fileName(), "main.bal");
        Assert.assertEquals(location.startLine().line(), 20);
        Assert.assertEquals(location.startLine().offset(), 17);
        Assert.assertEquals(location.endLine().line(), 20);
        Assert.assertEquals(location.endLine().offset(), 39);
        Rule rule = issue.rule();
        Assert.assertEquals(rule.id(), "ballerina:1");
        Assert.assertEquals(rule.numericId(), 1);
        Assert.assertEquals(rule.name(), "\"checkpanic\" should not be used");
        Assert.assertEquals(rule.kind(), RuleKind.CODE_SMELL);
    }

    @Test(description = "Test analyzing project with external analyzers")
    void testAnalyzingProjectWithExternalAnalyzers() {
        Map<String, List<Rule>> externalAnalyzers = projectAnalyzer.getExternalAnalyzers();
        Assert.assertFalse(externalAnalyzers.isEmpty());
        List<Issue> issues = projectAnalyzer.runExternalAnalyzers(externalAnalyzers);
        Assert.assertEquals(issues.size(), 3);

        assertIssue(issues.get(0), "main.bal", 16, 0, 21, 1, Source.BUILT_IN,
                "ballerina/example_module_static_code_analyzer:1", 1, "rule 1",
                RuleKind.CODE_SMELL);
        assertIssue(issues.get(1), "main.bal", 16, 0, 21, 1, Source.EXTERNAL,
                "exampleOrg/example_module_static_code_analyzer:1", 1, "rule 1",
                RuleKind.CODE_SMELL);
        assertIssue(issues.get(2), "main.bal", 16, 0, 21, 1, Source.BUILT_IN,
                "ballerinax/example_module_static_code_analyzer:1", 1, "rule 1",
                RuleKind.CODE_SMELL);
        Module defaultModule = project.currentPackage().getDefaultModule();
        Document document = null;
        for (DocumentId documentId : defaultModule.documentIds()) {
            document = defaultModule.document(documentId);
            if (!document.name().equals("main.bal")) {
                break;
            }
        }
        Assert.assertNotNull(document);
        String result = document.textDocument().toString().replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        Assert.assertTrue(result.contains("import exampleOrg/example_module_static_code_analyzer as _;"));
        Assert.assertTrue(result.contains("import ballerina/example_module_static_code_analyzer as _;"));
        Assert.assertTrue(result.contains("import ballerinax/example_module_static_code_analyzer as _;"));
        BallerinaToml ballerinaToml = project.currentPackage().ballerinaToml().orElse(null);
        if (ballerinaToml != null) {
            result = ballerinaToml.tomlDocument().textDocument().toString()
                    .replace(WINDOWS_LINE_SEPARATOR, LINUX_LINE_SEPARATOR);
        }
        Assert.assertTrue(result.contains("""
                [[dependency]]
                org = 'ballerina'
                name = 'example_module_static_code_analyzer'
                version = '0.1.0'
                """));
        Assert.assertTrue(result.contains("""
                [[dependency]]
                org = 'ballerinax'
                name = 'example_module_static_code_analyzer'
                version = '0.1.0'
                repository = 'local'
                """));
    }

    @Test(description = "Test external analyzers report through a context whose Reporter is not the scan tool's own")
    void testExternalAnalyzersWithAnyReporter() {
        List<String> received = new ArrayList<>();
        Reporter reporter = new Reporter() {
            @Override
            public void reportIssue(Document reportedDocument, Location location, int ruleId) {
                received.add(reportedDocument.name() + ":" + ruleId);
            }

            @Override
            public void reportIssue(Document reportedDocument, Location location, Rule rule) {
                received.add(reportedDocument.name() + ":" + rule.id());
            }
        };
        Map<String, Object> userData = new HashMap<>();
        // A project of its own, as the other tests add the analyzer imports to the shared one
        Project ownProject = ProjectLoader.load(project.sourceRoot()).project();
        ProjectAnalyzer analyzer = new ProjectAnalyzer(ownProject, scanTomlFile) {
            @Override
            protected ScannerContext getScannerContext(List<Rule> rules) {
                return new ScannerContext() {
                    @Override
                    public Reporter getReporter() {
                        return reporter;
                    }

                    @Override
                    public Map<String, Object> userData() {
                        return userData;
                    }
                };
            }
        };
        List<Issue> issues = analyzer.runExternalAnalyzers(analyzer.getExternalAnalyzers());
        Assert.assertEquals(issues.stream().map(issue -> issue.rule().id()).sorted().toList(), List.of(
                "ballerina/example_module_static_code_analyzer:1", "ballerinax/example_module_static_code_analyzer:1",
                "exampleOrg/example_module_static_code_analyzer:1"));
        // Every report also reaches the context's own reporter, including those in the generated import document
        // that the scan leaves out
        Assert.assertEquals(received.stream().filter(report -> report.startsWith("main.bal:")).count(), 3,
                received.toString());
        Assert.assertEquals(received.stream().filter(report -> report.startsWith(IMPORT_GENERATOR_FILE)).count(), 3,
                received.toString());
    }

    private void assertIssue(Issue issue, String fileName, int startLine, int startOffset, int endLine,
                             int endOffset, Source source, String id, int numericId, String description,
                             RuleKind kind) {
        Assert.assertEquals(issue.source(), source);
        LineRange location = issue.location().lineRange();
        Assert.assertEquals(location.fileName(), fileName);
        Assert.assertEquals(location.startLine().line(), startLine);
        Assert.assertEquals(location.startLine().offset(), startOffset);
        Assert.assertEquals(location.endLine().line(), endLine);
        Assert.assertEquals(location.endLine().offset(), endOffset);
        Rule rule = issue.rule();
        Assert.assertEquals(rule.id(), id);
        Assert.assertEquals(rule.numericId(), numericId);
        Assert.assertEquals(rule.description(), description);
        Assert.assertEquals(rule.kind(), kind);
    }

    @Test(description = "Test analyzing project with invalid external analyzer rules.json configurations")
    void testAnalyzingProjectWithInvalidExternalAnalyzerRules() throws IOException {
        Project invalidProject = ProjectLoader.load(testResources.resolve("test-resources")
                .resolve("bal-project-with-invalid-external-analyzer-rules")).project();
        System.setProperty("user.dir", invalidProject.sourceRoot().toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(invalidProject, printStream)
                .orElse(null);
        Assert.assertNotNull(scanTomlFile);
        System.setProperty("user.dir", userDir);
        projectAnalyzer = new ProjectAnalyzer(invalidProject, scanTomlFile);
        Map<String, List<Rule>> externalAnalyzers = null;
        String result = null;
        try {
            externalAnalyzers = projectAnalyzer.getExternalAnalyzers();
        } catch (ScanToolException ex) {
            result = ex.getMessage();
        }
        Assert.assertNull(externalAnalyzers);
        String expected = getExpectedOutput("invalid-json-format-for-rules.txt");
        Assert.assertEquals(result, expected);
    }

    @Test(description = "Test analyzing project with invalid external analyzer rule format")
    void testAnalyzingProjectWithInvalidExternalAnalyzerRuleFormat() throws IOException {
        Project invalidProject = ProjectLoader.load(testResources.resolve("test-resources")
                .resolve("bal-project-with-invalid-external-analyzer-rule-format")).project();
        System.setProperty("user.dir", invalidProject.sourceRoot().toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(invalidProject, printStream)
                .orElse(null);
        Assert.assertNotNull(scanTomlFile);
        System.setProperty("user.dir", userDir);
        projectAnalyzer = new ProjectAnalyzer(invalidProject, scanTomlFile);
        Map<String, List<Rule>> externalAnalyzers = null;
        String result = null;
        try {
            externalAnalyzers = projectAnalyzer.getExternalAnalyzers();
        } catch (ScanToolException ex) {
            result = ex.getMessage();
        }
        Assert.assertNull(externalAnalyzers);
        String expected = getExpectedOutput("invalid-json-rule-format.txt");
        Assert.assertEquals(result, expected);
    }

    @Test(description = "Test analyzing project with invalid external analyzer rule kind")
    void testAnalyzingProjectWithInvalidExternalAnalyzerRuleKind() throws IOException {
        Project invalidProject = ProjectLoader.load(testResources.resolve("test-resources")
                .resolve("bal-project-with-invalid-external-analyzer-rule-kind")).project();
        System.setProperty("user.dir", invalidProject.sourceRoot().toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(invalidProject, printStream)
                .orElse(null);
        Assert.assertNotNull(scanTomlFile);
        System.setProperty("user.dir", userDir);
        projectAnalyzer = new ProjectAnalyzer(invalidProject, scanTomlFile);
        Map<String, List<Rule>> externalAnalyzers = null;
        String result = null;
        try {
            externalAnalyzers = projectAnalyzer.getExternalAnalyzers();
        } catch (ScanToolException ex) {
            result = ex.getMessage();
        }
        Assert.assertNull(externalAnalyzers);
        String expected = getExpectedOutput("invalid-json-rule-kind.txt");
        Assert.assertEquals(result, expected);
    }

    @Test(description = "Test getting compilation errors for a project without compilation errors")
    void testGetCompilationErrorsWhenProjectHasNoErrors() throws IOException {
        Project validProject = ProjectLoader.load(testResources.resolve("test-resources")
                .resolve("valid-bal-project")).project();
        System.setProperty("user.dir", validProject.sourceRoot().toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(validProject, printStream)
                .orElse(null);
        Assert.assertNotNull(scanTomlFile);
        System.setProperty("user.dir", userDir);
        projectAnalyzer = new ProjectAnalyzer(validProject, scanTomlFile);
        List<Diagnostic> compilationErrors = projectAnalyzer.getCompilationErrors();
        Assert.assertTrue(compilationErrors.isEmpty());
    }

    @Test(description = "Test getting compilation errors for a project with compilation errors")
    void testGetCompilationErrorsWhenProjectHasErrors() throws IOException {
        Project invalidProject = ProjectLoader.load(testResources.resolve("test-resources")
                .resolve("bal-project-with-compilation-errors")).project();
        System.setProperty("user.dir", invalidProject.sourceRoot().toString());
        ScanTomlFile scanTomlFile = ScanUtils.loadScanTomlConfigurations(invalidProject, printStream)
                .orElse(null);
        Assert.assertNotNull(scanTomlFile);
        System.setProperty("user.dir", userDir);
        projectAnalyzer = new ProjectAnalyzer(invalidProject, scanTomlFile);
        List<Diagnostic> compilationErrors = projectAnalyzer.getCompilationErrors();
        Assert.assertEquals(compilationErrors.size(), 1);
        Assert.assertEquals(compilationErrors.get(0).location().lineRange().fileName(), "main.bal");
    }

    @Test(description = "test a resolution diagnostic names an analyzer only by its whole version, and a module "
            + "analyzer by its package")
    void testResolutionDiagnosticNamesAnalyzer() {
        String message = "Dependency version (1.0.0-alpha) cannot be found in the local repository. org: `myorg` "
                + "name: mypkg";
        Assert.assertTrue(ProjectAnalyzer.namesAnalyzer(message,
                new ScanTomlFile.Analyzer("myorg", "mypkg", "1.0.0-alpha", "local")));
        Assert.assertFalse(ProjectAnalyzer.namesAnalyzer(message,
                new ScanTomlFile.Analyzer("myorg", "mypkg", "1.0.0", "local")));
        Assert.assertTrue(ProjectAnalyzer.namesAnalyzer(message,
                new ScanTomlFile.Analyzer("myorg", "mypkg.rules", "1.0.0-alpha", "local")));
        Assert.assertFalse(ProjectAnalyzer.namesAnalyzer(message,
                new ScanTomlFile.Analyzer("myorg", "mypk", "1.0.0-alpha", "local")));
    }
}
