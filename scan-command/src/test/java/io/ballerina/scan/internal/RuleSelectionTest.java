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

import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.List;

/**
 * Rule selection tests.
 *
 * @since 0.11.3
 */
public class RuleSelectionTest {

    @Test(description = "test a provider followed by :* names every rule of that provider and no other")
    void testAllRulesOfProvider() {
        RuleSelection selection = new RuleSelection(List.of(), List.of("exampleOrg/examplePlugin:*"));
        Assert.assertFalse(selection.selects("exampleOrg/examplePlugin:1"));
        Assert.assertFalse(selection.selects("exampleOrg/examplePlugin:12"));
        Assert.assertTrue(selection.selects("exampleOrg/examplePluginTwo:1"));
        Assert.assertTrue(selection.selects("ballerina:1"));

        selection = new RuleSelection(List.of("ballerina:*"), List.of());
        Assert.assertTrue(selection.selects("ballerina:1"));
        Assert.assertFalse(selection.selects("ballerina/io:1"));

        selection = new RuleSelection(List.of("ballerina:2", "exampleOrg/examplePlugin:*"), List.of());
        Assert.assertTrue(selection.selects("ballerina:2"));
        Assert.assertFalse(selection.selects("ballerina:1"));
        Assert.assertTrue(selection.selects("exampleOrg/examplePlugin:3"));
    }

    @Test(description = "test an entry is known when it names at least one rule")
    void testMatchesAnyRule() {
        List<String> ruleIds = List.of("ballerina:1", "exampleOrg/examplePlugin:2");
        Assert.assertTrue(RuleSelection.matchesAnyRule("exampleOrg/examplePlugin:*", ruleIds));
        Assert.assertTrue(RuleSelection.matchesAnyRule("ballerina:1", ruleIds));
        Assert.assertFalse(RuleSelection.matchesAnyRule("exampleOrg/other:*", ruleIds));
        Assert.assertFalse(RuleSelection.matchesAnyRule("exampleOrg/examplePlugin:1", ruleIds));
    }

    @Test(description = "test an entry matches a rule by its ID or by its provider followed by :*")
    void testMatches() {
        Assert.assertTrue(RuleSelection.matches("exampleOrg/examplePlugin:1", "exampleOrg/examplePlugin:1"));
        Assert.assertTrue(RuleSelection.matches("exampleOrg/examplePlugin:*", "exampleOrg/examplePlugin:1"));
        Assert.assertFalse(RuleSelection.matches("exampleOrg/examplePlugin:2", "exampleOrg/examplePlugin:1"));
        Assert.assertFalse(RuleSelection.matches("exampleOrg/examplePlugin:*", "noProvider"));
    }

    @Test(description = "test a rule ID without a provider is matched only by itself")
    void testRuleIdWithoutProvider() {
        Assert.assertNull(RuleSelection.allRulesOfProvider("noProvider"));
        RuleSelection selection = new RuleSelection(List.of(), List.of("exampleOrg/examplePlugin:*"));
        Assert.assertTrue(selection.selects("noProvider"));
        Assert.assertFalse(new RuleSelection(List.of(), List.of("noProvider")).selects("noProvider"));
    }
}
