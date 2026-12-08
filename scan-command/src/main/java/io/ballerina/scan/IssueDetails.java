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

import java.util.Objects;

/**
 * {@code IssueDetails} holds what an analyzer says about one issue when it reports it: a message for the issue, such
 * as {@code Variable 'password' holds a hard-coded secret}, and a hint on how to fix it, such as
 * {@code Make 'password' a configurable variable}. Each is optional: an issue without a message of its own uses the
 * {@link Rule#description()} of its rule, and one without a hint of its own uses the {@link Rule#hint()} of its rule.
 * A blank message or hint counts as none.
 *
 * <pre>{@code
 * reporter.reportIssue(document, location, ruleId, IssueDetails.builder()
 *         .message("Variable 'password' holds a hard-coded secret")
 *         .hint("Make 'password' a configurable variable")
 *         .build());
 * }</pre>
 *
 * @since 0.15.0
 */
public final class IssueDetails {
    private final String message;
    private final String hint;

    private IssueDetails(String message, String hint) {
        this.message = message;
        this.hint = hint;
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
     * @return the message, or {@code null} when the issue uses the description of its rule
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

    @Override
    public boolean equals(Object other) {
        return other instanceof IssueDetails details && Objects.equals(message, details.message)
                && Objects.equals(hint, details.hint);
    }

    @Override
    public int hashCode() {
        return Objects.hash(message, hint);
    }

    @Override
    public String toString() {
        return "IssueDetails[message=" + message + ", hint=" + hint + "]";
    }

    /**
     * {@code Builder} builds the {@link IssueDetails} of an issue.
     */
    public static final class Builder {
        private String message;
        private String hint;

        private Builder() {
        }

        /**
         * Sets the message of the issue.
         *
         * @param message the message, or {@code null} to use the description of the rule
         * @return this builder
         */
        public Builder message(String message) {
            this.message = message;
            return this;
        }

        /**
         * Sets the hint on how to fix the issue.
         *
         * @param hint the hint, or {@code null} to use the hint of the rule
         * @return this builder
         */
        public Builder hint(String hint) {
            this.hint = hint;
            return this;
        }

        /**
         * Builds the details.
         *
         * @return the details of the issue
         */
        public IssueDetails build() {
            return new IssueDetails(blankToNull(message), blankToNull(hint));
        }

        private static String blankToNull(String value) {
            return value == null || value.isBlank() ? null : value;
        }
    }
}
