package com.example.mqclient;

import com.ibm.mq.MQException;
import com.ibm.mq.MQMessage;
import com.ibm.mq.MQPutMessageOptions;
import com.ibm.mq.MQQueue;
import com.ibm.mq.MQQueueManager;
import com.ibm.mq.constants.CMQC;

import java.util.Hashtable;

/**
 * Connects to an IBM MQ queue manager over a client (TCP) connection, puts a
 * single message onto a queue and disconnects.
 */
public final class MqSender {

    /** Immutable connection / target configuration. */
    public static final class Config {
        final String host;
        final int port;
        final String channel;
        final String queueManager;
        final String queue;
        final String user;
        final String password;

        /**
         * Creates an immutable configuration describing where and how to connect.
         *
         * @param host         host name or IP of the queue manager
         * @param port         listener port (e.g. {@code 1414})
         * @param channel      server connection channel (e.g. {@code DEV.APP.SVRCONN})
         * @param queueManager queue manager name (e.g. {@code QM1})
         * @param queue        target queue name (e.g. {@code DEV.QUEUE.1})
         * @param user         user name used for authentication
         * @param password     password used for authentication
         */
        public Config(String host, int port, String channel, String queueManager,
                      String queue, String user, String password) {
            this.host = host;
            this.port = port;
            this.channel = channel;
            this.queueManager = queueManager;
            this.queue = queue;
            this.user = user;
            this.password = password;
        }
    }

    /**
     * Send {@code body} to the configured queue.
     *
     * <p>Opens a fresh client connection, puts a single {@link MQMessage} in
     * {@link CMQC#MQFMT_STRING string format} and always closes the queue and
     * disconnects the queue manager before returning, even on failure.</p>
     *
     * @param config the connection and target configuration
     * @param body   the message text to put on the queue
     * @throws MQException if the queue manager rejects the connection or put
     */
    public void send(Config config, String body) throws MQException {
        final Hashtable<String, Object> props = buildConnectionProperties(config);

        MQQueueManager qmgr = null;
        MQQueue mqQueue = null;
        try {
            System.out.printf("Connecting to queue manager '%s' at %s(%d) via channel '%s'...%n",
                    config.queueManager, config.host, config.port, config.channel);
            qmgr = new MQQueueManager(config.queueManager, props);
            System.out.println("Connected.");

            final int openOptions = CMQC.MQOO_OUTPUT | CMQC.MQOO_FAIL_IF_QUIESCING;
            System.out.printf("Opening queue '%s' for output...%n", config.queue);
            mqQueue = qmgr.accessQueue(config.queue, openOptions);

            final MQMessage message = new MQMessage();
            message.format = CMQC.MQFMT_STRING;
            message.writeString(body);

            System.out.printf("Putting message (%d characters)...%n", body.length());
            mqQueue.put(message, new MQPutMessageOptions());

            System.out.println("Message sent. Message id: " + toHex(message.messageId));
        } catch (java.io.IOException e) {
            // MQMessage.writeString declares IOException but does not perform real IO.
            throw new IllegalStateException("Failed to encode message body", e);
        } finally {
            closeQuietly(mqQueue);
            disconnectQuietly(qmgr);
        }
    }

    /**
     * Builds the IBM MQ client connection properties from a {@link Config}.
     *
     * @param config the configuration to translate
     * @return a property table accepted by the {@link MQQueueManager} constructor
     */
    private static Hashtable<String, Object> buildConnectionProperties(Config config) {
        final Hashtable<String, Object> props = new Hashtable<>();
        props.put(CMQC.HOST_NAME_PROPERTY, config.host);
        props.put(CMQC.PORT_PROPERTY, config.port);
        props.put(CMQC.CHANNEL_PROPERTY, config.channel);
        props.put(CMQC.USER_ID_PROPERTY, config.user);
        props.put(CMQC.PASSWORD_PROPERTY, config.password);
        return props;
    }

    /**
     * Closes the queue if it is open, logging (but not rethrowing) any error.
     *
     * @param queue the queue to close; may be {@code null}
     */
    private static void closeQuietly(MQQueue queue) {
        if (queue == null) {
            return;
        }
        try {
            queue.close();
            System.out.println("Queue closed.");
        } catch (MQException e) {
            System.err.println("WARN: failed to close queue: " + e.getMessage());
        }
    }

    /**
     * Disconnects from the queue manager if connected, logging (but not
     * rethrowing) any error.
     *
     * @param qmgr the queue manager to disconnect; may be {@code null}
     */
    private static void disconnectQuietly(MQQueueManager qmgr) {
        if (qmgr == null) {
            return;
        }
        try {
            qmgr.disconnect();
            System.out.println("Disconnected from queue manager.");
        } catch (MQException e) {
            System.err.println("WARN: failed to disconnect: " + e.getMessage());
        }
    }

    /**
     * Renders a byte array as an upper-case hexadecimal string.
     *
     * @param bytes the bytes to render (typically an MQ message id)
     * @return the hex representation, or {@code "(none)"} if {@code bytes} is {@code null}
     */
    private static String toHex(byte[] bytes) {
        if (bytes == null) {
            return "(none)";
        }
        final StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }
}
