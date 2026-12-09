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
import io.ballerina.scan.Issue;
import io.ballerina.scan.RuleKind;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;

/**
 * Non isolated public constructs usage tests.
 *
 * @since 0.1.0
 */
public class Rule003And004Test extends StaticCodeAnalyzerTest {
    public static final String PUBLIC_NON_ISOLATED_FUNCTION_CONSTRUCT =
            "Public functions should be \"isolated\"";
    public static final String PUBLIC_NON_ISOLATED_METHOD_CONSTRUCT =
            "Public methods should be \"isolated\"";
    public static final String PUBLIC_NON_ISOLATED_CLASS_CONSTRUCT =
            "Public classes should be \"isolated\"";

    @Test(description = "test non isolated public functions analyzer")
    void testNonIsolatedPublicFunctionOrMethodConstructsUsage() {
        String documentName = "rule003_and_004_rules_non_isolated_public_functions_or_methods.bal";
        Document document = loadDocument(documentName);
        ScannerContextImpl scannerContext = new ScannerContextImpl(List.of(
                CoreRule.PUBLIC_NON_ISOLATED_FUNCTION_CONSTRUCT.rule(),
                CoreRule.PUBLIC_NON_ISOLATED_METHOD_CONSTRUCT.rule(),
                CoreRule.PUBLIC_NON_ISOLATED_CLASS_CONSTRUCT.rule()));
        StaticCodeAnalyzer staticCodeAnalyzer = new StaticCodeAnalyzer(document, scannerContext,
                document.module().getCompilation().getSemanticModel());
        staticCodeAnalyzer.analyze();

        List<Issue> issues = scannerContext.getReporter().getIssues();
        int index = 0;
        assertIssue(issueAt(issues, index++), documentName, 16, 0, 16, 6, "ballerina:3", 3,
                PUBLIC_NON_ISOLATED_FUNCTION_CONSTRUCT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 63, 4, 63, 10, "ballerina:4", 4,
                PUBLIC_NON_ISOLATED_METHOD_CONSTRUCT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 67, 4, 67, 10, "ballerina:4", 4,
                PUBLIC_NON_ISOLATED_METHOD_CONSTRUCT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 75, 4, 75, 10, "ballerina:4", 4,
                PUBLIC_NON_ISOLATED_METHOD_CONSTRUCT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 89, 4, 89, 10, "ballerina:4", 4,
                PUBLIC_NON_ISOLATED_METHOD_CONSTRUCT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 97, 4, 97, 10, "ballerina:4", 4,
                PUBLIC_NON_ISOLATED_METHOD_CONSTRUCT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 102, 0, 102, 6, "ballerina:5", 5,
                PUBLIC_NON_ISOLATED_CLASS_CONSTRUCT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 111, 4, 111, 10, "ballerina:4", 4,
                PUBLIC_NON_ISOLATED_METHOD_CONSTRUCT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 133, 4, 133, 10, "ballerina:4", 4,
                PUBLIC_NON_ISOLATED_METHOD_CONSTRUCT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 146, 0, 146, 6, "ballerina:5", 5,
                PUBLIC_NON_ISOLATED_CLASS_CONSTRUCT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 155, 4, 155, 10, "ballerina:4", 4,
                PUBLIC_NON_ISOLATED_METHOD_CONSTRUCT, RuleKind.CODE_SMELL);
        assertIssue(issueAt(issues, index++), documentName, 180, 0, 180, 6, "ballerina:5", 5,
                PUBLIC_NON_ISOLATED_CLASS_CONSTRUCT, RuleKind.CODE_SMELL);
        Assert.assertEquals(issues.size(), index, describe(issues));
    }
}
