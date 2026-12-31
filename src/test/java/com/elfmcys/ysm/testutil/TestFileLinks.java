package com.elfmcys.ysm.testutil;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class TestFileLinks implements org.junit.jupiter.api.extension.AfterEachCallback {
    private static final java.util.Deque<Path> JUNCTIONS = new java.util.ArrayDeque<>();

    public TestFileLinks() {}

    @Override
    public void afterEach(org.junit.jupiter.api.extension.ExtensionContext context) throws Exception {
        while (!JUNCTIONS.isEmpty())
            Files.deleteIfExists(JUNCTIONS.removeLast());
    }

    public static Path requireSymbolic(Path link, Path target) throws IOException {
        try {
            return Files.createSymbolicLink(link, target);
        } catch (IOException | UnsupportedOperationException unavailable) {
            org.junit.jupiter.api.Assumptions.abort("Symbolic links are unavailable: " + unavailable);
            throw unavailable;
        }
    }

    public static void assumeSupported(Path directory) throws IOException {
        var probe = directory.resolve(".ysm-symbolic-capability");
        requireSymbolic(probe, directory);
        Files.delete(probe);
    }

    public static Path create(Path link, Path target) throws IOException {
        if (!System.getProperty("os.name").startsWith("Windows"))
            return Files.createSymbolicLink(link, target);
        var absoluteLink = link.toAbsolutePath();
        var actualTarget = target.isAbsolute() ? target : absoluteLink.getParent().resolve(target).normalize();
        if (Files.isDirectory(actualTarget)) {
            try {
                var process = new ProcessBuilder("cmd.exe", "/c", "mklink", "/J", absoluteLink.toString(),
                    actualTarget.toRealPath().toString()).redirectErrorStream(true).start();
                var output = new String(process.getInputStream().readAllBytes());
                if (!process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS) || process.exitValue() != 0)
                    throw new IOException("Cannot create directory junction: " + output);
                JUNCTIONS.addLast(absoluteLink);
                return link;
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while creating directory junction", failure);
            }
        }
        return requireSymbolic(link, actualTarget);
    }
}
