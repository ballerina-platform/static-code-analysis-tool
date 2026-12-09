# Static Code Analyzer Compiler Plugin

# Contents

- [What is a static code analyzer compiler plugin?](#what-is-a-static-code-analyzer-compiler-plugin)
- [Components of the Static Code Analyzer Compiler Plugin](#components-of-the-static-code-analyzer-compiler-plugin)
  - [`Rule` interface](#rule-interface)
  - [`RuleFactory` class](#rulefactory-class)
  - [`ScannerContext` interface](#scannercontext-interface)
  - [`Reporter` interface](#reporter-interface)
- [Steps to create a Static Code Analyzer Compiler Plugin](#steps-to-create-a-static-code-analyzer-compiler-plugin)
  - [Step 1: Add the static code analysis tool dependencies to the project](#step-1-add-the-static-code-analysis-tool-dependencies-to-the-project)
  - [Step 2: Defining the static code analysis rules](#step-2-defining-the-static-code-analysis-rules)
  - [Step 3: Implementing the compiler plugin classes to perform static code analysis](#step-3-implementing-the-compiler-plugin-classes-to-perform-static-code-analysis)
- [References](#references)

# What is a static code analyzer compiler plugin?

```mermaid
sequenceDiagram
    participant Ballerina Scan Tool
    participant CustomStaticCodeAnalyzerPlugin
    participant CompilerPluginCache
    
    Ballerina Scan Tool ->> Ballerina Scan Tool: Perform core static code analysis
    activate Ballerina Scan Tool
    Ballerina Scan Tool ->> CustomStaticCodeAnalyzerPlugin: 
    activate CustomStaticCodeAnalyzerPlugin
    note over Ballerina Scan Tool, CustomStaticCodeAnalyzerPlugin: Parse 'rules.json' file and create in-memory rules
    CustomStaticCodeAnalyzerPlugin ->> Ballerina Scan Tool: 
    deactivate CustomStaticCodeAnalyzerPlugin
    Ballerina Scan Tool ->> CompilerPluginCache: Create and pass a ScannerContext
    activate CompilerPluginCache
    Ballerina Scan Tool ->> CustomStaticCodeAnalyzerPlugin: Engage through package compilation
    activate CustomStaticCodeAnalyzerPlugin
    CustomStaticCodeAnalyzerPlugin ->> CompilerPluginCache: 
    note over CustomStaticCodeAnalyzerPlugin, CompilerPluginCache: Get ScannerContext
    CompilerPluginCache ->> CustomStaticCodeAnalyzerPlugin: 
    CustomStaticCodeAnalyzerPlugin ->> CustomStaticCodeAnalyzerPlugin: Perform scans and reports issues via the Reporter from the ScannerContext
    deactivate CustomStaticCodeAnalyzerPlugin
    Ballerina Scan Tool ->> CompilerPluginCache: 
    note over Ballerina Scan Tool, CompilerPluginCache: Retrieve issues
    CompilerPluginCache ->> Ballerina Scan Tool: 
    deactivate CompilerPluginCache
    deactivate Ballerina Scan Tool
```

A static code analyzer compiler plugin is a Ballerina `CompilerPlugin` that allows extending the static code analysis features of the Ballerina scan tool.

To perform additional analysis, the user has to specify the details of the compiler plugin in a `Scan.toml` file.

```toml
[[analyzer]]
org = "arc"
name = "custom_static_code_analyzer"
```

Once the user defines `CompilerPlugin`'s in the `Scan.toml` file, and executes `bal scan`, core scans will be performed first. Then the tool generates the `CompilerPlugin`'s defined in the `Scan.toml` file as imports to an in-memory Ballerina file in the default module. Next the tool retrieves and parses the `rules.json`  file of the `CompilerPlugin`'s and creates a `ScannerContext`. The tool passes the created `ScannerContext`'s to the `CompilerPluginCache` and engages the compiler plugins through package compilation. The engaged `CompilerPlugin`'s perform additional static analysis and reports issues via the `Reporter`'s retrieved from the `ScannerContext`'s. Finally, the tool retrieves the reported issues and saves them to a report file.

# Components of the Static Code Analyzer Compiler Plugin

The static code analysis tool provides the following components to support additional static code analysis via compiler plugins:

- `Rule` interface.
- `RuleFactory` class.
- `ScannerContext` interface.
- `Reporter` interface.

## `Rule` interface

```java
package io.ballerina.scan;

public interface Rule {
   String id();
   int numericId();
   String description();
   RuleKind kind();
   default String name() { return description(); }
   default String details() { return description(); }
   default String helpUri() { return null; }
   default Severity severity() { return null; }
   default List<String> tags() { return List.of(); }
   default Standards standards() { return null; }
   default String hint() { return null; }
   default RuleText hintText() { /* the hint() as a fixed text, or null */ }
   default List<String> exceptions() { return List.of(); }
   default RuleText message() { return null; }
   default RemediationEffort remediationEffort() { return RemediationEffort.TRIVIAL; }
   default RuleExamples examples() { return null; }
}
```

The `Rule` interface consists of the following methods:

- `id()` - Returns the fully qualified identifier of the rule.
- `numericId()` - Returns the numeric identifier of the rule.
- `description()` - Returns the description of the rule.
- `kind()` - Returns the `RuleKind` of the rule.
- `name()` - Returns the title of the rule, which says what should or should not be done, such as `"checkpanic" should not be used`, or its description when it has none.
- `details()` - Returns the full description of the rule, or its description when it has none.
- `helpUri()` - Returns a link to the documentation of the rule, or `null`.
- `severity()` - Returns the `Severity` of the rule (`BLOCKER`, `HIGH`, `MEDIUM`, `LOW` or `INFO`), or `null`.
- `tags()` - Returns the tags of the rule.
- `standards()` - Returns the CWE and OWASP Top 10 coverage of the rule, or `null`.
- `hint()` - Returns a short instruction on how to fix an issue of the rule, or `null`: the fixed hint, or the default of the hint template. SARIF shows it at the start of "How to fix it" in the help of the rule.
- `hintText()` - Returns the hint of the issues of the rule, a `RuleText`, or `null`. See [Messages and hints](#messages-and-hints).
- `exceptions()` - Returns what the rule does not report, and why, one exception per entry.
- `message()` - Returns the message of the issues of the rule, a `RuleText`, or `null`. See [Messages and hints](#messages-and-hints).
- `remediationEffort()` - Returns the `RemediationEffort` of a typical fix: `TRIVIAL`, `EASY`, `MEDIUM`, `MAJOR`, `HIGH` or `COMPLEX`.
- `examples()` - Returns the noncompliant and compliant code examples of the rule, a `RuleExamples`, or `null`.

The `RuleKind` is an enum that represents the type of the rule.

```java
package io.ballerina.scan;

public enum RuleKind {
   CODE_SMELL,
   BUG,
   VULNERABILITY
}
```

It consists of the following types:

- `CODE_SMELL` - Rules related to code maintainability.
- `BUG` - Rules related to coding mistakes that cause errors or unexpected behaviour at runtime.
- `VULNERABILITY` - Rules related to code susceptible to exploits due to security weaknesses.

## `RuleFactory` class

```java
package io.ballerina.scan.internal;

class RuleFactory {
   private RuleFactory() {}
    
   static Rule createRule(int numericId, String description, RuleKind ruleKind, String org, String name) {
       // Create rule with fully qualified identifier
       // ...
   }
}
```

`RuleFactory` is internal to the static code analysis tool. When its `createRule` method is called by the tool, it combines the organization and package names of the compiler plugin with the rules’ numeric identifier to create a `Rule` with a unique fully qualified identifier.

## `ScannerContext` interface

```java
package io.ballerina.scan;

public interface ScannerContext {
   Reporter getReporter();
   Map<String, Object> userData();
   default boolean isExcludeTests() { return false; }
}
```

When the `getReporter` method of the `ScannerContext` is called by the static code analyzer compiler plugin, it returns the `Reporter` interface that allows reporting static analysis issues. `isExcludeTests()` returns `true` when the test sources are left out of the scan with `--exclude-tests` or `excludeTests = true` in the `[analysis]` table of `Scan.toml`. The scan tool drops the issues reported in test sources either way, so an analyzer can use it only to skip analyzing them.

The static code analysis tool creates a new scanner context that contains the in-memory rules for each static code analyzer plugin for reporting issues.

## `Reporter` interface

```java
package io.ballerina.scan;

public interface Reporter {
   void reportIssue(Document reportedDocument, Location location, int ruleId);
   void reportIssue(Document reportedDocument, Location location, Rule rule);
   default void reportIssue(Document reportedDocument, Location location, int ruleId, IssueDetails details) { ... }
   default void reportIssue(Document reportedDocument, Location location, Rule rule, IssueDetails details) { ... }
}
```

It consists of the following methods:

- `reportIssue(Document, Location, int)` - allows reporting static analysis issues by accepting the numeric identifier of a rule.
- `reportIssue(Document, Location, Rule)` - allows reporting static analysis issues by accepting a programmatically created rule.
- `reportIssue(Document, Location, int, IssueDetails)` and `reportIssue(Document, Location, Rule, IssueDetails)` - report an issue with details of its own, built from where the issue is, such as the name of the variable that holds a hard-coded secret.

`IssueDetails` holds what the analyzer says about one issue: the values that fill in the message and hint templates of its rule, by parameter name, and, for wording a template cannot express, a message or a hint of its own. Each is optional, and a blank message or hint counts as none.

```java
// The rule's message is {"template": "Parameter `{0}` is never used.", "parameters": ["parameter"], "default": "..."}
reporter.reportIssue(document, location, 1, IssueDetails.builder()
        .argument("parameter", "retries")
        .build());
```

### Messages and hints

Each issue has a message, which says what is wrong where the issue is, and a hint, which says how to fix it. The message and the hint of a rule, `Rule.message()` and `Rule.hintText()`, are each a `RuleText`, which is fixed or a template:

- A fixed text, `RuleText.fixed(...)`, is used as it is for every issue of the rule. Braces in it are never placeholders, so Ballerina code such as `{}` is safe.
- A template, `RuleText.template(template, parameters, default)`, has a placeholder `{0}` to `{n-1}` for each of its `n` parameters, where `{i}` stands for the i-th name in its own `parameters`, and `{{` and `}}` for literal braces. Every placeholder must have a parameter, and every parameter a placeholder. Its `default` is the text of an issue whose values cannot fill it, so it has no placeholder.

The analyzer passes the value of each parameter by name with `IssueDetails.Builder.argument(name, value)`, and the scan tool fills each template with the values its `parameters` name. Values that no template names are ignored, so the message and the hint can use different parameters. A template is filled in only when each of its parameters has a value that can be quoted: one that is not blank, has at most 60 characters, is on one line and holds no backtick. Otherwise it gives its `default`. A single quote is an ordinary character, unlike in `java.text.MessageFormat`.

- The message of an issue is the message the analyzer gave it, then the filled-in message template of its rule, then its default, then the `description` of its rule.
- The hint of an issue is the hint the analyzer gave it, then the filled-in hint template of its rule, then the fixed hint of its rule, then none.

The reports give the two as one text: the message, with a period added when it has no closing punctuation, a space, then the hint, or the message alone when there is no hint. It is the `message.text` of each SARIF result and the `message` of each issue in the JSON output, and neither report has a separate hint field. Platform plugins get the two parts through `Issue.message()` and `Issue.hint()`.

`IssueDetails`, its `argument` method, `RuleText`, the new methods of `Rule` and the `reportIssue` overloads that take `IssueDetails` are new in this release of the scan tool. An analyzer that calls them fails with a `NoClassDefFoundError` or `NoSuchMethodError` under an older scan tool, so use them only when the analyzer needs this scan tool version or later. A `Reporter` implemented outside the scan tool, such as one used in the analyzer's own tests, reports an issue without its details unless it overrides both overloads.

The reporters’ `reportIssue` method accepts the numeric identifier of a rule, matches it to the fully qualified identifier of the corresponding in-memory rule, and reports the `Issue` associated with that rule. 

An `Issue` is the in-memory representation of a static code analysis issue reported by the `Reporter`.

```java

package io.ballerina.scan;

public interface Issue {
    Location location();
    Rule rule();
    Source source();
    default Map<String, String> partialFingerprints() { return Map.of(); }
    default String message() { /* the message of its rule, or its description */ }
    default String hint() { /* the hint of its rule, or null */ }
}
```

It consists of the following methods:

- `location()` - Returns the [Location](https://github.com/ballerina-platform/ballerina-lang/blob/fcab497029f10a9424fa7c26f9592248d57843ee/compiler/ballerina-tools-api/src/main/java/io/ballerina/tools/diagnostics/Location.java) of the issue.
- `rule()` - Returns the `Rule` associated with the issue.
- `source()` - Returns the `Source` of the issue.
- `partialFingerprints()` - Returns the fingerprints that let a platform track the issue across scans.
- `message()` - Returns what is wrong at the spot of the issue: the message the analyzer gave it, or the message of its rule filled in with the values the analyzer gave it, or the default of that template, or the description of its rule.
- `hint()` - Returns how to fix the issue: the hint the analyzer gave it, or the hint of its rule filled in with the values the analyzer gave it, or the fixed hint of its rule, or `null`.

The `Source` interface represents the source of the issue.

```java
package io.ballerina.scan;

public enum Source {
    BUILT_IN,
    EXTERNAL
}
```

It consists of the following types:

- `BUILT_IN` - Label for marking issues reported by the static code analysis tool and Ballerina platform static code analyzer plugins.
- `EXTERNAL` - Label for marking issues reported by non-Ballerina platform static code analyzer plugins.

# Steps to create a Static Code Analyzer Compiler Plugin

There are three steps to follow to create a static code analyzer compiler plugin:

- Add the static code analysis tool dependencies to the project.
- Defining the static code analysis rules.
- Implementing the compiler plugin classes to perform static code analysis.

## Step 1: Add the static code analysis tool dependencies to the project

Add the GitHub Packages registry and choose the versions as described in [Adding the scan tool dependency](README.md#adding-the-scan-tool-dependency), and add the following dependencies, which hold the scan tool API and the Ballerina compiler plugin API used in the steps below:

```groovy
dependencies {
    compileOnly group: 'io.ballerina.scan', name: 'scan-command', version: '<scan-tool-version>'
    compileOnly group: 'org.ballerinalang', name: 'ballerina-lang', version: '<ballerina-version>'
    compileOnly group: 'org.ballerinalang', name: 'ballerina-parser', version: '<ballerina-version>'
    compileOnly group: 'org.ballerinalang', name: 'ballerina-tools-api', version: '<ballerina-version>'
}
```

The scan tool classes are provided by `bal scan`, which passes the `ScannerContext` to the plugin, and are not available to other commands such as `bal build`, so do not list `scan-command` as a dependency in the `CompilerPlugin.toml` file of the package. See the note in Step 3.

## Step 2: Defining the static code analysis rules

Create a `rules.json` file in the resources directory with static analysis rules defined in the following format:

```json
{
  "$schema": "https://ballerina.io/schemas/scan/rules-2.0.json",
  "schemaVersion": "2.0",
  "rules": [
    {
      "id": 1,
      "kind": "CODE_SMELL",
      "severity": "LOW",
      "name": "Rule 1 should be followed",
      "description": "rule 1"
    },
    {
      "id": 2,
      "kind": "VULNERABILITY",
      "severity": "HIGH",
      "name": "Tokens should not be hard-coded",
      "description": "A token is written in the source as a literal.",
      "fullDescription": "A token in source code is exposed to anyone with access to the code or its history.",
      "exceptions": ["An empty token is not reported, as it is a placeholder."],
      "message": {
        "template": "`{0}` is set to a hard-coded token.",
        "parameters": ["variable"],
        "default": "This value is a hard-coded token."
      },
      "hint": {
        "template": "Read `{0}` from a configurable variable.",
        "parameters": ["variable"],
        "default": "Read the token from a configurable variable."
      },
      "remediationEffort": "EASY",
      "helpUri": "https://example.com/rules/2",
      "tags": ["security"],
      "standards": {
        "cwe": [798],
        "owasp": [{ "year": 2025, "categories": [7] }]
      },
      "examples": {
        "noncompliant": [{ "code": "string token = \"abc123\"; // Noncompliant\n" }],
        "compliant": [{ "description": "Read the token from a configurable variable.", "code": "configurable string token = ?;\n" }]
      },
      "lifecycle": {
        "added": { "distribution": "2201.13.0", "scanTool": "0.15.0", "library": "1.2.0" }
      },
      "extensions": {
        "sonar": { "cleanCodeAttribute": "TRUSTWORTHY" }
      }
    }
  ]
}
```

The file is an object with the schema version, `2.x`, and the `rules` array; `$schema` is optional. The scan tool also reads a `rules.json` that is a bare array of rules, as before schema version 2, but fails on an object without a `schemaVersion` of `2.x`, such as one of a later major version.

Each static code analysis rule requires three fields:

- `id` - Integer numeric identifier of the rule. It is unique in the analyzer and never reused.
- `kind` - Can be one of the following types:
  - CODE_SMELL
  - BUG
  - VULNERABILITY
- `description` - What the rule detects: one sentence, of at most 200 characters, that describes the code rather than the risk.

In a file of schema version 2, each rule also requires a `name`, a `severity` and a `lifecycle` with its `added` stage; a bare array of rules, as before schema version 2, can leave them out. A bare array is read as before: the scan tool uses a field that schema version 2 adds, such as `message` or `remediationEffort`, when it has its type and ignores it otherwise, and it loads a rule with `lifecycle.removed`.

The following fields are optional. `bal scan --list-rules` prints only the rule ID, kind, severity and name, and the reports carry the rest, as listed in [Where each field goes](#where-each-field-goes):

- `name` - The title of the rule, which says what should or should not be done, such as `"checkpanic" should not be used`: at most 80 characters, code in double quotes, and no trailing period. Defaults to the description.
- `fullDescription` - Why the issue is a problem, in one to three short paragraphs. Fix advice belongs in `hint`, and what is not reported in `exceptions`. The description and the full description together should stay within 1,024 characters, which GitHub code scanning shows.
- `exceptions` - What the rule does not report, and why, as an array of strings with one exception each: one sentence of at most 200 characters per exception, and at most 600 for all of them.
- `message` - What is wrong at the spot of an issue, in one sentence of at most 150 characters that describes the finding and does not instruct, since the hint follows it, with code and values in backticks: a string, the same for every issue, or an object with a `template`, its `parameters` and a `default` without placeholders, as described in [Messages and hints](#messages-and-hints). An issue of a rule without a message uses the description.
- `hint` - How to fix an issue of the rule, in one or two imperative sentences of at most 250 characters, such as `Read the token from a configurable variable.`: a string, `null` for no hint, or an object with a `template`, its `parameters` and a `default`, which is the fixed hint, without placeholders. A `message` or `hint` that is neither a string, `null` nor such an object fails the scan with `invalid '<field>' for rule <id> in plugin '<plugin>'`, and so does a template whose placeholders do not match its parameters, with the reason.
- `remediationEffort` - The effort of a typical fix by someone who knows the code: `TRIVIAL` (5 minutes, the default) to delete or change one token or value, `EASY` (10 minutes) to rewrite one expression or statement, `MEDIUM` (20 minutes) to change a function and its callers or add validation, `MAJOR` (1 hour) to restructure a class or a flow, `HIGH` (3 hours) to change several modules or migrate data or secrets, and `COMPLEX` (1 day) to redesign.
- `helpUri` - Link to the documentation of the rule.
- `severity` - One of `BLOCKER`, `HIGH`, `MEDIUM`, `LOW` or `INFO`. A rule without a severity is counted by its kind, `BUG` as `HIGH`, `VULNERABILITY` as `MEDIUM` and `CODE_SMELL` as `LOW`, in the quality gate, the SARIF level and the HTML report, and `bal scan --list-rules` shows that severity followed by `(kind)`, such as `HIGH (kind)`.
- `tags` - Tags of the rule, as an array of lowercase strings.
- `standards` - The CWE identifiers and OWASP Top 10 categories, by year, that the rule covers: `cwe` is a list of CWE numbers, and `owasp` a list of objects, each with a `year` and the `categories` of that edition, from `1` to `10`. A CWE number or year that is not a whole number of 1 or more, a category outside `1` to `10`, or an OWASP entry without a `year` fails the scan with an invalid standards error.
- `examples` - Code examples, as an object with a `noncompliant` and a `compliant` array. Each example has the Ballerina `code`, with a `// Noncompliant` comment on the faulty line of noncompliant code, and an optional `description` shown before it.
- `lifecycle` - The versions that added, and optionally deprecated or removed, the rule, as in [Rule info](RuleInfo.md#lifecycle). In a file of schema version 2, a rule with `lifecycle.removed` stays in the file, so that `rule-info.json` keeps it, but the scan tool does not load it.
- `extensions` - Platform-specific values, such as the SonarQube `cleanCodeAttribute` and `impacts` in `extensions.sonar`. The scan tool does not read them.

The text fields, `name`, `description`, `fullDescription`, `exceptions`, `hint`, `message` and the descriptions of the examples, are plain text where inline code in backticks is the only formatting, and are not Markdown. The scan tool builds the headings, lists and code blocks of the reports from the separate fields.

The `id` must be a whole number of 1 or more, and `kind`, `description`, `name`, `fullDescription`, `helpUri` and `severity` must be strings. An optional field can be left out or set to `null`. A `rules.json` that is not a JSON array or an object with a `rules` array, an entry that is not an object or lacks a required field, or a field of the wrong type, such as `"tags": "security"`, fails the scan with an error that names the plugin, and once the entry has a valid `id`, the rule ID. The file is read leniently, as Gson reads JSON: comments, single-quoted and unquoted strings, and line breaks inside strings, which are kept, are accepted. A syntax error, such as a missing `:`, fails the scan with its line and column, and so does content after the rules. An extra comma, such as a trailing one, leaves an empty entry, which fails the scan with its index.

### Where each field goes

| Field | SARIF report | JSON output |
|-------|--------------|-------------|
| `name` | `shortDescription` of the rule | `rule.name` |
| `description` | First paragraph of the `fullDescription` of the rule | `rule.description` |
| `fullDescription` | `fullDescription` of the rule, and "Why is this an issue?" in its `help` | `rule.details` |
| `exceptions` | "Exceptions" in the `help` of the rule | `rule.exceptions` |
| `message` | `message.text` of each result, followed by the hint | `message` of each issue, followed by the hint |
| `hint` | The start of "How to fix it" in the `help` of the rule, and the end of the `message.text` of each result | The end of the `message` of each issue |
| `examples` | Noncompliant and compliant code under "How to fix it" in the `help` of the rule | Not in the JSON output, as it would repeat in every issue of the rule |
| `remediationEffort` | `properties.remediationEffort` of the rule | `rule.remediationEffort` |
| `severity` | `defaultConfiguration.level` of the rule and `level` of each result, and the `properties.security-severity` of a vulnerability | `rule.severity` |
| `kind` | `properties.ruleKind` of the rule, with a `security` tag for a vulnerability and a `properties.problem.severity` otherwise | `rule.ruleKind` |
| `tags`, `standards` | `properties.tags` of the rule | `rule.tags`, `rule.standards` |
| `helpUri` | `helpUri` of the rule | `rule.helpUri` |

## Step 3: Implementing the compiler plugin classes to perform static code analysis

- Create a plugin class that extends the `CompilerPlugin` class, and passes the `ScannerContext` retrieved from the `CompilerPluginContext`:

```java
package org.arc.scanner;

public class CustomStaticCodeAnalyzer extends CompilerPlugin {
   @Override
   public void init(CompilerPluginContext compilerPluginContext) {
      Object context = compilerPluginContext.userData().get("ScannerContext");
      
      // Passing the ScannerContext through a conditional block to avoid class loading exceptions
      if (context != null) {
         ScannerContext scannerContext = (ScannerContext) context;
         compilerPluginContext.addCodeAnalyzer(new CustomCodeAnalyzer(scannerContext));
      }
   }
}
```

> Note: compiler plugins of Ballerina modules should wrap the logic to retrieve and pass the `ScannerContext` in a conditional block to avoid potential class loading exceptions when running them with distribution packed commands like `bal run`.

- Create an analyzer class that extends the `CodeAnalyzer` class, and passes the `ScannerContext` to an analysis task:

```java
package org.arc.scanner;

public class CustomCodeAnalyzer extends CodeAnalyzer {
  private final ScannerContext scannerContext;

  public CustomCodeAnalyzer(ScannerContext scannerContext) {
    this.scannerContext = scannerContext;
  }

  @Override
  public void init(CodeAnalysisContext codeAnalysisContext) {
    codeAnalysisContext.addSyntaxNodeAnalysisTask(new CustomAnalysisTask(scannerContext), SyntaxKind.FUNCTION_BODY_BLOCK);
  }
}
```

- Create an analysis task class that extends the `SyntaxNodeAnalysisTask` class, and performs static code analysis:

```java
package org.arc.scanner;

public class CustomAnalysisTask implements AnalysisTask<SyntaxNodeAnalysisContext> {
   private final Reporter reporter;

   public CustomAnalysisTask(ScannerContext scannerContext) {
      this.reporter = scannerContext.getReporter();
   }

   @Override
   public void perform(SyntaxNodeAnalysisContext context) {
      Module module = context.currentPackage().module(context.moduleId());
      Document document = module.document(context.documentId());
      FunctionBodyBlockNode functionBodyBlockNode = (FunctionBodyBlockNode) context.node();

      // Perform analysis
      // ...

      reporter.reportIssue(document, functionBodyBlockNode.location(), 1);
   }
}
```

# References

- [Static Code Analyzer Compiler Plugin](https://docs.google.com/document/d/1yybxymfb2wWQEf2eOgTmIg6ebjY8mFSpElu37hL5lAQ/edit?usp=sharing)