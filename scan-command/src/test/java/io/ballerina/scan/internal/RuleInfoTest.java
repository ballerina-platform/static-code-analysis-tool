/*
 * Copyright (c) 2026, WSO2 LLC. (https://www.wso2.com).
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.ballerina.scan.internal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.ballerina.scan.OwaspCoverage;
import io.ballerina.scan.Rule;
import io.ballerina.scan.Standards;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validates the platform-neutral rule-info.json that Ballerina Central serves and the tool_scan bala packs.
 *
 * @since 0.11.3
 */
public class RuleInfoTest {

    private static final Path RULE_INFO = Path.of("tool-scan", "resources", "rule-info.json");
    private static final Path GRADLE_PROPERTIES = Path.of("..", "gradle.properties");
    private static final Pattern KEY = Pattern.compile("(ballerina|(?:ballerina|ballerinax)/[a-z0-9_.]+):([1-9]\\d*)");
    private static final Pattern VERSION = Pattern.compile("\\d+\\.\\d+\\.\\d+");
    private static final Set<String> KINDS = Set.of("CODE_SMELL", "BUG", "VULNERABILITY");
    private static final Set<String> SEVERITIES = Set.of("BLOCKER", "HIGH", "MEDIUM", "LOW", "INFO");
    private static final List<String> VERSION_FIELDS = List.of("distribution", "scanTool", "library");
    private static final List<String> STAGES = List.of("added", "deprecated", "removed");

    private JsonObject ruleInfo;
    private final Map<String, JsonObject> rules = new HashMap<>();

    @BeforeClass
    void loadRuleInfo() throws IOException {
        ruleInfo = JsonParser.parseString(Files.readString(RULE_INFO, StandardCharsets.UTF_8)).getAsJsonObject();
        for (JsonElement rule : ruleInfo.getAsJsonArray("rules")) {
            String key = rule.getAsJsonObject().get("key").getAsString();
            Assert.assertNull(rules.put(key, rule.getAsJsonObject()), "Duplicate key " + key);
        }
    }

    @Test(description = "rule-info.json uses schema version 1 and lists rules")
    void testSchemaVersion() {
        Assert.assertTrue(ruleInfo.get("schemaVersion").getAsString().matches("1\\.\\d+"),
                ruleInfo.get("schemaVersion").toString());
        Assert.assertFalse(rules.isEmpty());
    }

    @Test(description = "Every rule has a valid key, the generic fields and a lifecycle")
    void testRules() {
        for (Map.Entry<String, JsonObject> entry : rules.entrySet()) {
            String key = entry.getKey();
            JsonObject rule = entry.getValue();
            Matcher matcher = KEY.matcher(key);
            Assert.assertTrue(matcher.matches(), "Invalid key " + key);
            Assert.assertEquals(rule.get("id").getAsInt(), Integer.parseInt(matcher.group(2)), key);
            Assert.assertTrue(KINDS.contains(string(rule, "kind")), key + ": kind " + rule.get("kind"));
            Assert.assertTrue(SEVERITIES.contains(string(rule, "severity")),
                    key + ": severity " + rule.get("severity"));
            Assert.assertFalse(string(rule, "name").isBlank(), key + ": name");
            Assert.assertFalse(string(rule, "description").isBlank(), key + ": description");
            assertLifecycle(key, matcher.group(1).contains("/"), rule.getAsJsonObject("lifecycle"));
            JsonObject extensions = rule.getAsJsonObject("extensions");
            if (extensions != null && extensions.has("sonar") && extensions.getAsJsonObject("sonar").has("title")) {
                Assert.assertFalse(string(extensions.getAsJsonObject("sonar"), "title").isBlank(), key + ": title");
            }
        }
    }

    @Test(description = "Every core rule of the scan tool has an entry with the same generic fields")
    void testCoreRules() {
        for (Rule coreRule : CoreRule.rules()) {
            JsonObject rule = rules.get(coreRule.id());
            Assert.assertNotNull(rule, coreRule.id() + " is missing from rule-info.json");
            String key = coreRule.id();
            Assert.assertEquals(string(rule, "kind"), coreRule.kind().name(), key);
            Assert.assertEquals(string(rule, "name"), coreRule.name(), key);
            Assert.assertEquals(string(rule, "severity"), coreRule.severity().name(), key);
            Assert.assertEquals(string(rule, "description"), coreRule.description(), key);
            Assert.assertEquals(string(rule, "fullDescription"), coreRule.details(), key);
            Assert.assertEquals(string(rule, "helpUri"), coreRule.helpUri(), key);
            Assert.assertEquals(string(rule, "hint"), coreRule.hint(), key);
            Assert.assertEquals(strings(rule.getAsJsonArray("tags")), coreRule.tags(), key);
            JsonObject standards = rule.getAsJsonObject("standards");
            Standards coreStandards = coreRule.standards();
            Assert.assertEquals(integers(standards == null ? null : standards.getAsJsonArray("cwe")),
                    coreStandards == null ? List.of() : coreStandards.cwe(), key);
            List<String> owasp = new ArrayList<>();
            if (standards != null && standards.has("owasp")) {
                for (JsonElement coverage : standards.getAsJsonArray("owasp")) {
                    JsonObject object = coverage.getAsJsonObject();
                    owasp.add(object.get("year").getAsInt() + ":" + integers(object.getAsJsonArray("categories")));
                }
            }
            Assert.assertEquals(owasp, coreStandards == null ? List.of() : coreStandards.owasp().stream()
                    .map(RuleInfoTest::toString).toList(), key);
        }
    }

    @Test(description = "A core rule that this scan tool does not define is added in a later version, or removed")
    void testOtherCoreRules() throws IOException {
        Set<String> coreRuleKeys = Set.copyOf(CoreRule.rules().stream().map(Rule::id).toList());
        int[] scanToolVersion = version(scanToolVersion());
        for (Map.Entry<String, JsonObject> entry : rules.entrySet()) {
            if (entry.getKey().contains("/") || coreRuleKeys.contains(entry.getKey())) {
                continue;
            }
            JsonObject lifecycle = entry.getValue().getAsJsonObject("lifecycle");
            String added = string(lifecycle.getAsJsonObject("added"), "scanTool");
            Assert.assertTrue(lifecycle.has("removed")
                            || (!added.isEmpty() && Arrays.compare(version(added), scanToolVersion) > 0),
                    entry.getKey() + " is not a core rule of this scan tool, so it must be added in a later "
                            + "version or marked as removed");
        }
    }

    private void assertLifecycle(String key, boolean isLibraryRule, JsonObject lifecycle) {
        Assert.assertNotNull(lifecycle, key + ": lifecycle");
        Assert.assertTrue(lifecycle.has("added"), key + ": lifecycle.added");
        for (String stage : STAGES) {
            if (!lifecycle.has(stage)) {
                continue;
            }
            JsonObject versions = lifecycle.getAsJsonObject(stage);
            Assert.assertTrue(versions.has("distribution"), key + ": lifecycle." + stage + ".distribution");
            for (String field : VERSION_FIELDS) {
                if (versions.has(field)) {
                    Assert.assertTrue(VERSION.matcher(string(versions, field)).matches(),
                            key + ": lifecycle." + stage + "." + field + " " + versions.get(field));
                }
            }
            Assert.assertTrue(isLibraryRule || !versions.has("library"),
                    key + ": a core rule has no library version");
            if (!stage.equals("added")) {
                Assert.assertFalse(string(versions, "reason").isBlank(), key + ": lifecycle." + stage + ".reason");
                if (versions.has("replacedBy") && !versions.get("replacedBy").isJsonNull()) {
                    String replacedBy = string(versions, "replacedBy");
                    Assert.assertTrue(rules.containsKey(replacedBy) && !replacedBy.equals(key),
                            key + ": unknown replacedBy " + replacedBy);
                }
            }
        }
    }

    private static String string(JsonObject object, String field) {
        JsonElement value = object.get(field);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    private static List<String> strings(JsonArray array) {
        List<String> values = new ArrayList<>();
        if (array != null) {
            array.forEach(value -> values.add(value.getAsString()));
        }
        return values;
    }

    private static List<Integer> integers(JsonArray array) {
        List<Integer> values = new ArrayList<>();
        if (array != null) {
            array.forEach(value -> values.add(value.getAsInt()));
        }
        return values;
    }

    private static String toString(OwaspCoverage coverage) {
        return coverage.year() + ":" + coverage.categories();
    }

    private static String scanToolVersion() throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(GRADLE_PROPERTIES, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties.getProperty("version").replace("-SNAPSHOT", "");
    }

    private static int[] version(String version) {
        return Arrays.stream(version.split("\\.")).mapToInt(Integer::parseInt).toArray();
    }
}
