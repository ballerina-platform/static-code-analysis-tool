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

import java.util.List;
import java.util.Objects;

/**
 * {@code RuleExamples} holds the code examples of a rule: noncompliant code that the rule reports, and compliant code
 * that fixes it. The two lists need not have the same length.
 *
 * @since 0.15.0
 */
public final class RuleExamples {
    private final List<CodeExample> noncompliant;
    private final List<CodeExample> compliant;

    /**
     * Creates the code examples of a rule.
     *
     * @param noncompliant the code that the rule reports, or {@code null} for none
     * @param compliant    the code that fixes it, or {@code null} for none
     */
    public RuleExamples(List<CodeExample> noncompliant, List<CodeExample> compliant) {
        this.noncompliant = noncompliant != null ? List.copyOf(noncompliant) : List.of();
        this.compliant = compliant != null ? List.copyOf(compliant) : List.of();
    }

    /**
     * Returns the code that the rule reports.
     *
     * @return the noncompliant examples, or an empty list when none
     */
    public List<CodeExample> noncompliant() {
        return noncompliant;
    }

    /**
     * Returns the code that fixes the issues of the rule.
     *
     * @return the compliant examples, or an empty list when none
     */
    public List<CodeExample> compliant() {
        return compliant;
    }

    /**
     * Returns whether there is no example on either side.
     *
     * @return {@code true} when both lists are empty
     */
    public boolean isEmpty() {
        return noncompliant.isEmpty() && compliant.isEmpty();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RuleExamples examples && noncompliant.equals(examples.noncompliant)
                && compliant.equals(examples.compliant);
    }

    @Override
    public int hashCode() {
        return Objects.hash(noncompliant, compliant);
    }
}
