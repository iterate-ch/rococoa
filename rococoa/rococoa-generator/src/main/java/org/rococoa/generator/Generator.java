/*
 * Copyright 2026 iterate GmbH
 *
 * This file is part of Rococoa, a library to allow Java to talk to Cocoa.
 *
 * Rococoa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Rococoa is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Rococoa.  If not, see <http://www.gnu.org/licenses/>.
 */

package org.rococoa.generator;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Generates the mappings for each {@link Model.Framework} into the module for the framework such as
 * <code>rococoa-foundation</code> for Foundation and <code>rococoa-localauthentication</code> for LocalAuthentication.
 * <p>
 * Usage: <code>Generator &lt;project directory&gt; [SDK path]</code>. The SDK defaults to the result of
 * <code>xcrun --show-sdk-path</code>. Set the system property <code>libclang.path</code> to use a different libclang.
 * <p>
 * Headers are parsed for arm64 and x86_64. Constants with values differing by architecture are initialized at runtime.
 */
public final class Generator {

    /**
     * Minimum macOS version assumed for availability
     */
    public static final String DEPLOYMENT_TARGET = "10.13";

    public static void main(final String[] args) throws Exception {
        if(args.length < 1) {
            System.err.println("Usage: Generator <project directory> [SDK path]");
            System.exit(1);
        }
        final Path project = Paths.get(args[0]).toAbsolutePath().normalize();
        final String sdk = args.length > 1 ? args[1] : run("xcrun", "--sdk", "macosx", "--show-sdk-path");
        final Emitter.Provenance provenance = new Emitter.Provenance(sdkName(sdk), xcodeVersion());
        System.out.printf("Parsing headers in %s (%s, Xcode %s)%n", sdk, provenance.sdk(), provenance.xcode());
        final Model model = new Parser().parse(sdk, "arm64", DEPLOYMENT_TARGET);
        System.out.printf("Parsed %d classes, %d protocols, %d categories, %d enums, %d globals, %d functions, %d structs%n",
                model.classes.size(), model.protocols.size(), model.categories.size(), model.enums.size(),
                model.globals.size(), model.functions.size(), model.structs.size());
        // Values of some constants depend on the architecture such as with TARGET_ABI_USES_IOS_VALUES
        compare(model, new Parser().parse(sdk, "x86_64", DEPLOYMENT_TARGET));
        System.out.printf("Found %d enumeration constants and %d global constants with values differing on x86_64%n",
                model.x86Constants.size(), model.x86Globals.size());
        final Emitter emitter = new Emitter(model, project, provenance);
        emitter.emit();
        final Path report = project.resolve("rococoa-generator/target/skipped.txt");
        Files.createDirectories(report.getParent());
        Files.write(report, emitter.report(), StandardCharsets.UTF_8);
        System.out.printf("Wrote %d files. Skipped declarations listed in %s%n", emitter.count(), report);
        final Path pointers = project.resolve("rococoa-generator/target/pointer-parameters.txt");
        Files.write(pointers, model.pointers, StandardCharsets.UTF_8);
        System.out.printf("Mapped %d parameters to pointers not listed in single-values.txt. Review new entries in %s%n",
                model.pointers.size(), pointers);
        for(String unused : model.unusedSingleValues) {
            System.out.printf("Remove from single-values.txt as no longer declared: %s%n", unused);
        }
    }

    /**
     * Record constants of model with values differing in x86_64
     */
    static void compare(final Model model, final Model x86) {
        final Map<String, Long> constants = new HashMap<>();
        for(Model.Enum e : x86.enums) {
            for(Model.Constant c : e.constants) {
                constants.put(c.name(), c.value());
            }
        }
        for(Model.Enum e : model.enums) {
            for(Model.Constant c : e.constants) {
                final Long value = constants.get(c.name());
                if(value != null && value != c.value()) {
                    model.x86Constants.put(c.name(), value);
                }
            }
        }
        final Map<String, String> globals = new HashMap<>();
        for(Model.Global g : x86.globals) {
            if(g.value() != null) {
                globals.put(g.name(), g.value());
            }
        }
        for(Model.Global g : model.globals) {
            final String value = globals.get(g.name());
            if(g.value() != null && value != null && !value.equals(g.value())) {
                model.x86Globals.put(g.name(), value);
            }
        }
    }

    private static String run(final String... command) throws IOException, InterruptedException {
        final Process process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try(InputStream in = process.getInputStream()) {
            final String output = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
            if(process.waitFor() != 0 || output.isEmpty()) {
                throw new IOException("Failure running " + String.join(" ", command));
            }
            return output;
        }
    }

    /**
     * @return Canonical name of SDK such as <code>macosx26.2</code>
     */
    private static String sdkName(final String sdk) {
        try {
            final String settings = Files.readString(Paths.get(sdk, "SDKSettings.json"));
            final Matcher m = Pattern.compile("\"CanonicalName\"\\s*:\\s*\"([^\"]+)\"").matcher(settings);
            if(m.find()) {
                return m.group(1);
            }
        }
        catch(IOException e) {
            // Ignore
        }
        return "unknown";
    }

    /**
     * @return Version and build of Xcode such as <code>26.3 (17C529)</code>
     */
    private static String xcodeVersion() {
        try {
            final String output = run("xcodebuild", "-version");
            final Matcher m = Pattern.compile("Xcode (\\S+)\\s+Build version (\\S+)").matcher(output);
            if(m.find()) {
                return String.format("%s (%s)", m.group(1), m.group(2));
            }
        }
        catch(IOException | InterruptedException e) {
            // Command line tools only
        }
        return "unknown";
    }
}
