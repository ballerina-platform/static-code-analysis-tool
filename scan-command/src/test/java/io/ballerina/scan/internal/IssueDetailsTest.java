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

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.ballerina.compiler.syntax.tree.ModulePartNode;
import io.ballerina.projects.Document;
import io.ballerina.projects.Module;
import io.ballerina.projects.Project;
import io.ballerina.projects.directory.ProjectLoader;
import io.ballerina.projects.util.ProjectUtils;
import io.ballerina.scan.BaseTest;
import io.ballerina.scan.Issue;
import io.ballerina.scan.IssueDetails;
import io.ballerina.scan.Reporter;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.RuleText;
import io.ballerina.scan.ScannerContext;
import io.ballerina.scan.Source;
import io.ballerina.scan.utils.ScanToolException;
import io.ballerina.scan.utils.ScanUtils;
import io.ballerina.tools.diagnostics.Location;
import io.ballerina.tools.text.LineRange;
import io.ballerina.tools.text.TextRange;
import org.testng.Assert;
import org.testng.annotations.Test;
import org.wso2.ballerinalang.compiler.diagnostic.BLangDiagnosticLocation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static io.ballerina.scan.ScanReportTestUtils.readScanReportData;

/**
 * Tests the static and dynamic fix hints of issues: {@link Rule#hint()}, {@link IssueDetails}, and how the message
 * and hint of an issue reach the reports.
 *
 * @since 0.15.0
 */
public class IssueDetailsTest extends BaseTest {
    private static final String PLUGIN = "exampleOrg/exampleName";
    private static final IssueDetails DETAILS = IssueDetails.builder()
            .message("Variable 'password' holds a hard-coded secret")
            .hint("Make 'password' a configurable variable")
            .build();
    private static final String DETAILS_TEXT = "Variable 'password' holds a hard-coded secret. "
            + "Make 'password' a configurable variable";
    private static final String HINT = "Read the secret from a configurable variable.";

    private final Path balProject = testResources.resolve("test-resources")
            .resolve("bal-project-with-analyzer-configurations");

    @Test(description = "test that a blank message or hint counts as none, and that details compare by value")
    void testIssueDetailsValues() {
        IssueDetails blank = IssueDetails.builder().message(" ").hint("").build();
        Assert.assertNull(blank.message());
        Assert.assertNull(blank.hint());
        Assert.assertEquals(IssueDetails.builder().build(), blank);

        IssueDetails same = IssueDetails.builder().message(DETAILS.message()).hint(DETAILS.hint()).build();
        Assert.assertEquals(same, DETAILS);
        Assert.assertEquals(same.hashCode(), DETAILS.hashCode());
        Assert.assertNotEquals(IssueDetails.builder().message(DETAILS.message()).build(), DETAILS);
        Assert.assertNotEquals(IssueDetails.builder().message("Another message").hint(DETAILS.hint()).build(), DETAILS);
        Assert.assertNotEquals(IssueDetails.builder().message(DETAILS.message()).hint("Another hint").build(), DETAILS);
        Assert.assertNotEquals(IssueDetails.builder().message(DETAILS.message()).hint(DETAILS.hint())
                .argument("variable", "password").build(), DETAILS);
        Assert.assertNotEquals(DETAILS, "not details");
        Assert.assertEquals(DETAILS.toString(), "IssueDetails[message=Variable 'password' holds a hard-coded "
                + "secret, hint=Make 'password' a configurable variable, arguments={}]");
    }

    @Test(description = "test that the values of an issue are kept by name, and a later or null value replaces one")
    void testIssueDetailsArguments() {
        IssueDetails details = IssueDetails.builder()
                .argument("variable", "token")
                .argument("function", "connect")
                .argument("variable", "password")
                .argument("removed", "x")
                .argument("removed", null)
                .build();
        Assert.assertEquals(details.arguments(), Map.of("variable", "password", "function", "connect"));
        Assert.assertEquals(List.copyOf(details.arguments().keySet()), List.of("variable", "function"));
        Assert.expectThrows(UnsupportedOperationException.class, () -> details.arguments().put("a", "b"));
        Assert.expectThrows(NullPointerException.class, () -> IssueDetails.builder().argument(null, "x"));
        Assert.assertEquals(details, IssueDetails.builder().argument("variable", "password")
                .argument("function", "connect").build());
    }

    @Test(description = "test that the details given with a numeric rule ID and with a rule reach the issue")
    void testReportWithDetails() {
        Rule rule = externalRule("Read the secret from a configurable variable.");
        ReporterImpl reporter = new ReporterImpl(List.of(rule));
        Document document = mainDocument();
        reporter.reportIssue(document, location(document), rule.numericId(), DETAILS);
        reporter.reportIssue(document, location(document), rule, DETAILS);

        for (Issue issue : reporter.getIssues()) {
            Assert.assertEquals(issue.message(), DETAILS.message());
            Assert.assertEquals(issue.hint(), DETAILS.hint());
        }
    }

    @Test(description = "test that an issue without details uses the description and hint of its rule")
    void testIssueFallsBackToRule() {
        Rule rule = externalRule("Read the secret from a configurable variable.");
        Rule ruleWithoutHint = RuleFactory.createRule(2, "A rule without a hint", RuleKind.BUG, "exampleOrg",
                "exampleName");
        ReporterImpl reporter = new ReporterImpl(List.of(rule, ruleWithoutHint));
        Document document = mainDocument();
        reporter.reportIssue(document, location(document), rule.numericId());
        reporter.reportIssue(document, location(document), rule.numericId(), IssueDetails.builder()
                .message("Variable 'token' holds a hard-coded secret").build());
        reporter.reportIssue(document, location(document), ruleWithoutHint);

        List<Issue> issues = reporter.getIssues();
        Assert.assertEquals(issues.get(0).message(), rule.description());
        Assert.assertEquals(issues.get(0).hint(), "Read the secret from a configurable variable.");
        Assert.assertEquals(issues.get(1).message(), "Variable 'token' holds a hard-coded secret");
        Assert.assertEquals(issues.get(1).hint(), "Read the secret from a configurable variable.");
        Assert.assertEquals(issues.get(2).message(), "A rule without a hint");
        Assert.assertNull(issues.get(2).hint());
    }

    @Test(description = "test that the templates of a rule are filled in with the values of an issue, or give "
            + "their defaults")
    void testIssueFillsInTemplates() {
        Rule templated = RuleFactory.createRule(RuleImpl.builder()
                .numericId(3)
                .description("A secret is written in the source.")
                .ruleKind(RuleKind.VULNERABILITY)
                .message(RuleText.template("`{0}` holds a hard-coded secret.", List.of("variable"),
                        "This value is a hard-coded secret."))
                .hintText(RuleText.template("Read `{1}` in `{0}` from a configurable variable.",
                        List.of("function", "variable"), HINT)), "exampleOrg", "exampleName");
        ReporterImpl reporter = new ReporterImpl(List.of(templated));
        Document document = mainDocument();
        List<IssueDetails> reports = List.of(
                IssueDetails.builder().argument("variable", "token").argument("function", "connect").build(),
                IssueDetails.builder().argument("variable", "token").build(),
                IssueDetails.builder().build(),
                IssueDetails.builder().argument("variable", "a".repeat(61)).argument("function", "connect").build(),
                IssueDetails.builder().argument("variable", "a`b").build(),
                IssueDetails.builder().argument("variable", "a\nb").build(),
                IssueDetails.builder().argument("variable", " ").build(),
                IssueDetails.builder().argument("variable", "token").message("Own message.").hint("Own hint.")
                        .build());
        reports.forEach(details -> reporter.reportIssue(document, location(document), templated, details));
        reporter.reportIssue(document, location(document), templated);

        List<String> texts = reporter.getIssues().stream().map(IssueImpl::text).toList();
        Assert.assertEquals(texts, List.of(
                "`token` holds a hard-coded secret. Read `token` in `connect` from a configurable variable.",
                "`token` holds a hard-coded secret. " + HINT,
                "This value is a hard-coded secret. " + HINT,
                "This value is a hard-coded secret. " + HINT,
                "This value is a hard-coded secret. " + HINT,
                "This value is a hard-coded secret. " + HINT,
                "This value is a hard-coded secret. " + HINT,
                "Own message. Own hint.",
                "This value is a hard-coded secret. " + HINT));
        Assert.assertEquals(templated.hint(), HINT);
        Assert.assertEquals(RuleText.template("`{0}` is `{0}`, not {{{1}}}.", List.of("a", "b"), "d")
                .format(Map.of("a", "x", "b", "y", "c", "z")), "`x` is `x`, not {y}.");
        Assert.assertEquals(RuleText.fixed("Use {} or {0} as it is.").format(Map.of("0", "x")),
                "Use {} or {0} as it is.");
        Assert.assertEquals(RuleText.template("{0}", List.of("a"), "d").format(Map.of("a", "it's")), "it's");
    }

    @Test(description = "test that the reports end the message with a period before the hint")
    void testIssueText() {
        Rule rule = externalRule(HINT);
        Rule ruleWithoutHint = RuleFactory.createRule(2, "A rule without a hint", RuleKind.BUG, "exampleOrg",
                "exampleName");
        ReporterImpl reporter = new ReporterImpl(List.of(rule, ruleWithoutHint));
        Document document = mainDocument();
        for (String message : List.of("No period", "A period.", "A question?", "Spaces.  ")) {
            reporter.reportIssue(document, location(document), rule, IssueDetails.builder().message(message).build());
        }
        reporter.reportIssue(document, location(document), ruleWithoutHint,
                IssueDetails.builder().message("No hint").build());
        Assert.assertEquals(reporter.getIssues().stream().map(IssueImpl::text).toList(), List.of(
                "No period. " + HINT, "A period. " + HINT, "A question? " + HINT, "Spaces. " + HINT, "No hint"));
    }

    @Test(description = "test the default methods of Issue, Rule and Reporter for other implementations")
    void testDefaultMethods() {
        Rule rule = new Rule() {
            @Override
            public String id() {
                return "exampleOrg/exampleName:3";
            }

            @Override
            public int numericId() {
                return 3;
            }

            @Override
            public String description() {
                return "A rule of its own";
            }

            @Override
            public RuleKind kind() {
                return RuleKind.CODE_SMELL;
            }
        };
        Assert.assertNull(rule.hint());
        Issue issue = new Issue() {
            @Override
            public Location location() {
                return null;
            }

            @Override
            public Rule rule() {
                return rule;
            }

            @Override
            public Source source() {
                return Source.EXTERNAL;
            }
        };
        Assert.assertEquals(issue.message(), "A rule of its own");
        Assert.assertNull(issue.hint());

        List<String> reports = new ArrayList<>();
        Reporter reporter = new Reporter() {
            @Override
            public void reportIssue(Document reportedDocument, Location location, int ruleId) {
                reports.add("id " + ruleId);
            }

            @Override
            public void reportIssue(Document reportedDocument, Location location, Rule reportedRule) {
                reports.add("rule " + reportedRule.id());
            }
        };
        reporter.reportIssue(null, null, 3, DETAILS);
        reporter.reportIssue(null, null, rule, DETAILS);
        Assert.assertEquals(reports, List.of("id 3", "rule exampleOrg/exampleName:3"));
    }

    @Test(description = "test that the context of an analyzer records the details and passes them on")
    void testRecordingContextPassesDetails() {
        Rule rule = externalRule(null);
        List<IssueDetails> passedOn = new ArrayList<>();
        Reporter wrapped = new Reporter() {
            @Override
            public void reportIssue(Document reportedDocument, Location location, int ruleId) {
                Assert.fail("The details were not passed on");
            }

            @Override
            public void reportIssue(Document reportedDocument, Location location, Rule reportedRule) {
                Assert.fail("The details were not passed on");
            }

            @Override
            public void reportIssue(Document reportedDocument, Location location, int ruleId, IssueDetails details) {
                passedOn.add(details);
            }

            @Override
            public void reportIssue(Document reportedDocument, Location location, Rule reportedRule,
                                    IssueDetails details) {
                passedOn.add(details);
            }
        };
        ScannerContext context = new ScannerContext() {
            @Override
            public Reporter getReporter() {
                return wrapped;
            }

            @Override
            public Map<String, Object> userData() {
                return Map.of();
            }
        };
        RecordingScannerContext recording = new RecordingScannerContext(context, List.of(rule));
        Document document = mainDocument();
        recording.getReporter().reportIssue(document, location(document), rule.numericId(), DETAILS);
        recording.getReporter().reportIssue(document, location(document), rule, DETAILS);

        Assert.assertEquals(passedOn, List.of(DETAILS, DETAILS));
        Assert.assertEquals(recording.issues().size(), 2);
        recording.issues().forEach(issue -> Assert.assertEquals(issue.message(), DETAILS.message()));
    }

    @Test(description = "test the hint of an analyzer rule read from its rules.json")
    void testHintInRulesJson() {
        JsonObject withHint = JsonParser.parseString("{\"id\": 1, \"kind\": \"BUG\", \"description\": \"d\", "
                + "\"hint\": \"Fix it.\"}").getAsJsonObject();
        RulesFile.requireValidRule(PLUGIN, withHint);
        Rule rule = RuleFactory.createRule(new Gson().fromJson(withHint, CoreRuleDefinition.class).toRuleBuilder(),
                "exampleOrg", "exampleName");
        Assert.assertEquals(rule.hint(), "Fix it.");
        Assert.assertEquals(rule.hintText(), RuleText.fixed("Fix it."));

        JsonObject withTemplate = JsonParser.parseString("{\"id\": 1, \"kind\": \"BUG\", \"description\": \"d\", "
                + "\"hint\": {\"template\": \"Fix `{0}`.\", \"parameters\": [\"name\"], \"default\": \"Fix it.\"}}")
                .getAsJsonObject();
        RulesFile.requireValidRule(PLUGIN, withTemplate);
        Rule templated = RuleFactory.createRule(new Gson().fromJson(withTemplate, CoreRuleDefinition.class)
                .toRuleBuilder(), "exampleOrg", "exampleName");
        Assert.assertEquals(templated.hint(), "Fix it.");
        Assert.assertEquals(templated.hintText(), RuleText.template("Fix `{0}`.", List.of("name"), "Fix it."));

        RulesFile.requireValidRule(PLUGIN, JsonParser.parseString(
                "{\"id\": 1, \"kind\": \"BUG\", \"description\": \"d\", \"hint\": null}"));
        for (String hint : List.of("1", "true", "[\"Fix it.\"]", "{}",
                "{\"template\": \"Fix `{0}`.\", \"parameters\": [\"name\"]}")) {
            JsonObject invalid = JsonParser.parseString("{\"id\": 1, \"kind\": \"BUG\", \"description\": \"d\", "
                    + "\"hint\": " + hint + "}").getAsJsonObject();
            ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                    () -> RulesFile.requireValidRule(PLUGIN, invalid));
            Assert.assertEquals(exception.getMessage(), "invalid 'hint' for rule 1 in plugin '" + PLUGIN
                    + "'. Expected a string, or an object with a 'template' string, a 'parameters' array of strings "
                    + "and a 'default' string, but found: " + JsonParser.parseString(hint), hint);
        }
        JsonObject unused = JsonParser.parseString("{\"id\": 1, \"kind\": \"BUG\", \"description\": \"d\", "
                + "\"hint\": {\"template\": \"Fix it.\", \"parameters\": [\"name\"], \"default\": \"Fix it.\"}}")
                .getAsJsonObject();
        ScanToolException exception = Assert.expectThrows(ScanToolException.class,
                () -> RulesFile.requireValidRule(PLUGIN, unused));
        Assert.assertEquals(exception.getMessage(), "invalid 'hint' for rule 1 in plugin '" + PLUGIN
                + "': the parameter at index 0 has no placeholder {0}");
    }

    @Test(description = "test that every core rule has a hint, and that a copied rule keeps its hint")
    void testRuleHints() {
        for (CoreRule coreRule : CoreRule.values()) {
            String hint = coreRule.rule().hint();
            Assert.assertNotNull(hint, coreRule.rule().id());
            Assert.assertFalse(hint.isBlank(), coreRule.rule().id());
        }
        Rule rule = new AnalyzerRule("Fix it.");
        Assert.assertEquals(RuleImpl.of(rule).hint(), "Fix it.");
        Assert.assertNull(RuleImpl.of(new AnalyzerRule(" ")).hint());
    }

    @Test(description = "test that the reports give the message and hint of an issue as one text, without a hint "
            + "field")
    void testReports() throws IOException {
        Rule rule = externalRule("Read the secret from a configurable variable.");
        Rule ruleWithoutHint = RuleFactory.createRule(2, "A rule without a hint", RuleKind.BUG, "exampleOrg",
                "exampleName");
        ReporterImpl reporter = new ReporterImpl(List.of(rule, ruleWithoutHint));
        Project project = ProjectLoader.load(balProject).project();
        Document document = mainDocument(project);
        reporter.reportIssue(document, location(document), rule, DETAILS);
        reporter.reportIssue(document, location(document), ruleWithoutHint);
        List<Issue> issues = reporter.getIssues();

        JsonArray json = JsonParser.parseString(ScanUtils.convertIssuesToJsonString(issues, project, Map.of()))
                .getAsJsonArray();
        JsonObject detailed = issueWithRule(json, rule.id());
        Assert.assertEquals(detailed.get("message").getAsString(), DETAILS_TEXT);
        Assert.assertFalse(detailed.has("hint"));
        Assert.assertFalse(detailed.getAsJsonObject("rule").has("hint"));
        JsonObject plain = issueWithRule(json, ruleWithoutHint.id());
        Assert.assertEquals(plain.get("message").getAsString(), "A rule without a hint");
        Assert.assertFalse(plain.has("hint"));
        Assert.assertFalse(plain.getAsJsonObject("rule").has("hint"));

        JsonObject run = JsonParser.parseString(ScanUtils.convertIssuesToSarifString(issues, project))
                .getAsJsonObject().getAsJsonArray("runs").get(0).getAsJsonObject();
        for (JsonElement element : run.getAsJsonArray("results")) {
            JsonObject result = element.getAsJsonObject();
            if (result.get("ruleId").getAsString().equals(rule.id())) {
                Assert.assertEquals(result.getAsJsonObject("message").get("text").getAsString(), DETAILS_TEXT);
            } else {
                Assert.assertEquals(result.getAsJsonObject("message").get("text").getAsString(),
                        "A rule without a hint");
            }
            Assert.assertFalse(result.has("properties"));
        }
        for (JsonElement element : run.getAsJsonObject("tool").getAsJsonObject("driver").getAsJsonArray("rules")) {
            JsonObject sarifRule = element.getAsJsonObject();
            JsonObject help = sarifRule.getAsJsonObject("help");
            Assert.assertFalse(sarifRule.getAsJsonObject("properties").has("hint"));
            if (sarifRule.get("id").getAsString().equals(rule.id())) {
                Assert.assertTrue(help.get("markdown").getAsString().endsWith("## How to fix it\n\n" + HINT));
            } else {
                Assert.assertEquals(help.get("text").getAsString(), "Why is this an issue?\n\nA rule without a hint");
            }
        }

        Path reportDir = Files.createTempDirectory("issue-details-report");
        try {
            JsonObject reportData = readScanReportData(ScanUtils.generateScanReport(issues, project,
                    reportDir.toString()));
            List<JsonObject> reportIssues = new ArrayList<>();
            for (JsonElement scannedFile : reportData.getAsJsonArray("scannedFiles")) {
                scannedFile.getAsJsonObject().getAsJsonArray("issues")
                        .forEach(issue -> reportIssues.add(issue.getAsJsonObject()));
            }
            Assert.assertEquals(reportIssues.size(), 2);
            for (JsonObject reportIssue : reportIssues) {
                if (reportIssue.get("ruleID").getAsString().equals(rule.id())) {
                    Assert.assertEquals(reportIssue.get("message").getAsString(), DETAILS_TEXT);
                } else {
                    Assert.assertEquals(reportIssue.get("message").getAsString(), "A rule without a hint");
                }
                Assert.assertFalse(reportIssue.has("hint"));
            }
        } finally {
            ProjectUtils.deleteDirectory(reportDir);
        }
    }

    private static JsonObject issueWithRule(JsonArray issues, String ruleId) {
        for (JsonElement issue : issues) {
            if (issue.getAsJsonObject().getAsJsonObject("rule").get("id").getAsString().equals(ruleId)) {
                return issue.getAsJsonObject();
            }
        }
        throw new AssertionError("No issue of " + ruleId);
    }

    private static Rule externalRule(String hint) {
        return RuleFactory.createRule(RuleImpl.builder()
                .numericId(1)
                .description("A secret is written in the source")
                .ruleKind(RuleKind.VULNERABILITY)
                .hint(hint), "exampleOrg", "exampleName");
    }

    private Document mainDocument() {
        return mainDocument(ProjectLoader.load(balProject).project());
    }

    private static Document mainDocument(Project project) {
        Module module = project.currentPackage().getDefaultModule();
        return module.documentIds().stream().map(module::document)
                .filter(document -> document.name().equals("main.bal")).findFirst().orElseThrow();
    }

    private static Location location(Document document) {
        ModulePartNode modulePartNode = document.syntaxTree().rootNode();
        LineRange lineRange = modulePartNode.location().lineRange();
        TextRange textRange = modulePartNode.location().textRange();
        return new BLangDiagnosticLocation(lineRange.fileName(), lineRange.startLine().line(),
                lineRange.endLine().line(), lineRange.startLine().offset(), lineRange.endLine().offset(),
                textRange.startOffset(), textRange.length());
    }

    // A rule an analyzer implements itself, giving only a description and a hint
    private record AnalyzerRule(String hint) implements Rule {
        @Override
        public String id() {
            return "exampleOrg/exampleName:4";
        }

        @Override
        public int numericId() {
            return 4;
        }

        @Override
        public String description() {
            return "A rule of its own";
        }

        @Override
        public RuleKind kind() {
            return RuleKind.CODE_SMELL;
        }
    }
}
