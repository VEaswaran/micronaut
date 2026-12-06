package example.hello.support;

import example.hello.logging.AppLog;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Layout;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.WriterAppender;
import org.apache.logging.log4j.core.config.Configuration;

import java.io.StringWriter;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * Captures the final serialized output of the production appenders' layouts (from log4j2.xml), so assertions
 * run against exactly what would be written to stdout.
 */
public final class LogCapture implements AutoCloseable {

    private final StringWriter output = new StringWriter();
    private final WriterAppender appEvents;
    private final WriterAppender framework;

    private LogCapture() {
        Configuration config = context().getConfiguration();
        String suffix = "-" + java.util.UUID.randomUUID();
        appEvents = appender("capture-app-events" + suffix, config.getAppender("AppEvents").getLayout());
        framework = appender("capture-framework" + suffix, config.getAppender("Framework").getLayout());
        config.getLoggerConfig(AppLog.LOGGER_NAME).addAppender(appEvents, null, null);
        config.getRootLogger().addAppender(framework, null, null);
        context().updateLoggers();
    }

    public static LogCapture start() {
        return new LogCapture();
    }

    private WriterAppender appender(String name, Layout<?> layout) {
        WriterAppender appender = WriterAppender.newBuilder().setName(name).setTarget(output).setLayout(layout).build();
        appender.start();
        return appender;
    }

    public List<String> lines() {
        return Arrays.stream(output.toString().split("\n")).map(String::strip).filter(line -> !line.isEmpty()).toList();
    }

    public String text() {
        return output.toString();
    }

    public String awaitLine(Predicate<String> condition) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (System.nanoTime() < deadline) {
            for (String line : lines()) {
                if (condition.test(line)) {
                    return line;
                }
            }
            Thread.sleep(20);
        }
        throw new AssertionError("No matching log line in:\n" + text());
    }

    @Override
    public void close() {
        Configuration config = context().getConfiguration();
        config.getLoggerConfig(AppLog.LOGGER_NAME).removeAppender(appEvents.getName());
        config.getRootLogger().removeAppender(framework.getName());
        context().updateLoggers();
        appEvents.stop();
        framework.stop();
    }

    private static LoggerContext context() {
        return (LoggerContext) LogManager.getContext(false);
    }
}
