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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.ballerina.projects.Project;
import io.ballerina.projects.directory.ProjectLoader;
import io.ballerina.projects.util.ProjectUtils;
import io.ballerina.scan.BaseTest;
import io.ballerina.scan.Issue;
import io.ballerina.scan.OwaspCoverage;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.Severity;
import io.ballerina.scan.Source;
import io.ballerina.scan.Standards;
import io.ballerina.scan.utils.ScanUtils;
import org.testng.Assert;
import org.testng.annotations.Test;
import org.wso2.ballerinalang.compiler.diagnostic.BLangDiagnosticLocation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static io.ballerina.scan.ScanReportTestUtils.readScanReportData;

/**
 * Tests verifying that optional rule metadata fields are included in, or omitted from, the
 * Ballerina JSON and SARIF output depending on whether the underlying rule's bundled metadata
 * specifies them.
 *
 * @since 1.0.0
 */
public final class CoreRuleOutputTest extends BaseTest {
    private final Path balProject = testResources.resolve("test-resources")
            .resolve("bal-project-with-analyzer-configurations");

    private final BLangDiagnosticLocation location = buildLocationWithinFile(balProject.resolve("main.bal"));

    private static BLangDiagnosticLocation buildLocationWithinFile(Path filePath) {
        try {
            int length = (int) Math.min(20, Files.size(filePath));
            return new BLangDiagnosticLocation("main.bal", 1, 0, 1, length, 0, length);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test(description = "test that standards is omitted, tags stay general, and severity/snippet are present "
            + "in the Ballerina JSON output")
    void testOptionalFieldsOmittedFromJsonOutput() {
        Issue issue = new IssueImpl(location, CoreRule.PUBLIC_NON_ISOLATED_FUNCTION_CONSTRUCT.rule(), Source.BUILT_IN,
                "main.bal", balProject.resolve("main.bal").toString());
        String json = ScanUtils.convertIssuesToJsonString(List.of(issue), ProjectLoader.loadProject(balProject),
                Map.of());

        Assert.assertFalse(json.contains("\"standards\""),
                "standards should be omitted since rule 3's metadata does not specify any CWE/OWASP coverage");
        Assert.assertTrue(json.contains("\"severity\": \"LOW\""),
                "severity should be present since every core rule now specifies one");
        Assert.assertTrue(json.contains("\"tags\""), "tags should still be present");
        Assert.assertTrue(json.contains("\"details\""),
                "details should be serialized as \"details\" in the Ballerina JSON output");
        Assert.assertTrue(json.contains("\"snippet\": \""), "snippet should be a plain string in Ballerina JSON");
    }

    @Test(description = "test that standards is included in the Ballerina JSON output when specified")
    void testStandardsIncludedInJsonOutputWhenSpecified() {
        Issue issue = new IssueImpl(location, CoreRule.AVOID_CHECKPANIC.rule(), Source.BUILT_IN, "main.bal",
                balProject.resolve("main.bal").toString());
        String json = ScanUtils.convertIssuesToJsonString(List.of(issue), ProjectLoader.loadProject(balProject),
                Map.of());

        Assert.assertTrue(json.contains("\"helpUri\": \"https://ballerina.io/learn/scan-rules/#ballerina-1\""),
                "helpUri should point to the rule ID anchor of rule 1");
        Assert.assertTrue(json.contains("\"cwe\": ["), "the CWE coverage of rule 1 should be present");
        Assert.assertTrue(json.contains("\"owasp\": ["), "the OWASP coverage of rule 1 should be present");
        Assert.assertFalse(json.contains("\"external/cwe"),
                "Ballerina JSON tags should not embed external/cwe entries (that's SARIF-only)");
    }

    @Test(description = "test that the HTML report data carries the metadata of a rule")
    void testRuleMetadataInScanReport() throws IOException {
        Project project = ProjectLoader.loadProject(balProject);
        Issue issue = new IssueImpl(location, CoreRule.AVOID_CHECKPANIC.rule(), Source.BUILT_IN, "main.bal",
                balProject.resolve("main.bal").toString());
        Path reportPath = ScanUtils.generateScanReport(List.of(issue), project, "metadata-report");
        try {
            JsonObject reportIssue = readScanReportData(reportPath).getAsJsonArray("scannedFiles").get(0)
                    .getAsJsonObject().getAsJsonArray("issues").get(0).getAsJsonObject();
            Assert.assertEquals(reportIssue.get("name").getAsString(), "\"checkpanic\" should not be used");
            Assert.assertEquals(reportIssue.get("severity").getAsString(), "LOW");
            Assert.assertEquals(reportIssue.get("details").getAsString(), CoreRule.AVOID_CHECKPANIC.rule().details());
            Assert.assertEquals(reportIssue.get("helpUri").getAsString(),
                    "https://ballerina.io/learn/scan-rules/#ballerina-1");
            Assert.assertEquals(reportIssue.get("tags").toString(), "[\"error-handling\"]");
            Assert.assertEquals(reportIssue.get("cwe").toString(), "[248,636]");
            Assert.assertEquals(reportIssue.get("owasp").toString(), "[{\"year\":2025,\"categories\":[10]}]");
        } finally {
            ProjectUtils.deleteDirectory(balProject.resolve("metadata-report"));
        }
    }

    @Test(description = "test that standards-derived tags are present in the SARIF output but not in tags")
    void testStandardsDerivedTagsInSarifOutput() {
        Project project = ProjectLoader.loadProject(balProject);
        Issue issue = new IssueImpl(location, CoreRule.AVOID_CHECKPANIC.rule(), Source.BUILT_IN, "main.bal",
                balProject.resolve("main.bal").toString());
        String sarif = ScanUtils.convertIssuesToSarifString(List.of(issue), project);

        Assert.assertTrue(sarif.contains("\"external/cwe/cwe-248\""),
                "SARIF properties.tags should include a generated CWE tag");
        Assert.assertTrue(sarif.contains("\"external/cwe/cwe-636\""),
                "SARIF properties.tags should include a generated CWE tag");
        Assert.assertTrue(sarif.contains("\"external/owasp/owasp-a10-2025\""),
                "SARIF properties.tags should include a generated OWASP tag");
        Assert.assertTrue(sarif.contains("\"level\": \"note\""),
                "rule 1's LOW severity should resolve to the SARIF level note");
        Assert.assertFalse(sarif.contains("\"enabled\""), "defaultConfiguration should no longer include enabled");
        Assert.assertTrue(sarif.contains("\"snippet\": {"), "SARIF region.snippet should stay a nested object");
    }

    @Test(description = "test that a rule with no severity falls back to the RuleKind-based SARIF level")
    void testMissingSeverityFallsBackToRuleKindLevel() {
        Project project = ProjectLoader.loadProject(balProject);
        Rule externalRule = RuleFactory.createRule(101, "external rule 101", RuleKind.BUG);
        Issue issue = new IssueImpl(location, externalRule, Source.EXTERNAL, "main.bal",
                balProject.resolve("main.bal").toString());
        String sarif = ScanUtils.convertIssuesToSarifString(List.of(issue), project);

        Assert.assertTrue(sarif.contains("\"level\": \"error\""),
                "a rule with no severity should fall back to the RuleKind-based level "
                        + "(BUG -> error), matching the tool's original/upstream behavior");
    }

    @Test(description = "test that a rule created via the basic (no rich metadata) API does not duplicate its "
            + "description into a redundant SARIF fullDescription or JSON details, and gets its description as its "
            + "name")
    void testBasicRuleOmitsFullDescriptionWhenNotAuthored() {
        Project project = ProjectLoader.loadProject(balProject);
        Rule externalRule = RuleFactory.createRule(101, "external rule 101", RuleKind.BUG, "exampleOrg",
                "exampleModule");
        Issue issue = new IssueImpl(location, externalRule, Source.EXTERNAL, "main.bal",
                balProject.resolve("main.bal").toString());

        String sarif = ScanUtils.convertIssuesToSarifString(List.of(issue), project);
        Assert.assertTrue(sarif.contains("\"shortDescription\""), "shortDescription should always be present");
        Assert.assertFalse(sarif.contains("\"fullDescription\""),
                "a rule with no distinct full description should not duplicate shortDescription's text into "
                        + "a redundant SARIF fullDescription");

        String json = ScanUtils.convertIssuesToJsonString(List.of(issue), ProjectLoader.loadProject(balProject),
                Map.of());
        Assert.assertTrue(json.contains("\"name\": \"external rule 101\""), json);
        Assert.assertTrue(sarif.contains("\"name\": \"external rule 101\""), sarif);
        Assert.assertFalse(json.contains("\"details\""),
                "a rule with no authored full description should not duplicate description into a "
                        + "redundant \"details\" field in the Ballerina JSON output");
    }

    @Test(description = "test the CWE and OWASP coverage of a rule, and the SARIF tags made from it")
    void testStandards() {
        Standards standards = new Standards(List.of(89, 20),
                List.of(new OwaspCoverage(2025, List.of(5)), new OwaspCoverage(2021, List.of(3, 4))));
        Assert.assertEquals(standards.cwe(), List.of(89, 20));
        Assert.assertEquals(standards.owasp().get(1).year(), 2021);
        Assert.assertEquals(standards.owasp().get(1).categories(), List.of(3, 4));
        Assert.assertEquals(standards.toSarifTags(), List.of("external/cwe/cwe-89", "external/cwe/cwe-20",
                "external/owasp/owasp-a05-2025", "external/owasp/owasp-a03-2021", "external/owasp/owasp-a04-2021"));

        Standards empty = new Standards(null, null);
        Assert.assertEquals(empty.cwe(), List.of());
        Assert.assertEquals(empty.owasp(), List.of());
        Assert.assertEquals(new OwaspCoverage(2025, null).categories(), List.of());
    }

    @Test(description = "test the SARIF level and the HTML report data of a rule with its own severity and no "
            + "distinct details, tags or coverage")
    void testRuleWithSeverityAndNoOtherMetadata() throws IOException {
        Project project = ProjectLoader.loadProject(balProject);
        Rule rule = RuleFactory.createCoreRule(RuleImpl.builder().numericId(102).name("Informational rule")
                .description("An informational rule").details("An informational rule").ruleKind(RuleKind.BUG)
                .severity(Severity.INFO).tags(List.of()).standards(new Standards(List.of(), List.of())));
        Issue issue = new IssueImpl(location, rule, Source.BUILT_IN, "main.bal",
                balProject.resolve("main.bal").toString());

        String sarif = ScanUtils.convertIssuesToSarifString(List.of(issue), project);
        Assert.assertTrue(sarif.contains("\"level\": \"none\""), "INFO should resolve to the SARIF level none");
        JsonObject sarifRule = JsonParser.parseString(sarif).getAsJsonObject().getAsJsonArray("runs").get(0)
                .getAsJsonObject().getAsJsonObject("tool").getAsJsonObject("driver").getAsJsonArray("rules").get(0)
                .getAsJsonObject();
        Assert.assertEquals(sarifRule.getAsJsonObject("shortDescription").get("text").getAsString(),
                "An informational rule", sarif);
        Assert.assertFalse(sarifRule.has("fullDescription"), sarif);
        Assert.assertFalse(sarif.contains("\"tags\""), sarif);

        Path reportPath = ScanUtils.generateScanReport(List.of(issue), project, "minimal-metadata-report");
        try {
            JsonObject reportIssue = readScanReportData(reportPath).getAsJsonArray("scannedFiles").get(0)
                    .getAsJsonObject().getAsJsonArray("issues").get(0).getAsJsonObject();
            Assert.assertEquals(reportIssue.get("severity").getAsString(), "INFO");
            Assert.assertFalse(reportIssue.has("details"), reportIssue.toString());
            Assert.assertFalse(reportIssue.has("tags"), reportIssue.toString());
            Assert.assertFalse(reportIssue.has("cwe"), reportIssue.toString());
            Assert.assertFalse(reportIssue.has("owasp"), reportIssue.toString());
        } finally {
            ProjectUtils.deleteDirectory(balProject.resolve("minimal-metadata-report"));
        }
    }

    @Test(description = "test that a rule implemented by an analyzer with only a description reports it as its name "
            + "and no details, while one that overrides them reports both")
    void testAnalyzerImplementedRuleReportsOnlyAuthoredDetails() {
        Project project = ProjectLoader.loadProject(balProject);
        Issue plainIssue = new IssueImpl(location, new AnalyzerRule(null, null), Source.EXTERNAL, "main.bal",
                balProject.resolve("main.bal").toString());
        String json = ScanUtils.convertIssuesToJsonString(List.of(plainIssue), project, Map.of());
        Assert.assertTrue(json.contains("\"name\": \"analyzer rule 1\""), json);
        Assert.assertFalse(json.contains("\"details\""), json);
        Assert.assertEquals(plainIssue.rule().name(), "analyzer rule 1");

        Issue namedIssue = new IssueImpl(location, new AnalyzerRule("Rule one", "The details of rule one"),
                Source.EXTERNAL, "main.bal", balProject.resolve("main.bal").toString());
        json = ScanUtils.convertIssuesToJsonString(List.of(namedIssue), project, Map.of());
        Assert.assertTrue(json.contains("\"name\": \"Rule one\""), json);
        Assert.assertTrue(json.contains("\"details\": \"The details of rule one\""), json);
    }

    @Test(description = "test that SARIF gives each file under the root relative to %SRCROOT%, percent-encoded, and "
            + "a file outside the root by its name only")
    void testSarifPathsRelativeToSourceRoot() {
        Path root = balProject.toAbsolutePath().normalize();
        Path underRoot = root.resolve("my dir").resolve("a#b%c.bal");
        Rule rule = CoreRule.AVOID_CHECKPANIC.rule();
        Issue inside = new IssueImpl(new BLangDiagnosticLocation("a#b%c.bal", 1, 1, 0, 1, 0, 1), rule,
                Source.BUILT_IN, "a#b%c.bal", underRoot.toString());
        Issue outside = new IssueImpl(new BLangDiagnosticLocation("other.bal", 1, 1, 0, 1, 0, 1), rule,
                Source.BUILT_IN, "other.bal", root.resolveSibling("other.bal").toString());

        JsonObject run = JsonParser.parseString(ScanUtils.convertIssuesToSarifString(List.of(inside, outside), root,
                Map.of())).getAsJsonObject().getAsJsonArray("runs").get(0).getAsJsonObject();
        String baseUri = run.getAsJsonObject("originalUriBaseIds").getAsJsonObject("%SRCROOT%").get("uri")
                .getAsString();
        Assert.assertEquals(baseUri, root.toUri().toASCIIString().replaceAll("([^/])$", "$1/"));

        JsonArray results = run.getAsJsonArray("results");
        Assert.assertEquals(results.size(), 2);
        for (int i = 0; i < results.size(); i++) {
            JsonObject result = results.get(i).getAsJsonObject();
            Assert.assertEquals(result.getAsJsonObject("message").get("text").getAsString(),
                    inside.message());
            JsonObject artifactLocation = result.getAsJsonArray("locations").get(0).getAsJsonObject()
                    .getAsJsonObject("physicalLocation").getAsJsonObject("artifactLocation");
            String uri = artifactLocation.get("uri").getAsString();
            if (uri.equals("other.bal")) {
                Assert.assertFalse(artifactLocation.has("uriBaseId"), artifactLocation.toString());
                continue;
            }
            Assert.assertEquals(uri, "my%20dir/a%23b%25c.bal");
            Assert.assertEquals(artifactLocation.get("uriBaseId").getAsString(), "%SRCROOT%");
            Assert.assertEquals(Path.of(URI.create(baseUri).resolve(uri)), underRoot);
        }

        JsonObject sarifRule = run.getAsJsonObject("tool").getAsJsonObject("driver").getAsJsonArray("rules").get(0)
                .getAsJsonObject();
        Assert.assertEquals(sarifRule.get("name").getAsString(), rule.name());
        Assert.assertEquals(sarifRule.getAsJsonObject("properties").get("source").getAsString(),
                Source.BUILT_IN.toString());
    }

    private static final class AnalyzerRule implements Rule {
        private final String name;
        private final String details;

        private AnalyzerRule(String name, String details) {
            this.name = name;
            this.details = details;
        }

        @Override
        public String id() {
            return "exampleOrg/exampleModule:1";
        }

        @Override
        public int numericId() {
            return 1;
        }

        @Override
        public String description() {
            return "analyzer rule 1";
        }

        @Override
        public RuleKind kind() {
            return RuleKind.CODE_SMELL;
        }

        @Override
        public String name() {
            return name != null ? name : Rule.super.name();
        }

        @Override
        public String details() {
            return details != null ? details : Rule.super.details();
        }
    }
}
