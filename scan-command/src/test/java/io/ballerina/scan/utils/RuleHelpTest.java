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

import io.ballerina.scan.CodeExample;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleExamples;
import io.ballerina.scan.RuleKind;
import org.testng.Assert;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.util.List;

/**
 * Tests the Markdown form of the help of a rule.
 *
 * @since 0.15.0
 */
public class RuleHelpTest {

    @DataProvider
    Object[][] plainTexts() {
        return new Object[][]{
                {"Use `check` instead.", "Use `check` instead."},
                {"A placeholder such as <password> is not reported.",
                        "A placeholder such as \\<password\\> is not reported."},
                {"Pass *args* or __init__ & [x](y) # !", "Pass \\*args\\* or \\_\\_init\\_\\_ & \\[x\\](y) # \\!"},
                {"See https://ballerina.io/learn/scan-rules/#ballerina-7?a=1&b=2 and &lt; &#60;",
                        "See https://ballerina.io/learn/scan-rules/#ballerina-7?a=1&b=2 and \\&lt; \\&#60;"},
                {"# Not a heading\nText\n===\n| a | b |\n1. one\n2) two\n10 items",
                        "\\# Not a heading\nText\n\\===\n\\| a \\| b \\|\n1\\. one\n2\\) two\n10 items"},
                {"`a\n\n<b>`", "\\`a\n\n\\<b\\>\\`"},
                {"Keep `a_b * c` and ``x ` y`` as code.", "Keep `a_b * c` and ``x ` y`` as code."},
                {"An unclosed ` backtick.", "An unclosed \\` backtick."},
                {"- not a list\n+ nor this\na - b", "\\- not a list\n\\+ nor this\na - b"},
                {"A \\ backslash.", "A \\\\ backslash."},
                {"Count to 10", "Count to 10"},
                {"10", "10"},
                {"  - indented\n  # lines", "  \\- indented\n  \\# lines"},
        };
    }

    @Test(description = "test that plain text keeps its code spans and reads the same in Markdown",
            dataProvider = "plainTexts")
    void testEscape(String text, String markdown) {
        Assert.assertEquals(RuleHelp.escape(text), markdown);
    }

    @Test(description = "test that the help escapes rule text in Markdown only, and fences code longer than its runs")
    void testHelp() {
        String code = "# ```ballerina\n# int x = 1;\n# ```\nint x = 1; // Noncompliant";
        Rule rule = new TestRule(new RuleExamples(List.of(new CodeExample("Not <this>.", code)), List.of()));
        String markdown = RuleHelp.markdown(rule);
        Assert.assertTrue(markdown.contains("\n````ballerina\n" + code + "\n````"), markdown);
        Assert.assertTrue(markdown.contains("A value such as \\<x\\> is \\*wrong\\*."), markdown);
        Assert.assertTrue(markdown.contains("- Not \\<this\\> one."), markdown);
        Assert.assertTrue(markdown.contains("Not \\<this\\>."), markdown);
        Assert.assertEquals(RuleHelp.fullDescriptionMarkdown(rule), "A value such as \\<x\\> is \\*wrong\\*.");
        String text = RuleHelp.text(rule);
        Assert.assertTrue(text.contains("A value such as <x> is *wrong*."), text);
        Assert.assertTrue(text.contains(code), text);
    }

    @Test(description = "test that a plain code example gets the shortest fence")
    void testShortFence() {
        Rule rule = new TestRule(new RuleExamples(List.of(new CodeExample(null, "int x = 1;")), List.of()));
        Assert.assertTrue(RuleHelp.markdown(rule).contains("\n```ballerina\nint x = 1;\n```"));
    }

    @Test(description = "test the help of a rule with no details, exceptions, hint or examples")
    void testMinimalHelp() {
        Rule rule = new MinimalRule(null, null, null);
        Assert.assertEquals(RuleHelp.fullDescription(rule), "A value is wrong.");
        Assert.assertEquals(RuleHelp.markdown(rule), "## Why is this an issue?\n\nA value is wrong.");
        Assert.assertEquals(RuleHelp.text(rule), "Why is this an issue?\n\nA value is wrong.");
        Rule withEmptyLists = new MinimalRule(null, List.of(), new RuleExamples(null, null));
        Assert.assertEquals(RuleHelp.text(withEmptyLists), "Why is this an issue?\n\nA value is wrong.");
    }

    @Test(description = "test the help of a rule with details and a hint but no examples")
    void testHelpWithHint() {
        Rule rule = new MinimalRule("Use <b>.", null, null) {
            @Override
            public String hint() {
                return "Fix *it*.";
            }
        };
        Assert.assertEquals(RuleHelp.fullDescription(rule), "A value is wrong.\n\nUse <b>.");
        Assert.assertEquals(RuleHelp.markdown(rule), "## Why is this an issue?\n\nUse \\<b\\>.\n\n"
                + "## How to fix it\n\nFix \\*it\\*.");
    }

    @Test(description = "test the help of a rule with only compliant examples")
    void testCompliantExamplesOnly() {
        Rule rule = new MinimalRule(null, null, new RuleExamples(null, List.of(new CodeExample(null, "int x = 2;"))));
        Assert.assertEquals(RuleHelp.text(rule), "Why is this an issue?\n\nA value is wrong.\n\n"
                + "How to fix it\n\nCompliant solution\n\nint x = 2;");
    }

    private static class MinimalRule implements Rule {
        private final String details;
        private final List<String> exceptions;
        private final RuleExamples examples;

        MinimalRule(String details, List<String> exceptions, RuleExamples examples) {
            this.details = details;
            this.exceptions = exceptions;
            this.examples = examples;
        }

        @Override
        public String id() {
            return "exampleOrg/exampleName:2";
        }

        @Override
        public int numericId() {
            return 2;
        }

        @Override
        public String description() {
            return "A value is wrong.";
        }

        @Override
        public String details() {
            return details;
        }

        @Override
        public RuleKind kind() {
            return RuleKind.BUG;
        }

        @Override
        public List<String> exceptions() {
            return exceptions;
        }

        @Override
        public RuleExamples examples() {
            return examples;
        }
    }

    private record TestRule(RuleExamples examples) implements Rule {
        @Override
        public String id() {
            return "exampleOrg/exampleName:1";
        }

        @Override
        public int numericId() {
            return 1;
        }

        @Override
        public String description() {
            return "A value such as <x> is *wrong*.";
        }

        @Override
        public RuleKind kind() {
            return RuleKind.BUG;
        }

        @Override
        public List<String> exceptions() {
            return List.of("Not <this> one.");
        }
    }
}
