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
 * Always false evaluates tests.
 *
 * @since 0.5.0
 */
public class Rule008Test extends StaticCodeAnalyzerTest {
    public static final String OPERATION_ALWAYS_EVALUATES_TO_FALSE =
            "Conditions should not always evaluate to \"false\"";

    @Test(description = "test always false evaluates")
    void testFalseEvaluates() {
        String documentName = "rule_008_always_false.bal";
        Document document = loadDocument(documentName);
        ScannerContextImpl scannerContext = new ScannerContextImpl(List.of(
                CoreRule.OPERATION_ALWAYS_EVALUATES_TO_FALSE.rule()));

        SemanticModel semanticModel = document.module().getCompilation().getSemanticModel();
        StaticCodeAnalyzer staticCodeAnalyzer = new StaticCodeAnalyzer(document, scannerContext, semanticModel);
        staticCodeAnalyzer.analyze();
        List<Issue> issues = scannerContext.getReporter().getIssues();
        int index = 0;

        assertIssue(issueAt(issues, index++), documentName, 17, 10, 17, 16, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 18, 10, 18, 15, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 19, 10, 19, 15, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 20, 10, 20, 17, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 21, 10, 21, 20, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 22, 10, 22, 19, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 23, 10, 23, 19, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 24, 10, 24, 21, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 25, 10, 25, 52, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 26, 10, 26, 51, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 27, 10, 27, 51, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 28, 10, 28, 53, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 29, 10, 29, 26, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 30, 10, 30, 25, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 31, 10, 31, 25, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 32, 10, 32, 27, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 33, 13, 33, 30, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 34, 13, 34, 30, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 35, 13, 35, 31, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 36, 13, 36, 23, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 37, 14, 37, 19, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 131, 13, 131, 30, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 132, 13, 132, 30, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 133, 13, 133, 31, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 134, 13, 134, 32, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 135, 13, 135, 32, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 136, 13, 136, 28, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 142, 13, 142, 34, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 143, 13, 143, 31, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 144, 13, 144, 32, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 147, 13, 147, 33, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 148, 13, 148, 34, "ballerina:8", 8,
                OPERATION_ALWAYS_EVALUATES_TO_FALSE, RuleKind.CODE_SMELL);
        Assert.assertEquals(issues.size(), index, describe(issues));
    }
}
