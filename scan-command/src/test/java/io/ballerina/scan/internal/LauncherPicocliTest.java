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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import io.ballerina.cli.BLauncherCmd;
import io.ballerina.projects.util.ProjectUtils;
import io.ballerina.scan.BaseTest;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Tests the scan command with the picocli JAR of the bal launcher, which the launcher loads ahead of the tool. A
 * picocli API that the launcher does not have fails only when the tool runs in a distribution.
 *
 * @since 0.13.0
 */
public class LauncherPicocliTest extends BaseTest {
    private static final String NO_TESTS_WARNING = "a single bal file has no tests to exclude";
    private static final String TEST_FILE = "main_test.bal";

    private final Path testResourcesRoot = testResources.resolve("test-resources");
    private final Path singleFile = testResourcesRoot.resolve("valid-single-file-project").resolve("main.bal")
            .toAbsolutePath();
    private final Path testsProject = testResourcesRoot.resolve("bal-project-with-tests").toAbsolutePath();
    private Path launcherPicocli;
    private URLClassLoader launcherLoader;

    /**
     * Loads the scan command with the picocli JAR of the Ballerina distribution the tests run on.
     */
    @BeforeClass
    void loadWithLauncherPicocli() throws IOException {
        String ballerinaHome = Objects.requireNonNull(System.getProperty("ballerina.home"),
                "the ballerina.home system property must point to the Ballerina distribution");
        Path libDir = Paths.get(ballerinaHome, "bre", "lib");
        List<Path> picocliJars;
        try (Stream<Path> jars = Files.list(libDir)) {
            picocliJars = jars.filter(jar -> String.valueOf(jar.getFileName()).matches("picocli-.*\\.jar"))
                    .sorted().toList();
        }
        if (picocliJars.size() != 1) {
            throw new IllegalStateException("expected one picocli JAR in " + libDir + ", found " + picocliJars);
        }
        launcherPicocli = picocliJars.get(0);
        URL scanClasses = ScanCmd.class.getProtectionDomain().getCodeSource().getLocation();
        URL cliClasses = BLauncherCmd.class.getProtectionDomain().getCodeSource().getLocation();
        launcherLoader = new LauncherClassLoader(new URL[]{launcherPicocli.toUri().toURL(), scanClasses, cliClasses},
                ScanCmd.class.getClassLoader());
    }

    @AfterClass
    void close() throws IOException {
        launcherLoader.close();
        Path target = testsProject.resolve("target");
        if (Files.exists(target)) {
            ProjectUtils.deleteDirectory(target);
        }
    }

    @Test(description = "test the scan command is loaded with the picocli JAR of the launcher")
    void testLauncherPicocliIsUsed() throws ReflectiveOperationException {
        Class<?> commandLineClass = launcherLoader.loadClass("picocli.CommandLine");
        Assert.assertSame(commandLineClass.getClassLoader(), launcherLoader, "picocli must come from the launcher");
        Assert.assertSame(launcherLoader.loadClass(ScanCmd.class.getName()).getClassLoader(), launcherLoader,
                "the scan command must resolve picocli through the launcher loader");
        String version = (String) commandLineClass.getField("VERSION").get(null);
        Assert.assertEquals(launcherPicocli.getFileName().toString(), "picocli-" + version + ".jar");
    }

    @DataProvider(name = "exclude-tests-arguments")
    public Object[][] excludeTestsArguments() {
        String file = singleFile.toString();
        return new Object[][]{
                {new String[]{"--exclude-tests", file}, 0, NO_TESTS_WARNING, null},
                {new String[]{file, "--exclude-tests"}, 0, NO_TESTS_WARNING, null},
                {new String[]{"--exclude-tests=true", file}, 0, NO_TESTS_WARNING, null},
                {new String[]{"--exclude-tests", "true", file}, 0, NO_TESTS_WARNING, null},
                {new String[]{"--exclude-tests=false", file}, 0, "Running Scans", NO_TESTS_WARNING},
                {new String[]{"--exclude-tests", "false", file}, 0, "Running Scans", NO_TESTS_WARNING},
                {new String[]{"--exclude-tests=maybe", file}, 2,
                        "invalid value 'maybe' for --exclude-tests; expected true or false", null},
                {new String[]{"a.bal", "--exclude-tests", "b.bal"}, 2, "received 2: a.bal b.bal", null},
                {new String[]{"--exclude-tests", "--fail-on-severty=HIGH", file}, 2,
                        "bal scan: error: unknown option '--fail-on-severty=HIGH'", "Running Scans"},
        };
    }

    @Test(description = "test --exclude-tests is parsed and run with the picocli version of the launcher",
            dataProvider = "exclude-tests-arguments")
    void testExcludeTests(String[] args, int exitCode, String expectedOutput, String unexpectedOutput)
            throws IOException, ReflectiveOperationException {
        // A single file is saved in the current directory, so the scan runs in a temporary one
        Path workDir = Files.createTempDirectory("single-file-scan");
        int actualExitCode;
        try {
            actualExitCode = runAsLauncher(workDir, args);
        } finally {
            ProjectUtils.deleteDirectory(workDir);
        }
        String output = readOutput(true);
        Assert.assertEquals(actualExitCode, exitCode, output);
        Assert.assertTrue(output.contains(expectedOutput), output);
        if (unexpectedOutput != null) {
            Assert.assertFalse(output.contains(unexpectedOutput), output);
        }
        if (exitCode == 0) {
            Assert.assertTrue(output.contains("Running Scans"), "the file is scanned: " + output);
        }
    }

    @DataProvider(name = "launcher-usage-errors")
    public Object[][] launcherUsageErrors() {
        String file = singleFile.toString();
        return new Object[][]{
                {new String[]{"--bogus"}, "unknown option '--bogus'"},
                {new String[]{"--bogus=1", file}, "unknown option '--bogus=1'"},
                {new String[]{"-x", file}, "unknown option '-x'"},
                {new String[]{"-x", "--", file}, "unknown option '-x'"},
                {new String[]{"-x", "--", "-x"}, "unknown option '-x'"},
                {new String[]{"--help", "--bogus"}, "unknown option '--bogus'"},
                {new String[]{"--format", "--help"}, "missing value for --format; expected json or sarif"},
                {new String[]{file, "--bogus", "-y"}, "unknown options '--bogus' and '-y'"},
                {new String[]{"-y", "--bogus", file}, "unknown options '-y' and '--bogus'"},
                {new String[]{"--bogus", file, "--bogus"}, "unknown option '--bogus'"},
                // picocli gives an unknown long option written after an option that takes a value to it as the value
                {new String[]{"--format", "--bogus"}, "unknown option '--bogus'"},
                {new String[]{"--target-dir", "--bogus", file}, "unknown option '--bogus'"},
                {new String[]{"--include-rules", "--bogus=1", file}, "unknown option '--bogus=1'"},
                {new String[]{"--exclude-tests", "--bogus", file}, "unknown option '--bogus'"},
                {new String[]{"--fail-on-count", "--format"},
                        "missing value for --fail-on-count; expected a whole number of 1 or more"},
                {new String[]{"--format"}, "missing value for --format; expected json or sarif"},
                {new String[]{"--report"}, "missing value for --report; expected json, sarif or html"},
                {new String[]{"--report", "--bogus"}, "unknown option '--bogus'"},
                {new String[]{"--format", "--scan-report", file}, "missing value for --format; expected json or sarif"},
                {new String[]{file, "--target-dir"}, "missing value for --target-dir; expected a directory path"},
                {new String[]{"--include-rules"},
                        "missing value for --include-rules; expected a comma-separated list of rule IDs"},
                {new String[]{"--exclude-rules", "--list-rules"},
                        "missing value for --exclude-rules; expected a comma-separated list of rule IDs"},
                {new String[]{"--platforms"},
                        "missing value for --platforms; expected a comma-separated list of platform names"},
                {new String[]{"--fail-on-severity"},
                        "missing value for --fail-on-severity; expected BLOCKER, HIGH, MEDIUM, LOW, INFO or NONE"},
                {new String[]{"--fail-on-count"},
                        "missing value for --fail-on-count; expected a whole number of 1 or more"},
                {new String[]{"--fail-on-count=99999999999", file},
                        "invalid value '99999999999' for --fail-on-count; the number is too large, expected at most "
                                + "2147483647"},
        };
    }

    @Test(description = "test unknown options and missing option values exit as usage errors of the tool through "
            + "the picocli version of the launcher", dataProvider = "launcher-usage-errors")
    void testLauncherUsageErrors(String[] args, String message) throws IOException, ReflectiveOperationException {
        int exitCode = runAsLauncher(testResourcesRoot, args);
        String output = readOutput(true);
        Assert.assertEquals(exitCode, 2, output);
        Assert.assertEquals(output.trim(), "bal scan: error: " + message + "\n"
                + "Usage: bal scan [OPTIONS] [<workspace>|<package>|<source-file>]\n"
                + "Try 'bal scan --help' for more information.");
    }

    @DataProvider(name = "launcher-valid-arguments")
    public Object[][] launcherValidArguments() {
        String file = singleFile.toString();
        return new Object[][]{
                {new String[]{"--format", "sarif", file}, "\"$schema\""},
                {new String[]{"--format=sarif", file}, "\"$schema\""},
                {new String[]{file, "--include-rules", "ballerina:1"}, "Running Scans"},
                {new String[]{"--exclude-rules=ballerina:1,ballerina:2", file}, "Running Scans"},
                {new String[]{"--fail-on-count", "2147483647", file}, "Running Scans"},
                {new String[]{"--fail-on-severity", "NONE", "--", file}, "Running Scans"},
                {new String[]{"--list-rules", file}, "ballerina:1"},
        };
    }

    @Test(description = "test options with values still take them, written either way, through the picocli version "
            + "of the launcher", dataProvider = "launcher-valid-arguments")
    void testLauncherValidArguments(String[] args, String expectedOutput)
            throws IOException, ReflectiveOperationException {
        // A single file saves its results in the current directory, so the scan runs from a directory of its own
        Path workDir = Files.createTempDirectory("launcher-valid-arguments");
        int exitCode;
        try {
            exitCode = runAsLauncher(workDir, args);
        } finally {
            ProjectUtils.deleteDirectory(workDir);
        }
        String output = readOutput(true);
        Assert.assertEquals(exitCode, 0, output);
        Assert.assertTrue(output.contains(expectedOutput), output);
    }

    @Test(description = "test a target that starts with a dash is a path after the end of the options, and a "
            + "single dash is always a path", dataProvider = "dash-targets")
    void testDashTargets(String[] args, String target) throws IOException, ReflectiveOperationException {
        int exitCode = runAsLauncher(testResourcesRoot, args);
        String output = readOutput(true);
        Assert.assertEquals(exitCode, 3, output);
        Assert.assertTrue(output.contains("bal scan: error: not a Ballerina package, workspace or source file: "
                + target), output);
    }

    @DataProvider(name = "dash-targets")
    public Object[][] dashTargets() {
        return new Object[][]{
                {new String[]{"--", "-x"}, "-x"},
                {new String[]{"--target-dir", "-foo", "--", "-foo"}, "-foo"},
                {new String[]{"-"}, "-"},
                {new String[]{"--exclude-tests", "-"}, "-"},
        };
    }

    @Test(description = "test --help prints the help whatever the targets")
    void testHelp() throws IOException, ReflectiveOperationException {
        for (String[] args : List.of(new String[]{"--help"}, new String[]{"--help", "a.bal", "b.bal"})) {
            int exitCode = runAsLauncher(testResourcesRoot, args);
            String output = readOutput(true);
            Assert.assertEquals(exitCode, 0, output);
            Assert.assertTrue(output.contains("SYNOPSIS"), output);
        }
    }

    @DataProvider(name = "exclude-tests-package-arguments")
    public Object[][] excludeTestsPackageArguments() {
        return new Object[][]{
                {testResourcesRoot, new String[]{"--exclude-tests", testsProject.toString()}},
                {testsProject, new String[]{"--exclude-tests", "--scan-report"}},
                {testsProject, new String[]{"--exclude-tests"}},
        };
    }

    @Test(description = "test --exclude-tests leaves the test sources of a package out with the launcher picocli",
            dataProvider = "exclude-tests-package-arguments")
    void testExcludeTestsOnPackage(Path workingDirectory, String[] args)
            throws IOException, ReflectiveOperationException {
        Path scanToml = testsProject.resolve("Scan.toml");
        String original = Files.readString(scanToml, StandardCharsets.UTF_8);
        // The analyzer of the fixture is left out, as its classes would come from the test loader
        Files.writeString(scanToml, "");
        try {
            int exitCode = runAsLauncher(workingDirectory, args);
            String output = readOutput(true);
            Assert.assertEquals(exitCode, 0, output);
            JsonArray issues = JsonParser.parseString(Files.readString(testsProject.resolve("target")
                    .resolve("report").resolve("scan_results.json"), StandardCharsets.UTF_8)).getAsJsonArray();
            Assert.assertFalse(issues.isEmpty(), "the main sources are scanned");
            for (JsonElement issue : issues) {
                Assert.assertFalse(issue.getAsJsonObject().get("filePath").getAsString().contains(TEST_FILE),
                        "no issue is reported in the test file: " + issues);
            }
            if (List.of(args).contains("--scan-report")) {
                Assert.assertTrue(output.contains("View scan report at:"), output);
            }
        } finally {
            Files.writeString(scanToml, original);
        }
    }

    /**
     * Parses the arguments as the launcher does, as the arguments of a scan subcommand, and runs the command from the
     * given working directory.
     */
    private int runAsLauncher(Path workingDirectory, String[] args) throws ReflectiveOperationException {
        System.setProperty("user.dir", workingDirectory.toAbsolutePath().toString());
        try {
            Class<?> scanCmdClass = launcherLoader.loadClass(ScanCmd.class.getName());
            Constructor<?> constructor = scanCmdClass.getDeclaredConstructor(PrintStream.class);
            constructor.setAccessible(true);
            Object scanCmd = constructor.newInstance(printStream);

            Class<?> commandLineClass = launcherLoader.loadClass("picocli.CommandLine");
            Class<?> commandSpecClass = launcherLoader.loadClass("picocli.CommandLine$Model$CommandSpec");
            Object rootSpec = commandSpecClass.getMethod("create").invoke(null);
            Object root = commandLineClass.getConstructor(Object.class).newInstance(rootSpec);
            commandLineClass.getMethod("addSubcommand", String.class, Object.class).invoke(root, "scan", scanCmd);
            // As the launcher does after adding the tool's command
            scanCmdClass.getMethod("setParentCmdParser", commandLineClass).invoke(scanCmd, root);
            commandLineClass.getMethod("setPosixClusteredShortOptionsAllowed", boolean.class).invoke(root, false);
            String[] launcherArgs = Stream.concat(Stream.of("scan"), Stream.of(args)).toArray(String[]::new);
            commandLineClass.getMethod("parseArgs", String[].class).invoke(root, (Object) launcherArgs);

            try {
                scanCmdClass.getMethod("execute").invoke(scanCmd);
            } catch (InvocationTargetException ex) {
                // An error such as a NoClassDefFoundError is what the launcher reports as a crash
                throw new AssertionError("the scan crashed with " + List.of(args), ex.getCause());
            }
            Method exitCode = scanCmdClass.getDeclaredMethod("exitCode");
            exitCode.setAccessible(true);
            return (int) exitCode.invoke(scanCmd);
        } finally {
            System.setProperty("user.dir", userDir);
        }
    }

    /**
     * Loads picocli and the scan command from its own URLs first, so that the command runs on the launcher's picocli
     * while the Ballerina compiler is shared with the tests. Resources are still found parent first.
     */
    private static final class LauncherClassLoader extends URLClassLoader {
        LauncherClassLoader(URL[] urls, ClassLoader parent) {
            super(urls, parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith("picocli.") && !name.startsWith("io.ballerina.scan.")
                    && !name.equals(BLauncherCmd.class.getName())) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    loaded = findClass(name);
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
        }
    }
}
