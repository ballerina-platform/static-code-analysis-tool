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

package io.ballerina.scan;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * {@code IssueDetails} holds what an analyzer says about one issue when it reports it: the values that fill in the
 * {@link Rule#message()} and {@link Rule#hintText()} templates of its rule, by parameter name, such as the name of the
 * parameter that is never used, or, for wording a template cannot express, a message or a hint of its own.
 * <ul>
 *     <li>The message of an issue is its own message, then the message template of its rule filled in with its
 *     values, then the default of that template, then the {@link Rule#description()} of its rule.</li>
 *     <li>The hint of an issue is its own hint, then the hint template of its rule filled in with its values, then
 *     the {@link Rule#hint()} of its rule, then none.</li>
 * </ul>
 * A blank message or hint counts as none.
 *
 * <pre>{@code
 * reporter.reportIssue(document, location, ruleId, IssueDetails.builder()
 *         .argument("parameter", "retries")
 *         .build());
 * }</pre>
 *
 * @since 0.11.3
 */
public final class IssueDetails {
    private final String message;
    private final String hint;
    private final Map<String, String> arguments;

    private IssueDetails(String message, String hint, Map<String, String> arguments) {
        this.message = message;
        this.hint = hint;
        this.arguments = arguments;
    }

    /**
     * Returns a builder for the details of an issue.
     *
     * @return a new builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns the message of the issue.
     *
     * @return the message, or {@code null} when the issue uses the message of its rule
     */
    public String message() {
        return message;
    }

    /**
     * Returns the hint on how to fix the issue.
     *
     * @return the hint, or {@code null} when the issue uses the hint of its rule
     */
    public String hint() {
        return hint;
    }

    /**
     * Returns the values that fill in the templates of the rule, by parameter name, in the order they were given.
     *
     * @return an unmodifiable map of the values, which is empty when the issue gives none
     * @since 0.15.0
     */
    public Map<String, String> arguments() {
        return Collections.unmodifiableMap(arguments);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof IssueDetails details && Objects.equals(message, details.message)
                && Objects.equals(hint, details.hint) && arguments.equals(details.arguments);
    }

    @Override
    public int hashCode() {
        return Objects.hash(message, hint, arguments);
    }

    @Override
    public String toString() {
        return "IssueDetails[message=" + message + ", hint=" + hint + ", arguments=" + arguments + "]";
    }

    /**
     * {@code Builder} builds the {@link IssueDetails} of an issue.
     */
    public static final class Builder {
        private String message;
        private String hint;
        private final Map<String, String> arguments = new LinkedHashMap<>();

        private Builder() {
        }

        /**
         * Sets the message of the issue, which replaces the message of its rule.
         *
         * @param message the message, or {@code null} to use the message of the rule
         * @return this builder
         */
        public Builder message(String message) {
            this.message = message;
            return this;
        }

        /**
         * Sets the hint on how to fix the issue, which replaces the hint of its rule.
         *
         * @param hint the hint, or {@code null} to use the hint of the rule
         * @return this builder
         */
        public Builder hint(String hint) {
            this.hint = hint;
            return this;
        }

        /**
         * Sets the value of a parameter of the message or hint template of the rule, such as the name of the
         * variable that the issue is about. A later value of the same name replaces an earlier one.
         *
         * @param name  the name of the parameter, as the {@code parameters} of the template give it
         * @param value the value, or {@code null} for none, so that the template uses its default
         * @return this builder
         * @throws NullPointerException if the name is {@code null}
         * @since 0.15.0
         */
        public Builder argument(String name, String value) {
            Objects.requireNonNull(name, "name");
            if (value == null) {
                arguments.remove(name);
            } else {
                arguments.put(name, value);
            }
            return this;
        }

        /**
         * Builds the details.
         *
         * @return the details of the issue
         */
        public IssueDetails build() {
            return new IssueDetails(blankToNull(message), blankToNull(hint),
                    new LinkedHashMap<>(arguments));
        }

        private static String blankToNull(String value) {
            return value == null || value.isBlank() ? null : value;
        }
    }
}
