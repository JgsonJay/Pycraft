package dev.pycraft.python;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Finds the Python 3 that runs scripts. The Minecraft launcher does not get the terminal's settings, so a plain
 * {@code python3} is often a different Python (or none), and the usual install places are searched too. The choice
 * is written to a settings file, where it can be changed.
 */
public final class PythonLocator {
    public static final String SETTING = "python";
    private static final Logger LOGGER = LoggerFactory.getLogger("pycraft");
    private static final int MINIMUM_MINOR_VERSION = 9;

    private final Path settingsFile;
    private volatile String found;

    /** @param settingsFile the settings file to read and write the choice in, or null to use none */
    public PythonLocator(Path settingsFile) {
        this.settingsFile = settingsFile;
    }

    /** The Python to run, or empty if none was found; the reason is then in {@link #problem()}. */
    public synchronized Optional<String> find() {
        if (found != null) {
            return Optional.of(found);
        }
        String fromSettings = readSetting();
        if (fromSettings != null) {
            if (works(fromSettings)) {
                found = fromSettings;
                return Optional.of(found);
            }
            return Optional.empty();
        }
        for (String candidate : candidates()) {
            if (works(candidate)) {
                found = candidate;
                writeSetting(candidate);
                LOGGER.info("Code Block scripts will run with {}", candidate);
                return Optional.of(found);
            }
        }
        return Optional.empty();
    }

    /** Why no Python could be used, in words for the player. */
    public String problem() {
        String fromSettings = readSetting();
        if (fromSettings != null) {
            return "The Python set in " + settingsFile + " (" + fromSettings + ") could not be started or is older than"
                    + " Python 3." + MINIMUM_MINOR_VERSION + ". Fix the python= line there, or delete it to search again.";
        }
        return "No Python 3." + MINIMUM_MINOR_VERSION + " or newer was found. Install Python from python.org"
                + (settingsFile == null ? "." : ", or put its path in " + settingsFile + " as python=/path/to/python3.");
    }

    private static List<String> candidates() {
        List<String> candidates = new ArrayList<>();
        String chosen = System.getenv("PYCRAFT_PYTHON");
        if (chosen != null && !chosen.isBlank()) {
            candidates.add(chosen);
        }
        candidates.add("/Library/Frameworks/Python.framework/Versions/Current/bin/python3");
        candidates.add("/opt/homebrew/bin/python3");
        candidates.add("/usr/local/bin/python3");
        candidates.add("python3");
        candidates.add("python");
        candidates.add("/usr/bin/python3");
        return candidates;
    }

    /** Whether this Python starts and is new enough. */
    private static boolean works(String python) {
        try {
            Process process = new ProcessBuilder(python, "-c", "import sys; print(sys.version_info[0], sys.version_info[1])")
                    .redirectErrorStream(true).start();
            process.getOutputStream().close();
            String answer;
            try (InputStream output = process.getInputStream()) {
                answer = new String(output.readAllBytes(), StandardCharsets.UTF_8).trim();
            }
            if (!process.waitFor(10, TimeUnit.SECONDS) || process.exitValue() != 0) {
                process.destroyForcibly();
                return false;
            }
            String[] version = answer.split(" ");
            return version.length == 2 && Integer.parseInt(version[0]) == 3
                    && Integer.parseInt(version[1]) >= MINIMUM_MINOR_VERSION;
        } catch (IOException | NumberFormatException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private String readSetting() {
        if (settingsFile == null || !Files.isRegularFile(settingsFile)) {
            return null;
        }
        Properties settings = new Properties();
        try (InputStream input = Files.newInputStream(settingsFile)) {
            settings.load(input);
        } catch (IOException e) {
            return null;
        }
        String python = settings.getProperty(SETTING);
        return python == null || python.isBlank() ? null : python.trim();
    }

    private void writeSetting(String python) {
        if (settingsFile == null || Files.exists(settingsFile)) {
            return;
        }
        Properties settings = new Properties();
        settings.setProperty(SETTING, python);
        try {
            Files.createDirectories(settingsFile.getParent());
            try (OutputStream output = Files.newOutputStream(settingsFile)) {
                settings.store(output, "PyCraft: the Python that runs Code Block scripts. Change it to use another"
                        + " Python 3." + MINIMUM_MINOR_VERSION + " or newer, or delete this line to search again.");
            }
        } catch (IOException e) {
            LOGGER.warn("Could not write {}", settingsFile, e);
        }
    }
}
