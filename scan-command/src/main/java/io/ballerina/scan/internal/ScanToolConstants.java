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

/**
 * {@code ScanToolConstants} contains the constant variables used within the Ballerina scan tool.
 *
 * @since 0.1.0
 */
public class ScanToolConstants {
    static final String SCAN_COMMAND = "scan";
    // The one-line description of the command, also in the NAME section of the help
    static final String SCAN_DESCRIPTION = "Perform static code analysis of Ballerina source code";
    static final String BALLERINA_RULE_PREFIX = "ballerina:";
    static final String BALLERINA_ORG = "ballerina";
    static final String BALLERINAI_ORG = "ballerinai";
    static final String BALLERINAX_ORG = "ballerinax";
    static final String USE_IMPORT_AS_UNDERSCORE = " as _;";
    static final String RULES_FILE = "rules.json";
    static final String CORE_RULES_DIRECTORY = "core-rules/";
    static final String RULE_KIND = "kind";
    static final String RULE_ID = "id";
    static final String RULE_DESCRIPTION = "description";
    static final String RULE_SEVERITY = "severity";
    static final String RULE_HINT = "hint";
    static final String RULE_STANDARDS = "standards";
    static final String RULE_NAME = "name";
    static final String RULE_FULL_DESCRIPTION = "fullDescription";
    static final String RULE_HELP_URI = "helpUri";
    static final String RULE_TAGS = "tags";
    static final String RULE_EXCEPTIONS = "exceptions";
    static final String RULE_MESSAGE = "message";
    static final String RULE_MESSAGE_TEMPLATE = "template";
    static final String RULE_MESSAGE_PARAMETERS = "parameters";
    static final String RULE_MESSAGE_DEFAULT = "default";
    static final String RULE_REMEDIATION_EFFORT = "remediationEffort";
    static final String RULE_EXAMPLES = "examples";
    static final String RULE_EXAMPLE_NONCOMPLIANT = "noncompliant";
    static final String RULE_EXAMPLE_COMPLIANT = "compliant";
    static final String RULE_EXAMPLE_CODE = "code";
    static final String RULE_LIFECYCLE = "lifecycle";
    static final String RULE_LIFECYCLE_ADDED = "added";
    static final String RULE_LIFECYCLE_REMOVED = "removed";
    static final String RULES_FILE_SCHEMA_VERSION = "schemaVersion";
    static final String RULES_FILE_RULES = "rules";
    static final String RULE_STANDARDS_CWE = "cwe";
    static final String RULE_STANDARDS_OWASP = "owasp";
    static final String RULE_OWASP_YEAR = "year";
    static final String RULE_OWASP_CATEGORIES = "categories";
    static final String RUNNING_SCANS_LOG = "Running Scans";
    static final String RUNNING_PACKAGE_SCANS_LOG = "Running scans on ";
    static final String LOADING_CONFIGURATIONS_LOG = "Loading scan tool configurations for ";
    static final String WORKSPACE_CONFIGURATIONS_LOG = "Using the workspace scan tool configurations for ";
    static final String COMBINING_RESULTS_LOG = "Combining the results of ";
    static final String EXECUTING_BUILD_TOOLS_LOG = "Executing Build Tools";
    static final String RESOLVING_WORKSPACE_DEPENDENCIES_LOG = "Resolving workspace dependencies";
    static final String RESOLVING_PACKAGE_SCAN_RULES_LOG = "Resolving scan rules from package dependencies";
    static final String RESOLVING_WORKSPACE_SCAN_RULES_LOG = "Resolving scan rules from workspace dependencies";

    public static final String SCANNER_CONTEXT = "ScannerContext";
    public static final String FORWARD_SLASH = "/";

    private ScanToolConstants() {
    }
}
