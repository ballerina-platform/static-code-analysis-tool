/*
 *  Copyright (c) 2024, WSO2 LLC. (https://www.wso2.com).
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

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import io.ballerina.compiler.api.SemanticModel;
import io.ballerina.projects.CompilerPluginCache;
import io.ballerina.projects.DependencyGraph;
import io.ballerina.projects.DiagnosticResult;
import io.ballerina.projects.Document;
import io.ballerina.projects.DocumentConfig;
import io.ballerina.projects.DocumentId;
import io.ballerina.projects.Module;
import io.ballerina.projects.ModuleId;
import io.ballerina.projects.Package;
import io.ballerina.projects.PackageDependencyScope;
import io.ballerina.projects.PackageManifest;
import io.ballerina.projects.PackageResolution;
import io.ballerina.projects.Project;
import io.ballerina.projects.ResolvedPackageDependency;
import io.ballerina.projects.SemanticVersion;
import io.ballerina.projects.directory.BuildProject;
import io.ballerina.projects.internal.model.CompilerPluginDescriptor;
import io.ballerina.scan.Issue;
import io.ballerina.scan.Rule;
import io.ballerina.scan.RuleKind;
import io.ballerina.scan.ScannerContext;
import io.ballerina.scan.Severity;
import io.ballerina.scan.utils.AnalyzedSources;
import io.ballerina.scan.utils.DiagnosticCode;
import io.ballerina.scan.utils.DiagnosticLog;
import io.ballerina.scan.utils.ScanTomlFile;
import io.ballerina.scan.utils.ScanToolException;
import io.ballerina.tools.diagnostics.Diagnostic;
import io.ballerina.tools.diagnostics.Location;
import org.ballerinalang.util.diagnostic.DiagnosticErrorCode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static io.ballerina.projects.util.ProjectConstants.IMPORT_PREFIX;
import static io.ballerina.scan.internal.ScanToolConstants.FORWARD_SLASH;
import static io.ballerina.scan.internal.ScanToolConstants.RULES_FILE;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_DESCRIPTION;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_FULL_DESCRIPTION;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_HELP_URI;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_HINT;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_ID;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_KIND;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_NAME;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_OWASP_CATEGORIES;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_OWASP_YEAR;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_SEVERITY;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_STANDARDS;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_STANDARDS_CWE;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_STANDARDS_OWASP;
import static io.ballerina.scan.internal.ScanToolConstants.RULE_TAGS;
import static io.ballerina.scan.internal.ScanToolConstants.SCANNER_CONTEXT;
import static io.ballerina.scan.internal.ScanToolConstants.USE_IMPORT_AS_UNDERSCORE;
import static io.ballerina.scan.utils.Constants.IMPORT_GENERATOR_FILE;

/**
 * Represents the project analyzer used for analyzing projects.
 *
 * @since 0.1.0
 * */
public class ProjectAnalyzer {
    private final Project project;
    private final ScanTomlFile scanTomlFile;
    private final AnalyzedSources analyzedSources;
    // Prints the found values as written, with null members and without escaping characters such as '='
    private static final Gson GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();
    private static final Pattern READER_POSITION = Pattern.compile("at line \\d+ column \\d+");
    private String pluginImportsDocumentName;
    private Set<String> excludedFilePaths;
    private final Map<ScanTomlFile.Analyzer, String> unresolvedAnalyzers = new LinkedHashMap<>();

    /**
     * Creates an analyzer that scans the sources selected by {@code [analysis] excludeTests} in the Scan.toml file.
     *
     * @param project      the project to analyze
     * @param scanTomlFile the Scan.toml configurations of the project
     */
    protected ProjectAnalyzer(Project project, ScanTomlFile scanTomlFile) {
        this(project, scanTomlFile, AnalyzedSources.of(scanTomlFile.isExcludeTests()));
    }

    /**
     * Creates an analyzer that scans the given sources, such as when a command-line option overrides the Scan.toml
     * file.
     *
     * @param project         the project to analyze
     * @param scanTomlFile    the Scan.toml configurations of the project
     * @param analyzedSources the sources of the project to analyze
     * @since 0.13.0
     */
    protected ProjectAnalyzer(Project project, ScanTomlFile scanTomlFile, AnalyzedSources analyzedSources) {
        this.project = project;
        this.scanTomlFile = scanTomlFile;
        this.analyzedSources = analyzedSources;
        Module defaultModule = project.currentPackage().getDefaultModule();
        List<String> defaultModuleFiles = defaultModule.documentIds()
                .stream()
                .map(documentId -> defaultModule.document(documentId).name())
                .toList();
        do {
            pluginImportsDocumentName = String.format("%s-%s.bal", IMPORT_GENERATOR_FILE, UUID.randomUUID());
        } while (defaultModuleFiles.contains(pluginImportsDocumentName));
    }

    List<Diagnostic> getCompilationErrors() {
        DiagnosticResult diagnosticResult = project.currentPackage().getCompilation().diagnosticResult();
        return diagnosticResult.errors().stream()
                .filter(diagnostic -> !inPluginImports(diagnostic))
                .toList();
    }

    /**
     * Returns the errors that come from resolving the dependencies of the package rather than from its code: the
     * errors of the package resolution, and the imports of modules of other packages that cannot be resolved. An
     * import of a module of the package itself that does not exist is a mistake in its code.
     */
    List<Diagnostic> getDependencyErrors() {
        Package currentPackage = project.currentPackage();
        Stream<Diagnostic> resolutionErrors = currentPackage.getResolution().diagnosticResult().errors().stream();
        String ownModulePrefix = "'" + currentPackage.packageOrg().value() + "/"
                + currentPackage.packageName().value() + ".";
        Stream<Diagnostic> unresolvedImports = getCompilationErrors().stream()
                .filter(diagnostic -> DiagnosticErrorCode.MODULE_NOT_FOUND.diagnosticId()
                        .equals(diagnostic.diagnosticInfo().code()))
                .filter(diagnostic -> !diagnostic.message().contains(ownModulePrefix));
        return Stream.concat(resolutionErrors, unresolvedImports)
                .filter(diagnostic -> !inPluginImports(diagnostic))
                .distinct()
                .toList();
    }

    private boolean inPluginImports(Diagnostic diagnostic) {
        Location location = diagnostic.location();
        return location != null && location.lineRange() != null
                && pluginImportsDocumentName.equals(location.lineRange().fileName());
    }

    List<Issue> analyze(List<Rule> inbuiltRules) {
        ScannerContextImpl scannerContext = new ScannerContextImpl(inbuiltRules);
        project.currentPackage().moduleIds().forEach(moduleId -> {
            Module module = project.currentPackage().module(moduleId);
            SemanticModel semanticModel = module.getCompilation().getSemanticModel();
            // The secret value resolver caches what it traces across the documents of a module.
            SecretValueResolver secretValueResolver = new SecretValueResolver(semanticModel, module);
            analyzedSources.documentIds(module)
                    .forEach(analyzeDocument(module, semanticModel, secretValueResolver, scannerContext));
        });
        return scannerContext.getReporter().getIssues();
    }

    /**
     * Returns the sources of the project that this analyzer scans.
     *
     * @return the analyzed sources
     * @since 0.13.0
     */
    protected AnalyzedSources analyzedSources() {
        return analyzedSources;
    }

    /**
     * Returns whether an issue that an analyzer reported is in a source this analyzer scans. Analyzers run as
     * compiler plugins on every document, so an issue in an excluded test source is dropped after it is reported.
     *
     * @param issue an issue reported by an analyzer
     * @return true if the issue is kept
     * @since 0.13.0
     */
    protected boolean isAnalyzed(Issue issue) {
        if (excludedFilePaths == null) {
            excludedFilePaths = analyzedSources.excludedFilePaths(project.currentPackage());
        }
        return !(issue instanceof IssueImpl issueImpl) || !excludedFilePaths.contains(issueImpl.filePath());
    }

    private static Consumer<DocumentId> analyzeDocument(Module module, SemanticModel semanticModel,
                                                        SecretValueResolver secretValueResolver,
                                                        ScannerContextImpl scannerContext) {
        return documentId -> {
            Document document = module.document(documentId);
            StaticCodeAnalyzer analyzer = new StaticCodeAnalyzer(document, scannerContext, semanticModel,
                    secretValueResolver);
            analyzer.analyze();
        };
    }

    Map<String, List<Rule>> getExternalAnalyzers() {
        StringBuilder newImports = new StringBuilder();
        StringBuilder tomlDependencies = new StringBuilder();
        Set<ScanTomlFile.Analyzer> analyzers = scanTomlFile.getAnalyzers();
        // Importing this package, or a workspace package that depends on it, would be a cycle
        List<Package> cyclicPackages = packagesDependingOnThis();
        for (ScanTomlFile.Analyzer analyzer : analyzers) {
            if (cyclicPackages.stream().noneMatch(pkg -> provides(pkg, analyzer))) {
                extractAnalyzerImportsAndDependencies(analyzer, newImports, tomlDependencies);
            }
        }

        Module defaultModule = project.currentPackage().getDefaultModule();
        ModuleId defaultModuleId = defaultModule.moduleId();
        DocumentId documentId = DocumentId.create(pluginImportsDocumentName, defaultModuleId);
        DocumentConfig documentConfig = DocumentConfig.from(documentId, newImports.toString(),
                pluginImportsDocumentName);
        defaultModule.modify().addDocument(documentConfig).apply();
        project.currentPackage().ballerinaToml().ifPresent(ballerinaToml -> {
            String tomlFileContent = ballerinaToml.tomlDocument().textDocument().toString();
            ballerinaToml.modify().withContent(tomlFileContent + tomlDependencies).apply();
        });

        PackageResolution packageResolution = project.currentPackage().getResolution(project.currentPackage()
                .compilationOptions());
        ResolvedPackageDependency rootPkgNode = new ResolvedPackageDependency(project.currentPackage(),
                PackageDependencyScope.DEFAULT);
        Collection<ResolvedPackageDependency> directDependencies = packageResolution.dependencyGraph()
                .getDirectDependencies(rootPkgNode);
        findUnresolvedAnalyzers(analyzers, directDependencies, cyclicPackages, packageResolution);
        Map<String, List<Rule>> externalAnalyzers = new HashMap<>();
        directDependencies.stream()
                .map(ResolvedPackageDependency::packageInstance).forEach(pkgDependency -> {
                    PackageManifest pkgManifest = pkgDependency.manifest();
                    String org = pkgManifest.org().value();
                    String name = pkgManifest.name().value();
                    String pluginName = org + FORWARD_SLASH + name;
                    if (pkgManifest.compilerPluginDescriptor().isEmpty()) {
                        return;
                    }
                    CompilerPluginDescriptor pluginDesc = pkgManifest.compilerPluginDescriptor().get();
                    Optional<String> ruleFileContent = loadRuleFileContent(pluginName, pluginDesc);
                    if (ruleFileContent.isEmpty()) {
                        return;
                    }
                    List<Rule> externalRules = loadExternalRules(org, name, pluginName, ruleFileContent.get());
                    externalAnalyzers.put(pluginDesc.plugin().getClassName(), externalRules);
                });
        return externalAnalyzers;
    }

    /**
     * Records each analyzer of the Scan.toml file that cannot be used, with the reason, or the resolution diagnostic
     * that names it, if any.
     */
    private void findUnresolvedAnalyzers(Set<ScanTomlFile.Analyzer> analyzers,
                                         Collection<ResolvedPackageDependency> directDependencies,
                                         List<Package> cyclicPackages, PackageResolution packageResolution) {
        unresolvedAnalyzers.clear();
        for (ScanTomlFile.Analyzer analyzer : analyzers) {
            Optional<Package> cyclicPackage = cyclicPackages.stream().filter(pkg -> provides(pkg, analyzer))
                    .findFirst();
            if (cyclicPackage.isPresent()) {
                // A Scan.toml shared by several packages, such as the workspace one, can name some of them
                if (!isSharedScanToml()) {
                    unresolvedAnalyzers.put(analyzer, cyclicPackage.get() == cyclicPackages.get(0)
                            ? "it is the package being scanned" : "it depends on the package being scanned");
                }
                continue;
            }
            Optional<Package> dependency = directDependencies.stream()
                    .map(ResolvedPackageDependency::packageInstance)
                    .filter(pkg -> provides(pkg, analyzer))
                    .findFirst();
            if (dependency.isPresent() && acceptsVersion(analyzer, dependency.get())) {
                continue;
            }
            String reason = packageResolution.diagnosticResult().diagnostics().stream()
                    .map(Diagnostic::message)
                    .filter(message -> namesAnalyzer(message, analyzer))
                    .findFirst()
                    .or(() -> dependency.map(pkg -> "version " + pkg.packageVersion() + " was resolved instead"))
                    .orElse("");
            unresolvedAnalyzers.put(analyzer, reason);
        }
    }

    /**
     * Whether the resolved version of an analyzer is one it asks for. A version that does not exist only gets a
     * warning, and resolution keeps the locked version, so an older one is refused, and from the local repository,
     * where a package is found only by its exact version, any other one is.
     */
    private static boolean acceptsVersion(ScanTomlFile.Analyzer analyzer, Package resolved) {
        if (analyzer.version() == null) {
            return true;
        }
        SemanticVersion resolvedVersion = resolved.packageVersion().value();
        SemanticVersion requested = SemanticVersion.from(analyzer.version());
        if (analyzer.repository() != null) {
            return !resolvedVersion.lessThan(requested) && !resolvedVersion.greaterThan(requested);
        }
        return !resolvedVersion.lessThan(requested);
    }

    /**
     * Returns this package, first, and the packages of its workspace that depend on it.
     */
    private List<Package> packagesDependingOnThis() {
        List<Package> packages = new ArrayList<>();
        packages.add(project.currentPackage());
        project.workspaceProject().ifPresent(workspace -> {
            DependencyGraph<BuildProject> graph = workspace.getResolution().dependencyGraph();
            graph.getNodes().stream()
                    .filter(member -> member.sourceRoot().equals(project.sourceRoot()))
                    .findFirst()
                    .ifPresent(member -> graph.getAllDependents(member)
                            .forEach(dependent -> packages.add(dependent.currentPackage())));
        });
        return packages;
    }

    // A remote file, whose cached copy can be anywhere, or one outside the package, such as the workspace Scan.toml
    private boolean isSharedScanToml() {
        return scanTomlFile.isRemote() || scanTomlFile.getPath()
                .map(path -> !path.toAbsolutePath().normalize().startsWith(project.sourceRoot().toAbsolutePath()
                        .normalize()))
                .orElse(true);
    }

    // The name of an analyzer is that of its package, or of a module of it, such as "pkg.mod"
    private static boolean provides(Package pkg, ScanTomlFile.Analyzer analyzer) {
        if (!analyzer.org().equals(pkg.packageOrg().value())) {
            return false;
        }
        for (Module module : pkg.modules()) {
            if (module.moduleName().toString().equals(analyzer.name())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a resolution diagnostic names an analyzer by its whole org, name and version. For a module, such as
     * "pkg.mod", the diagnostic may name only its package.
     */
    static boolean namesAnalyzer(String message, ScanTomlFile.Analyzer analyzer) {
        if (!containsToken(message, analyzer.org())
                || (analyzer.version() != null && !containsToken(message, analyzer.version()))) {
            return false;
        }
        String name = analyzer.name();
        while (!containsToken(message, name)) {
            int lastDot = name.lastIndexOf('.');
            if (lastDot < 0) {
                return false;
            }
            name = name.substring(0, lastDot);
        }
        return true;
    }

    // Whether a value appears as a whole token, so that "io" does not match other words and "1.0.0" not "1.0.0-alpha"
    private static boolean containsToken(String message, String value) {
        return Pattern.compile("(?<![\\w.])" + Pattern.quote(value) + "(?![\\w+-]|\\.\\w)").matcher(message).find();
    }

    /**
     * Returns the analyzers of the Scan.toml file that {@link #getExternalAnalyzers} could not resolve, each with the
     * resolution diagnostic that names it, or an empty string when there is none.
     */
    Map<ScanTomlFile.Analyzer, String> getUnresolvedAnalyzers() {
        return Collections.unmodifiableMap(unresolvedAnalyzers);
    }

    private void extractAnalyzerImportsAndDependencies(ScanTomlFile.Analyzer analyzer, StringBuilder imports,
                                                       StringBuilder dependencies) {
        String org = analyzer.org();
        String name = analyzer.name();
        String analyzerDescriptor = org + FORWARD_SLASH + name;
        buildStringWithNewLine(imports, IMPORT_PREFIX + analyzerDescriptor + USE_IMPORT_AS_UNDERSCORE);

        String version = analyzer.version();
        if (version != null) {
            buildStringWithNewLine(dependencies, "");
            buildStringWithNewLine(dependencies, "[[dependency]]");
            buildStringWithNewLine(dependencies, "org = '" + org + "'");
            buildStringWithNewLine(dependencies, "name = '" + name + "'");
            buildStringWithNewLine(dependencies, "version = '" + version + "'");
        }

        String repository = analyzer.repository();
        if (repository != null) {
            buildStringWithNewLine(dependencies, "repository = '" + repository + "'");
        }
    }

    private void buildStringWithNewLine(StringBuilder stringBuilder, String content) {
        stringBuilder.append(content).append(System.lineSeparator());
    }

    private Optional<String> loadRuleFileContent(String pluginName, CompilerPluginDescriptor pluginDesc) {
        InputStream resource = loadResource(pluginDesc);
        if (resource == null) {
            return Optional.empty();
        }

        try {
            return Optional.of(readRuleFile(resource));
        } catch (IOException ex) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.READING_RULES_FILE, RULES_FILE, pluginName,
                    ex.getMessage()));
        }
    }

    // The lines stay apart, so that a // comment ends at its line
    static String readRuleFile(InputStream resource) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource, StandardCharsets.UTF_8))) {
            return reader.lines().collect(Collectors.joining("\n"));
        }
    }

    private InputStream loadResource(CompilerPluginDescriptor pluginDesc) {
        List<URL> jarUrls = pluginDesc.dependencies().stream().map(dependency -> {
            try {
                return Path.of(dependency.getPath()).toUri().toURL();
            } catch (MalformedURLException ex) {
                throw new ScanToolException(
                        DiagnosticLog.error(DiagnosticCode.FAILED_TO_LOAD_COMPILER_PLUGIN,
                                ex.getMessage()));
            }
        }).toList();

        URLClassLoader ucl = URLClassLoader.newInstance(jarUrls.toArray(URL[]::new),
                this.getClass().getClassLoader());
        return ucl.getResourceAsStream(RULES_FILE);
    }

    private List<Rule> loadExternalRules(String org, String name, String pluginName, String ruleFileContent) {
        List<Rule> rules = new ArrayList<>();
        JsonArray ruleArray = getRuleJsonArray(pluginName, ruleFileContent);
        for (JsonElement rule : ruleArray) {
            JsonObject ruleObject = requireValidRule(pluginName, rule);
            CoreRuleDefinition definition = GSON.fromJson(ruleObject, CoreRuleDefinition.class);
            Rule inMemoryRule = RuleFactory.createRule(definition.toRuleBuilder(), org, name);
            rules.add(inMemoryRule);
        }
        return rules;
    }

    static JsonArray getRuleJsonArray(String pluginName, String ruleFileContent) {
        JsonElement element;
        try {
            JsonReader reader = new JsonReader(new StringReader(ruleFileContent));
            reader.setLenient(true);
            element = JsonParser.parseReader(reader);
            if (!element.isJsonNull() && reader.peek() != JsonToken.END_DOCUMENT) {
                throw invalidRuleFile(pluginName, "unexpected content after the rules" + position(reader));
            }
        } catch (JsonParseException | IOException ex) {
            throw invalidRuleFile(pluginName, parseError(ex));
        }
        if (!element.isJsonArray()) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT, RULES_FILE,
                    pluginName, element.isJsonNull() ? "nothing" : GSON.toJson(element)));
        }
        JsonArray rules = element.getAsJsonArray();
        for (int index = 0; index < rules.size(); index++) {
            if (rules.get(index).isJsonNull()) {
                // Lenient parsing reads an extra comma, such as a trailing one, as a null entry
                throw invalidRuleFile(pluginName, "the rule at index " + index
                        + " is empty or null, as after a trailing comma");
            }
        }
        return rules;
    }

    private static ScanToolException invalidRuleFile(String pluginName, String reason) {
        return new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_RULES_FILE, RULES_FILE,
                pluginName, reason));
    }

    // Gson wraps the syntax error, whose message gives the position, in an exception named by the error's class
    private static String parseError(Exception ex) {
        Throwable error = ex.getCause() != null ? ex.getCause() : ex;
        String message = error.getMessage();
        return message == null ? error.getClass().getSimpleName() : message.lines().findFirst().orElse(message);
    }

    private static String position(JsonReader reader) {
        Matcher matcher = READER_POSITION.matcher(reader.toString());
        return matcher.find() ? " " + matcher.group() : "";
    }

    /**
     * Fails on an entry of an analyzer's rules.json that the scan cannot read: one without a whole number id, a kind
     * or a description, or with an optional field of the wrong type, such as {@code "tags": "x"}.
     */
    static JsonObject requireValidRule(String pluginName, JsonElement rule) {
        if (!rule.isJsonObject() || !isValidRule(rule.getAsJsonObject())) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE,
                    pluginName, GSON.toJson(rule)));
        }
        JsonObject ruleObject = rule.getAsJsonObject();
        JsonElement kind = ruleObject.get(RULE_KIND);
        getRuleKind(pluginName, ruleId(ruleObject), isString(kind) ? kind.getAsString() : kind.toString());
        JsonElement severity = ruleObject.get(RULE_SEVERITY);
        if (severity != null && !severity.isJsonNull()) {
            getSeverity(pluginName, ruleId(ruleObject),
                    isString(severity) ? severity.getAsString() : severity.toString());
        }
        for (String field : List.of(RULE_DESCRIPTION, RULE_NAME, RULE_FULL_DESCRIPTION, RULE_HELP_URI, RULE_HINT)) {
            requireFieldType(pluginName, ruleObject, field, ProjectAnalyzer::isString, "a string");
        }
        requireFieldType(pluginName, ruleObject, RULE_TAGS,
                tags -> tags.isJsonArray() && isListOf(tags, ProjectAnalyzer::isString), "an array of strings");
        requireValidStandards(pluginName, ruleObject);
        return ruleObject;
    }

    private static boolean isValidRule(JsonObject ruleObject) {
        return isWholeNumber(ruleObject.get(RULE_ID), 1, Integer.MAX_VALUE) &&
                isPresent(ruleObject.get(RULE_KIND)) && isPresent(ruleObject.get(RULE_DESCRIPTION));
    }

    // An optional field may be left out or null
    private static void requireFieldType(String pluginName, JsonObject ruleObject, String field,
                                         Predicate<JsonElement> hasType, String type) {
        JsonElement value = ruleObject.get(field);
        if (value != null && !value.isJsonNull() && !hasType.test(value)) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_FIELD,
                    pluginName, ruleId(ruleObject), field, type, GSON.toJson(value)));
        }
    }

    // Called once the entry has a whole number id
    private static String ruleId(JsonObject ruleObject) {
        return String.valueOf(ruleObject.get(RULE_ID).getAsInt());
    }

    private static boolean isPresent(JsonElement element) {
        return element != null && !element.isJsonNull();
    }

    private static boolean isString(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    static void requireValidStandards(String pluginName, JsonObject ruleObject) {
        JsonElement standards = ruleObject.get(RULE_STANDARDS);
        if (!isValidStandards(standards)) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_STANDARDS,
                    pluginName, ruleId(ruleObject), standards));
        }
    }

    // CWE numbers and OWASP years are positive whole numbers, and OWASP Top 10 categories are 1 to 10
    static boolean isValidStandards(JsonElement standards) {
        if (standards == null || standards.isJsonNull()) {
            return true;
        }
        if (!standards.isJsonObject()) {
            return false;
        }
        JsonObject standardsObject = standards.getAsJsonObject();
        if (!isListOf(standardsObject.get(RULE_STANDARDS_CWE), cwe -> isWholeNumber(cwe, 1, Integer.MAX_VALUE))) {
            return false;
        }
        return isListOf(standardsObject.get(RULE_STANDARDS_OWASP), coverage -> coverage.isJsonObject()
                && isWholeNumber(coverage.getAsJsonObject().get(RULE_OWASP_YEAR), 1, Integer.MAX_VALUE)
                && isListOf(coverage.getAsJsonObject().get(RULE_OWASP_CATEGORIES),
                        category -> isWholeNumber(category, 1, 10)));
    }

    private static boolean isListOf(JsonElement list, Predicate<JsonElement> isValidEntry) {
        if (list == null || list.isJsonNull()) {
            return true;
        }
        if (!list.isJsonArray()) {
            return false;
        }
        for (JsonElement entry : list.getAsJsonArray()) {
            if (!isValidEntry.test(entry)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isWholeNumber(JsonElement element, int min, int max) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return false;
        }
        BigDecimal value;
        try {
            value = element.getAsBigDecimal();
        } catch (NumberFormatException ex) {
            return false;
        }
        return value.compareTo(BigDecimal.valueOf(min)) >= 0 && value.compareTo(BigDecimal.valueOf(max)) <= 0
                && value.stripTrailingZeros().scale() <= 0;
    }

    private static RuleKind getRuleKind(String pluginName, String ruleId, String kind) {
        try {
            return RuleKind.valueOf(kind);
        } catch (IllegalArgumentException ex) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_KIND,
                    pluginName, ruleId, Arrays.toString(RuleKind.values()), kind));
        }
    }

    private static Severity getSeverity(String pluginName, String ruleId, String severity) {
        try {
            return Severity.valueOf(severity);
        } catch (IllegalArgumentException ex) {
            throw new ScanToolException(DiagnosticLog.error(DiagnosticCode.INVALID_JSON_FORMAT_RULE_SEVERITY,
                    pluginName, ruleId, Arrays.toString(Severity.values()), severity));
        }
    }

    /**
     * Compiles the package with the analyzers engaged as compiler plugins, and returns the issues they report in the
     * analyzed sources.
     */
    List<Issue> runExternalAnalyzers(Map<String, List<Rule>> externalAnalyzers) {
        List<RecordingScannerContext> scannerContextList = new ArrayList<>(externalAnalyzers.size());
        for (Map.Entry<String, List<Rule>> externalAnalyzer : externalAnalyzers.entrySet()) {
            // The context of getScannerContext can have any Reporter, so the issues are recorded around it
            RecordingScannerContext scannerContext = new RecordingScannerContext(
                    getScannerContext(externalAnalyzer.getValue()), externalAnalyzer.getValue());
            scannerContextList.add(scannerContext);

            // Save the scanner context to plugin cache for the compiler plugin to use during package compilation
            Map<String, Object> pluginProperties = new HashMap<>();
            pluginProperties.put(SCANNER_CONTEXT, scannerContext);
            project.projectEnvironmentContext()
                    .getService(CompilerPluginCache.class)
                    .putData(externalAnalyzer.getKey(), pluginProperties);
        }

        project.currentPackage().getCompilation();
        List<Issue> externalIssues = new ArrayList<>(scannerContextList.size());
        for (RecordingScannerContext scannerContext : scannerContextList) {
            for (Issue issue : scannerContext.issues()) {
                if (!issue.location().lineRange().fileName().equals(pluginImportsDocumentName) && isAnalyzed(issue)) {
                    externalIssues.add(issue);
                }
            }
        }
        return externalIssues;
    }

    // Every rule the scan can report, before rule selection
    static List<Rule> rules(List<Rule> coreRules, Map<String, List<Rule>> externalAnalyzers) {
        List<Rule> rules = new ArrayList<>(coreRules);
        externalAnalyzers.values().forEach(rules::addAll);
        return rules;
    }

    protected ScannerContext getScannerContext(List<Rule> rules) {
        return new ScannerContextImpl(rules, analyzedSources.excludesTests());
    }
}
