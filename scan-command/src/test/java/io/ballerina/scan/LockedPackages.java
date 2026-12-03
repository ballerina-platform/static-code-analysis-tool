/*
 * Copyright (c) 2026, WSO2 LLC. (https://www.wso2.com).
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.ballerina.scan;

import org.wso2.ballerinalang.util.RepoUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Packages with and without their dependencies locked in Dependencies.toml.
 */
public final class LockedPackages {

    /**
     * The direct dependencies of the package in its Dependencies.toml entry, which mark {@code ballerina/lang.regexp}
     * as imported by the package rather than as a transitive dependency.
     */
    public static final String ROOT_IMPORTS = """
            dependencies = [
            \t{org = "ballerina", name = "lang.regexp"}
            ]
            """;

    private LockedPackages() {
    }

    /**
     * Creates a package that imports {@code ballerina/lang.regexp}, which the distribution bundles, so that no test
     * needs Central. Its Dependencies.toml is the one {@code bal build} writes, without the entry of
     * {@code ballerina/lang.regexp} when it is not locked.
     *
     * @param root       the directory to create the package in
     * @param name       the name of the package and its directory
     * @param lockRegexp whether Dependencies.toml locks {@code ballerina/lang.regexp}
     * @return the root of the package
     */
    public static Path create(Path root, String name, boolean lockRegexp) throws IOException {
        Path pkg = Files.createDirectories(root.resolve(name));
        Files.writeString(pkg.resolve("Ballerina.toml"), """
                [package]
                org = "demo"
                name = "NAME"
                version = "0.1.0"
                """.replace("NAME", name));
        Files.writeString(pkg.resolve("main.bal"), """
                import ballerina/lang.regexp;

                public function main() returns error? {
                    _ = check regexp:fromString("a");
                }
                """);
        String regexp = """

                [[package]]
                org = "ballerina"
                name = "lang.regexp"
                version = "0.0.0"
                dependencies = [
                \t{org = "ballerina", name = "jballerina.java"}
                ]
                modules = [
                \t{org = "ballerina", packageName = "lang.regexp", moduleName = "lang.regexp"}
                ]
                """;
        Files.writeString(pkg.resolve("Dependencies.toml"), """
                [ballerina]
                dependencies-toml-version = "2"
                distribution-version = "VERSION"

                [[package]]
                org = "ballerina"
                name = "jballerina.java"
                version = "0.0.0"
                REGEXP
                [[package]]
                org = "demo"
                name = "NAME"
                version = "0.1.0"
                IMPORTSmodules = [
                \t{org = "demo", packageName = "NAME", moduleName = "NAME"}
                ]
                """.replace("VERSION", RepoUtils.getBallerinaShortVersion())
                .replace("REGEXP", lockRegexp ? regexp : "").replace("IMPORTS", lockRegexp ? ROOT_IMPORTS : "")
                .replace("NAME", name));
        return pkg;
    }
}
