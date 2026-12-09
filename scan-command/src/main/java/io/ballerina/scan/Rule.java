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

package io.ballerina.scan;

import java.util.List;

/**
 * {@code Rule} represents a static code analysis rule.
 *
 * @since 0.1.0
 */
public interface Rule {
    /**
     * Retrieve the fully qualified identifier of the rule.
     *
     * @return fully qualified identifier of the rule
     */
    String id();

    /**
     * Returns the numeric identifier of the rule.
     *
     * @return numeric identifier of the rule
     */
    int numericId();

    /**
     * Returns the description of the rule.
     *
     * @return description of the rule
     */
    String description();

    /**
     * Returns {@link RuleKind} of the rule.
     *
     * @return rule kind of the rule
     */
    RuleKind kind();

    /**
     * Returns the title of the rule, which says what should or should not be done, such as
     * {@code "checkpanic" should not be used}. Defaults to {@link #description()} when not overridden.
     *
     * @return name of the rule
     */
    default String name() {
        return description();
    }

    /**
     * Returns the full/long description of the rule. Defaults to {@link #description()} when not
     * overridden.
     *
     * @return full description of the rule
     */
    default String details() {
        return description();
    }

    /**
     * Returns a URI pointing to further documentation on the rule, or {@code null} when unavailable.
     *
     * @return help URI of the rule, or {@code null}
     */
    default String helpUri() {
        return null;
    }

    /**
     * Returns the severity of the rule, or {@code null} when unavailable.
     *
     * @return {@link Severity} of the rule, or {@code null}
     */
    default Severity severity() {
        return null;
    }

    /**
     * Returns the tags associated with the rule (e.g. category references).
     *
     * @return tags of the rule, or an empty list when unavailable
     */
    default List<String> tags() {
        return List.of();
    }

    /**
     * Returns the structured CWE/OWASP coverage of the rule, or {@code null} when unavailable.
     *
     * @return {@link Standards} of the rule, or {@code null}
     */
    default Standards standards() {
        return null;
    }

    /**
     * Returns a short instruction on how to fix an issue of the rule, which applies to every issue of the rule, or
     * {@code null} when the rule has none: the fixed hint, or the default of the {@link #hintText()} template. An
     * issue can give its own hint through {@link IssueDetails}.
     *
     * @return hint of the rule, or {@code null}
     * @since 0.15.0
     */
    default String hint() {
        return null;
    }

    /**
     * Returns the hint of the issues of the rule: a fixed hint, or a template that names the code of each issue,
     * filled in with the values the analyzer gives through {@link IssueDetails.Builder#argument(String, String)}.
     * Defaults to the {@link #hint()} of the rule as a fixed hint.
     *
     * @return the hint of the rule, or {@code null} when it has none
     * @since 0.15.0
     */
    default RuleText hintText() {
        String hint = hint();
        return hint == null || hint.isBlank() ? null : RuleText.fixed(hint);
    }

    /**
     * Returns what the rule does not report, and why, one exception per entry.
     *
     * @return the exceptions of the rule, or an empty list when it has none
     * @since 0.15.0
     */
    default List<String> exceptions() {
        return List.of();
    }

    /**
     * Returns what is wrong at the spot of each issue of the rule: a fixed message, or a template filled in with the
     * values the analyzer gives through {@link IssueDetails.Builder#argument(String, String)}. An issue of a rule
     * without a message uses the {@link #description()} of the rule.
     *
     * @return the message of the rule, or {@code null} when it has none
     * @since 0.15.0
     */
    default RuleText message() {
        return null;
    }

    /**
     * Returns the effort a typical fix of an issue of the rule takes.
     *
     * @return the remediation effort of the rule, {@link RemediationEffort#TRIVIAL} unless the rule gives one
     * @since 0.15.0
     */
    default RemediationEffort remediationEffort() {
        return RemediationEffort.TRIVIAL;
    }

    /**
     * Returns the code examples of the rule.
     *
     * @return the examples, or {@code null} when the rule has none
     * @since 0.15.0
     */
    default RuleExamples examples() {
        return null;
    }
}
