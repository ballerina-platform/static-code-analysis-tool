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

import io.ballerina.compiler.api.SemanticModel;
import io.ballerina.projects.Document;
import io.ballerina.projects.Module;
import io.ballerina.projects.Project;
import io.ballerina.projects.directory.ProjectLoader;
import io.ballerina.scan.Issue;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.utils.ScanUtils;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

/**
 * Self assignment tests.
 *
 * @since 0.1.0
 */
public class Rule010Test extends StaticCodeAnalyzerTest {
    public static final String SELF_ASSIGNMENT = "Variables should not be assigned to themselves";

    @Test(description = "test self assignment")
    void testSelfAssignmentAnalyzer() {
        String documentName = "rule009_self_assignment.bal";
        Document document = loadDocument(documentName);
        ScannerContextImpl scannerContext = new ScannerContextImpl(List.of(CoreRule.SELF_ASSIGNMENT.rule()));
        SemanticModel semanticModel = document.module().getCompilation().getSemanticModel();
        StaticCodeAnalyzer staticCodeAnalyzer = new StaticCodeAnalyzer(document, scannerContext, semanticModel);
        staticCodeAnalyzer.analyze();
        List<Issue> issues = scannerContext.getReporter().getIssues();

        int index = 0;

        assertIssue(issueAt(issues, index++), documentName, 5, 4, 5, 10, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 6, 4, 6, 11, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 7, 4, 7, 11, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 8, 4, 8, 11, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 9, 4, 9, 11, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 10, 4, 10, 11, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 11, 4, 11, 11, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 12, 4, 12, 11, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 13, 4, 13, 12, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 14, 4, 14, 12, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 15, 4, 15, 13, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 28, 4, 28, 14, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 29, 4, 29, 15, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 30, 4, 30, 15, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 31, 4, 31, 15, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 32, 4, 32, 15, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 33, 4, 33, 15, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 34, 4, 34, 15, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 35, 4, 35, 15, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 36, 4, 36, 16, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 37, 4, 37, 16, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 38, 4, 38, 17, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 62, 4, 62, 20, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 63, 4, 63, 21, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 64, 4, 64, 21, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 65, 4, 65, 21, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 66, 4, 66, 21, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 67, 4, 67, 21, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 68, 4, 68, 21, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 69, 4, 69, 21, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 70, 4, 70, 22, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 71, 4, 71, 22, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 72, 4, 72, 23, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        Assert.assertEquals(issues.size(), index, describe(issues));

    }

    @Test(description = "test that a self-assignment on a reserved-keyword identifier written with the ' "
            + "escape (e.g. 'default) is reported with the identifier preserved literally - not HTML-escaped "
            + "(e.g. as \\u0027default) - in the JSON and SARIF snippet output")
    void testSnippetPreservesReservedKeywordIdentifier() {
        String documentName = "rule010_reserved_keyword_self_assignment.bal";
        Path documentPath = Paths.get("src", "test", "resources").resolve("test-resources").resolve("core-rules")
                .resolve(documentName);
        Project project = ProjectLoader.load(documentPath).project();
        Module defaultModule = project.currentPackage().getDefaultModule();
        Document document = defaultModule.document(defaultModule.documentIds().iterator().next());

        ScannerContextImpl scannerContext = new ScannerContextImpl(List.of(CoreRule.SELF_ASSIGNMENT.rule()));
        SemanticModel semanticModel = document.module().getCompilation().getSemanticModel();
        StaticCodeAnalyzer staticCodeAnalyzer = new StaticCodeAnalyzer(document, scannerContext, semanticModel);
        staticCodeAnalyzer.analyze();
        List<Issue> issues = scannerContext.getReporter().getIssues();

        int index = 0;
        assertIssue(issueAt(issues, index++), documentName, 2, 4, 2, 24, "ballerina:10", 10,
                SELF_ASSIGNMENT, RuleKind.CODE_SMELL);
        Assert.assertEquals(issues.size(), index, describe(issues));

        String expectedSnippet = "'default = 'default;";

        String json = ScanUtils.convertIssuesToJsonString(issues, project, Map.of());
        Assert.assertTrue(json.contains("\"snippet\": \"" + expectedSnippet + "\""),
                "expected an unescaped reserved-keyword snippet in JSON output, got: " + json);

        String sarif = ScanUtils.convertIssuesToSarifString(issues, project);
        Assert.assertTrue(sarif.contains("\"text\": \"" + expectedSnippet + "\""),
                "expected an unescaped reserved-keyword snippet in SARIF output, got: " + sarif);
    }
}
