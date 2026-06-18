# mq-client

A small, self-contained command line tool that sends a single payload to an
[IBM MQ](https://www.ibm.com/products/mq) queue over a client (TCP) connection.

The message body can be supplied inline on the command line or read from a file.
The tool connects to the queue manager, puts the message in string format, prints
the resulting message id and disconnects.

---

## Features

- Send a message to any IBM MQ queue using a client connection.
- Provide the payload inline (`--message`) **or** from a file (`--file`).
- Clear, verbose progress logging to `stdout`.
- Meaningful exit codes for scripting and CI pipelines.
- Built as a single, runnable "fat" JAR (all dependencies shaded in).

---

## Requirements

- **Java 17** or newer (the project targets `maven.compiler.release = 17`).
- Network access to a running IBM MQ queue manager and its listener port.
- Valid credentials, channel and queue names for that queue manager.

Maven itself is **not** required to be installed locally — the project ships with
the Maven Wrapper (`mvnw` / `mvnw.cmd`).

---

## Building

From the project root:

```bash
# macOS / Linux
./mvnw clean package

# Windows
mvnw.cmd clean package
```

This produces a runnable JAR at:

```
target/mq-client-1.0.0.jar
```

All runtime dependencies (IBM MQ client, picocli) are bundled into that JAR by
the Maven Shade plugin, so no classpath setup is needed.

---

## Usage

```bash
java -jar target/mq-client-1.0.0.jar [OPTIONS]
```

### Options

| Short | Long              | Argument          | Required | Description                                            |
|-------|-------------------|-------------------|----------|--------------------------------------------------------|
| `-u`  | `--user`          | `user:password`   | yes      | Credentials in the form `username:password`.           |
| `-qm` | `--queue-manager` | `QMGR`            | yes      | Queue manager name (e.g. `QM1`).                       |
| `-c`  | `--channel`       | `CHANNEL`         | yes      | Server connection channel (e.g. `DEV.APP.SVRCONN`).   |
| `-p`  | `--port`          | `PORT`            | yes      | Listener port (e.g. `1414`).                          |
| `-h`  | `--host`          | `HOST`            | yes      | Host name or IP of the queue manager.                  |
| `-q`  | `--queue`         | `QUEUE`           | yes      | Target queue name (e.g. `DEV.QUEUE.1`).               |
| `-m`  | `--message`       | `MESSAGE`         | one of\* | Message text to send.                                  |
| `-f`  | `--file`          | `FILE`            | one of\* | Path to a file whose contents are sent as the message. |

\* Exactly **one** of `--message` or `--file` must be provided.

> **Note:** The password may itself contain colons — only the first `:` in the
> `--user` value is treated as the separator.

### Examples

Send an inline message:

```bash
java -jar target/mq-client-1.0.0.jar \
  --host localhost \
  --port 1414 \
  --channel DEV.APP.SVRCONN \
  --queue-manager QM1 \
  --queue DEV.QUEUE.1 \
  --user app:passw0rd \
  --message "Hello IBM MQ"
```

Send the contents of a file:

```bash
java -jar target/mq-client-1.0.0.jar \
  --host localhost \
  --port 1414 \
  --channel DEV.APP.SVRCONN \
  --queue-manager QM1 \
  --queue DEV.QUEUE.1 \
  --user app:passw0rd \
  --file ./payload.txt
```

Show help / version:

```bash
java -jar target/mq-client-1.0.0.jar --help
java -jar target/mq-client-1.0.0.jar --version
```

### Sample output

```
Connecting to queue manager 'QM1' at localhost(1414) via channel 'DEV.APP.SVRCONN'...
Connected.
Opening queue 'DEV.QUEUE.1' for output...
Putting message (12 characters)...
Message sent. Message id: 414D5120514D31...
Queue closed.
Disconnected from queue manager.
```

---

## Exit codes

The tool returns an exit code suitable for use in scripts and CI:

| Code | Meaning                                                    |
|------|------------------------------------------------------------|
| `0`  | Message sent successfully.                                  |
| `1`  | The queue manager rejected the connection or the put.      |
| `2`  | The message file (`--file`) could not be read.             |

---

## Project structure

```
mq-client/
├── pom.xml                  # Maven build (Java 17, shade plugin)
├── mvnw / mvnw.cmd          # Maven Wrapper
└── src/main/java/com/example/mqclient/
    ├── MqClient.java        # CLI entry point: arg parsing & payload resolution
    └── MqSender.java        # IBM MQ connect / put / disconnect logic
```

### How it works

1. **`MqClient`** is the picocli-based command line entry point. It validates and
   parses arguments, splits the `username:password` credentials, and resolves the
   payload from either the inline `--message` or the `--file` contents.
2. It then builds an immutable **`MqSender.Config`** and hands the work to
   **`MqSender`**.
3. **`MqSender`** opens a client connection to the queue manager, opens the target
   queue for output, writes a single `MQMessage` in string format, and always
   closes the queue and disconnects — even on failure.

The source is documented with Javadoc on all classes and methods; you can browse
it directly or generate HTML docs with:

```bash
./mvnw javadoc:javadoc
```

---

## Troubleshooting

| Symptom                                   | Likely cause / fix                                                          |
|-------------------------------------------|----------------------------------------------------------------------------|
| `MQRC_NOT_AUTHORIZED` / `2035`            | Wrong user/password, or the channel lacks authority for the user.          |
| `MQRC_HOST_NOT_AVAILABLE` / `2538`        | Wrong `--host`/`--port`, or the listener/queue manager is not running.     |
| `MQRC_UNKNOWN_OBJECT_NAME` / `2085`       | The `--queue` does not exist on the queue manager.                         |
| `MQRC_Q_MGR_NAME_ERROR` / `2058`          | The `--queue-manager` name is incorrect.                                    |
| `ERROR: could not read message file`      | The path given to `--file` does not exist or is not readable.              |

---

## License

This project is licensed under the [MIT License](LICENSE).
