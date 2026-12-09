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
import io.ballerina.scan.Issue;
import io.ballerina.scan.RuleKind;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;

/**
 * Always true evaluates tests.
 *
 * @since 0.5.0
 */
public class Rule007Test extends StaticCodeAnalyzerTest {
    public static final String OPERATION_ALWAYS_EVALUATES_TO_TRUE = "Conditions should not always evaluate to \"true\"";

    @Test(description = "test always true evaluates")
    void testTrueEvaluates() {
        String documentName = "rule_007_always_true.bal";
        Document document = loadDocument(documentName);
        ScannerContextImpl scannerContext = new ScannerContextImpl(List.of(
                CoreRule.OPERATION_ALWAYS_EVALUATES_TO_TRUE.rule()));

        SemanticModel semanticModel = document.module().getCompilation().getSemanticModel();
        StaticCodeAnalyzer staticCodeAnalyzer = new StaticCodeAnalyzer(document, scannerContext, semanticModel);
        staticCodeAnalyzer.analyze();
        List<Issue> issues = scannerContext.getReporter().getIssues();
        int index = 0;

        assertIssue(issueAt(issues, index++), documentName, 16, 10, 16, 16, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 17, 10, 17, 16, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 18, 10, 18, 16, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 19, 10, 19, 17, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 20, 10, 20, 20, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 21, 10, 21, 20, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 22, 10, 22, 20, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 23, 10, 23, 21, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 24, 10, 24, 52, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 25, 10, 25, 52, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 26, 10, 26, 52, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 27, 10, 27, 53, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 28, 10, 28, 26, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 29, 10, 29, 26, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 30, 10, 30, 26, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 31, 10, 31, 27, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 32, 13, 32, 31, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 33, 13, 33, 31, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 35, 13, 35, 22, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 36, 14, 36, 20, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 71, 13, 71, 31, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 72, 13, 72, 31, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 73, 13, 73, 29, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 85, 13, 85, 32, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 86, 13, 86, 32, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 91, 13, 91, 33, "ballerina:7", 7,
                OPERATION_ALWAYS_EVALUATES_TO_TRUE, RuleKind.CODE_SMELL);
        Assert.assertEquals(issues.size(), index, describe(issues));
    }
}
