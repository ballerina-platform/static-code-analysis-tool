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
import com.google.gson.JsonArray;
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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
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

    private static final String PLUGIN = "exampleOrg/exampleName";
    private static final String SEVERITIES = "[BLOCKER, HIGH, MEDIUM, LOW, INFO]";

    @Test(description = "test that an analyzer rule with a field of the wrong type fails with a scan error",
            dataProvider = "invalidRules")
    void testInvalidRuleFields(String fields, String expectedMessage) {
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> ProjectAnalyzer.requireValidRule(PLUGIN, JsonParser.parseString(fields)));
        Assert.assertEquals(exception.getMessage(), expectedMessage, fields);
    }

    @DataProvider
    Object[][] invalidRules() {
        String rule = "{\"id\": 7, \"kind\": \"BUG\", \"description\": \"rule 7\", ";
        String missing = "invalid json format for rule object in plugin '" + PLUGIN + "'. rule object should "
                + "contain 'id', 'kind', and 'description' but found: ";
        String field = "' for rule 7 in plugin '" + PLUGIN + "'. Expected ";
        return new Object[][]{
                {"\"rule 7\"", missing + "\"rule 7\""},
                {"{\"id\": 7, \"kind\": null, \"description\": \"rule 7\"}",
                        missing + "{\"id\":7,\"kind\":null,\"description\":\"rule 7\"}"},
                {"{\"id\": 7, \"kind\": \"BUG\"}", missing + "{\"id\":7,\"kind\":\"BUG\"}"},
                {"{\"id\": 7.0, \"kind\": \"BUG\", \"description\": 5}",
                        "invalid 'description" + field + "a string, but found: 5"},
                {"{\"id\": 7, \"kind\": {}, \"description\": \"rule 7\"}",
                        "invalid kind for rule 7 in plugin '" + PLUGIN
                                + "'. Expected one of [CODE_SMELL, BUG, VULNERABILITY], but found: '{}'"},
                {rule + "\"severity\": 1}", "invalid severity for rule 7 in plugin '" + PLUGIN
                        + "'. Expected one of " + SEVERITIES + ", but found: '1'"},
                {rule + "\"severity\": [\"HIGH\"]}", "invalid severity for rule 7 in plugin '" + PLUGIN
                        + "'. Expected one of " + SEVERITIES + ", but found: '[\"HIGH\"]'"},
                {rule + "\"name\": []}", "invalid 'name" + field + "a string, but found: []"},
                {rule + "\"name\": 1}", "invalid 'name" + field + "a string, but found: 1"},
                {rule + "\"fullDescription\": {}}", "invalid 'fullDescription" + field + "a string, but found: {}"},
                {rule + "\"helpUri\": true}", "invalid 'helpUri" + field + "a string, but found: true"},
                {rule + "\"helpUri\": [\"https://example.org/r?a=1&b=2\"]}",
                        "invalid 'helpUri" + field + "a string, but found: [\"https://example.org/r?a=1&b=2\"]"},
                {rule + "\"tags\": \"x\"}", "invalid 'tags" + field + "an array of strings, but found: \"x\""},
                {rule + "\"tags\": [\"x\", null]}",
                        "invalid 'tags" + field + "an array of strings, but found: [\"x\",null]"},
                {rule + "\"tags\": [1]}", "invalid 'tags" + field + "an array of strings, but found: [1]"},
                {rule + "\"tags\": [{}]}", "invalid 'tags" + field + "an array of strings, but found: [{}]"},
        };
    }

    @Test(description = "test that an analyzer rule may leave out or null its optional fields")
    void testValidRuleFields() {
        String required = "\"id\": 7, \"kind\": \"BUG\", \"description\": \"rule 7\"";
        ProjectAnalyzer.requireValidRule(PLUGIN, JsonParser.parseString("{" + required + "}"));
        ProjectAnalyzer.requireValidRule(PLUGIN, JsonParser.parseString("{" + required + ", \"name\": null, "
                + "\"fullDescription\": null, \"helpUri\": null, \"severity\": null, \"tags\": null, "
                + "\"standards\": null}"));
        ProjectAnalyzer.requireValidRule(PLUGIN, JsonParser.parseString("{" + required + ", \"name\": \"Rule\", "
                + "\"fullDescription\": \"Details\", \"helpUri\": \"https://example.com\", \"severity\": \"HIGH\", "
                + "\"tags\": [\"security\"], \"standards\": {\"cwe\": [798]}}"));
    }

    @Test(description = "test that a rules.json that is not a JSON array fails with a scan error",
            dataProvider = "invalidRuleFiles")
    void testInvalidRuleFile(String content, String found) {
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> ProjectAnalyzer.getRuleJsonArray(PLUGIN, content));
        Assert.assertEquals(exception.getMessage(), "invalid json format for 'rules.json' in plugin '" + PLUGIN
                + "'. expected an array, but found: " + found);
    }

    @DataProvider
    Object[][] invalidRuleFiles() {
        return new Object[][]{
                {"{\"id\": 1}", "{\"id\":1}"},
                {"  ", "nothing"},
        };
    }

    @Test(description = "test that a rules.json that is not valid JSON fails with the position of the error",
            dataProvider = "unparsableRuleFiles")
    void testUnparsableRuleFile(String content, String reason) {
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> ProjectAnalyzer.getRuleJsonArray(PLUGIN, content));
        Assert.assertEquals(exception.getMessage(), "invalid json in 'rules.json' of plugin '" + PLUGIN + "': "
                + reason);
    }

    @DataProvider
    Object[][] unparsableRuleFiles() {
        String rule = "{\"id\": 1, \"kind\": \"BUG\", \"description\": \"d\"}";
        return new Object[][]{
                {"[{\"id\": 1,\n  \"kind\" \"BUG\"}]", "Expected ':' at line 2 column 11 path $[0].kind"},
                {"[" + rule + "] []", "unexpected content after the rules at line 1 column 49"},
                {"[" + rule + ",]", "the rule at index 1 is empty or null, as after a trailing comma"},
                {"[" + rule + ", null]", "the rule at index 1 is empty or null, as after a trailing comma"},
        };
    }

    @Test(description = "test that a rules.json is read leniently, as Gson does")
    void testLenientRuleFile() throws IOException {
        String content = ProjectAnalyzer.readRuleFile(new ByteArrayInputStream(("""
                [
                  // rule 1
                  {'id': 1, kind: BUG, "description": "first
                  line"}
                ]""").getBytes(StandardCharsets.UTF_8)));
        JsonArray rules = ProjectAnalyzer.getRuleJsonArray(PLUGIN, content);
        Assert.assertEquals(rules.size(), 1);
        JsonObject rule = ProjectAnalyzer.requireValidRule(PLUGIN, rules.get(0));
        Assert.assertEquals(rule.get("kind").getAsString(), "BUG");
        Assert.assertEquals(rule.get("description").getAsString(), "first\n  line");
    }
}
