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
import io.ballerina.scan.Rule;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * @since 1.0.0
 */
public class RuleInfoTest {

    private static final Path RULE_INFO = Path.of("tool-scan", "resources", "rule-info.json");
    private static final Path GRADLE_PROPERTIES = Path.of("..", "gradle.properties");
    private static final String CORE_RULES = "core-rules/rules.json";
    private static final Pattern KEY = Pattern.compile("(ballerina|(?:ballerina|ballerinax)/[a-z0-9_.]+):([1-9]\\d*)");
    private static final Pattern VERSION = Pattern.compile("\\d+\\.\\d+\\.\\d+");
    private static final Set<String> KINDS = Set.of("CODE_SMELL", "BUG", "VULNERABILITY");
    private static final Set<String> SEVERITIES = Set.of("BLOCKER", "HIGH", "MEDIUM", "LOW", "INFO");
    private static final List<String> VERSION_FIELDS = List.of("distribution", "scanTool", "library");
    private static final List<String> STAGES = List.of("added", "deprecated", "removed");
    private static final List<String> TEXTS = List.of("message", "hint");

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
            for (String text : TEXTS) {
                Assert.assertTrue(!rule.has(text) || rule.get(text).isJsonNull() || rule.get(text).isJsonPrimitive(),
                        key + ": " + text + " is not a plain text");
            }
            assertLifecycle(key, matcher.group(1).contains("/"), rule.getAsJsonObject("lifecycle"));
            JsonObject extensions = rule.getAsJsonObject("extensions");
            if (extensions != null && extensions.has("sonar") && extensions.getAsJsonObject("sonar").has("title")) {
                Assert.assertFalse(string(extensions.getAsJsonObject("sonar"), "title").isBlank(), key + ": title");
            }
        }
    }

    @Test(description = "Every core rule has the entry that its rules.json entry gives")
    void testCoreRules() throws IOException {
        JsonObject coreRulesFile;
        try (InputStream input = RuleInfoTest.class.getClassLoader().getResourceAsStream(CORE_RULES)) {
            Assert.assertNotNull(input, CORE_RULES);
            coreRulesFile = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
        for (JsonElement coreRule : coreRulesFile.getAsJsonArray("rules")) {
            JsonObject expected = toRuleInfo(coreRule.getAsJsonObject());
            String key = expected.get("key").getAsString();
            Assert.assertEquals(rules.get(key), expected, key + " differs from its entry in " + CORE_RULES);
        }
        for (Rule coreRule : CoreRule.rules()) {
            Assert.assertTrue(rules.containsKey(coreRule.id()), coreRule.id() + " is missing from rule-info.json");
        }
    }

    /**
     * Returns the rule-info.json entry of a rules.json entry: its fields under its key, with the default of a message
     * or hint template as its text, and its examples as one example group whose code blocks are in Ballerina.
     */
    static JsonObject toRuleInfo(JsonObject rule) {
        JsonObject entry = new JsonObject();
        entry.addProperty("key", "ballerina:" + rule.get("id").getAsInt());
        for (Map.Entry<String, JsonElement> field : rule.entrySet()) {
            if (TEXTS.contains(field.getKey()) && field.getValue().isJsonObject()) {
                // Only the scan tool fills in templates, so rule-info.json gives the text without values
                entry.add(field.getKey(), field.getValue().getAsJsonObject().get("default").deepCopy());
                continue;
            }
            if (!field.getKey().equals("examples")) {
                entry.add(field.getKey(), field.getValue().deepCopy());
                continue;
            }
            JsonObject group = new JsonObject();
            for (String side : List.of("noncompliant", "compliant")) {
                JsonArray blocks = new JsonArray();
                JsonObject examples = field.getValue().getAsJsonObject();
                if (examples.has(side)) {
                    for (JsonElement example : examples.getAsJsonArray(side)) {
                        JsonObject block = example.getAsJsonObject().deepCopy();
                        block.addProperty("language", "ballerina");
                        blocks.add(block);
                    }
                }
                group.add(side, blocks);
            }
            JsonArray groups = new JsonArray();
            groups.add(group);
            entry.add("examples", groups);
        }
        return entry;
    }

    @Test(description = "A core rule that this scan tool does not define is added in a later version or "
            + "distribution line, or removed")
    void testOtherCoreRules() throws IOException {
        Set<String> coreRuleKeys = Set.copyOf(CoreRule.rules().stream().map(Rule::id).toList());
        int[] scanToolVersion = version(gradleProperty("version"));
        int[] distributionLine = Arrays.copyOf(version(gradleProperty("ballerinaLangVersion")), 2);
        for (Map.Entry<String, JsonObject> entry : rules.entrySet()) {
            if (entry.getKey().contains("/") || coreRuleKeys.contains(entry.getKey())) {
                continue;
            }
            JsonObject lifecycle = entry.getValue().getAsJsonObject("lifecycle");
            JsonObject added = lifecycle.getAsJsonObject("added");
            String addedScanTool = string(added, "scanTool");
            String addedDistribution = string(added, "distribution");
            Assert.assertTrue(lifecycle.has("removed")
                            || (!addedScanTool.isEmpty()
                                    && Arrays.compare(version(addedScanTool), scanToolVersion) > 0)
                            || (!addedDistribution.isEmpty() && Arrays.compare(
                                    Arrays.copyOf(version(addedDistribution), 2), distributionLine) > 0),
                    entry.getKey() + " is not a core rule of this scan tool, so it must be added in a later "
                            + "version or distribution line, or marked as removed");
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

    private static String gradleProperty(String name) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(GRADLE_PROPERTIES, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties.getProperty(name).replace("-SNAPSHOT", "");
    }

    private static int[] version(String version) {
        return Arrays.stream(version.split("\\.")).mapToInt(Integer::parseInt).toArray();
    }
}
