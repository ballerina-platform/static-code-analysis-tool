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
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Tests the values of the rule text, code example and rule examples API classes.
 *
 * @since 0.15.0
 */
public class RuleTextTest {

    @DataProvider
    Object[][] invalidTemplates() {
        return new Object[][]{
                {null, List.of(), "d", "the template is empty"},
                {"x", List.of(), null, "the template has no default"},
                {"x", List.of(), " ", "the template has no default"},
                {"{}", List.of(), "d", "the '{' at index 0 does not start a placeholder such as {0}; write '{{' for "
                        + "a literal brace"},
                {"{-1}", List.of("a"), "d", "the '{' at index 0 does not start a placeholder such as {0}; write '{{' "
                        + "for a literal brace"},
                {"{12345678901}", List.of("a"), "d", "the placeholder {12345678901} has no parameter, as 1 parameter "
                        + "is declared"},
                {"{0} {2}", List.of("a", "b", "c"), "d", "the parameter at index 1 has no placeholder {1}"},
        };
    }

    @Test(description = "test the templates that are rejected", dataProvider = "invalidTemplates")
    void testInvalidTemplate(String template, List<String> parameters, String defaultText, String reason) {
        IllegalArgumentException exception = Assert.expectThrows(IllegalArgumentException.class,
                () -> RuleText.template(template, parameters, defaultText));
        Assert.assertEquals(exception.getMessage(), reason);
    }

    @Test(description = "test that a template needs its parameter names")
    void testNullParameters() {
        Assert.expectThrows(NullPointerException.class, () -> RuleText.template("x", null, "d"));
    }

    @Test(description = "test that a fixed text is not blank")
    void testInvalidFixedText() {
        Assert.assertEquals(Assert.expectThrows(IllegalArgumentException.class, () -> RuleText.fixed(null))
                .getMessage(), "the text is empty");
        Assert.assertEquals(Assert.expectThrows(IllegalArgumentException.class, () -> RuleText.fixed(" "))
                .getMessage(), "the text is empty");
    }

    @Test(description = "test the parts of a template that are literal text")
    void testLiteralParts() {
        RuleText template = RuleText.template("{0}{{}}{1} ends}}", List.of("a", "b"), "d");
        Assert.assertEquals(template.format(Map.of("a", "x", "b", "y")), "x{}y ends}");
        Assert.assertEquals(RuleText.template("{0}", List.of("a"), "d").format(Map.of("a", "x")), "x");
    }

    @Test(description = "test the values that can fill a template")
    void testCanQuote() {
        Assert.assertTrue(RuleText.canQuote("x".repeat(RuleText.MAX_VALUE_LENGTH)));
        Assert.assertFalse(RuleText.canQuote(null));
        Assert.assertFalse(RuleText.canQuote(" "));
        Assert.assertFalse(RuleText.canQuote("x".repeat(RuleText.MAX_VALUE_LENGTH + 1)));
        Assert.assertFalse(RuleText.canQuote("a\rb"));
        Assert.assertFalse(RuleText.canQuote("a\nb"));
        Assert.assertFalse(RuleText.canQuote("a`b"));
    }

    @Test(description = "test the equality, hash code and string form of a rule text")
    void testRuleTextValue() {
        RuleText template = RuleText.template("'{0}' is wrong.", List.of("value"), "A value is wrong.");
        RuleText fixed = RuleText.fixed("A value is wrong.");
        Assert.assertEquals(template, RuleText.template("'{0}' is wrong.", List.of("value"), "A value is wrong."));
        Assert.assertEquals(template.hashCode(),
                RuleText.template("'{0}' is wrong.", List.of("value"), "A value is wrong.").hashCode());
        Assert.assertEquals(fixed, RuleText.fixed("A value is wrong."));
        Assert.assertEquals(fixed.hashCode(), RuleText.fixed("A value is wrong.").hashCode());
        Assert.assertNotEquals(template, fixed);
        Assert.assertNotEquals(fixed, template);
        Assert.assertNotEquals(fixed, RuleText.fixed("Another value is wrong."));
        Assert.assertNotEquals(template, RuleText.template("'{0}' is wrong.", List.of("other"),
                "A value is wrong."));
        Assert.assertNotEquals(fixed, "A value is wrong.");
        Assert.assertEquals(template.template(), "'{0}' is wrong.");
        Assert.assertEquals(template.parameters(), List.of("value"));
        Assert.assertEquals(template.toString(),
                "RuleText[template='{0}' is wrong., parameters=[value], default=A value is wrong.]");
        Assert.assertEquals(fixed.toString(), "RuleText[A value is wrong.]");
    }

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

    @Test(description = "test that rule texts, code examples and rule examples are equal only when each part is")
    void testEqualsByPart() {
        RuleText template = RuleText.template("{0}", List.of("a"), "d");
        Assert.assertTrue(isEqual(template, template));
        Assert.assertFalse(isEqual(template, null));
        Assert.assertFalse(isEqual(template, RuleText.template("{0}", List.of("a"), "e")));
        Assert.assertFalse(isEqual(template, RuleText.template("{0}.", List.of("a"), "d")));
        Assert.assertFalse(isEqual(template, RuleText.template("{0}", List.of("b"), "d")));
        Assert.assertFalse(isEqual(template, RuleText.fixed("d")));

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
