package org.sc.common.logging;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Shared utility to set {@code logging.file.name} early in the Spring Boot
 * lifecycle.
 */
public final class LoggingBootstrap {

    public static final String LOGGING_FILE_NAME_PROPERTY = "logging.file.name";
    public static final String LOG_FILE_ENV_SUFFIX = "_LOG_FILE";

    private LoggingBootstrap() {
    }

    /**
     * Configures the log file path early, handling monorepo root detection.
     *
     * @param serviceName The name of the service (e.g., "auth-service")
     */
    public static void configureFileTargetEarly(String serviceName) {
        String current = System.getProperty(LOGGING_FILE_NAME_PROPERTY);
        if (current != null && !current.isBlank()) {
            ensureParentDirectories(Paths.get(current.trim()));
            return;
        }

        String envVarName = serviceName.toUpperCase().replace("-", "_") + LOG_FILE_ENV_SUFFIX;
        String fromEnv = System.getenv(envVarName);
        if (fromEnv != null && !fromEnv.isBlank()) {
            String path = fromEnv.trim();
            System.setProperty(LOGGING_FILE_NAME_PROPERTY, path);
            ensureParentDirectories(Paths.get(path));
            return;
        }

        Path userDir = Paths.get(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
        Path logFile;

        // Monorepo root detection: if we see the service directory with a pom.xml, use
        // it.
        if (Files.exists(userDir.resolve(serviceName).resolve("pom.xml"))) {
            logFile = userDir.resolve(serviceName).resolve("logs").resolve(serviceName + ".log");
        } else {
            logFile = userDir.resolve("logs").resolve(serviceName + ".log");
        }

        System.setProperty(LOGGING_FILE_NAME_PROPERTY, logFile.toString());
        ensureParentDirectories(logFile);
    }

    private static void ensureParentDirectories(Path file) {
        Path parent = file.getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException ignored) {
            }
        }
    }
}
