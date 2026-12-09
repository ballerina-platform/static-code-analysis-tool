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
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import io.ballerina.scan.RemediationEffort;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.RuleText;
import io.ballerina.scan.Severity;
import io.ballerina.scan.utils.DiagnosticCode;
import io.ballerina.scan.utils.DiagnosticLog;
import io.ballerina.scan.utils.ScanToolException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static io.ballerina.scan.internal.ScanToolConstants.RULES_FILE;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_DESCRIPTION;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_EXAMPLES;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_EXAMPLE_CODE;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_EXAMPLE_COMPLIANT;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_EXAMPLE_NONCOMPLIANT;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_EXCEPTIONS;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_FULL_DESCRIPTION;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_HELP_URI;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_HINT;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_ID;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_KIND;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_LIFECYCLE;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_LIFECYCLE_ADDED;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_LIFECYCLE_REMOVED;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_MESSAGE;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_MESSAGE_DEFAULT;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_MESSAGE_PARAMETERS;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_MESSAGE_TEMPLATE;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_NAME;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_OWASP_CATEGORIES;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_OWASP_YEAR;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_REMEDIATION_EFFORT;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_SEVERITY;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_STANDARDS;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_STANDARDS_CWE;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_STANDARDS_OWASP;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_TAGS;
import static io.ballerina.scan.internal.ScanToolConstants.RULES_FILE_RULES;
import static io.ballerina.scan.internal.ScanToolConstants.RULES_FILE_SCHEMA_VERSION;

/**
 * {@code RulesFile} reads the {@code rules.json} file of the core rules and of each analyzer. The file is an object,
 * {@code {"schemaVersion": "2.0", "rules": [...]}}, or, as before schema version 2, a bare array of rules. In the
 * object form, a rule whose {@code lifecycle} has {@code removed} is kept in the file but not loaded. A bare array is
 * read as before: a field that schema version 2 adds is used when it has its type and ignored otherwise.
 *
 * @since 0.15.0
 */
final class RulesFile {

    // Prints the found values as written, with null members and without escaping characters such as '='
    private static final Gson GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();
    private static final Pattern READER_POSITION = Pattern.compile("at line \\d+ column \\d+");
    private static final Pattern SCHEMA_VERSION = Pattern.compile("2\\.\\d+");
    private static final String STRING_LIST = "an array of strings";
    private static final String TEXT = "a string, or an object with a 'template' string, a 'parameters' array of "
            + "strings and a 'default' string";
    private static final String EXAMPLES = "an object with 'noncompliant' and 'compliant' arrays of objects with "
            + "a 'code' string and an optional 'description' string";
    private static final String LIFECYCLE = "an object whose 'added', 'deprecated' and 'removed' stages are objects";
    private static final String LIFECYCLE_WITH_ADDED = "an object with an 'added' stage";

    private RulesFile() {
    }

    /**
     * Returns the rules of a {@code rules.json} file that are not removed, ready to be given their fully qualified
     * ids, failing on a file or a rule that the scan cannot read.
     *
     * @param pluginName the analyzer that the file belongs to, as diagnostics name it
     * @param content    the content of the file
     * @return the rules of the file, in order
     */
    static List<RuleImpl.Builder> loadRules(String pluginName, String content) {
        JsonElement file = parse(pluginName, content);
        // A bare array predates schema version 2, which makes the name, severity and lifecycle required
        boolean isVersion2 = file.isJsonObject() && file.getAsJsonObject().has(RULES_FILE_SCHEMA_VERSION);
        List<RuleImpl.Builder> rules = new ArrayList<>();
        for (JsonElement rule : rulesArray(pluginName, file)) {
            JsonObject ruleObject = requireValidRule(pluginName, isVersion2 ? rule : withoutInvalidNewFields(rule));
            if (isVersion2) {
                requireVersion2Fields(pluginName, ruleObject);
            }
            if (!isVersion2 || !isRemoved(ruleObject)) {
                rules.add(GSON.fromJson(ruleObject, CoreRuleDefinition.class).toRuleBuilder());
            }
        }
        return rules;
    }

    /**
     * Returns a rule of a bare array without the fields that schema version 2 adds when they do not have their type.
     * A bare array was read without them before, so a released analyzer that used one of these keys in another shape
     * still loads.
     */
    private static JsonElement withoutInvalidNewFields(JsonElement rule) {
        if (!rule.isJsonObject()) {
            return rule;
        }
        JsonObject ruleObject = rule.getAsJsonObject().deepCopy();
        Map<String, Predicate<JsonElement>> newFields = Map.of(
                RULE_EXCEPTIONS, RulesFile::isStringList,
                RULE_REMEDIATION_EFFORT, RulesFile::isRemediationEffort,
                RULE_EXAMPLES, RulesFile::isExamples,
                RULE_LIFECYCLE, RulesFile::isLifecycle,
                RULE_MESSAGE, RulesFile::isValidText);
        newFields.forEach((field, hasType) -> {
            JsonElement value = ruleObject.get(field);
            if (isPresent(value) && !hasType.test(value)) {
                ruleObject.remove(field);
            }
        });
        return ruleObject;
    }

    // The lines stay apart, so that a // comment ends at its line
    static String read(InputStream resource) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource, StandardCharsets.UTF_8))) {
            return reader.lines().collect(Collectors.joining("\n"));
        }
    }

    static JsonArray getRuleJsonArray(String pluginName, String ruleFileContent) {
        return rulesArray(pluginName, parse(pluginName, ruleFileContent));
    }

    private static JsonElement parse(String pluginName, String ruleFileContent) {
        JsonElement element;
        try {
            JsonReader reader = new JsonReader(new StringReader(ruleFileContent));
            reader.setLenient(true);
            element = JsonParser.parseReader(reader);
            if (!element.isJsonNull() && reader.peek() != JsonToken.END_DOCUMENT) {
                throw invalidRuleFile(pluginName, "unexpected content after the rules" + position(reader));
            }
        } catch (JsonParseException | IOException ex) {
            throw invalidRuleFile(pluginName, parseError(ex));
        }
        return element;
    }

    private static JsonArray rulesArray(String pluginName, JsonElement element) {
        if (element.isJsonObject()) {
            element = rulesOf(pluginName, element.getAsJsonObject());
        }
        if (!element.isJsonArray()) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT, RULES_FILE,
                    pluginName, element.isJsonNull() ? "nothing" : GSON.toJson(element)));
        }
        JsonArray rules = element.getAsJsonArray();
        for (int index = 0; index < rules.size(); index++) {
            if (rules.get(index).isJsonNull()) {
                // Lenient parsing reads an extra comma, such as a trailing one, as a null entry
                throw invalidRuleFile(pluginName, "the rule at index " + index
                        + " is empty or null, as after a trailing comma");
            }
        }
        return rules;
    }

    // The schema version decides the shape of the rules, so a file of a later major version is not read
    private static JsonElement rulesOf(String pluginName, JsonObject file) {
        JsonElement schemaVersion = file.get(RULES_FILE_SCHEMA_VERSION);
        if (schemaVersion == null && !file.has(RULES_FILE_RULES)) {
            // Not the object form, such as a single rule written without its array
            return file;
        }
        if (!isString(schemaVersion) || !SCHEMA_VERSION.matcher(schemaVersion.getAsString()).matches()) {
            throw invalidRuleFile(pluginName, "expected a 'schemaVersion' of 2.x, such as \"2.0\", but found: "
                    + (schemaVersion == null ? "nothing" : GSON.toJson(schemaVersion)));
        }
        JsonElement rules = file.get(RULES_FILE_RULES);
        return rules == null ? file : rules;
    }

    private static ScanToolException invalidRuleFile(String pluginName, String reason) {
        return new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_RULES_FILE, RULES_FILE,
                pluginName, reason));
    }

    // Gson wraps the syntax error, whose message gives the position, in an exception named by the error's class
    private static String parseError(Exception ex) {
        Throwable error = ex.getCause() != null ? ex.getCause() : ex;
        String message = error.getMessage();
        return message == null ? error.getClass().getSimpleName() : message.lines().findFirst().orElse(message);
    }

    private static String position(JsonReader reader) {
        Matcher matcher = READER_POSITION.matcher(reader.toString());
        return matcher.find() ? " " + matcher.group() : "";
    }

    /**
     * Fails on an entry of a rules.json file that the scan cannot read: one without a whole number id, a kind or a
     * description, or with an optional field of the wrong type, such as {@code "tags": "x"}.
     */
    static JsonObject requireValidRule(String pluginName, JsonElement rule) {
        if (!rule.isJsonObject() || !isValidRule(rule.getAsJsonObject())) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE,
                    pluginName, GSON.toJson(rule)));
        }
        JsonObject ruleObject = rule.getAsJsonObject();
        JsonElement kind = ruleObject.get(RULE_KIND);
        getRuleKind(pluginName, ruleId(ruleObject), isString(kind) ? kind.getAsString() : kind.toString());
        JsonElement severity = ruleObject.get(RULE_SEVERITY);
        if (severity != null && !severity.isJsonNull()) {
            getSeverity(pluginName, ruleId(ruleObject),
                    isString(severity) ? severity.getAsString() : severity.toString());
        }
        for (String field : List.of(RULE_DESCRIPTION, RULE_NAME, RULE_FULL_DESCRIPTION, RULE_HELP_URI)) {
            requireFieldType(pluginName, ruleObject, field, RulesFile::isString, "a string");
        }
        requireFieldType(pluginName, ruleObject, RULE_TAGS, RulesFile::isStringList, STRING_LIST);
        requireFieldType(pluginName, ruleObject, RULE_EXCEPTIONS, RulesFile::isStringList, STRING_LIST);
        requireFieldType(pluginName, ruleObject, RULE_REMEDIATION_EFFORT, RulesFile::isRemediationEffort,
                "one of " + Arrays.toString(RemediationEffort.values()));
        requireFieldType(pluginName, ruleObject, RULE_EXAMPLES, RulesFile::isExamples, EXAMPLES);
        requireFieldType(pluginName, ruleObject, RULE_LIFECYCLE, RulesFile::isLifecycle, LIFECYCLE);
        requireValidStandards(pluginName, ruleObject);
        requireValidText(pluginName, ruleObject, RULE_MESSAGE);
        requireValidText(pluginName, ruleObject, RULE_HINT);
        return ruleObject;
    }

    // Called once the entry is valid, so a field that is present has its type
    private static void requireVersion2Fields(String pluginName, JsonObject ruleObject) {
        for (String field : List.of(RULE_NAME, RULE_SEVERITY)) {
            if (!isPresent(ruleObject.get(field))) {
                throw missingField(pluginName, ruleObject, field, "a string");
            }
        }
        JsonElement name = ruleObject.get(RULE_NAME);
        if (name.getAsString().isBlank()) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_FIELD,
                    pluginName, ruleId(ruleObject), RULE_NAME, "a string that is not blank", GSON.toJson(name)));
        }
        JsonElement lifecycle = ruleObject.get(RULE_LIFECYCLE);
        if (!isPresent(lifecycle) || !isPresent(lifecycle.getAsJsonObject().get(RULE_LIFECYCLE_ADDED))) {
            throw isPresent(lifecycle)
                    ? new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_FIELD,
                            pluginName, ruleId(ruleObject), RULE_LIFECYCLE, LIFECYCLE_WITH_ADDED,
                            GSON.toJson(lifecycle)))
                    : missingField(pluginName, ruleObject, RULE_LIFECYCLE, LIFECYCLE_WITH_ADDED);
        }
    }

    private static ScanToolException missingField(String pluginName, JsonObject ruleObject, String field,
                                                  String type) {
        return new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_FIELD,
                pluginName, ruleId(ruleObject), field, type, "nothing"));
    }

    private static boolean isValidRule(JsonObject ruleObject) {
        return isWholeNumber(ruleObject.get(RULE_ID), 1, Integer.MAX_VALUE) &&
                isPresent(ruleObject.get(RULE_KIND)) && isPresent(ruleObject.get(RULE_DESCRIPTION));
    }

    // Called once the entry is valid
    private static boolean isRemoved(JsonObject ruleObject) {
        JsonElement lifecycle = ruleObject.get(RULE_LIFECYCLE);
        return isPresent(lifecycle) && isPresent(lifecycle.getAsJsonObject().get(RULE_LIFECYCLE_REMOVED));
    }

    // An optional field may be left out or null
    private static void requireFieldType(String pluginName, JsonObject ruleObject, String field,
                                         Predicate<JsonElement> hasType, String type) {
        JsonElement value = ruleObject.get(field);
        if (value != null && !value.isJsonNull() && !hasType.test(value)) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_FIELD,
                    pluginName, ruleId(ruleObject), field, type, GSON.toJson(value)));
        }
    }

    // The message and the hint of a rule have the same shape
    private static void requireValidText(String pluginName, JsonObject ruleObject, String field) {
        requireFieldType(pluginName, ruleObject, field, RulesFile::isText, TEXT);
        try {
            toRuleText(ruleObject.get(field));
        } catch (IllegalArgumentException ex) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_MESSAGE,
                    pluginName, ruleId(ruleObject), field, ex.getMessage()));
        }
    }

    /**
     * Returns the message or the hint of a rule as rules.json gives it: a string for a fixed text, or an object with
     * a template, its parameters and its default. A blank fixed text counts as none.
     *
     * @param text the message or the hint, as validated by {@link #requireValidRule}
     * @return the text, or {@code null} when the rule has none
     */
    static RuleText toRuleText(JsonElement text) {
        if (text == null || text.isJsonNull()) {
            return null;
        }
        if (isString(text)) {
            return text.getAsString().isBlank() ? null : RuleText.fixed(text.getAsString());
        }
        JsonObject template = text.getAsJsonObject();
        List<String> parameters = new ArrayList<>();
        template.getAsJsonArray(RULE_MESSAGE_PARAMETERS).forEach(parameter -> parameters.add(parameter.getAsString()));
        return RuleText.template(template.get(RULE_MESSAGE_TEMPLATE).getAsString(), parameters,
                template.get(RULE_MESSAGE_DEFAULT).getAsString());
    }

    private static boolean isText(JsonElement text) {
        return isString(text) || text.isJsonObject()
                && isString(text.getAsJsonObject().get(RULE_MESSAGE_TEMPLATE))
                && text.getAsJsonObject().get(RULE_MESSAGE_PARAMETERS) != null
                && isStringList(text.getAsJsonObject().get(RULE_MESSAGE_PARAMETERS))
                && isString(text.getAsJsonObject().get(RULE_MESSAGE_DEFAULT));
    }

    private static boolean isValidText(JsonElement text) {
        if (!isText(text)) {
            return false;
        }
        try {
            toRuleText(text);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    // Called once the entry has a whole number id
    private static String ruleId(JsonObject ruleObject) {
        return String.valueOf(ruleObject.get(RULE_ID).getAsInt());
    }

    private static boolean isPresent(JsonElement element) {
        return element != null && !element.isJsonNull();
    }

    private static boolean isString(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    private static boolean isStringList(JsonElement element) {
        return element.isJsonArray() && isListOf(element, RulesFile::isString);
    }

    private static boolean isRemediationEffort(JsonElement element) {
        return isString(element) && Arrays.stream(RemediationEffort.values())
                .anyMatch(effort -> effort.name().equals(element.getAsString()));
    }

    private static boolean isExamples(JsonElement element) {
        if (!element.isJsonObject()) {
            return false;
        }
        Predicate<JsonElement> isExample = example -> example.isJsonObject()
                && isString(example.getAsJsonObject().get(RULE_EXAMPLE_CODE))
                && isOptional(example.getAsJsonObject().get(RULE_DESCRIPTION), RulesFile::isString);
        JsonObject examples = element.getAsJsonObject();
        return isListOf(examples.get(RULE_EXAMPLE_NONCOMPLIANT), isExample)
                && isListOf(examples.get(RULE_EXAMPLE_COMPLIANT), isExample);
    }

    private static boolean isLifecycle(JsonElement element) {
        if (!element.isJsonObject()) {
            return false;
        }
        JsonObject lifecycle = element.getAsJsonObject();
        return List.of(RULE_LIFECYCLE_ADDED, "deprecated", RULE_LIFECYCLE_REMOVED).stream()
                .allMatch(stage -> isOptional(lifecycle.get(stage), JsonElement::isJsonObject));
    }

    private static boolean isOptional(JsonElement element, Predicate<JsonElement> hasType) {
        return element == null || element.isJsonNull() || hasType.test(element);
    }

    static void requireValidStandards(String pluginName, JsonObject ruleObject) {
        JsonElement standards = ruleObject.get(RULE_STANDARDS);
        if (!isValidStandards(standards)) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_STANDARDS,
                    pluginName, ruleId(ruleObject), standards));
        }
    }

    // CWE numbers and OWASP years are positive whole numbers, and OWASP Top 10 categories are 1 to 10
    static boolean isValidStandards(JsonElement standards) {
        if (standards == null || standards.isJsonNull()) {
            return true;
        }
        if (!standards.isJsonObject()) {
            return false;
        }
        JsonObject standardsObject = standards.getAsJsonObject();
        if (!isListOf(standardsObject.get(RULE_STANDARDS_CWE), cwe -> isWholeNumber(cwe, 1, Integer.MAX_VALUE))) {
            return false;
        }
        return isListOf(standardsObject.get(RULE_STANDARDS_OWASP), coverage -> coverage.isJsonObject()
                && isWholeNumber(coverage.getAsJsonObject().get(RULE_OWASP_YEAR), 1, Integer.MAX_VALUE)
                && isListOf(coverage.getAsJsonObject().get(RULE_OWASP_CATEGORIES),
                        category -> isWholeNumber(category, 1, 10)));
    }

    private static boolean isListOf(JsonElement list, Predicate<JsonElement> isValidEntry) {
        if (list == null || list.isJsonNull()) {
            return true;
        }
        if (!list.isJsonArray()) {
            return false;
        }
        for (JsonElement entry : list.getAsJsonArray()) {
            if (!isValidEntry.test(entry)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isWholeNumber(JsonElement element, int min, int max) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return false;
        }
        BigDecimal value;
        try {
            value = element.getAsBigDecimal();
        } catch (NumberFormatException ex) {
            return false;
        }
        return value.compareTo(BigDecimal.valueOf(min)) >= 0 && value.compareTo(BigDecimal.valueOf(max)) <= 0
                && value.stripTrailingZeros().scale() <= 0;
    }

    private static RuleKind getRuleKind(String pluginName, String ruleId, String kind) {
        try {
            return RuleKind.valueOf(kind);
        } catch (IllegalArgumentException ex) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_KIND,
                    pluginName, ruleId, Arrays.toString(RuleKind.values()), kind));
        }
    }

    private static Severity getSeverity(String pluginName, String ruleId, String severity) {
        try {
            return Severity.valueOf(severity);
        } catch (IllegalArgumentException ex) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_SEVERITY,
                    pluginName, ruleId, Arrays.toString(Severity.values()), severity));
        }
    }
}
