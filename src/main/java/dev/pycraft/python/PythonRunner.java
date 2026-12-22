package dev.pycraft.python;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs player scripts one at a time, each in a new process of the computer's own Python, so that every library
 * installed there (NumPy, SciPy, Matplotlib, ...) works as in any Python editor. The script's {@code minecraft}
 * library reaches the game through a {@link ScriptConnection}; print() and errors arrive as the process's output.
 * Stopping a script ends its process.
 */
public final class PythonRunner {
    /** Receives everything the script has printed so far, not just the newest text. */
    public interface OutputListener {
        void onOutput(String fullOutput, boolean finished);
    }

    /** Told once, just before the last output, whether the script reached its end with no error and no Stop. */
    public interface CompletionListener {
        void onCompleted(boolean succeeded);
    }

    private static final CompletionListener NO_COMPLETION_LISTENER = succeeded -> { };
    private static final Logger LOGGER = LoggerFactory.getLogger("pycraft");
    private static final int MAX_OUTPUT_BYTES = 60_000;
    private static final long OUTPUT_INTERVAL_MILLIS = 100;
    private static final String STOPPED = "Script stopped.";
    /** The files that make up the Python side, copied out of the mod so that Python can run them. */
    private static final String[] RUNTIME_FILES = {"bootstrap.py", "minecraft_module.py"};

    private final PythonLocator locator;
    private final Path workingDirectory;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(daemonThread("pycraft-python"));
    private final ScheduledExecutorService flusher =
            Executors.newSingleThreadScheduledExecutor(daemonThread("pycraft-output"));
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final Object processLock = new Object();
    private volatile Object runningFrom;
    private volatile String stopMessage = STOPPED;
    private boolean stopRequested;
    private Process process;
    private Path runtimeDirectory;

    /** A runner for tests and tools: finds Python itself and runs scripts in a temporary folder. */
    public PythonRunner() {
        this(new PythonLocator(null), null);
    }

    /**
     * @param locator finds the Python to use
     * @param workingDirectory the folder scripts run in (where a script's files, such as a saved plot, go), or null
     *     for a temporary folder
     */
    public PythonRunner(PythonLocator locator, Path workingDirectory) {
        this.locator = locator;
        this.workingDirectory = workingDirectory;
        Runtime.getRuntime().addShutdownHook(new Thread(this::endProcess, "pycraft-shutdown"));
    }

    /**
     * Starts the script and returns false, without running it, if another script is running.
     * The script's Minecraft commands are sent through {@code commands}.
     */
    public boolean run(String script, ScriptHost commands, OutputListener listener) {
        return run(script, commands, listener, null);
    }

    /**
     * Like {@link #run(String, ScriptHost, OutputListener)}, remembering where the script came from (for example
     * its Code Block), so that {@link #stopIfRunningFrom} can stop it when that source goes away.
     */
    public boolean run(String script, ScriptHost commands, OutputListener listener, Object source) {
        return run(script, commands, listener, source, NO_COMPLETION_LISTENER);
    }

    /**
     * Like {@link #run(String, ScriptHost, OutputListener, Object)}, also telling {@code completion} whether the
     * script succeeded: it compiled, ran to its end without an error, and was not stopped.
     */
    public boolean run(String script, ScriptHost commands, OutputListener listener, Object source,
            CompletionListener completion) {
        if (!running.compareAndSet(false, true)) {
            return false;
        }
        runningFrom = source;
        stopMessage = STOPPED;
        synchronized (processLock) {
            stopRequested = false;
        }
        worker.execute(() -> execute(script, commands, listener, completion));
        return true;
    }

    /** Finds Python and prepares its files in the background, so that the first script does not wait for it. */
    public void warmUp() {
        worker.execute(() -> {
            try {
                prepareRuntime();
                Optional<String> python = locator.find();
                if (python.isEmpty()) {
                    LOGGER.warn(locator.problem());
                }
            } catch (RuntimeException e) {
                LOGGER.error("Could not prepare Python", e);
            }
        });
    }

    public boolean isRunning() {
        return running.get();
    }

    /** Stops the running script, if any. Returns immediately. */
    public void stop() {
        stopWith(STOPPED);
    }

    /**
     * Stops the running script only if it was started from {@code source}, and says why in its console.
     * Returns immediately.
     */
    public void stopIfRunningFrom(Object source, String reason) {
        if (source != null && running.get() && source.equals(runningFrom)) {
            stopWith(reason);
        }
    }

    private void stopWith(String message) {
        if (!running.get()) {
            return;
        }
        stopMessage = message;
        synchronized (processLock) {
            // a script that has not started yet sees this and is not started at all
            stopRequested = true;
        }
        endProcess();
    }

    /** Ends the script's process, and anything it started (such as a Matplotlib window). */
    private void endProcess() {
        Process current;
        synchronized (processLock) {
            current = process;
        }
        if (current != null) {
            current.descendants().forEach(ProcessHandle::destroyForcibly);
            current.destroyForcibly();
        }
    }

    private void execute(String script, ScriptHost commands, OutputListener listener,
            CompletionListener completion) {
        OutputCollector output = new OutputCollector(listener);
        boolean succeeded = false;
        try (ScriptConnection connection = new ScriptConnection()) {
            Optional<String> python = locator.find();
            if (python.isEmpty()) {
                output.appendLine(locator.problem());
                return;
            }
            Process started = startPython(python.get(), connection);
            if (started == null) {
                output.appendLine(stopMessage);
                return;
            }
            Thread reader = new Thread(() -> copyOutput(started.getInputStream(), output), "pycraft-output-reader");
            reader.setDaemon(true);
            reader.start();
            try {
                connection.serve(script, new MinecraftBridge(commands), () -> started.isAlive() && !isStopRequested());
            } catch (IOException e) {
                LOGGER.warn("Lost the connection to a script", e);
            }
            int exitCode = started.waitFor();
            reader.join();
            if (isStopRequested()) {
                output.appendLine(stopMessage);
            } else {
                // the launcher exits with 0 only when the script had no error
                succeeded = exitCode == 0;
            }
        } catch (IOException e) {
            output.appendLine("Python could not be started: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            LOGGER.error("Python runner failed", e);
            output.appendLine("Internal error: " + e);
        } finally {
            synchronized (processLock) {
                process = null;
            }
            runningFrom = null;
            running.set(false);
            try {
                completion.onCompleted(succeeded);
            } finally {
                output.finish();
            }
        }
    }

    /** Starts Python on the launcher file, unless a stop came first; returns null in that case. */
    private Process startPython(String python, ScriptConnection connection) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(python, "-u", prepareRuntime().resolve("bootstrap.py").toString())
                .directory(scriptFolder().toFile())
                .redirectErrorStream(true);
        builder.environment().put("PYCRAFT_PORT", Integer.toString(connection.port()));
        builder.environment().put("PYCRAFT_TOKEN", connection.token());
        builder.environment().put("PYTHONIOENCODING", "utf-8");
        builder.environment().put("PYTHONUNBUFFERED", "1");
        builder.environment().put("PYTHONDONTWRITEBYTECODE", "1");
        synchronized (processLock) {
            if (stopRequested) {
                return null;
            }
            process = builder.start();
        }
        // no keyboard input: input() ends with EOFError instead of waiting forever
        process.getOutputStream().close();
        return process;
    }

    private boolean isStopRequested() {
        synchronized (processLock) {
            return stopRequested;
        }
    }

    private static void copyOutput(InputStream from, OutputCollector output) {
        byte[] buffer = new byte[8192];
        try (from) {
            int read;
            while ((read = from.read(buffer)) != -1) {
                output.append(buffer, 0, read);
            }
        } catch (IOException e) {
            // the process ended
        }
    }

    private Path scriptFolder() throws IOException {
        Path folder = workingDirectory != null ? workingDirectory : prepareRuntime().resolve("scripts");
        Files.createDirectories(folder);
        return folder;
    }

    /** Copies the Python side out of the mod into a temporary folder, once. */
    private synchronized Path prepareRuntime() {
        if (runtimeDirectory != null) {
            return runtimeDirectory;
        }
        try {
            Path folder = Files.createTempDirectory("pycraft-python");
            for (String name : RUNTIME_FILES) {
                try (InputStream source = PythonRunner.class.getResourceAsStream("/pycraft/" + name)) {
                    Files.copy(Objects.requireNonNull(source, name + " is missing from the mod"), folder.resolve(name));
                }
                folder.resolve(name).toFile().deleteOnExit();
            }
            folder.toFile().deleteOnExit();
            runtimeDirectory = folder;
            return folder;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static ThreadFactory daemonThread(String name) {
        return task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            return thread;
        };
    }

    /** Collects one script's output and tells the listener, at most every 100 ms while it runs. */
    private final class OutputCollector {
        private final OutputListener listener;
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private boolean truncated;
        private final StringBuilder statusLines = new StringBuilder();
        private long lastNotifiedMillis;
        private ScheduledFuture<?> pendingNotification;

        OutputCollector(OutputListener listener) {
            this.listener = listener;
        }

        void append(byte[] data, int offset, int length) {
            synchronized (this) {
                int room = MAX_OUTPUT_BYTES - bytes.size();
                if (length > room) {
                    truncated = true;
                }
                bytes.write(data, offset, Math.max(0, Math.min(length, room)));
            }
            scheduleNotification();
        }

        /**
         * Adds a status line from the mod, such as "Script stopped.", after the script's own output. It is kept
         * apart from the size cap so that it still shows when a script has filled the console.
         */
        synchronized void appendLine(String line) {
            statusLines.append(line).append("\n");
            scheduleNotification();
        }

        void finish() {
            synchronized (this) {
                if (pendingNotification != null) {
                    pendingNotification.cancel(false);
                }
            }
            listener.onOutput(currentText(), true);
        }

        private synchronized String currentText() {
            String text = bytes.toString(StandardCharsets.UTF_8);
            if (truncated) {
                text += "\n... (output truncated)";
            }
            if (statusLines.isEmpty()) {
                return text;
            }
            return (text.isEmpty() || text.endsWith("\n") ? text : text + "\n") + statusLines;
        }

        private synchronized void scheduleNotification() {
            if (pendingNotification != null && !pendingNotification.isDone()) {
                return;
            }
            long wait = Math.max(0, lastNotifiedMillis + OUTPUT_INTERVAL_MILLIS - System.currentTimeMillis());
            pendingNotification = flusher.schedule(() -> {
                synchronized (this) {
                    lastNotifiedMillis = System.currentTimeMillis();
                }
                listener.onOutput(currentText(), false);
            }, wait, TimeUnit.MILLISECONDS);
        }
    }
}
