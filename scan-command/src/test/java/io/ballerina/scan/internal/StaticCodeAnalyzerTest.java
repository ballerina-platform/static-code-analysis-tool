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

import io.ballerina.projects.Document;
import io.ballerina.projects.Module;
import io.ballerina.projects.Project;
import io.ballerina.projects.directory.ProjectLoader;
import io.ballerina.scan.BaseTest;
import io.ballerina.scan.Issue;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.Source;
import io.ballerina.tools.text.LineRange;
import org.testng.Assert;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Static code analyzer test.
 *
 * @since 0.1.0
 */
public class StaticCodeAnalyzerTest extends BaseTest {
    static List<Issue> analyze(String documentName, List<Rule> rules) {
        Module defaultModule = getModule(documentName);
        Document document = defaultModule.document(defaultModule.documentIds().iterator().next());
        ScannerContextImpl scannerContext = new ScannerContextImpl(rules);
        StaticCodeAnalyzer staticCodeAnalyzer = new StaticCodeAnalyzer(document,
                scannerContext, document.module().getCompilation().getSemanticModel());
        staticCodeAnalyzer.analyze();
        return scannerContext.getReporter().getIssues();
    }

    static Document loadDocument(String documentName) {
        Module defaultModule = getModule(documentName);
        return defaultModule.document(defaultModule.documentIds().iterator().next());
    }

    static Document loadDocument(String projectName, String documentName) {
        Module defaultModule = getModule(projectName);
        return defaultModule.documentIds().stream()
                .map(defaultModule::document)
                .filter(document -> document.name().equals(documentName))
                .findFirst()
                .orElseThrow();
    }

    private static Module getModule(String documentName) {
        Path coreRuleBalFiles = Paths.get("src", "test", "resources").resolve("test-resources").resolve("core-rules");
        Project project = ProjectLoader.load(coreRuleBalFiles.resolve(documentName)).project();
        return project.currentPackage().getDefaultModule();
    }

    /**
     * Returns the issue at an index, failing with the reported issues when there are too few of them.
     *
     * @param issues the reported issues
     * @param index  the index of the issue
     * @return the issue at the index
     */
    static Issue issueAt(List<Issue> issues, int index) {
        Assert.assertTrue(index < issues.size(),
                "expected more than " + index + " issues but found " + issues.size() + ": " + describe(issues));
        return issues.get(index);
    }

    /**
     * Describes reported issues by rule ID and location, for assertion messages.
     *
     * @param issues the reported issues
     * @return the rule ID and line range of each issue
     */
    static String describe(List<Issue> issues) {
        return issues.stream().map(issue -> {
            LineRange range = issue.location().lineRange();
            return issue.rule().id() + "@" + range.startLine().line() + ":" + range.startLine().offset() + "-"
                    + range.endLine().line() + ":" + range.endLine().offset();
        }).toList().toString();
    }

    static void assertIssue(Issue issue, String documentName, int startLine, int startOffset, int endLine,
                    int endOffset, String ruleId, int numericId, String name, RuleKind ruleKind) {
        Assert.assertEquals(issue.source(), Source.BUILT_IN);
        LineRange location = issue.location().lineRange();
        Assert.assertEquals(location.fileName(), documentName);
        Assert.assertEquals(location.startLine().line(), startLine);
        Assert.assertEquals(location.startLine().offset(), startOffset);
        Assert.assertEquals(location.endLine().line(), endLine);
        Assert.assertEquals(location.endLine().offset(), endOffset);
        Rule rule = issue.rule();
        Assert.assertEquals(rule.id(), ruleId);
        Assert.assertEquals(rule.numericId(), numericId);
        Assert.assertEquals(rule.name(), name);
        Assert.assertEquals(rule.kind(), ruleKind);
    }

    static void assertIssue(Issue issue, String documentName, Location expectedLocation, Rule expectedRule) {
        Assert.assertEquals(issue.source(), Source.BUILT_IN);
        assertIssue(issue, documentName, expectedLocation.statLine(), expectedLocation.startOffset(),
                expectedLocation.endLine(), expectedLocation.endOffset(), expectedRule.id(),
                expectedRule.numericId(), expectedRule.name(), expectedRule.kind());
    }
}
