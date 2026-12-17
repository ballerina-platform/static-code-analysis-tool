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

import java.util.Arrays;
import java.util.Objects;

/**
 * {@code IssueDetails} holds the text an analyzer writes for one issue when it reports it: a message and a hint that
 * name the code of the issue, such as the parameter that is never used.
 * <ul>
 *     <li>The message of an issue is its own message, then the {@link Rule#message()} of its rule, then the
 *     {@link Rule#description()} of its rule.</li>
 *     <li>The hint of an issue is its own hint, then the {@link Rule#hint()} of its rule, then none.</li>
 * </ul>
 * A blank message or hint counts as none.
 * <p>
 * To name code, pass the text as a format and the code as its values. The text is set only when every piece of code
 * {@linkplain #canQuote(String) can be quoted}, so code that is too long gives the issue the text of its rule:
 *
 * <pre>{@code
 * reporter.reportIssue(document, location, ruleId, IssueDetails.builder()
 *         .message("Parameter `%s` is never used.", parameterName)
 *         .hint("Remove the unused parameter `%s`, or use it.", parameterName)
 *         .build());
 * }</pre>
 *
 * @since 1.0.0
 */
public final class IssueDetails {
    private static final int MAX_QUOTED_LENGTH = 60;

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
     * Returns whether a message or a hint can quote a piece of code: it is not blank, has at most
     * {@value #MAX_QUOTED_LENGTH} characters, is on one line and holds no backtick.
     *
     * @param code the code
     * @return {@code true} if the code can be quoted
     * @since 1.0.0
     */
    public static boolean canQuote(String code) {
        return code != null && !code.isBlank() && code.length() <= MAX_QUOTED_LENGTH
                && code.chars().noneMatch(character -> character == '`' || character == '\n' || character == '\r');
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
         * Sets the message of the issue to a text that quotes code, such as {@code "Parameter `%s` is never used."},
         * when every piece of code {@linkplain #canQuote(String) can be quoted}. Otherwise, the message is left unset,
         * so the issue uses the message of its rule.
         *
         * @param format the message, as a {@link String#format(String, Object...)} format with a {@code %s} for each
         *               piece of code
         * @param code   the code to quote
         * @return this builder
         * @throws java.util.IllegalFormatException if the code can be quoted but the format does not fit it
         * @since 1.0.0
         */
        public Builder message(String format, String... code) {
            this.message = quote(format, code);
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
         * Sets the hint of the issue to a text that quotes code, such as
         * {@code "Remove the unused parameter `%s`, or use it."}, when every piece of code
         * {@linkplain #canQuote(String) can be quoted}. Otherwise, the hint is left unset, so the issue uses the hint
         * of its rule.
         *
         * @param format the hint, as a {@link String#format(String, Object...)} format with a {@code %s} for each
         *               piece of code
         * @param code   the code to quote
         * @return this builder
         * @throws java.util.IllegalFormatException if the code can be quoted but the format does not fit it
         * @since 1.0.0
         */
        public Builder hint(String format, String... code) {
            this.hint = quote(format, code);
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

        private static String quote(String format, String... code) {
            return format != null && code != null && Arrays.stream(code).allMatch(IssueDetails::canQuote)
                    ? String.format(format, (Object[]) code) : null;
        }

        private static String blankToNull(String value) {
            return value == null || value.isBlank() ? null : value;
        }
    }
}
