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

import io.ballerina.scan.Issue;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;

import static io.ballerina.scan.internal.CoreRule.HARD_CODED_SECRET;
import static io.ballerina.scan.internal.CoreRule.NON_CONFIGURABLE_SECRET;

/**
 * Hard-coded secret analyzer tests.
 *
 * @since 0.1.0
 */
public class Rule013Test extends StaticCodeAnalyzerTest {
    @Test
    void testHardcodedModuleLevelSecretVariable() {
        String documentName = "rule013_hardcoded_module_level_secret_variable.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(16, 18, 16, 28),
                new Location(17, 16, 17, 24),
                new Location(18, 13, 18, 18),
                new Location(19, 20, 19, 32),
                new Location(20, 16, 20, 30),
                new Location(21, 22, 21, 36)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testHardcodedLocalSecretVariable() {
        String documentName = "rule013_hardcoded_local_secret_variable.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(17, 22, 17, 32),
                new Location(18, 20, 18, 28),
                new Location(19, 17, 19, 22),
                new Location(20, 24, 20, 36),
                new Location(21, 20, 21, 34),
                new Location(22, 26, 22, 40)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testHardcodedDefaultRecordField() {
        String documentName = "rule013_hardcoded_default_record_field_value.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(18, 22, 18, 32),
                new Location(23, 26, 23, 40)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testHardcodedSecretRecordFieldInArgument() {
        String documentName = "rule013_hardcoded_secret_record_field_in_argument.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(28, 70, 28, 78),
                new Location(30, 57, 30, 65),
                new Location(31, 89, 31, 94)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testHardcodedSecretFunctionArgument() {
        String documentName = "rule013_hardcoded_secret_function_argument.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(19, 38, 19, 48),
                new Location(20, 49, 20, 57),
                new Location(23, 36, 23, 44),
                new Location(24, 47, 24, 55),
                new Location(26, 38, 26, 46),
                new Location(27, 41, 27, 51),
                new Location(44, 37, 44, 45),
                new Location(45, 59, 45, 67)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testPlaceholderSecretValues() {
        String documentName = "rule013_placeholder_secret_values.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        int index = 0;
        assertIssue(issueAt(issues, index++), documentName, new Location(26, 23, 26, 37), HARD_CODED_SECRET.rule());
        Assert.assertEquals(issues.size(), index, describe(issues));
    }

    @Test
    void testSecretValueTypes() {
        String documentName = "rule013_secret_value_types.bal";
        List<Issue> issues = analyze(documentName,
                List.of(HARD_CODED_SECRET.rule(), NON_CONFIGURABLE_SECRET.rule()));
        int index = 0;
        assertIssue(issueAt(issues, index++), documentName, new Location(29, 26, 29, 37), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(29, 39, 29, 50), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(30, 34, 30, 48), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(30, 57, 30, 71), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(31, 21, 31, 37), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(32, 24, 32, 34), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(33, 31, 33, 41), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(34, 24, 34, 34), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(36, 52, 36, 60), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(39, 21, 39, 55), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(41, 33, 41, 38), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(42, 24, 42, 40), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(43, 25, 43, 36), NON_CONFIGURABLE_SECRET.rule());
        Assert.assertEquals(issues.size(), index, describe(issues));
    }

    @Test
    void testHardcodedSecretNames() {
        String documentName = "rule013_hardcoded_secret_names.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(17, 26, 17, 43),
                new Location(18, 19, 18, 32),
                new Location(19, 22, 19, 30),
                new Location(20, 24, 20, 39),
                new Location(21, 23, 21, 37),
                new Location(22, 23, 22, 37),
                new Location(23, 20, 23, 36),
                new Location(24, 24, 24, 39),
                new Location(25, 23, 25, 37),
                new Location(26, 44, 26, 59),
                new Location(26, 74, 26, 85),
                new Location(26, 97, 26, 108),
                new Location(27, 23, 27, 48),
                new Location(28, 29, 28, 50)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testHardcodedSecretPositionalArgument() {
        String documentName = "rule013_hardcoded_secret_positional_argument.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(27, 81, 27, 95),
                new Location(29, 32, 29, 49),
                new Location(30, 16, 30, 26),
                new Location(30, 28, 30, 38),
                new Location(31, 51, 31, 70),
                new Location(33, 41, 33, 60),
                new Location(34, 37, 34, 56)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testNonSecretNames() {
        List<Issue> issues = analyze("rule013_non_secret_names.bal",
                List.of(HARD_CODED_SECRET.rule(), NON_CONFIGURABLE_SECRET.rule()));
        Assert.assertEquals(issues, List.of());
    }

    @Test
    void testTracedHardcodedSecrets() {
        String documentName = "rule013_traced_hardcoded_secrets.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(22, 22, 22, 36),
                new Location(24, 23, 24, 42),
                new Location(25, 23, 25, 38),
                new Location(26, 23, 26, 44),
                new Location(27, 23, 27, 47),
                new Location(28, 24, 28, 45),
                new Location(29, 27, 29, 39)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testCsrfTokenSample() {
        String documentName = "rule013_csrf_token_sample.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule(), NON_CONFIGURABLE_SECRET.rule()))
                .stream()
                .filter(issue -> issue.rule().equals(HARD_CODED_SECRET.rule())
                        || issue.rule().equals(NON_CONFIGURABLE_SECRET.rule()))
                .toList();
        // "Fetch" asks the server for a CSRF token; it is a request value, not a generated secret
        int index = 0;
        assertIssue(issueAt(issues, index++), documentName, new Location(58, 88, 58, 106), HARD_CODED_SECRET.rule());
        Assert.assertEquals(issues.size(), index, describe(issues));
    }

    @Test
    void testHardcodedSecretObjectFields() {
        String documentName = "rule013_hardcoded_secret_object_field.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(17, 26, 17, 42),
                new Location(18, 23, 18, 36)
        ));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testHardcodedSecretMapField() {
        String documentName = "rule013_hardcoded_secret_for_map_field.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(28, 60, 28, 70),
                new Location(29, 74, 29, 79),
                new Location(30, 56, 30, 66)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testHardcodedDefaultSecretParameter() {
        String documentName = "rule013_hardcoded_default_secret_parameter.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(18, 58, 18, 75),
                new Location(23, 55, 23, 69)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testUrlWithHardcodedCredentials() {
        String documentName = "rule013_url_with_hardcoded_credentials.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(16, 27, 16, 65),
                new Location(20, 31, 20, 89)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test
    void testHardcodedSecretConstant() {
        // A constant is reported where it is used as a secret, not where it is declared.
        List<Issue> issues = analyze("rule013_hardcoded_secret_constant.bal", List.of(HARD_CODED_SECRET.rule()));
        Assert.assertEquals(issues, List.of());
    }

    @Test
    void testHardcodedConstantAssignment() {
        String documentName = "rule013_hardcoded_constant_assignment.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule()));
        List<Location> expectedIssueLocations = new ArrayList<>(List.of(
                new Location(19, 28, 19, 66),
                new Location(23, 22, 23, 35),
                new Location(31, 70, 31, 83),
                new Location(33, 57, 33, 70),
                new Location(34, 89, 34, 102),
                new Location(35, 56, 35, 69),
                new Location(59, 58, 59, 71),
                new Location(64, 55, 64, 68)));
        Assert.assertEquals(issues.size(), expectedIssueLocations.size());
        issues.forEach(issue -> assertIssue(issue, documentName,
                expectedIssueLocations.remove(0), HARD_CODED_SECRET.rule()));
    }

    @Test(description = "test a key, token or secret is reported only for a generated-looking value, while a "
            + "password is reported for any value")
    void testNonSecretValues() {
        String documentName = "rule013_non_secret_values.bal";
        List<Issue> issues = analyze(documentName, List.of(HARD_CODED_SECRET.rule(), NON_CONFIGURABLE_SECRET.rule()))
                .stream()
                .filter(issue -> issue.rule().id().equals(HARD_CODED_SECRET.rule().id())
                        || issue.rule().id().equals(NON_CONFIGURABLE_SECRET.rule().id()))
                .toList();
        int index = 0;
        assertIssue(issueAt(issues, index++), documentName, new Location(39, 29, 39, 57), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(44, 24, 44, 31), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(55, 24, 55, 29), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(57, 23, 57, 32), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(66, 20, 66, 42), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(67, 25, 67, 52), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(75, 37, 75, 43), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(76, 30, 76, 40), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(96, 20, 96, 38), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(97, 23, 97, 33), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(98, 23, 98, 41), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(107, 39, 107, 48), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(121, 26, 121, 79), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(134, 24, 134, 46), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(135, 20, 135, 57), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(147, 23, 147, 32), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(153, 46, 153, 55), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(159, 29, 159, 36), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(170, 20, 170, 34), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(171, 25, 171, 55), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(174, 19, 174, 37), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(176, 26, 176, 44), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(198, 27, 198, 42), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(200, 19, 200, 49), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(203, 20, 203, 43), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(204, 25, 204, 58), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(211, 20, 211, 39), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(220, 45, 220, 67), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(230, 20, 230, 39), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(231, 31, 231, 44), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(251, 20, 251, 56), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(253, 44, 253, 58), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(255, 26, 255, 52), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(261, 30, 261, 39), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(262, 27, 262, 34), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(278, 51, 278, 60), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(305, 27, 305, 44), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(311, 24, 311, 42), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(312, 24, 312, 42), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(325, 33, 325, 47), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(326, 27, 326, 34), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(338, 50, 338, 59), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(352, 27, 352, 39), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(354, 27, 354, 42), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName,
                new Location(357, 27, 357, 32), NON_CONFIGURABLE_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(358, 40, 358, 49), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(367, 20, 367, 42), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(370, 23, 370, 63), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(371, 25, 371, 60), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(379, 24, 379, 39), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(385, 24, 385, 31), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(393, 27, 393, 34), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(403, 25, 403, 44), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(404, 26, 404, 36), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(409, 69, 409, 79), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(411, 58, 411, 68), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(421, 30, 421, 49), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(429, 40, 429, 49), HARD_CODED_SECRET.rule());
        assertIssue(issueAt(issues, index++), documentName, new Location(431, 54, 431, 63), HARD_CODED_SECRET.rule());
        Assert.assertEquals(issues.size(), index, describe(issues));
    }
}
