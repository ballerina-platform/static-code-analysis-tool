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

import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.Arrays;
import java.util.List;

/**
 * Tests the values of the code example and rule examples API classes.
 *
 * @since 1.0.0
 */
public class RuleExamplesTest {

    @Test(description = "test the equality and hash code of a code example")
    void testCodeExampleValue() {
        CodeExample example = new CodeExample("Use 2.", "int x = 2;");
        Assert.assertEquals(example.description(), "Use 2.");
        Assert.assertEquals(example.code(), "int x = 2;");
        Assert.assertEquals(example, new CodeExample("Use 2.", "int x = 2;"));
        Assert.assertEquals(example.hashCode(), new CodeExample("Use 2.", "int x = 2;").hashCode());
        Assert.assertEquals(new CodeExample(null, "x"), new CodeExample(null, "x"));
        Assert.assertNotEquals(example, new CodeExample(null, "int x = 2;"));
        Assert.assertNotEquals(example, new CodeExample("Use 2.", "int x = 3;"));
        Assert.assertNotEquals(example, "int x = 2;");
        Assert.assertEquals(Assert.expectThrows(NullPointerException.class, () -> new CodeExample("d", null))
                .getMessage(), "code");
    }

    @Test(description = "test the equality, hash code and emptiness of the examples of a rule")
    void testRuleExamplesValue() {
        CodeExample noncompliant = new CodeExample(null, "int x = 1;");
        CodeExample compliant = new CodeExample(null, "int x = 2;");
        RuleExamples examples = new RuleExamples(List.of(noncompliant), List.of(compliant));
        Assert.assertEquals(examples.noncompliant(), List.of(noncompliant));
        Assert.assertEquals(examples.compliant(), List.of(compliant));
        Assert.assertFalse(examples.isEmpty());
        Assert.assertEquals(examples, new RuleExamples(List.of(noncompliant), List.of(compliant)));
        Assert.assertEquals(examples.hashCode(),
                new RuleExamples(List.of(noncompliant), List.of(compliant)).hashCode());
        Assert.assertNotEquals(examples, new RuleExamples(List.of(compliant), List.of(compliant)));
        Assert.assertNotEquals(examples, new RuleExamples(List.of(noncompliant), List.of(noncompliant)));
        Assert.assertNotEquals(examples, List.of(noncompliant));

        RuleExamples none = new RuleExamples(null, null);
        Assert.assertEquals(none.noncompliant(), List.of());
        Assert.assertEquals(none.compliant(), List.of());
        Assert.assertTrue(none.isEmpty());
        Assert.assertFalse(new RuleExamples(null, List.of(compliant)).isEmpty());
        Assert.assertFalse(new RuleExamples(List.of(noncompliant), null).isEmpty());
        Assert.assertEquals(none, new RuleExamples(List.of(), List.of()));
    }

    @Test(description = "test that code examples and rule examples are equal only when each part is")
    void testEqualsByPart() {
        CodeExample example = new CodeExample("d", "c");
        Assert.assertTrue(isEqual(example, example));
        Assert.assertFalse(isEqual(example, null));
        Assert.assertFalse(isEqual(example, new CodeExample("e", "c")));
        Assert.assertFalse(isEqual(example, new CodeExample("d", "e")));

        RuleExamples examples = new RuleExamples(List.of(example), List.of(example));
        Assert.assertTrue(isEqual(examples, examples));
        Assert.assertFalse(isEqual(examples, null));
        Assert.assertFalse(isEqual(examples, new RuleExamples(null, List.of(example))));
        Assert.assertFalse(isEqual(examples, new RuleExamples(List.of(example), null)));
    }

    @Test(description = "test that the examples of a rule do not change with the lists they were given")
    void testRuleExamplesCopy() {
        List<CodeExample> noncompliant = Arrays.asList(new CodeExample(null, "int x = 1;"));
        RuleExamples examples = new RuleExamples(noncompliant, null);
        noncompliant.set(0, new CodeExample(null, "int y = 1;"));
        Assert.assertEquals(examples.noncompliant().get(0).code(), "int x = 1;");
    }

    private static boolean isEqual(Object value, Object other) {
        return value.equals(other);
    }
}
