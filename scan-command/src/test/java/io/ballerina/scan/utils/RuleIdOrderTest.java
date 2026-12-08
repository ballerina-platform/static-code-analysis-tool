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

package io.ballerina.scan.utils;

import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Tests the order of the rule IDs that the reports use to break ties between issues at the same place.
 *
 * @since 0.14.1
 */
public class RuleIdOrderTest {

    @DataProvider
    Object[][] orderedRuleIds() {
        return new Object[][]{
                {"myorg/tool:S2", "myorg/tool:S10"},
                {"S9", "S10"},
                {"S01", "S1"},
                {"S1", "S1x"},
                {"S1", "Sa"},
                {"S1a", "S1b"},
                {"S1a2", "S1a10"},
                {"A", "S"},
                {"S", "S1"}
        };
    }

    @Test(description = "test rule IDs are ordered with digit runs compared as numbers",
            dataProvider = "orderedRuleIds")
    void testRuleIdOrder(String first, String second) {
        Assert.assertTrue(ScanUtils.compareRuleIds(first, second) < 0, first + " must come before " + second);
        Assert.assertTrue(ScanUtils.compareRuleIds(second, first) > 0, second + " must come after " + first);
    }

    @Test(description = "test only identical rule IDs are equal")
    void testEqualRuleIds() {
        Assert.assertEquals(ScanUtils.compareRuleIds("myorg/tool:S10", "myorg/tool:S10"), 0);
        Assert.assertEquals(ScanUtils.compareRuleIds("", ""), 0);
        Assert.assertNotEquals(ScanUtils.compareRuleIds("S007", "S7"), 0);
    }
}
