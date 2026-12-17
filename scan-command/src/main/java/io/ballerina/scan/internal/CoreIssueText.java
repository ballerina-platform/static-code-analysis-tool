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

import io.ballerina.scan.IssueDetails;

import java.util.Optional;

/**
 * {@code CoreIssueText} writes the message and the hint of an issue of a core rule, naming the code the issue is
 * about. A value that cannot be quoted gives the issue no text of its own, so that it uses the message and the hint
 * of its rule in {@code core-rules/rules.json}.
 *
 * @since 1.0.0
 */
final class CoreIssueText {

    /**
     * The longest value that an issue quotes.
     */
    static final int MAX_QUOTED_LENGTH = 60;
    private static final String KEEP_CALLS = ", keeping any call in it that must still run.";

    private CoreIssueText() {
    }

    /**
     * Returns the text of an issue of a rule that names one value: the checked expression, the parameter, the
     * function, method, class or object type, the assigned target, the field, the range, or the secret.
     *
     * @param rule  the rule of the issue
     * @param value the value the issue names, or nothing when the analyzer could not name it
     * @return the text of the issue, or details without text when the value cannot be quoted
     * @throws IllegalArgumentException if the rule names more than one value
     */
    static IssueDetails of(CoreRule rule, Optional<String> value) {
        return value.flatMap(CoreIssueText::quotable).map(name -> switch (rule) {
            case AVOID_CHECKPANIC -> details("`checkpanic` panics if `" + name + "` returns an error.", null);
            case UNUSED_FUNCTION_PARAMETER -> details("Parameter `" + name + "` is never used.",
                    "Remove the unused parameter `" + name + "`, or use it.");
            case PUBLIC_NON_ISOLATED_FUNCTION_CONSTRUCT -> details("Public function `" + name + "` is not `isolated`.",
                    "Mark function `" + name + "` as `isolated`, and fix the calls and mutable state accesses that "
                            + "the compiler then reports.");
            case PUBLIC_NON_ISOLATED_METHOD_CONSTRUCT -> details("Public method `" + name + "` is not `isolated`.",
                    "Mark method `" + name + "` as `isolated`, and fix the calls and mutable state accesses that the "
                            + "compiler then reports.");
            case PUBLIC_NON_ISOLATED_CLASS_CONSTRUCT -> details("Public class `" + name + "` is not `isolated`.",
                    "Mark class `" + name + "` as `isolated` and access its mutable fields only in `lock` "
                            + "statements, or make it a `readonly` class.");
            case PUBLIC_NON_ISOLATED_OBJECT_CONSTRUCT -> details("Public object type `" + name + "` is not `isolated`.",
                    "Mark object type `" + name + "` as `isolated`, and access its mutable fields only in `lock` "
                            + "statements.");
            case SELF_ASSIGNMENT -> details("`" + name + "` is assigned to itself.",
                    "Remove the assignment, or assign `" + name + "` the intended value.");
            case UNUSED_PRIVATE_CLASS_FIELD -> details("Private field `" + name + "` is never used.",
                    "Remove the unused field `" + name + "`, or use it in the class.");
            case INVALID_RANGE_EXPRESSION -> details("`" + name + "` produces no elements.",
                    "Correct the bounds of `" + name + "`, or remove the range.");
            case HARD_CODED_SECRET -> details("`" + name + "` is set to a hard-coded secret.",
                    "Remove the secret from the source: read `" + name + "` from a configurable variable without a "
                            + "default value, or from a secret store.");
            case NON_CONFIGURABLE_SECRET -> details("`" + name + "` is set to a secret that is not configurable.",
                    "Read `" + name + "` from a configurable variable without a default value, or from a secret "
                            + "store.");
            case OPERATION_ALWAYS_EVALUATES_TO_TRUE, OPERATION_ALWAYS_EVALUATES_TO_FALSE,
                 OPERATION_ALWAYS_EVALUATES_TO_SELF_VALUE ->
                    throw new IllegalArgumentException(rule + " names an operation and its result");
        }).orElseGet(CoreIssueText::none);
    }

    /**
     * Returns the text of an operation that always evaluates to the same value, such as {@code x || true}.
     *
     * @param operation  the code of the operation, or nothing when it cannot be quoted
     * @param result     the value it evaluates to
     * @param keepsCalls whether the operation holds a call that must still run when it is replaced
     * @return the text of the issue, or details without text when the operation cannot be quoted
     */
    static IssueDetails constantResult(Optional<String> operation, String result, boolean keepsCalls) {
        return operation.flatMap(CoreIssueText::quotable).map(code -> details(
                "`" + code + "` always evaluates to `" + result + "`.",
                "Fix `" + code + "` so that its result depends on its operands, or replace it with `" + result + "`"
                        + (keepsCalls ? KEEP_CALLS : "."))).orElseGet(CoreIssueText::none);
    }

    /**
     * Returns the text of an operation that always evaluates to one of its operands, such as {@code x && true}.
     *
     * @param operation the code of the operation, or nothing when it cannot be quoted
     * @param operand   the code of the operand it evaluates to, or nothing when it cannot be quoted
     * @return the text of the issue, or details without text when either cannot be quoted
     */
    static IssueDetails operandResult(Optional<String> operation, Optional<String> operand) {
        return operation.flatMap(CoreIssueText::quotable)
                .flatMap(code -> operand.flatMap(CoreIssueText::quotable).map(value -> details(
                        "`" + code + "` always evaluates to `" + value + "`.",
                        "Replace `" + code + "` with `" + value + "`.")))
                .orElseGet(CoreIssueText::none);
    }

    /**
     * Returns a value that an issue can quote in backticks: one that is not blank, has at most
     * {@value #MAX_QUOTED_LENGTH} characters, is on one line and holds no backtick.
     *
     * @param value the value
     * @return the value, or nothing when it cannot be quoted
     */
    static Optional<String> quotable(String value) {
        return value != null && !value.isBlank() && value.length() <= MAX_QUOTED_LENGTH
                && value.chars().noneMatch(character -> character == '`' || character == '\n' || character == '\r')
                ? Optional.of(value)
                : Optional.empty();
    }

    private static IssueDetails details(String message, String hint) {
        return IssueDetails.builder().message(message).hint(hint).build();
    }

    private static IssueDetails none() {
        return IssueDetails.builder().build();
    }
}
