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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.ballerina.projects.Project;
import io.ballerina.projects.directory.ProjectLoader;
import io.ballerina.scan.Issue;
import io.ballerina.scan.RemediationEffort;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.Severity;
import io.ballerina.scan.Source;
import io.ballerina.scan.utils.ScanUtils;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.wso2.ballerinalang.compiler.diagnostic.BLangDiagnosticLocation;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Tests the properties that the SARIF report gives a rule for GitHub code scanning.
 *
 * @since 1.0.0
 */
public class SarifRuleTest {
    private static final Path PROJECT = Paths.get("src", "test", "resources", "test-resources",
            "valid-single-file-project", "main.bal");

    @DataProvider
    Object[][] severities() {
        return new Object[][]{
                {Severity.BLOCKER, "9.5", "error"},
                {Severity.HIGH, "8.0", "error"},
                {Severity.MEDIUM, "5.5", "warning"},
                {Severity.LOW, "3.0", "recommendation"},
                {Severity.INFO, "0.1", "recommendation"},
        };
    }

    @Test(description = "test the security severity of a vulnerability and the problem severity of another rule",
            dataProvider = "severities")
    void testSeverity(Severity severity, String securitySeverity, String problemSeverity) {
        RuleImpl vulnerability = rule(1, RuleKind.VULNERABILITY, severity, null);
        RuleImpl bug = rule(2, RuleKind.BUG, severity, null);
        List<JsonObject> rules = sarifRules(vulnerability, bug);

        JsonObject vulnerabilityProperties = rules.get(0).getAsJsonObject("properties");
        Assert.assertEquals(vulnerabilityProperties.get("security-severity").getAsString(), securitySeverity);
        Assert.assertFalse(vulnerabilityProperties.has("problem.severity"));
        Assert.assertEquals(tags(vulnerabilityProperties), List.of("security"));

        JsonObject bugProperties = rules.get(1).getAsJsonObject("properties");
        Assert.assertEquals(bugProperties.get("problem.severity").getAsString(), problemSeverity);
        Assert.assertFalse(bugProperties.has("security-severity"));
        Assert.assertFalse(bugProperties.has("tags"));
    }

    @Test(description = "test that a vulnerability already tagged security is not tagged twice")
    void testSecurityTag() {
        RuleImpl vulnerability = rule(1, RuleKind.VULNERABILITY, Severity.HIGH, List.of("injection", "security"));
        JsonObject properties = sarifRules(vulnerability).get(0).getAsJsonObject("properties");
        Assert.assertEquals(tags(properties), List.of("injection", "security"));
        Assert.assertEquals(properties.get("remediationEffort").getAsString(), RemediationEffort.TRIVIAL.name());
    }

    @Test(description = "test that a rule gives its name and description, and its full description only when "
            + "authored")
    void testFullDescription() {
        RuleImpl sameAsName = RuleImpl.builder().id("ballerina:1").numericId(1).ruleKind(RuleKind.BUG)
                .description("A value is wrong").build();
        RuleImpl withDetails = RuleImpl.builder().id("ballerina:2").numericId(2).ruleKind(RuleKind.BUG)
                .name("Values should be right").description("A value is wrong.").details("Use <b> instead.")
                .build();
        List<JsonObject> rules = sarifRules(sameAsName, withDetails);
        Assert.assertFalse(rules.get(0).has("fullDescription"));
        JsonObject fullDescription = rules.get(1).getAsJsonObject("fullDescription");
        Assert.assertEquals(fullDescription.get("text").getAsString(), "Use <b> instead.");
        Assert.assertEquals(fullDescription.get("markdown").getAsString(), "Use \\<b\\> instead.");
        Assert.assertEquals(rules.get(0).get("name").getAsString(), "A value is wrong");
        Assert.assertEquals(rules.get(0).getAsJsonObject("shortDescription").get("text").getAsString(),
                "A value is wrong");
        Assert.assertEquals(rules.get(1).get("name").getAsString(), "Values should be right");
        Assert.assertEquals(rules.get(1).getAsJsonObject("shortDescription").get("text").getAsString(),
                "A value is wrong.");
    }

    private static RuleImpl rule(int numericId, RuleKind kind, Severity severity, List<String> tags) {
        return RuleImpl.builder().id("ballerina:" + numericId).numericId(numericId).ruleKind(kind)
                .name("Rule " + numericId).description("A value is wrong.").severity(severity).tags(tags).build();
    }

    private static List<JsonObject> sarifRules(RuleImpl... rules) {
        Project project = ProjectLoader.load(PROJECT).project();
        List<Issue> issues = new ArrayList<>();
        for (int index = 0; index < rules.length; index++) {
            BLangDiagnosticLocation location = new BLangDiagnosticLocation("main.bal", index, index, 0, 1, 0, 1);
            issues.add(new IssueImpl(location, rules[index], Source.BUILT_IN, "main.bal", PROJECT.toString()));
        }
        JsonArray sarifRules = JsonParser.parseString(ScanUtils.convertIssuesToSarifString(issues, project))
                .getAsJsonObject().getAsJsonArray("runs").get(0).getAsJsonObject()
                .getAsJsonObject("tool").getAsJsonObject("driver").getAsJsonArray("rules");
        List<JsonObject> result = new ArrayList<>();
        sarifRules.forEach(rule -> result.add(rule.getAsJsonObject()));
        return result;
    }

    private static List<String> tags(JsonObject properties) {
        List<String> tags = new ArrayList<>();
        properties.getAsJsonArray("tags").forEach(tag -> tags.add(tag.getAsString()));
        return tags;
    }
}
