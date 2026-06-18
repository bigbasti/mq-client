package com.example.mqclient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

import picocli.CommandLine;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

/**
 * Command line entry point.
 *
 * <p>Parses arguments, resolves the payload (inline or from a file) and hands the
 * work off to {@link MqSender}. All progress is logged to stdout; failures are
 * logged to stderr and result in a non-zero exit code.</p>
 */
@Command(
        name = "mq-client",
        version = "mq-client 1.0.0",
        description = "Send a payload to an IBM MQ queue.")
public final class MqClient implements Callable<Integer> {

    @Option(names = {"-u", "--user"},
            paramLabel = "user:password",
            description = "Credentials in the form username:password.",
            required = true)
    private String credentials;

    @Option(names = {"-qm", "--queue-manager"},
            paramLabel = "QMGR",
            description = "Queue manager name (e.g. QM1).",
            required = true)
    private String queueManager;

    @Option(names = {"-c", "--channel"},
            paramLabel = "CHANNEL",
            description = "Server connection channel (e.g. DEV.APP.SVRCONN).",
            required = true)
    private String channel;

    @Option(names = {"-p", "--port"},
            paramLabel = "PORT",
            description = "Listener port (e.g. 1414).",
            required = true)
    private int port;

    @Option(names = {"-h", "--host"},
            paramLabel = "HOST",
            description = "Host name or IP of the queue manager.",
            required = true)
    private String host;

    @Option(names = {"-q", "--queue"},
            paramLabel = "QUEUE",
            description = "Target queue name (e.g. DEV.QUEUE.1).",
            required = true)
    private String queue;

    @ArgGroup(multiplicity = "1")
    private Payload payload;

    /**
     * Mutually exclusive payload source: an inline message or a file.
     *
     * <p>Exactly one of {@link #message} or {@link #file} must be supplied; this
     * is enforced by the {@code @ArgGroup(multiplicity = "1")} declaration on the
     * enclosing field.</p>
     */
    static final class Payload {
        @Option(names = {"-m", "--message"},
                paramLabel = "MESSAGE",
                description = "Message text to send.")
        String message;

        @Option(names = {"-f", "--file"},
                paramLabel = "FILE",
                description = "Path to a file whose contents are sent as the message.")
        Path file;
    }

    /**
     * Runs the command after picocli has populated the option fields.
     *
     * <p>Splits the credentials, resolves the payload, builds an
     * {@link MqSender.Config} and delegates the actual send to {@link MqSender}.</p>
     *
     * @return the process exit code:
     *         <ul>
     *           <li>{@code 0} – message sent successfully</li>
     *           <li>{@code 1} – the queue manager rejected the connection or put</li>
     *           <li>{@code 2} – the message file could not be read</li>
     *         </ul>
     */
    @Override
    public Integer call() {
        final String[] userPass = splitCredentials(credentials);
        final String user = userPass[0];
        final String password = userPass[1];

        final String body;
        try {
            body = resolvePayload();
        } catch (IOException e) {
            System.err.println("ERROR: could not read message file: " + e.getMessage());
            return 2;
        }

        final MqSender.Config config = new MqSender.Config(
                host, port, channel, queueManager, queue, user, password);

        try {
            new MqSender().send(config, body);
            return 0;
        } catch (Exception e) {
            System.err.println("ERROR: failed to send message: " + e.getMessage());
            return 1;
        }
    }

    /**
     * Resolves the message body from whichever payload source was supplied.
     *
     * @return the file contents when {@code --file} was given, otherwise the
     *         inline {@code --message} text
     * @throws IOException if the file cannot be read
     */
    private String resolvePayload() throws IOException {
        if (payload.file != null) {
            System.out.println("Reading payload from file: " + payload.file);
            return Files.readString(payload.file);
        }
        return payload.message;
    }

    /**
     * Splits a {@code username:password} string into its two parts.
     *
     * <p>Only the first colon is treated as the separator, so passwords may
     * themselves contain colons.</p>
     *
     * @param value the raw credentials argument
     * @return a two-element array of {@code [username, password]}
     * @throws CommandLine.ParameterException if no colon is present
     */
    private static String[] splitCredentials(String value) {
        final int idx = value.indexOf(':');
        if (idx < 0) {
            throw new CommandLine.ParameterException(
                    new CommandLine(new MqClient()),
                    "Credentials must be in the form username:password");
        }
        return new String[]{value.substring(0, idx), value.substring(idx + 1)};
    }

    /**
     * Application entry point.
     *
     * <p>Delegates parsing and execution to picocli and terminates the JVM with
     * the exit code returned by {@link #call()}.</p>
     *
     * @param args the raw command line arguments
     */
    public static void main(String[] args) {
        final int exitCode = new CommandLine(new MqClient()).execute(args);
        System.exit(exitCode);
    }
}
