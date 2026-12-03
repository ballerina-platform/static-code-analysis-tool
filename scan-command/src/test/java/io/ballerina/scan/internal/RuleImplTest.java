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

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.Severity;
import io.ballerina.scan.Standards;
import io.ballerina.scan.utils.ScanToolException;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.List;

/**
 * Static Code Analysis Rule tests.
 *
 * @since 0.1.0
 */
public class RuleImplTest {
    @Test(description = "test creating and retrieving values from a core rule")
    void testCoreRule() {
        Rule rule = RuleFactory.createRule(101, "rule 101", RuleKind.BUG);
        Assert.assertEquals(rule.id(), "ballerina:101");
        Assert.assertEquals(rule.numericId(), 101);
        Assert.assertEquals(rule.description(), "rule 101");
        Assert.assertEquals(rule.kind(), RuleKind.BUG);
    }

    @Test(description = "test creating and retrieving values from an external rule")
    void testExternalRule() {
        Rule rule = RuleFactory.createRule(101, "rule 101", RuleKind.BUG,
                "exampleOrg", "exampleName");
        Assert.assertEquals(rule.id(), "exampleOrg/exampleName:101");
        Assert.assertEquals(rule.numericId(), 101);
        Assert.assertEquals(rule.description(), "rule 101");
        Assert.assertEquals(rule.kind(), RuleKind.BUG);
    }

    @Test(description = "test an external rule carrying the same rich metadata core rules support")
    void testExternalRuleWithRichMetadata() {
        String json = "{"
                + "\"id\": 1,"
                + "\"kind\": \"VULNERABILITY\","
                + "\"name\": \"Path injection\","
                + "\"description\": \"I/O calls should not be vulnerable to path injection\","
                + "\"fullDescription\": \"Passing unsanitized user input to an I/O function can let an "
                + "attacker read or write arbitrary files.\","
                + "\"severity\": \"HIGH\","
                + "\"tags\": [\"security\"],"
                + "\"standards\": {\"cwe\": [22]}"
                + "}";
        JsonObject ruleObject = JsonParser.parseString(json).getAsJsonObject();
        CoreRuleDefinition definition = new Gson().fromJson(ruleObject, CoreRuleDefinition.class);
        Rule rule = RuleFactory.createRule(definition.toRuleBuilder(), "ballerina", "io");

        Assert.assertEquals(rule.id(), "ballerina/io:1");
        Assert.assertEquals(rule.numericId(), 1);
        Assert.assertEquals(rule.kind(), RuleKind.VULNERABILITY);
        Assert.assertEquals(rule.name(), "Path injection");
        Assert.assertEquals(rule.description(), "I/O calls should not be vulnerable to path injection");
        Assert.assertEquals(rule.details(), "Passing unsanitized user input to an I/O function can let an "
                + "attacker read or write arbitrary files.");
        Assert.assertEquals(rule.severity(), Severity.HIGH);
        Assert.assertEquals(rule.tags(), List.of("security"));
        Assert.assertNotNull(rule.standards());
        Assert.assertEquals(rule.standards().cwe(), List.of(22));
    }

    @Test(description = "test an external rule without rich metadata falls back to description like core rules do")
    void testExternalRuleWithoutRichMetadataFallsBackToDescription() {
        String json = "{\"id\": 1, \"kind\": \"CODE_SMELL\", \"description\": \"rule 1\"}";
        JsonObject ruleObject = JsonParser.parseString(json).getAsJsonObject();
        CoreRuleDefinition definition = new Gson().fromJson(ruleObject, CoreRuleDefinition.class);
        Rule rule = RuleFactory.createRule(definition.toRuleBuilder(), "exampleOrg", "exampleName");

        Assert.assertEquals(rule.id(), "exampleOrg/exampleName:1");
        Assert.assertEquals(rule.name(), "rule 1");
        Assert.assertEquals(rule.details(), "rule 1");
        Assert.assertNull(rule.severity());
        Assert.assertTrue(rule.tags().isEmpty());
        Assert.assertNull(rule.standards());
    }
    @Test(description = "test that the standards of a rule are immutable copies")
    void testRuleStandardsAreImmutable() {
        String json = "{\"id\": 1, \"kind\": \"VULNERABILITY\", \"description\": \"rule 1\","
                + "\"standards\": {\"cwe\": [22], \"owasp\": [{\"year\": 2021, \"categories\": [1]}]}}";
        CoreRuleDefinition definition = new Gson().fromJson(json, CoreRuleDefinition.class);
        Standards standards = RuleFactory.createRule(definition.toRuleBuilder(), "exampleOrg", "exampleName")
                .standards();

        Assert.assertEquals(standards.toSarifTags(), List.of("external/cwe/cwe-22", "external/owasp/owasp-a01-2021"));
        Assert.assertThrows(UnsupportedOperationException.class, () -> standards.cwe().add(1));
        Assert.assertThrows(UnsupportedOperationException.class, () -> standards.owasp().clear());
        Assert.assertThrows(UnsupportedOperationException.class,
                () -> standards.owasp().get(0).categories().add(2));
        Assert.assertThrows(UnsupportedOperationException.class,
                () -> CoreRule.AVOID_CHECKPANIC.rule().standards().cwe().add(1));
    }

    @Test(description = "test which standards of an analyzer's rules.json entry are accepted",
            dataProvider = "standards")
    void testStandardsValidation(String standards, boolean valid) {
        Assert.assertEquals(ProjectAnalyzer.isValidStandards(JsonParser.parseString(standards)), valid, standards);
    }

    @Test(description = "test that an analyzer rule with invalid standards fails with the standards error")
    void testInvalidStandardsError() {
        JsonObject ruleObject = JsonParser.parseString("{\"id\": 7, \"kind\": \"BUG\", \"description\": \"rule 7\","
                + "\"standards\": {\"owasp\": [{\"categories\": [3]}]}}").getAsJsonObject();
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> ProjectAnalyzer.requireValidStandards("exampleOrg/exampleName", ruleObject));
        Assert.assertEquals(exception.getMessage(), "invalid standards for rule 7 in plugin 'exampleOrg/exampleName'. "
                + "Expected CWE numbers and OWASP years that are whole numbers of 1 or more, and OWASP categories "
                + "from 1 to 10, but found: {\"owasp\":[{\"categories\":[3]}]}");

        ruleObject.remove("standards");
        ProjectAnalyzer.requireValidStandards("exampleOrg/exampleName", ruleObject);
    }

    @DataProvider
    Object[][] standards() {
        return new Object[][]{
                {"null", true},
                {"{}", true},
                {"{\"cwe\": [22, 79], \"owasp\": [{\"year\": 2021, \"categories\": [1, 10]}]}", true},
                {"{\"cwe\": [22.0]}", true},
                {"{\"owasp\": [{\"year\": 2021}]}", true},
                {"[]", false},
                {"{\"cwe\": 22}", false},
                {"{\"cwe\": [null]}", false},
                {"{\"cwe\": [\"CWE-22\"]}", false},
                {"{\"cwe\": [0]}", false},
                {"{\"cwe\": [1.5]}", false},
                {"{\"cwe\": [3000000000]}", false},
                {"{\"cwe\": [1e9999999999]}", false},
                {"{\"owasp\": {}}", false},
                {"{\"owasp\": [null]}", false},
                {"{\"owasp\": [{\"categories\": [3]}]}", false},
                {"{\"owasp\": [{\"year\": 0, \"categories\": [3]}]}", false},
                {"{\"owasp\": [{\"year\": 2021, \"categories\": [0]}]}", false},
                {"{\"owasp\": [{\"year\": 2021, \"categories\": [11]}]}", false},
                {"{\"owasp\": [{\"year\": 2021, \"categories\": [null]}]}", false},
                {"{\"owasp\": [{\"year\": 2021, \"categories\": 3}]}", false},
        };
    }
}
