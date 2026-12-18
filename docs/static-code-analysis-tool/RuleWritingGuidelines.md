# Rule writing guidelines

How to fill in the fields of a rule in `rules.json`. For each field's type, whether it is required, and where it ends up in the reports, see [Defining the static code analysis rules](StaticCodeAnalyzerCompilerPlugin.md#step-2-defining-the-static-code-analysis-rules).

## One question per field

Each text field answers one question and nothing else.

| Field | Answers | Write it as | Before → after |
|-------|---------|-------------|----------------|
| `name` | What should or shouldn't be done? | "X should (not) be Y". At most 80 characters, no category prefix, no trailing period, code in double quotes. | `Avoid checkpanic` → `"checkpanic" should not be used` |
| `description` | What does the rule detect? | One sentence of at most 200 characters, in the present tense, describing the code rather than the risk. | `Using checkpanic lets an unhandled error panic and crash the program…` → ``An expression is checked with `checkpanic`, which panics instead of returning the error.`` |
| `fullDescription` | Why is it a problem? | One to three short paragraphs on the consequence. No "use X instead" (that goes in `hint`) and no "is not reported when" (that goes in `exceptions`). `description` and `fullDescription` together stay within 1,024 characters. | Drop a trailing "Prefer `check`…" sentence. |
| `exceptions` | What isn't reported, and why? | One exception per array item, one sentence of at most 200 characters each and at most 600 in all. Name the case and give a short example; leave thresholds and word lists to the code and tests. | Split out of `fullDescription`. |
| `message` | What is wrong at this spot? | One sentence of at most 150 characters ending with a period. It describes the finding and never instructs, since the hint follows it. | `Remove the unused parameter '{0}' of '{1}'.` → `This function parameter is never used.` |
| `hint` | How do I fix it? | One or two imperative sentences of at most 250 characters that say what to write instead. | `Remove the parameter, or use it in the function body.` |

## Text format

- The text fields (`name`, `description`, `fullDescription`, `exceptions`, `message`, `hint` and example descriptions) are plain text, not Markdown. The only formatting is inline code in backticks. The scan tool builds headings, lists and code blocks from the separate fields.
- In `message`, `hint` and descriptions, put code and values in backticks: ``Public function `process` is not `isolated`.`` In `name`, use double quotes instead.
- There are no templates or placeholders. Braces are never filled in, so Ballerina code like `{}` is safe.

## Message and hint

- The message describes and the hint instructs. They are often shown side by side, so a message that instructs repeats the hint: ``Parameter `retries` is never used.`` and ``Remove the unused parameter `retries`, or use it.``
- `message` and `hint` in `rules.json` are the rule's fixed text. An analyzer that can name the code passes its own text through `IssueDetails` instead. If neither gives a message, the message falls back to `description`.
- An analyzer only quotes code that `IssueDetails.canQuote` accepts: not blank, at most 60 characters, on one line and without backticks. Otherwise it passes no text, so the rule's fixed `message` and `hint` apply.

## Examples

- Every code block is Ballerina, so don't add a language.
- Mark the faulty line in noncompliant code with a `// Noncompliant` comment, and use neutral hosts such as `example.com`.
- When a rule covers several scenarios, keep them in the same order on both sides and start each `description` with the scenario name, such as "AES: use GCM mode with a random initialization vector."

## Remediation effort

Pick the class that fits a typical fix by someone who knows the code.

| Class | Effort | Typical fix |
|-------|--------|-------------|
| `TRIVIAL` | 5min | Delete or change one token or value |
| `EASY` | 10min | Rewrite one expression or statement, or change one config field |
| `MEDIUM` | 20min | Change a function or its signature and its callers, or add validation |
| `MAJOR` | 1h | Restructure a class or a flow, or add state such as a stored IV |
| `HIGH` | 3h | Change across modules, migrate data or secrets |
| `COMPLEX` | 1d | Redesign |

## Other fields

- `tags`: lowercase. Keep a rule within 10 tags, counting the CWE and OWASP tags derived from `standards` and the `security` tag the build adds to a `VULNERABILITY` rule that lacks it. GitHub code scanning keeps only 10 tags per rule and rejects the SARIF file if a rule has more than 20.
- `extensions.sonar.cleanCodeAttribute`: one of Sonar's attributes. Consistency: `FORMATTED`, `CONVENTIONAL`, `IDENTIFIABLE`. Intentionality: `CLEAR`, `LOGICAL`, `COMPLETE`, `EFFICIENT`. Adaptability: `FOCUSED`, `DISTINCT`, `MODULAR`, `TESTED`. Responsibility: `LAWFUL`, `TRUSTWORTHY`, `RESPECTFUL`. It defaults to `CONVENTIONAL`.
- `extensions.sonar.impacts`: optional. The plugin derives one impact from `kind` and `severity`. An entry for another software quality adds a rating, and an entry for the derived quality overrides its severity, in SonarQube only.
- Never write values the build derives: `key`, the SARIF level, the Sonar type and remediation minutes, and the standards tags.
- Field order: identity (`id`, `kind`, `severity`), then text (`name` through `hint`), then classification, then `examples`, `lifecycle` and `extensions`. A fixed order keeps review diffs readable.

## Example

`ballerina:1`, from the core `rules.json`:

```json
{
  "id": 1,
  "kind": "CODE_SMELL",
  "severity": "LOW",
  "name": "\"checkpanic\" should not be used",
  "description": "An expression is checked with `checkpanic`, which panics instead of returning the error.",
  "fullDescription": "If the checked expression evaluates to an error, `checkpanic` raises a panic instead of returning the error. Unless a caller traps the panic with `trap`, it unwinds the call stack and can terminate the program.",
  "message": "`checkpanic` panics if the checked expression returns an error.",
  "hint": "Use `check` to return the error to the caller, or handle the error explicitly, instead of `checkpanic`.",
  "remediationEffort": "EASY",
  "helpUri": "https://ballerina.io/learn/scan-rules/#ballerina-1",
  "tags": ["error-handling"],
  "standards": {
    "cwe": [248, 636],
    "owasp": [{ "year": 2025, "categories": [10] }]
  },
  "examples": {
    "noncompliant": [
      { "code": "public function checkResult() {\n    json result = checkpanic getResult(); // Noncompliant\n}\n" }
    ],
    "compliant": [
      {
        "description": "Use `check`, which returns the error or transfers control to an `on fail` block, instead of panicking.",
        "code": "public function checkResult() returns error? {\n    json result = check getResult();\n}\n"
      }
    ]
  },
  "lifecycle": {
    "added": { "distribution": "2201.10.2", "scanTool": "0.5.0" }
  },
  "extensions": {
    "sonar": { "cleanCodeAttribute": "COMPLETE" }
  }
}
```

`remediationEffort` is `EASY` rather than `TRIVIAL`, because switching to `check` often also means adding `error?` to the function's return type.
