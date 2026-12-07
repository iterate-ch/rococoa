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

/**
 * Generates the mappings for Foundation and AppKit into the <code>rococoa-foundation</code> and
 * <code>rococoa-appkit</code> modules.
 * <p>
 * Usage: <code>Generator &lt;project directory&gt; [SDK path]</code>. The SDK defaults to the result of
 * <code>xcrun --show-sdk-path</code>. Set the system property <code>libclang.path</code> to use a different libclang.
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
        final String sdk = args.length > 1 ? args[1] : xcrun();
        System.out.printf("Parsing headers in %s%n", sdk);
        final Model model = new Parser().parse(sdk, DEPLOYMENT_TARGET);
        System.out.printf("Parsed %d classes, %d protocols, %d categories, %d enums, %d globals, %d functions, %d structs%n",
                model.classes.size(), model.protocols.size(), model.categories.size(), model.enums.size(),
                model.globals.size(), model.functions.size(), model.structs.size());
        final Emitter emitter = new Emitter(model, project, sdkVersion(sdk));
        emitter.emit();
        final Path report = project.resolve("rococoa-generator/target/skipped.txt");
        Files.createDirectories(report.getParent());
        Files.write(report, emitter.report(), StandardCharsets.UTF_8);
        System.out.printf("Wrote %d files. Skipped declarations listed in %s%n", emitter.count(), report);
    }

    private static String xcrun() throws IOException, InterruptedException {
        final Process process = new ProcessBuilder("xcrun", "--sdk", "macosx", "--show-sdk-path").start();
        try(InputStream in = process.getInputStream()) {
            final String path = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
            if(process.waitFor() != 0 || path.isEmpty()) {
                throw new IOException("Failure running xcrun");
            }
            return path;
        }
    }

    private static String sdkVersion(final String sdk) {
        try {
            final String settings = Files.readString(Paths.get(sdk, "SDKSettings.json"));
            final java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"Version\"\\s*:\\s*\"([^\"]+)\"").matcher(settings);
            if(m.find()) {
                return m.group(1);
            }
        }
        catch(IOException e) {
            // Ignore
        }
        return "unknown";
    }
}
