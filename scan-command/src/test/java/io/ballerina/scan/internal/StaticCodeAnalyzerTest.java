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
import io.ballerina.projects.directory.SingleFileProject;
import io.ballerina.scan.BaseTest;
import io.ballerina.scan.Issue;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.Source;
import io.ballerina.tools.text.LineRange;
import org.testng.Assert;

import java.nio.file.Path;
import java.util.List;

/**
 * Static code analyzer test.
 *
 * @since 0.1.0
 */
public class StaticCodeAnalyzerTest extends BaseTest {
    private final Path coreRuleBalFiles = testResources.resolve("test-resources").resolve("core-rules");

    Document loadDocument(String documentName) {
        Project project = SingleFileProject.load(coreRuleBalFiles.resolve(documentName));
        Module defaultModule = project.currentPackage().getDefaultModule();
        return defaultModule.document(defaultModule.documentIds().iterator().next());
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

    void assertIssue(Issue issue, String documentName, int startLine, int startOffset, int endLine, int endOffset,
                     String ruleId, int numericId, String name, RuleKind ruleKind) {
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
}
