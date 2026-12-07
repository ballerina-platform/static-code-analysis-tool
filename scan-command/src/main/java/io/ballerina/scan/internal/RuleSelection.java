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

import java.util.Collection;
import java.util.Set;

/**
 * The rules a scan reports, chosen with the include and exclude lists of the command line and {@code Scan.toml}. An
 * entry such as {@code exampleOrg/examplePlugin:*} or {@code ballerina:*} names every rule of that provider.
 *
 * @param include the rules to report; every rule when empty
 * @param exclude the rules not to report
 * @since 0.13.0
 */
record RuleSelection(Set<String> include, Set<String> exclude) {

    private static final String ALL_RULES_OF_PROVIDER = ":*";

    RuleSelection(Collection<String> include, Collection<String> exclude) {
        this(Set.copyOf(include), Set.copyOf(exclude));
    }

    boolean selects(String ruleId) {
        return (include.isEmpty() || matchesAny(include, ruleId)) && !matchesAny(exclude, ruleId);
    }

    /**
     * Returns whether a rule ID or an entry such as {@code exampleOrg/examplePlugin:*} names a rule.
     *
     * @param entry  a rule ID, or a provider followed by {@code :*}
     * @param ruleId the ID of the rule
     * @return true if the entry names the rule
     */
    static boolean matches(String entry, String ruleId) {
        if (entry.endsWith(ALL_RULES_OF_PROVIDER)) {
            return ruleId.startsWith(entry.substring(0, entry.length() - 1));
        }
        return entry.equals(ruleId);
    }

    /**
     * Returns whether an entry names at least one of the given rules.
     *
     * @param entry   a rule ID, or a provider followed by {@code :*}
     * @param ruleIds the IDs of the rules
     * @return true if the entry names any of the rules
     */
    static boolean matchesAnyRule(String entry, Collection<String> ruleIds) {
        return entry.endsWith(ALL_RULES_OF_PROVIDER)
                ? ruleIds.stream().anyMatch(ruleId -> matches(entry, ruleId))
                : ruleIds.contains(entry);
    }

    private static boolean matchesAny(Set<String> entries, String ruleId) {
        return entries.stream().anyMatch(entry -> matches(entry, ruleId));
    }

    boolean isPartial() {
        return !include.isEmpty() || !exclude.isEmpty();
    }
}
