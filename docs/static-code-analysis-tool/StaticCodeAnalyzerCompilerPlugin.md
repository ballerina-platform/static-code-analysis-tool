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
}
```

The `Rule` interface consists of the following methods:

- `id()` - Returns the fully qualified identifier of the rule.
- `numericId()` - Returns the numeric identifier of the rule.
- `description()` - Returns the description of the rule.
- `kind()` - Returns the `RuleKind` of the rule.
- `name()` - Returns the human-readable name of the rule, or its description when it has none.
- `details()` - Returns the full description of the rule, or its description when it has none.
- `helpUri()` - Returns a link to the documentation of the rule, or `null`.
- `severity()` - Returns the `Severity` of the rule (`BLOCKER`, `HIGH`, `MEDIUM`, `LOW` or `INFO`), or `null`.
- `tags()` - Returns the tags of the rule.
- `standards()` - Returns the CWE and OWASP Top 10 coverage of the rule, or `null`.
- `hint()` - Returns a short instruction on how to fix an issue of the rule, or `null`. Issues of the rule use it unless the analyzer gives an issue a hint of its own.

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
- `reportIssue(Document, Location, int, IssueDetails)` and `reportIssue(Document, Location, Rule, IssueDetails)` - report an issue with a message and a hint of its own, built from where the issue is, such as the name of the variable that holds a hard-coded secret.

`IssueDetails` holds the message and hint of one issue. Both are optional: an issue without a message of its own uses the `description` of its rule, and one without a hint of its own uses the `hint` of its rule. A blank message or hint counts as none.

```java
reporter.reportIssue(document, location, 1, IssueDetails.builder()
        .message("Variable 'password' holds a hard-coded secret")
        .hint("Make 'password' a configurable variable")
        .build());
```

`IssueDetails` and the `reportIssue` overloads that take it are new in this release of the scan tool. An analyzer that calls them fails with a `NoClassDefFoundError` or `NoSuchMethodError` under an older scan tool, so use them only when the analyzer needs this scan tool version or later. A `Reporter` implemented outside the scan tool, such as one used in the analyzer's own tests, reports an issue without its details unless it overrides both overloads.

The reporters’ `reportIssue` method accepts the numeric identifier of a rule, matches it to the fully qualified identifier of the corresponding in-memory rule, and reports the `Issue` associated with that rule. 

An `Issue` is the in-memory representation of a static code analysis issue reported by the `Reporter`.

```java

package io.ballerina.scan;

public interface Issue {
    Location location();
    Rule rule();
    Source source();
    default Map<String, String> partialFingerprints() { return Map.of(); }
    default String message() { return rule().description(); }
    default String hint() { return rule().hint(); }
}
```

It consists of the following methods:

- `location()` - Returns the [Location](https://github.com/ballerina-platform/ballerina-lang/blob/fcab497029f10a9424fa7c26f9592248d57843ee/compiler/ballerina-tools-api/src/main/java/io/ballerina/tools/diagnostics/Location.java) of the issue.
- `rule()` - Returns the `Rule` associated with the issue.
- `source()` - Returns the `Source` of the issue.
- `partialFingerprints()` - Returns the fingerprints that let a platform track the issue across scans.
- `message()` - Returns the message of the issue: the one the analyzer gave it, or the description of its rule.
- `hint()` - Returns how to fix the issue: the hint the analyzer gave it, or the hint of its rule, or `null` when neither has one.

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
[
  {
    "id": 1,
    "kind": "CODE_SMELL",
    "description": "rule 1"
  },
  {
    "id": 2,
    "kind": "BUG",
    "description": "rule 2"
  },
  {
    "id": 3,
    "kind": "VULNERABILITY",
    "name": "Hard-coded tokens",
    "description": "A token is written in source code.",
    "fullDescription": "A token written in source code is exposed to anyone with access to the code.",
    "helpUri": "https://example.com/rules/3",
    "severity": "HIGH",
    "hint": "Read the token from a configurable variable.",
    "tags": ["security"],
    "standards": {
      "cwe": [798],
      "owasp": [{ "year": 2025, "categories": [7] }]
    }
  }
]
```

Each static code analysis rule requires three fields:

- `id` - Integer numeric identifier of the rule.
- `kind` - Can be one of the following types:
  - CODE_SMELL
  - BUG
  - VULNERABILITY
- `description` - Description of the rule.

The following fields are optional. They are included in the JSON, SARIF and HTML reports, while `bal scan --list-rules` prints only the rule ID, kind, severity and name:

- `name` - Human-readable name of the rule. Defaults to the description.
- `fullDescription` - Full description of the rule. Defaults to the description.
- `helpUri` - Link to the documentation of the rule.
- `hint` - A short instruction on how to fix an issue of the rule, such as `Read the token from a configurable variable.` It is a string, or `null` for no hint; any other value fails the scan with `invalid 'hint' for rule <id> in plugin '<plugin>'`.
- `severity` - One of `BLOCKER`, `HIGH`, `MEDIUM`, `LOW` or `INFO`. A rule without a severity is counted by its kind, `BUG` as `HIGH`, `VULNERABILITY` as `MEDIUM` and `CODE_SMELL` as `LOW`, in the quality gate, the SARIF level and the HTML report, and `bal scan --list-rules` shows that severity followed by `(kind)`, such as `HIGH (kind)`.
- `tags` - Tags of the rule, as an array of strings.
- `standards` - The CWE identifiers and OWASP Top 10 categories, by year, that the rule covers: `cwe` is a list of CWE numbers, and `owasp` a list of objects, each with a `year` and the `categories` of that edition, from `1` to `10`. A CWE number or year that is not a whole number of 1 or more, a category outside `1` to `10`, or an OWASP entry without a `year` fails the scan with an invalid standards error.

The `id` must be a whole number of 1 or more, and `kind`, `description`, `name`, `fullDescription`, `helpUri` and `severity` must be strings. An optional field can be left out or set to `null`. A `rules.json` that is not a JSON array, an entry that is not an object or lacks a required field, or a field of the wrong type, such as `"tags": "security"`, fails the scan with an error that names the plugin, and once the entry has a valid `id`, the rule ID. The file is read leniently, as Gson reads JSON: comments, single-quoted and unquoted strings, and line breaks inside strings, which are kept, are accepted. A syntax error, such as a missing `:`, fails the scan with its line and column, and so does content after the array. An extra comma, such as a trailing one, leaves an empty entry, which fails the scan with its index.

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