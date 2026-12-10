/*
 *  Copyright (c) 2026, WSO2 LLC. (https://www.wso2.com).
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

import io.ballerina.compiler.syntax.tree.BinaryExpressionNode;
import io.ballerina.compiler.syntax.tree.Node;
import io.ballerina.compiler.syntax.tree.NonTerminalNode;
import io.ballerina.compiler.syntax.tree.SyntaxTree;
import io.ballerina.scan.Issue;
import io.ballerina.scan.Rule;
import io.ballerina.tools.text.TextDocuments;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Tests the message and hint that the core rules give each issue, built from the code the issue is reported on.
 *
 * @since 1.0.0
 */
public class CoreRuleIssueDetailsTest extends StaticCodeAnalyzerTest {
    private static final List<Rule> CORE_RULES = Arrays.stream(CoreRule.values()).map(CoreRule::rule).toList();
    private static final String DETAILS_DOCUMENT = "core_rule_issue_details.bal";
    private static final String SECRET_DOCUMENT = "core_rule_secret_details.bal";

    @DataProvider
    Object[][] issueDetails() {
        return new Object[][]{
                {DETAILS_DOCUMENT, 14, 1, "`checkpanic` panics if `int:fromString(\"1\")` returns an error.",
                        hint(CoreRule.AVOID_CHECKPANIC)},
                {"rule002_unused_func_parameters.bal", 0, 2, "Parameter `c` is never used.",
                        "Remove the unused parameter `c`, or use it."},
                {"rule003_and_004_rules_non_isolated_public_functions_or_methods.bal", 0, 3,
                        "Public function `a` is not `isolated`.",
                        "Mark function `a` as `isolated`, and fix the calls and mutable state accesses that the "
                                + "compiler then reports."},
                {"rule003_and_004_rules_non_isolated_public_functions_or_methods.bal", 0, 4,
                        "Public method `c` is not `isolated`.",
                        "Mark method `c` as `isolated`, and fix the calls and mutable state accesses that the "
                                + "compiler then reports."},
                {"rule005_and_006_rule_non_isolated_public_classes_or_objects.bal", 0, 5,
                        "Public class `B` is not `isolated`.",
                        "Mark class `B` as `isolated` and access its mutable fields only in `lock` statements, or "
                                + "make it a `readonly` class."},
                {"rule005_and_006_rule_non_isolated_public_classes_or_objects.bal", 0, 6,
                        "Public object type `F` is not `isolated`.",
                        "Mark object type `F` as `isolated`, and access its mutable fields only in `lock` statements."},
                {"rule007_always_true.bal", 36, 7, "`b || true` always evaluates to `true`.",
                        "Fix `b || true` so that its result depends on its operands, or replace it with `true`."},
                {"rule007_always_true.bal", 37, 7, "`x | -1` always evaluates to `-1`.",
                        "Fix `x | -1` so that its result depends on its operands, or replace it with `-1`."},
                {"rule008_always_false.bal", 0, 8, "`x > int:MAX_VALUE` always evaluates to `false`.",
                        "Fix `x > int:MAX_VALUE` so that its result depends on its operands, or replace it with "
                                + "`false`."},
                {"rule008_always_false.bal", 0, 8, "`x & 0` always evaluates to `0`.",
                        "Fix `x & 0` so that its result depends on its operands, or replace it with `0`."},
                {"rule009_evaluates_same_value.bal", 0, 9, "`b && true` always evaluates to `b`.",
                        "Replace `b && true` with `b`."},
                {"rule009_evaluates_same_value.bal", 0, 9, "`a.a & a.a` always evaluates to `a.a`.",
                        "Replace `a.a & a.a` with `a.a`."},
                {"rule009_self_assignment.bal", 0, 10, "`a` is assigned to itself.",
                        "Remove the assignment, or assign `a` the intended value."},
                {"rule009_self_assignment.bal", 0, 10, "`a.a -= a.a` uses `a.a` on both sides.",
                        "Use the intended operand in `a.a -= a.a`."},
                {"rule010_reserved_keyword_self_assignment.bal", 0, 10, "`'default` is assigned to itself.",
                        "Remove the assignment, or assign `'default` the intended value."},
                {"rule011_unused_class_fields.bal", 0, 11, "Private field `c` is never used.",
                        "Remove the unused field `c`, or use it in the class."},
                {"rule012_invalid_range_expression.bal", 0, 12, "`10 ... 3` produces no elements.",
                        "Correct the bounds of `10 ... 3`, or remove the range."},
                {"rule013_hardcoded_secret_names.bal", 0, 13, "`privateKey` is set to a hard-coded secret.",
                        "Remove the secret from the source: read `privateKey` from a configurable variable without a "
                                + "default value, or from a secret store."},
                {"rule013_hardcoded_secret_names.bal", 0, 13, "`Authorization` is set to a hard-coded secret.",
                        "Remove the secret from the source: read `Authorization` from a configurable variable "
                                + "without a default value, or from a secret store."},
                {"rule013_url_with_hardcoded_credentials.bal", 0, 13, "The URL holds a hard-coded password.",
                        hint(CoreRule.HARD_CODED_SECRET)},
                {"rule014_non_config_variable_assignment_to_secret.bal", 0, 14,
                        "`password` is set to a secret that is not configurable.",
                        "Read `password` from a configurable variable without a default value, or from a secret "
                                + "store."},
                {DETAILS_DOCUMENT, 13, 7, "`isReady(x) || true` always evaluates to `true`.",
                        "Fix `isReady(x) || true` so that its result depends on its operands, or replace it with "
                                + "`true`, keeping any call in it that must still run."},
                {DETAILS_DOCUMENT, 15, 9, "`0 | x` always evaluates to `x`.", "Replace `0 | x` with `x`."},
                {DETAILS_DOCUMENT, 16, 7, "`x >= x` always evaluates to `true`.",
                        "Fix `x >= x` so that its result depends on its operands, or replace it with `true`."},
                {DETAILS_DOCUMENT, 18, 7, "`\"a  b\" == \"a  b\" || true` always evaluates to `true`.",
                        "Fix `\"a  b\" == \"a  b\" || true` so that its result depends on its operands, or replace "
                                + "it with `true`."},
                {DETAILS_DOCUMENT, 17, 7, "`ratio >= ratio` compares `ratio` with itself.",
                        "Compare `ratio` with the intended value."},
                {DETAILS_DOCUMENT, 19, 7, "`true || isReady(x)` always evaluates to `true`.",
                        "Fix `true || isReady(x)` so that its result depends on its operands, or replace it with "
                                + "`true`."},
                {DETAILS_DOCUMENT, 20, 7, "`ratios <= ratios` compares `ratios` with itself.",
                        "Compare `ratios` with the intended value."},
                {DETAILS_DOCUMENT, 21, 7, "`NAN >= NAN` compares `NAN` with itself.",
                        "Compare `NAN` with the intended value."},
                {DETAILS_DOCUMENT, 22, 7, "`maybeRatio >= maybeRatio` compares `maybeRatio` with itself.",
                        "Compare `maybeRatio` with the intended value."},
                {DETAILS_DOCUMENT, 23, 7, "`pair <= pair` compares `pair` with itself.",
                        "Compare `pair` with the intended value."},
                {DETAILS_DOCUMENT, 24, 7, "`series >= series` compares `series` with itself.",
                        "Compare `series` with the intended value."},
                {DETAILS_DOCUMENT, 25, 7, "`count >= count` always evaluates to `true`.",
                        "Fix `count >= count` so that its result depends on its operands, or replace it with `true`."},
                {DETAILS_DOCUMENT, 26, 7, "This comparison compares a value with itself.",
                        "Compare the value with the intended one."},
                {DETAILS_DOCUMENT, 36, 10, "This compound assignment uses the same operand on both sides.",
                        "Use the intended operand in the compound assignment."},
                {DETAILS_DOCUMENT, 28, 8, "`false && isReady(x)` always evaluates to `false`.",
                        "Fix `false && isReady(x)` so that its result depends on its operands, or replace it with "
                                + "`false`."},
                {SECRET_DOCUMENT, 7, 13, "`passwords[\"default\"]` is set to a hard-coded secret.",
                        "Remove the secret from the source: read `passwords[\"default\"]` from a configurable "
                                + "variable without a default value, or from a secret store."},
                {SECRET_DOCUMENT, 11, 13, "`headers[\"Authorization\"]` is set to a hard-coded secret.",
                        "Remove the secret from the source: read `headers[\"Authorization\"]` from a configurable "
                                + "variable without a default value, or from a secret store."},
                {SECRET_DOCUMENT, 12, 13, "`credentials[0][\"password\"]` is set to a hard-coded secret.",
                        "Remove the secret from the source: read `credentials[0][\"password\"]` from a configurable "
                                + "variable without a default value, or from a secret store."},
                {SECRET_DOCUMENT, 21, 13, "`self.password` is set to a hard-coded secret.",
                        "Remove the secret from the source: read `self.password` from a configurable variable "
                                + "without a default value, or from a secret store."},
                {SECRET_DOCUMENT, 34, 13, "`passwords[2]` is set to a hard-coded secret.",
                        "Remove the secret from the source: read `passwords[2]` from a configurable variable "
                                + "without a default value, or from a secret store."},
                {SECRET_DOCUMENT, 7, 13, "`passwords[\"admin\"]` is set to a hard-coded secret.",
                        "Remove the secret from the source: read `passwords[\"admin\"]` from a configurable variable "
                                + "without a default value, or from a secret store."},
                {SECRET_DOCUMENT, 7, 13, "`passwords[\"ops\"]` is set to a hard-coded secret.",
                        "Remove the secret from the source: read `passwords[\"ops\"]` from a configurable variable "
                                + "without a default value, or from a secret store."},
                {SECRET_DOCUMENT, 9, 13, "`password` is set to a hard-coded secret.",
                        "Remove the secret from the source: read `password` from a configurable variable without a "
                                + "default value, or from a secret store."}
        };
    }

    @Test(description = "test a core rule issue is given a message, and a hint where one helps, from its code",
            dataProvider = "issueDetails")
    void testIssueDetails(String documentName, int line, int numericId, String message, String hint) {
        List<Issue> issues = issuesOf(documentName, numericId, line);
        Assert.assertTrue(issues.stream().anyMatch(issue -> issue.message().equals(message)
                        && hint.equals(issue.hint())),
                "no issue of ballerina:" + numericId + " with the message '" + message + "' and the hint '" + hint
                        + "' in " + issues.stream().map(issue -> issue.message() + " / " + issue.hint()).toList());
    }

    @DataProvider
    Object[][] ruleDetails() {
        return new Object[][]{
                {10, 7, "an operation too long to quote"},
                {11, 7, "an operation over more than one line"}
        };
    }

    @Test(description = "test an issue whose code cannot be quoted uses the default message and hint of its rule",
            dataProvider = "ruleDetails")
    void testRuleDetails(int line, int numericId, String reason) {
        assertRuleDetails(issuesOf(DETAILS_DOCUMENT, numericId, line), reason);
    }

    @Test(description = "test a secret whose target cannot be named uses the default message and hint of its rule")
    void testSecretWithoutName() {
        assertRuleDetails(issuesOf(SECRET_DOCUMENT, 13, 8), "a hard-coded secret in a map entry with an empty key");
        assertRuleDetails(issuesOf(SECRET_DOCUMENT, 14, 13), "a fixed secret in a map entry with an empty key");
        assertRuleDetails(issuesOf(SECRET_DOCUMENT, 13, 29), "a secret set to a field too long to quote");
        assertRuleDetails(issuesOf(SECRET_DOCUMENT, 13, 35), "a secret after a spread of unknown length");
        assertRuleDetails(issuesOf(SECRET_DOCUMENT, 13, 39), "a hard-coded secret declared under a long name");
        assertRuleDetails(issuesOf(SECRET_DOCUMENT, 14, 40), "a fixed secret declared under a long name");
    }

    @Test(description = "test code is quoted from its own text range, also after an invalid token")
    void testCodeAfterInvalidToken() {
        String source = "function f() { boolean b = $ x == x ; }";
        SyntaxTree syntaxTree = SyntaxTree.from(TextDocuments.from(source));
        BinaryExpressionNode binaryExpression = findBinaryExpression(syntaxTree.rootNode()).orElseThrow();
        Assert.assertEquals(StaticCodeAnalyzer.code(binaryExpression), Optional.of("x == x"));
    }

    @Test(description = "test code that is empty or written over more than one line is not quoted")
    void testCodeNotQuoted() {
        SyntaxTree missingOperand = SyntaxTree.from(TextDocuments.from("function f() { boolean b = x == ; }"));
        BinaryExpressionNode comparison = findBinaryExpression(missingOperand.rootNode()).orElseThrow();
        Assert.assertEquals(StaticCodeAnalyzer.code(comparison.rhsExpr()), Optional.empty());
        SyntaxTree twoLines = SyntaxTree.from(TextDocuments.from("function f() { boolean b = x\r\n == x; }"));
        Assert.assertEquals(StaticCodeAnalyzer.code(findBinaryExpression(twoLines.rootNode()).orElseThrow()),
                Optional.empty());
    }

    @Test(description = "test the values that an issue can quote")
    void testQuotable() {
        Assert.assertEquals(CoreIssueText.quotable("x"), Optional.of("x"));
        Assert.assertEquals(CoreIssueText.quotable("x".repeat(CoreIssueText.MAX_QUOTED_LENGTH)),
                Optional.of("x".repeat(CoreIssueText.MAX_QUOTED_LENGTH)));
        for (String value : Arrays.asList(null, "", " ", "x".repeat(CoreIssueText.MAX_QUOTED_LENGTH + 1), "a`b",
                "a\nb", "a\rb")) {
            Assert.assertEquals(CoreIssueText.quotable(value), Optional.empty(), String.valueOf(value));
        }
    }

    @Test(description = "test that the rules naming an operation and its result are not given the text of one value")
    void testOperationRulesNameOneValue() {
        for (CoreRule rule : List.of(CoreRule.OPERATION_ALWAYS_EVALUATES_TO_TRUE,
                CoreRule.OPERATION_ALWAYS_EVALUATES_TO_FALSE, CoreRule.OPERATION_ALWAYS_EVALUATES_TO_SELF_VALUE)) {
            IllegalArgumentException exception = Assert.expectThrows(IllegalArgumentException.class,
                    () -> CoreIssueText.of(rule, Optional.of("x")));
            Assert.assertEquals(exception.getMessage(), rule + " names an operation and its result");
            Assert.assertNull(CoreIssueText.of(rule, Optional.empty()).message());
        }
    }

    @Test(description = "test that an operation or an operand that cannot be quoted gives the issue no text")
    void testOperationNotQuoted() {
        Assert.assertNull(CoreIssueText.constantResult(Optional.empty(), "true", false).message());
        Assert.assertEquals(CoreIssueText.constantResult(Optional.of("f() || true"), "true", true).hint(),
                "Fix `f() || true` so that its result depends on its operands, or replace it with `true`, keeping "
                        + "any call in it that must still run.");
        Assert.assertNull(CoreIssueText.operandResult(Optional.of("x && true"), Optional.empty()).message());
        Assert.assertNull(CoreIssueText.operandResult(Optional.empty(), Optional.of("x")).message());
    }

    private static Optional<BinaryExpressionNode> findBinaryExpression(Node node) {
        if (node instanceof BinaryExpressionNode binaryExpression) {
            return Optional.of(binaryExpression);
        }
        if (node instanceof NonTerminalNode nonTerminalNode) {
            for (Node child : nonTerminalNode.children()) {
                Optional<BinaryExpressionNode> found = findBinaryExpression(child);
                if (found.isPresent()) {
                    return found;
                }
            }
        }
        return Optional.empty();
    }

    private static void assertRuleDetails(List<Issue> issues, String reason) {
        Assert.assertEquals(issues.size(), 1, reason);
        Issue issue = issues.get(0);
        Assert.assertEquals(issue.message(), issue.rule().message(), reason);
        Assert.assertEquals(issue.hint(), issue.rule().hint(), reason);
    }

    // The issues of a rule, on a line counted from 1, or on any line for line 0
    private static List<Issue> issuesOf(String documentName, int numericId, int line) {
        return analyze(documentName, CORE_RULES).stream()
                .filter(issue -> issue.rule().numericId() == numericId)
                .filter(issue -> line == 0 || issue.location().lineRange().startLine().line() + 1 == line)
                .toList();
    }

    private static String hint(CoreRule coreRule) {
        return coreRule.rule().hint();
    }
}
