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

package io.ballerina.scan.utils;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * {@code Constants} contains the constants used by the scan tool utilities.
 *
 * @since 0.1.0
 */
public class Constants {
    public static final String RESULTS_JSON_FILE = "scan_results.json";
    public static final String RESULTS_SARIF_FILE = "scan_results.sarif";
    static final String RESULTS_HTML_FILE = "index.html";
    static final String REPORT_DATA_PLACEHOLDER = "__data__";
    public static final String IMPORT_GENERATOR_FILE = "scan_file";
    /**
     * The name of the in-memory document the analyzer adds to import the external analyzer plugins.
     *
     * @since 0.11.1
     */
    public static final Pattern IMPORT_GENERATOR_DOCUMENT = Pattern.compile(Pattern.quote(IMPORT_GENERATOR_FILE)
            + "-\\p{XDigit}{8}-\\p{XDigit}{4}-\\p{XDigit}{4}-\\p{XDigit}{4}-\\p{XDigit}{12}\\.bal");
    public static final String FINGERPRINT_KEY = "ballerinaScanHash/v1";
    static final String SCAN_REPORT_PROJECT_NAME = "projectName";
    static final String SCAN_REPORT_PROJECT_VERSION = "projectVersion";
    static final String SCAN_REPORT_PROJECT_KIND = "projectKind";
    static final String SCAN_REPORT_PACKAGES = "packages";
    static final String SCAN_REPORT_PACKAGE_ORG = "org";
    static final String SCAN_REPORT_PACKAGE_NAME = "name";
    static final String SCAN_REPORT_PACKAGE_VERSION = "version";
    static final String SCAN_REPORT_PACKAGE_PATH = "path";
    static final String SCAN_REPORT_FILE_NAME = "fileName";
    static final String SCAN_REPORT_FILE_PATH = "filePath";
    static final String SCAN_REPORT_FILE_CONTENT = "fileContent";
    static final String SCAN_REPORT_FILE_RELATIVE_PATH = "relativePath";
    static final String SCAN_REPORT_FILE_PACKAGE = "packageName";
    static final String SCAN_REPORT_SCANNED_FILES = "scannedFiles";
    static final String SCAN_REPORT_ZIP_FILE = "report.zip";
    static final String SCAN_REPORT_ISSUES = "issues";
    static final String SCAN_REPORT_ISSUE_RULE_ID = "ruleID";
    static final String SCAN_REPORT_ISSUE_NAME = "name";
    static final String SCAN_REPORT_ISSUE_KIND = "ruleKind";
    static final String SCAN_REPORT_ISSUE_SEVERITY = "severity";
    static final String SCAN_REPORT_ISSUE_DETAILS = "details";
    static final String SCAN_REPORT_ISSUE_HELP_URI = "helpUri";
    static final String SCAN_REPORT_ISSUE_TAGS = "tags";
    static final String SCAN_REPORT_ISSUE_CWE = "cwe";
    static final String SCAN_REPORT_ISSUE_OWASP = "owasp";
    static final String SCAN_REPORT_ISSUE_OWASP_YEAR = "year";
    static final String SCAN_REPORT_ISSUE_OWASP_CATEGORIES = "categories";
    static final String SCAN_REPORT_ISSUE_TYPE = "issueType";
    static final String SCAN_REPORT_ISSUE_MESSAGE = "message";
    static final String SCAN_REPORT_ISSUE_HINT = "hint";
    static final String SCAN_REPORT_ISSUE_TEXT_RANGE = "textRange";
    static final String SCAN_REPORT_ISSUE_SUPPRESSION = "suppression";
    static final String SCAN_REPORT_ISSUE_FINGERPRINT = "fingerprint";
    static final String PARTIAL_FINGERPRINTS = "partialFingerprints";
    static final String SCAN_REPORT_SUPPRESSION_RULES = "rules";
    static final String SCAN_REPORT_ISSUE_TEXT_RANGE_START_LINE = "startLine";
    static final String SCAN_REPORT_ISSUE_TEXT_RANGE_START_LINE_OFFSET = "startLineOffset";
    static final String SCAN_REPORT_ISSUE_TEXT_RANGE_END_LINE = "endLine";
    static final String SCAN_REPORT_ISSUE_TEXT_RANGE_END_LINE_OFFSET = "endLineOffset";
    static final String SCAN_TABLE = "scan";
    static final String SCAN_FILE_FIELD = "configPath";
    public static final String SCAN_FILE = "Scan.toml";
    static final String PLATFORM_TABLE = "platform";
    static final String PLATFORM_NAME = "name";
    static final String PLATFORM_PATH = "path";
    static final String ANALYZER_TABLE = "analyzer";
    static final String ANALYZER_ORG = "org";
    static final String ANALYZER_NAME = "name";
    static final String ANALYZER_VERSION = "version";
    static final String ANALYZER_REPOSITORY = "repository";
    static final String RULES_TABLE = "rule";
    static final String SUPPRESSION_TABLE = "suppression";
    static final String SUPPRESSIONS = "suppressions";
    static final String SUPPRESSION_KIND = "kind";
    static final String SUPPRESSION_KIND_IN_SOURCE = "inSource";
    static final String SUPPRESSION_STATUS = "status";
    static final String SUPPRESSION_STATUS_ACCEPTED = "accepted";
    static final String SUPPRESSION_JUSTIFICATION = "justification";
    static final String SUPPRESSION_ENABLED = "enabled";
    static final String SUPPRESSION_REQUIRE_REASON = "requireReason";
    static final String SUPPRESSION_REQUIRE_RULE_ID = "requireRuleId";
    static final String GATE_TABLE = "gate";
    static final String GATE_FAIL_ON_SEVERITY = "failOnSeverity";
    static final String GATE_FAIL_ON_COUNT = "failOnCount";
    static final String ANALYSIS_TABLE = "analysis";
    static final String ANALYSIS_EXCLUDE_TESTS = "excludeTests";
    static final String PATH_ARGUMENT_SUFFIX = "Path";
    static final String INCLUDE_KEY = "include";
    static final String EXCLUDE_KEY = "exclude";
    public static final String MODULE_LEVEL_SYMBOL = "<module>";
    static final String JAR_PREDICATE = ".jar";
    static final String RULE_ID_COLUMN = "RuleID";
    static final String RULE_KIND_COLUMN = "Rule Kind";
    static final String RULE_SEVERITY_COLUMN = "Severity";
    static final String RULE_NAME_COLUMN = "Rule Name";
    static final String[] RULE_PRIORITY_LIST = {"ballerina", "ballerinax", "wso2"};
    public static final String MAIN_FUNCTION = "main";
    public static final String INIT_FUNCTION = "init";
    public static final String SARIF_VERSION = "2.1.0";
    // The base ID of the paths in a SARIF report, which the run maps to the root of the scan
    public static final String SARIF_SRCROOT = "%SRCROOT%";
    public static final String SARIF_SCHEMA = "https://www.schemastore.org/schemas/json/" +
            "sarif-2.1.0.json";
    public static final String SARIF_TOOL_NAME = "Ballerina Scan Tool";
    public static final String SARIF_TOOL_ORGANIZATION = "WSO2";
    public static final String SARIF_TOOL_VERSION = getAppVersion();
    /**
     * The information URI of the tool in earlier SARIF reports.
     *
     * @deprecated The SARIF report no longer gives the tool's information URI.
     */
    @Deprecated(since = "1.0.0")
    public static final String SARIF_TOOL_URI = "https://central.ballerina.io/ballerina/tool_scan/";
    static final String SARIF_REMEDIATION_EFFORT = "remediationEffort";
    static final String SARIF_SECURITY_SEVERITY = "security-severity";
    static final String SARIF_PROBLEM_SEVERITY = "problem.severity";
    static final String SARIF_SECURITY_TAG = "security";

    private static String getAppVersion() {
        try (InputStream input = Constants.class.getClassLoader().getResourceAsStream("version.properties")) {
            if (input != null) {
                Properties props = new Properties();
                props.load(input);
                return props.getProperty("app.version", "0.1.0");
            }
        } catch (IOException ex) {
            DiagnosticLog.error(DiagnosticCode.FAILED_TO_LOAD_VERSION_PROPERTIES,
                    ex.getMessage());
        }
        return System.getProperty("app.version", "0.1.0");
    }

    public static class Token {
        public static final String FLOAT = "float";
        public static final String INT = "int";
        public static final String INFINITY = "Infinity";
        public static final String MAX_VALUE = "MAX_VALUE";
        public static final String MIN_VALUE = "MIN_VALUE";
        public static final String TRUE = "true";
        public static final String FALSE = "false";
        public static final String ZERO = "0";
        public static final String ONE = "1";
        public static final String MINUS_ONE = "-1";

        private Token() {
        }
    }

    private Constants() {
    }
}
