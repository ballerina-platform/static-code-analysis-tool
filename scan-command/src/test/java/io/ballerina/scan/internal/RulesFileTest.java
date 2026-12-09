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

import io.ballerina.scan.CodeExample;
import io.ballerina.scan.Issue;
import io.ballerina.scan.IssueDetails;
import io.ballerina.scan.RemediationEffort;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleExamples;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.RuleText;
import io.ballerina.scan.Source;
import io.ballerina.scan.utils.ScanToolException;
import io.ballerina.tools.diagnostics.Location;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.wso2.ballerinalang.compiler.diagnostic.BLangDiagnosticLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Tests the rules.json format of schema version 2: the object form of the file, the fields it adds, and how the
 * message template of a rule gives the message of an issue.
 *
 * @since 0.15.0
 */
public class RulesFileTest {
    private static final String PLUGIN = "exampleOrg/exampleName";
    private static final String RULE = "{\"id\": 1, \"kind\": \"BUG\", \"description\": \"A value is wrong.\"";
    // The fields that a rule of schema version 2 requires beyond those of a bare array
    private static final String VERSION_2_FIELDS = ", \"name\": \"Values should be right\", \"severity\": \"LOW\", "
            + "\"lifecycle\": {\"added\": {\"distribution\": \"2201.13.0\"}}";

    @Test(description = "test that the object form and the bare array of rules give the same rules")
    void testFileForms() {
        List<RuleImpl.Builder> array = RulesFile.loadRules(PLUGIN, "[" + RULE + "}]");
        List<RuleImpl.Builder> object = RulesFile.loadRules(PLUGIN, "{\"$schema\": \"https://example.com/s.json\", "
                + "\"schemaVersion\": \"2.0\", \"rules\": [" + RULE + VERSION_2_FIELDS + "}]}");
        Assert.assertEquals(array.size(), 1);
        Assert.assertEquals(object.size(), 1);
        Assert.assertEquals(object.get(0).build().description(), array.get(0).build().description());
        Assert.assertEquals(RulesFile.loadRules(PLUGIN, "{\"schemaVersion\": \"2.3\", \"rules\": []}"), List.of());
    }

    @DataProvider
    Object[][] invalidFiles() {
        return new Object[][]{
                {"{\"rules\": []}", "expected a 'schemaVersion' of 2.x, such as \"2.0\", but found: nothing"},
                {"{\"schemaVersion\": \"3.0\", \"rules\": []}",
                        "expected a 'schemaVersion' of 2.x, such as \"2.0\", but found: \"3.0\""},
                {"{\"schemaVersion\": 2, \"rules\": []}",
                        "expected a 'schemaVersion' of 2.x, such as \"2.0\", but found: 2"},
        };
    }

    @Test(description = "test that a file of another schema version is not read", dataProvider = "invalidFiles")
    void testInvalidSchemaVersion(String content, String reason) {
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> RulesFile.loadRules(PLUGIN, content));
        Assert.assertEquals(exception.getMessage(), "invalid json in 'rules.json' of plugin '" + PLUGIN + "': "
                + reason);
    }

    @DataProvider
    Object[][] missingVersion2Fields() {
        String lifecycle = "an object with an 'added' stage";
        return new Object[][]{
                {", \"severity\": \"LOW\", \"lifecycle\": {\"added\": {}}", "name", "a string", "nothing"},
                {", \"name\": \"n\", \"severity\": null, \"lifecycle\": {\"added\": {}}", "severity", "a string",
                        "nothing"},
                {", \"name\": \"n\", \"severity\": \"LOW\"", "lifecycle", lifecycle, "nothing"},
                {", \"name\": \"n\", \"severity\": \"LOW\", \"lifecycle\": {\"deprecated\": {}}", "lifecycle",
                        lifecycle, "{\"deprecated\":{}}"},
                {", \"name\": \" \", \"severity\": \"LOW\", \"lifecycle\": {\"added\": {}}", "name",
                        "a string that is not blank", "\" \""},
        };
    }

    @Test(description = "test that a rule of schema version 2 needs a name, a severity and when it was added",
            dataProvider = "missingVersion2Fields")
    void testMissingVersion2Field(String fields, String field, String expected, String found) {
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> RulesFile.loadRules(PLUGIN, "{\"schemaVersion\": \"2.0\", \"rules\": [" + RULE + fields + "}]}"));
        Assert.assertEquals(exception.getMessage(), "invalid '" + field + "' for rule 1 in plugin '" + PLUGIN
                + "'. Expected " + expected + ", but found: " + found);
        // A bare array predates schema version 2, so it does not need them
        Assert.assertEquals(RulesFile.loadRules(PLUGIN, "[" + RULE + fields + "}]").size(), 1);
    }

    @Test(description = "test that an object without the rules array is reported as not holding rules")
    void testObjectWithoutRules() {
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> RulesFile.loadRules(PLUGIN, "{\"schemaVersion\": \"2.0\"}"));
        Assert.assertEquals(exception.getMessage(), "invalid json format for 'rules.json' in plugin '" + PLUGIN
                + "'. expected an array of rules, or an object with a 'rules' array, but found: "
                + "{\"schemaVersion\":\"2.0\"}");
    }

    @Test(description = "test the fields that schema version 2 adds")
    void testNewFields() {
        List<RuleImpl.Builder> rules = RulesFile.loadRules(PLUGIN, "[" + RULE + ", "
                + "\"name\": \"Values should be right\", "
                + "\"exceptions\": [\"A constant is not reported.\", \"A test is not reported.\"], "
                + "\"message\": {\"template\": \"'{0}' is wrong.\", \"parameters\": [\"value\"], "
                + "\"default\": \"This value is wrong.\"}, "
                + "\"hint\": {\"template\": \"Fix '{0}'.\", \"parameters\": [\"value\"], "
                + "\"default\": \"Fix the value.\"}, "
                + "\"remediationEffort\": \"MAJOR\", "
                + "\"examples\": {\"noncompliant\": [{\"code\": \"int x = 1; // Noncompliant\\n\"}], "
                + "\"compliant\": [{\"description\": \"Use 2.\", \"code\": \"int x = 2;\\n\"}]}, "
                + "\"lifecycle\": {\"added\": {\"distribution\": \"2201.13.0\"}}, "
                + "\"extensions\": {\"sonar\": {\"cleanCodeAttribute\": \"LOGICAL\"}}}]");
        Rule rule = RuleFactory.createRule(rules.get(0), "exampleOrg", "exampleName");
        Assert.assertEquals(rule.name(), "Values should be right");
        Assert.assertEquals(rule.exceptions(), List.of("A constant is not reported.", "A test is not reported."));
        Assert.assertEquals(rule.message(), RuleText.template("'{0}' is wrong.", List.of("value"),
                "This value is wrong."));
        Assert.assertEquals(rule.hintText(), RuleText.template("Fix '{0}'.", List.of("value"), "Fix the value."));
        Assert.assertEquals(rule.hint(), "Fix the value.");
        Assert.assertEquals(rule.remediationEffort(), RemediationEffort.MAJOR);
        Assert.assertEquals(rule.examples(), new RuleExamples(
                List.of(new CodeExample(null, "int x = 1; // Noncompliant\n")),
                List.of(new CodeExample("Use 2.", "int x = 2;\n"))));
    }

    @Test(description = "test the values of a rule without the fields that schema version 2 adds")
    void testDefaults() {
        Rule rule = RuleFactory.createRule(RulesFile.loadRules(PLUGIN, "[" + RULE + ", \"message\": \" \", "
                + "\"exceptions\": [], \"examples\": {}}]").get(0), "exampleOrg", "exampleName");
        Assert.assertEquals(rule.exceptions(), List.of());
        Assert.assertNull(rule.message());
        Assert.assertEquals(rule.remediationEffort(), RemediationEffort.TRIVIAL);
        Assert.assertNull(rule.examples());
    }

    @Test(description = "test that a removed rule stays in the file but is not loaded")
    void testRemovedRule() {
        List<RuleImpl.Builder> rules = RulesFile.loadRules(PLUGIN, "{\"schemaVersion\": \"2.0\", \"rules\": ["
                + RULE + ", \"name\": \"n\", \"severity\": \"LOW\", \"lifecycle\": {\"added\": "
                + "{\"distribution\": \"2201.8.0\"}, \"removed\": "
                + "{\"distribution\": \"2201.14.0\", \"reason\": \"The language rejects it.\"}}}, "
                + "{\"id\": 2, \"kind\": \"BUG\", \"description\": \"d\"" + VERSION_2_FIELDS + "}]}");
        Assert.assertEquals(rules.size(), 1);
        Assert.assertEquals(rules.get(0).build().numericId(), 2);
        // A bare array was read without lifecycles, so its rules are all loaded
        Assert.assertEquals(RulesFile.loadRules(PLUGIN, "[" + RULE + ", \"lifecycle\": {\"removed\": {}}}]").size(),
                1);
    }

    @DataProvider
    Object[][] invalidFields() {
        String effort = "one of [TRIVIAL, EASY, MEDIUM, MAJOR, HIGH, COMPLEX]";
        String text = "a string, or an object with a 'template' string, a 'parameters' array of strings and a "
                + "'default' string";
        String examples = "an object with 'noncompliant' and 'compliant' arrays of objects with a 'code' string "
                + "and an optional 'description' string";
        String lifecycle = "an object whose 'added', 'deprecated' and 'removed' stages are objects";
        return new Object[][]{
                {"exceptions", "\"x\"", "an array of strings"},
                {"exceptions", "[1]", "an array of strings"},
                {"remediationEffort", "\"FAST\"", effort},
                {"remediationEffort", "1", effort},
                {"message", "1", text},
                {"message", "{\"template\": \"x\", \"default\": \"d\"}", text},
                {"message", "{\"template\": 1, \"parameters\": [], \"default\": \"d\"}", text},
                {"message", "{\"template\": \"x\", \"parameters\": [1], \"default\": \"d\"}", text},
                {"message", "{\"template\": \"x\", \"parameters\": []}", text},
                {"hint", "1", text},
                {"hint", "{\"template\": \"x\", \"parameters\": [], \"default\": 1}", text},
                {"examples", "[]", examples},
                {"examples", "{\"compliant\": [{\"description\": \"d\"}]}", examples},
                {"examples", "{\"compliant\": [{\"code\": \"c\", \"description\": 1}]}", examples},
                {"examples", "{\"noncompliant\": [1]}", examples},
                {"examples", "{\"noncompliant\": [{\"description\": \"d\"}]}", examples},
                {"examples", "{\"noncompliant\": {}}", examples},
                {"lifecycle", "\"2201.8.0\"", lifecycle},
                {"lifecycle", "{\"removed\": true}", lifecycle},
        };
    }

    @Test(description = "test a field of the wrong type", dataProvider = "invalidFields")
    void testInvalidField(String field, String value, String expected) {
        String fields = ", \"name\": \"n\", \"severity\": \"LOW\""
                + (field.equals("lifecycle") ? "" : ", \"lifecycle\": {\"added\": {}}");
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> RulesFile.loadRules(PLUGIN, "{\"schemaVersion\": \"2.0\", \"rules\": [" + RULE + fields + ", \""
                        + field + "\": " + value + "}]}"));
        Assert.assertEquals(exception.getMessage(), "invalid '" + field + "' for rule 1 in plugin '" + PLUGIN
                + "'. Expected " + expected + ", but found: " + value.replace(" ", ""));
        String bareArray = "[" + RULE + ", \"" + field + "\": " + value + "}]";
        if (field.equals("hint")) {
            // A bare array has always given a hint as a string
            Assert.expectThrows(ScanToolException.class, () -> RulesFile.loadRules(PLUGIN, bareArray));
        } else {
            // A bare array was read without the fields that schema version 2 adds, so one of another shape is ignored
            Assert.assertEquals(RulesFile.loadRules(PLUGIN, bareArray).size(), 1);
        }
    }

    @DataProvider
    Object[][] invalidTemplates() {
        return new Object[][]{
                {"'{0}' is wrong.", "[]", "the placeholder {0} has no parameter, as 0 parameters are declared"},
                {"'{1}' is wrong.", "[\"value\"]",
                        "the placeholder {1} has no parameter, as 1 parameter is declared"},
                {"It is wrong.", "[\"value\"]", "the parameter at index 0 has no placeholder {0}"},
                {"'{value}' is wrong.", "[\"value\"]",
                        "the '{' at index 1 does not start a placeholder such as {0}; write '{{' for a literal brace"},
                {"'{0}' is {", "[\"value\"]",
                        "the '{' at index 9 does not start a placeholder such as {0}; write '{{' for a literal brace"},
                {"'{0}' is }", "[\"value\"]",
                        "the '}' at index 9 does not close a placeholder; write '}}' for a literal brace"},
                {"'{0}' and '{1}'", "[\"value\", \"value\"]", "the parameter name 'value' is repeated"},
                {"'{0}'", "[\" \"]", "the parameter name ' ' is empty"},
                {" ", "[]", "the template is empty"},
        };
    }

    @Test(description = "test a message template that does not match its parameters", dataProvider = "invalidTemplates")
    void testInvalidTemplate(String template, String parameters, String reason) {
        assertInvalidMessage("{\"template\": \"" + template + "\", \"parameters\": " + parameters
                + ", \"default\": \"d\"}", reason);
    }

    @Test(description = "test that the default of a template has no placeholder")
    void testDefaultWithPlaceholder() {
        assertInvalidMessage("{\"template\": \"'{0}' is wrong.\", \"parameters\": [\"value\"], "
                + "\"default\": \"'{0}' is wrong.\"}",
                "the default has a placeholder, but it is used when the values cannot fill the template");
    }

    private static void assertInvalidMessage(String message, String reason) {
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> RulesFile.loadRules(PLUGIN, "{\"schemaVersion\": \"2.0\", \"rules\": [" + RULE
                        + VERSION_2_FIELDS + ", \"message\": " + message + "}]}"));
        Assert.assertEquals(exception.getMessage(), "invalid 'message' for rule 1 in plugin '" + PLUGIN + "': "
                + reason);
        // A bare array ignores a message that it cannot read, as it did before schema version 2
        Rule rule = RuleFactory.createRule(RulesFile.loadRules(PLUGIN, "[" + RULE + ", \"message\": " + message
                + "}]").get(0), "exampleOrg", "exampleName");
        Assert.assertNull(rule.message());
    }

    @Test(description = "test how a template is filled in")
    void testTemplateFormat() {
        RuleText template = RuleText.template("'{1}' is {{not}} '{0}', and '{1}' is '{1}'.",
                List.of("expected", "actual"), "A value is wrong.");
        Assert.assertTrue(template.isTemplate());
        Assert.assertEquals(template.format(Map.of("expected", "a", "actual", "b")),
                "'b' is {not} 'a', and 'b' is 'b'.");
        Assert.assertEquals(template.format(Map.of("expected", "{0}", "actual", "$1", "other", "x")),
                "'$1' is {not} '{0}', and '$1' is '$1'.");
        Assert.assertEquals(template.format(Map.of("expected", "a")), "A value is wrong.");
        Assert.assertEquals(template.format(Map.of("expected", "a", "actual", "`b`")), "A value is wrong.");
        Assert.assertEquals(template.format(Map.of("expected", "a", "actual", "b\nc")), "A value is wrong.");
        Assert.assertEquals(template.format(Map.of("expected", "a", "actual", "b".repeat(61))),
                "A value is wrong.");
        Assert.assertEquals(template.format(Map.of()), "A value is wrong.");
        Assert.assertEquals(template.format(null), "A value is wrong.");

        RuleText fixed = RuleText.fixed("Use {} or '{0}' as it is.");
        Assert.assertFalse(fixed.isTemplate());
        Assert.assertNull(fixed.template());
        Assert.assertEquals(fixed.parameters(), List.of());
        Assert.assertEquals(fixed.format(Map.of("value", "ignored")), "Use {} or '{0}' as it is.");
        Assert.assertEquals(fixed.format(null), "Use {} or '{0}' as it is.");
    }

    @Test(description = "test that the message of an issue is its own, its rule's filled in, or the description")
    void testIssueMessage() {
        RuleImpl template = RuleImpl.builder().id("ballerina:1").numericId(1).ruleKind(RuleKind.BUG)
                .description("A value is wrong.")
                .message(RuleText.template("'{0}' is wrong.", List.of("value"), "This value is wrong.")).build();
        RuleImpl fixed = RuleImpl.builder().id("ballerina:2").numericId(2).ruleKind(RuleKind.BUG)
                .description("A value is wrong.").message(RuleText.fixed("This value is wrong.")).build();
        RuleImpl none = RuleImpl.builder().id("ballerina:3").numericId(3).ruleKind(RuleKind.BUG)
                .description("A value is wrong.").build();

        Assert.assertEquals(issue(template, IssueDetails.builder().argument("value", "x").build()).message(),
                "'x' is wrong.");
        Assert.assertEquals(issue(template, IssueDetails.builder().argument("other", "x").build()).message(),
                "This value is wrong.");
        Assert.assertEquals(issue(template, null).message(), "This value is wrong.");
        Assert.assertEquals(issue(template, IssueDetails.builder().message("Own message.").argument("value", "x")
                .build()).message(), "Own message.");
        Assert.assertEquals(issue(fixed, null).message(), "This value is wrong.");
        Assert.assertEquals(issue(fixed, IssueDetails.builder().argument("value", "x").build()).message(),
                "This value is wrong.");
        Assert.assertEquals(issue(none, IssueDetails.builder().argument("value", "x").build()).message(),
                "A value is wrong.");
        Assert.expectThrows(NullPointerException.class, () -> IssueDetails.builder().argument(null, "x"));
    }

    @Test(description = "test that a rule an analyzer implemented itself keeps the new fields when copied")
    void testCopiedRule() {
        RuleExamples examples = new RuleExamples(List.of(new CodeExample(null, "x")), null);
        Rule rule = new Rule() {
            @Override
            public String id() {
                return "exampleOrg/exampleName:1";
            }

            @Override
            public int numericId() {
                return 1;
            }

            @Override
            public String description() {
                return "A value is wrong.";
            }

            @Override
            public RuleKind kind() {
                return RuleKind.BUG;
            }

            @Override
            public List<String> exceptions() {
                return List.of("A constant is not reported.");
            }

            @Override
            public RuleText message() {
                return RuleText.fixed("This value is wrong.");
            }

            @Override
            public RemediationEffort remediationEffort() {
                return RemediationEffort.HIGH;
            }

            @Override
            public RuleExamples examples() {
                return examples;
            }
        };
        RuleImpl copy = RuleImpl.of(rule);
        Assert.assertEquals(copy.exceptions(), rule.exceptions());
        Assert.assertEquals(copy.message(), rule.message());
        Assert.assertEquals(copy.remediationEffort(), RemediationEffort.HIGH);
        Assert.assertEquals(copy.examples(), examples);
        Assert.assertEquals(issue(rule, null).message(), "This value is wrong.");
    }

    @Test(description = "test that the optional parts of the examples and the lifecycle of a rule may be null")
    void testNullOptionalParts() {
        List<RuleImpl.Builder> rules = RulesFile.loadRules(PLUGIN, "{\"schemaVersion\": \"2.0\", \"rules\": ["
                + RULE + ", \"name\": \"n\", \"severity\": \"LOW\", "
                + "\"lifecycle\": {\"added\": {}, \"deprecated\": null}, "
                + "\"examples\": {\"noncompliant\": null, "
                + "\"compliant\": [{\"code\": \"c\", \"description\": null}]}}]}");
        Assert.assertEquals(rules.get(0).build().examples(), new RuleExamples(null,
                List.of(new CodeExample(null, "c"))));
    }

    @DataProvider
    Object[][] invalidRules() {
        return new Object[][]{
                {"[1]", "1"},
                {"[\"rule\"]", "\"rule\""},
                {"[{\"id\": 1, \"description\": \"d\"}]", "{\"id\":1,\"description\":\"d\"}"},
                {"[{\"id\": 1, \"kind\": \"BUG\"}]", "{\"id\":1,\"kind\":\"BUG\"}"},
                {"[{\"id\": 0, \"kind\": \"BUG\", \"description\": \"d\"}]",
                        "{\"id\":0,\"kind\":\"BUG\",\"description\":\"d\"}"},
        };
    }

    @Test(description = "test that an entry of a bare array that is not a rule is reported as it is",
            dataProvider = "invalidRules")
    void testInvalidRule(String content, String rule) {
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> RulesFile.loadRules(PLUGIN, content));
        Assert.assertTrue(exception.getMessage().endsWith(rule), exception.getMessage());
    }

    @Test(description = "test that content after the rules that the reader cannot read is reported with its position")
    void testInvalidContentAfterRules() {
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> RulesFile.loadRules(PLUGIN, "[] }"));
        Assert.assertTrue(exception.getMessage().startsWith("invalid json in 'rules.json' of plugin '" + PLUGIN
                + "': "), exception.getMessage());
        Assert.assertTrue(exception.getMessage().contains("line 1 column 4"), exception.getMessage());
    }

    @Test(description = "test that a blank hint counts as none")
    void testBlankHint() {
        Assert.assertNull(ruleWithHint(" ").hintText());
        Assert.assertNull(ruleWithHint(null).hintText());
        Assert.assertEquals(ruleWithHint("Fix it.").hintText(), RuleText.fixed("Fix it."));
        Assert.assertEquals(ruleWithHint("Fix it.").hint(), "Fix it.");
    }

    private static RuleImpl ruleWithHint(String hint) {
        return RuleImpl.builder().id("ballerina:1").numericId(1).ruleKind(RuleKind.BUG)
                .description("A value is wrong.").hint(hint).build();
    }

    @DataProvider
    Object[][] issueTexts() {
        return new Object[][]{
                {"It is wrong.", "Fix it.", "It is wrong. Fix it."},
                {"It is wrong!", "Fix it.", "It is wrong! Fix it."},
                {"Is it wrong?", "Fix it.", "Is it wrong? Fix it."},
                {"It is wrong", " Fix it. ", "It is wrong. Fix it."},
                {" It is wrong ", null, "It is wrong"},
                {"It is wrong", " ", "It is wrong"},
        };
    }

    @Test(description = "test that a blank hint of an issue implemented elsewhere is left out of its text")
    void testBlankIssueHint() {
        RuleImpl rule = RuleImpl.builder().id("ballerina:1").numericId(1).ruleKind(RuleKind.BUG)
                .description("A value is wrong.").build();
        Issue issue = new Issue() {
            @Override
            public Location location() {
                return new BLangDiagnosticLocation("main.bal", 0, 0, 0, 1, 0, 1);
            }

            @Override
            public Rule rule() {
                return rule;
            }

            @Override
            public Source source() {
                return Source.EXTERNAL;
            }

            @Override
            public String hint() {
                return " ";
            }
        };
        Assert.assertEquals(IssueImpl.text(issue), "A value is wrong.");
    }

    @Test(description = "test that the text of an issue is its message followed by its hint",
            dataProvider = "issueTexts")
    void testIssueText(String message, String hint, String text) {
        RuleImpl rule = RuleImpl.builder().id("ballerina:1").numericId(1).ruleKind(RuleKind.BUG)
                .description("A value is wrong.").build();
        Assert.assertEquals(IssueImpl.text(issue(rule, IssueDetails.builder().message(message).hint(hint).build())),
                text);
    }

    @Test(description = "test that a rule an analyzer implemented itself has no null exception")
    void testCopiedRuleExceptions() {
        List<String> exceptionsWithNull = new ArrayList<>();
        exceptionsWithNull.add(null);
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> RuleImpl.of(analyzerRule(exceptionsWithNull)));
        Assert.assertEquals(exception.getMessage(),
                "rule 'exampleOrg/exampleName:1' cannot be reported: its exceptions contain null");
        Assert.assertEquals(RuleImpl.of(analyzerRule(null)).exceptions(), List.of());
    }

    private static Rule analyzerRule(List<String> exceptions) {
        return new Rule() {
            @Override
            public String id() {
                return "exampleOrg/exampleName:1";
            }

            @Override
            public int numericId() {
                return 1;
            }

            @Override
            public String description() {
                return "A value is wrong.";
            }

            @Override
            public RuleKind kind() {
                return RuleKind.BUG;
            }

            @Override
            public List<String> exceptions() {
                return exceptions;
            }
        };
    }

    private static Issue issue(Rule rule, IssueDetails details) {
        Location location = new BLangDiagnosticLocation("main.bal", 0, 0, 0, 1, 0, 1);
        return new IssueImpl(location, rule, Source.BUILT_IN, "main.bal", "main.bal", null, details);
    }
}
