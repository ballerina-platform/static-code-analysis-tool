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

import io.ballerina.scan.CodeExample;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleText;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Checks the core rules against the writing conventions of rules.json: each text field answers one question, within
 * the limits of GitHub code scanning, in plain text where inline code in backticks is the only formatting.
 *
 * @since 0.15.0
 */
public class CoreRulesJsonTest {
    private static final Pattern INLINE_CODE = Pattern.compile("`[^`]*`");
    private static final Pattern SENTENCE_BREAK = Pattern.compile("[.!?] +[A-Z]");
    private static final List<Pattern> MARKDOWN = List.of(
            Pattern.compile("(?m)^\\s*#"),
            Pattern.compile("(?m)^\\s*[-*+] "),
            Pattern.compile("(?<!\\w)\\*[^*\\s\"][^*]*\\*(?!\\w)"),
            Pattern.compile("(?<!\\w)_[^_\\s]+_(?!\\w)"),
            Pattern.compile("\\[[^]]*]\\("),
            Pattern.compile("<[a-zA-Z/!]"));

    @Test(description = "The name of a core rule says what should or should not be done, in at most 80 characters")
    void testNames() {
        for (Rule rule : CoreRule.rules()) {
            String name = rule.name();
            Assert.assertNotEquals(name, rule.description(), rule.id());
            Assert.assertTrue(name.length() <= 80, rule.id() + ": " + name);
            Assert.assertFalse(name.endsWith("."), rule.id() + ": " + name);
            Assert.assertTrue(name.contains(" should "), rule.id() + ": " + name);
            assertPlainText(rule.id(), name);
        }
    }

    @Test(description = "The description of a core rule is one sentence of at most 200 characters")
    void testDescriptions() {
        for (Rule rule : CoreRule.rules()) {
            String description = rule.description();
            Assert.assertTrue(description.length() <= 200, rule.id());
            Assert.assertTrue(description.endsWith("."), rule.id() + ": " + description);
            Assert.assertFalse(SENTENCE_BREAK.matcher(withoutCode(description)).find(),
                    rule.id() + " has more than one sentence: " + description);
            assertPlainText(rule.id(), description);
        }
    }

    @Test(description = "The full description of a core rule says only why it is an issue, within GitHub's limit")
    void testFullDescriptions() {
        for (Rule rule : CoreRule.rules()) {
            String details = rule.details();
            Assert.assertNotEquals(details, rule.description(), rule.id());
            // GitHub code scanning truncates the fullDescription of a rule at 1024 characters
            Assert.assertTrue(rule.description().length() + details.length() <= 1024, rule.id());
            Assert.assertFalse(details.contains("not reported"), rule.id() + ": exceptions belong in exceptions");
            Assert.assertFalse(details.contains("Prefer ") || details.contains(" instead."),
                    rule.id() + ": fix advice belongs in the hint");
            assertPlainText(rule.id(), details);
        }
    }

    @Test(description = "Each exception of a core rule is one plain-text sentence of at most 200 characters, and all "
            + "of them together at most 600, about what is not reported")
    void testExceptions() {
        for (Rule rule : CoreRule.rules()) {
            int total = 0;
            for (String exception : rule.exceptions()) {
                Assert.assertTrue(exception.length() <= 200, rule.id() + ": " + exception);
                Assert.assertTrue(exception.endsWith("."), rule.id() + ": " + exception);
                Assert.assertFalse(SENTENCE_BREAK.matcher(withoutCode(exception)).find(),
                        rule.id() + " has an exception of more than one sentence: " + exception);
                Assert.assertTrue(exception.contains("not reported") || exception.contains("never reported")
                                || exception.contains(" unless "),
                        rule.id() + ": an exception says what is not reported: " + exception);
                assertPlainText(rule.id(), exception);
                total += exception.length();
            }
            Assert.assertTrue(total <= 600, rule.id() + ": exceptions of " + total + " characters");
        }
    }

    @Test(description = "Every core rule has a hint of at most 250 characters and a message of at most 150")
    void testHintsAndMessages() {
        for (Rule rule : CoreRule.rules()) {
            assertRuleText(rule.id(), rule.hintText(), 250);
            assertRuleText(rule.id(), rule.message(), 150);
        }
    }

    private static void assertRuleText(String ruleId, RuleText text, int maxLength) {
        Assert.assertNotNull(text, ruleId);
        List<String> texts = new ArrayList<>(List.of(text.text()));
        if (text.isTemplate()) {
            texts.add(text.template());
        }
        for (String value : texts) {
            Assert.assertTrue(value.length() <= maxLength, ruleId + ": " + value);
            Assert.assertTrue(value.endsWith("."), ruleId + ": " + value);
            assertPlainText(ruleId, value);
        }
    }

    @Test(description = "Every core rule has examples, whose noncompliant code marks the faulty line")
    void testExamples() {
        for (Rule rule : CoreRule.rules()) {
            Assert.assertNotNull(rule.examples(), rule.id());
            Assert.assertFalse(rule.examples().noncompliant().isEmpty(), rule.id());
            Assert.assertFalse(rule.examples().compliant().isEmpty(), rule.id());
            for (CodeExample example : rule.examples().noncompliant()) {
                Assert.assertTrue(example.code().contains("// Noncompliant"), rule.id());
            }
            List<String> descriptions = new ArrayList<>();
            rule.examples().noncompliant().forEach(example -> descriptions.add(example.description()));
            rule.examples().compliant().forEach(example -> descriptions.add(example.description()));
            descriptions.stream().filter(description -> description != null)
                    .forEach(description -> assertPlainText(rule.id(), description));
        }
    }

    @Test(description = "The Markdown check finds Markdown and lets inline code and quoted values through")
    void testMarkdownCheck() {
        for (String markdown : List.of("# Heading", "- item", "Some *emphasis* here", "Some _emphasis_ here",
                "A [link](https://example.com)", "An <b>HTML</b> tag")) {
            Assert.assertTrue(hasMarkdown(markdown), markdown);
        }
        for (String plain : List.of("Use `*T` and `<T>`.", "A value such as \"*\" or \"${DB_PASSWORD}\".",
                "A name such as snake_case_name.", "An object type included with `*T`, or a `- x`.")) {
            Assert.assertFalse(hasMarkdown(plain), plain);
        }
    }

    private static void assertPlainText(String ruleId, String text) {
        Assert.assertFalse(hasMarkdown(text), ruleId + " has Markdown in: " + text);
    }

    private static boolean hasMarkdown(String text) {
        String withoutCode = withoutCode(text);
        return MARKDOWN.stream().anyMatch(markdown -> markdown.matcher(withoutCode).find());
    }

    private static String withoutCode(String text) {
        return INLINE_CODE.matcher(text).replaceAll("code");
    }
}
