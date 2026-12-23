# ChitChat – System Overview

# **IMPORTANT**
The current GUI version is not yet optimized for mobile. It is almost unusable if accessed on mobilephones, especially using vertical mode. Mobile optimization is the next step in development.
---

Project description (Sytem Overview) can be found below. The source code files I have created for this project are located inside the `O4-web` directory, including AI-Bot, Welcome-Bot and o4-web files. Below is the overview of the whle project. 

The first version of the new web interface is now available. I designed the interface myself, without AI assistance, to reflect my own design preferences and ideas.

You can access it here: [https://o4-web-sdx-assignment-juhanaku.2.rahtiapp.fi/](https://o4-web-sdx-assignment-juhanaku.2.rahtiapp.fi/).

## 1. Overview

**ChitChat** is a web-based application deployed on **CSC Rahti**, which is a container platform based on **Red Hat OpenShift**.

The application consists of four main workloads:

- `o4-web` – Web application, presenting the ChitChat interface to users.
- `o4-server` – Backend Java server, based on existing code from [O4-server](https://github.com/anttijuu/O4-server).
- `o4-ai-bot` – AI bot that communicates with the backend and an external Groq API.
- `o4-welcome-bot` – Welcome bot component.

The application components run as workloads inside an OpenShift project. Internal communication between services uses the OpenShift cluster network.

The name **ChitChat** is the user-facing application name. The internal deployment and service names retain their existing `o4-` prefixes.

## 2. Deployment Environment

The application is hosted on:

- **Cloud platform:** CSC Rahti
- **Container orchestration:** Red Hat OpenShift
- **Deployment boundary:** OpenShift Project
- **Management interface:** OpenShift CLI (`oc`)

The application workloads are deployed as OpenShift Deployments.

### Application Deployments

| Deployment | Purpose |
|---|---|
| `o4-web` | ChitChat web application |
| `o4-server` | Backend Java server |
| `o4-ai-bot` | AI bot, that permanently stays on AIBot channel |
| `o4-welcome-bot` | Welcome bot, which welcomes every user when they join main channel |

Each of the four deployments has one running replica.

## 3. Backend Server and Existing Code

The backend server is based on existing code from the following repository:

**GitHub:** https://github.com/anttijuu/O4-server

The existing O4-server code is used as the foundation for the backend component deployed in Rahti.

The backend is deployed as `o4-server` and is accessible internally through an OpenShift ClusterIP Service.

```text
Service: o4-server
Host: o4-server
Port: 10000
Protocol: TCP
```

## 4. OpenShift Services

The following internal OpenShift Services have been identified:

| Service | Type | Internal port |
|---|---|---|
| `o4-web` | ClusterIP | 8080 |
| `o4-server` | ClusterIP | 10000 |

Both services use the `ClusterIP` type, meaning they are accessible inside the OpenShift cluster and are not directly exposed through a public IP address.

The internal backend service can be reached using:

```text
o4-server:10000
```

## 5. System Components and Communication

### 5.1 Web Application (`o4-web`)

The `o4-web` component contains `server.js`, which acts as the web application's server-side entry point.

It provides the ChitChat interface that users access through their web browsers.

The browser interface is divided into three files in `o4-web/public`:

- `index.html` defines the page structure.
- `styles.css` defines the layout, colors and themes.
- `chat.js` handles login, channels, messages and other interface interactions.

The Node.js server serves these files and connects the browser to the backend through a
WebSocket-to-TCP bridge. The interface supports channel switching, private messages, replies
and timestamps displayed in the user's local time.

Chat messages support Markdown, including headings, emphasis, lists, links, tables and code
blocks. Raw HTML is displayed as text, and Markdown images are shown as their alt text
without loading remote images. Press Enter to send a message or Shift+Enter to insert a
line break.
Use **EXIT** next to the theme control to disconnect and return to the login screen.

Theme colors are defined in `o4-web/public/styles.css`: `:root` contains the dark theme and
`body.light-theme` contains the light theme. Each theme's `--palette-*` variables hold
its colors, while component variables control individual backgrounds, text, status
indicators, scrollbars and button icons.

The browser communicates with the web application using HTTPS in production, assuming the OpenShift Route is configured with TLS.

The web application's internal OpenShift Service listens on port `8080`.

### 5.2 Backend Server (`o4-server`)

The `o4-server` component provides backend functionality to ChitChat.

It is based on the existing O4-server code:

https://github.com/anttijuu/O4-server

The `o4-web` component's `server.js` communicates with the backend using TCP.

The WebSocket-to-TCP bridge forwards supported O4 client protocol messages (`1`, `2`, `3`,
`4`, and `5`) as newline-delimited JSON without changing their fields. It parses and
reserializes client messages and forwards TCP responses to the WebSocket unchanged.

Supported O4 response types include:

- `-1` Error messages
- `0` Status messages
- `1` Chat and private chat messages
- `2` Join channel messages
- `3` Change topic messages
- `4` List channels messages
- `5` List users messages

The bridge uses additional WebSocket-specific messages with the browser interface, because these
messages are needed to initialize the connection and manage browser-side state. They include
`init`, `switch`, `channelChanged` and `channels`.

The bridge keeps the same TCP connection when switching channels. It sends `channelChanged` only
after the backend confirms the join, and requests an updated channel list after each successful
join. Join errors are forwarded to the browser instead of reporting a successful connection.

The backend validates usernames during channel joins and chat nickname changes:

- A username must contain 1-20 characters.
- A username must be unique among active users across the server.
- Username uniqueness is checked without regard to letter case i.e. User, user or usER are treated as equal.
- A channel name can contain 1-15 characters.

Additional backend functionality includes:

- **Active users:** Message type `5` returns the active users across all channels, sorted
  alphabetically without regard to letter case.
- **Temporary message history:** Public channel messages are stored in memory and remain
  eligible for replay for 20 minutes. The server checks for expired messages every minute
  and before replaying history. Private messages are not stored. A non-permanent
  channel and its history are removed when its last user leaves; restarting the server also
  clears the in-memory history. Expiration does not remove messages already displayed in a browser.
- **Timestamps:** Server-generated chat messages use UTC, and message timestamps are sent as
  Unix epoch milliseconds so clients can display them in the user's local time.
- **Bot channel:** The `botchannel` setting selects both the channel name and its message file
  in the server's working directory. For example, `odysseuKirjaBot` uses
  `odysseuKirjaBot.txt`. The bot channel is created only if the matching file exists.

### 5.3 AI Bot (`o4-ai-bot`)

The AI bot replies publicly to messages in the `AIBot` channel and privately to messages
addressed to `O4AIBot`, including messages sent from other channels. Private messages are sent
to the Groq API to generate a response, but are not added to the shared public conversation
history. Each private request is independent and does not retain previous private messages.

The AI bot communicates with the backend server using the following configuration:

```text
O4_HOST=o4-server
O4_PORT=10000
```

It also accesses the external Groq API.

The Groq API key is configured as an environment variable inside the o4-ai-bot container. Its value is securely injected from an OpenShift Secret named groq-api, using the key GROQ_API_KEY.

Environment variable: GROQ_API_KEY
Source: OpenShift Secret (groq-api)
Secret key: GROQ_API_KEY

This keeps the API key out of the application's deployment configuration as a hardcoded value.

### 5.4 Welcome Bot (`o4-welcome-bot`)

The welcome bot is deployed as a separate application workload in the OpenShift project.

It connects to the backend server using the same configuration as `o4-ai-bot`:

```text
O4_HOST=o4-server
O4_PORT=10000
```

The welcome bot communicates with `o4-server` through the internal OpenShift network using TCP on port `10000`.


## 6. Communication Architecture

![ChitChat architecture](arch.png)

## 7. Developer Access and Port Forwarding

The application can be managed from a local PC using the OpenShift CLI (`oc`).

As the developer with the necessary Rahti project permissions, I can inspect deployments, services, pods, logs and configuration.

I can also access the backend server locally using OpenShift port forwarding:

```bash
oc port-forward service/o4-server 10000:10000
```

This creates a temporary TCP tunnel between my local PC and the backend server:

```text
My PC: localhost:10000
        |
        | oc port-forward
        |
Rahti: o4-server:10000
```

After establishing the tunnel, I can connect a local application or TCP client to:

```text
localhost:10000
```

**Access limitation:** This port-forwarding access is available to me because I have the required OpenShift permissions and CLI access. Other users cannot use this access method unless they have been granted the necessary permissions and authenticated access to the Rahti project.

Port forwarding is intended for development, debugging and testing. It does not expose the backend service publicly.

## 8. Configuration and Secrets

Application configuration is managed through OpenShift environment variables and Secrets.

For example, the AI bot uses:

```text
O4_HOST=o4-server
O4_PORT=10000
GROQ_API_KEY=<injected from OpenShift Secret>
```

Secrets should not be committed to source control or included in documentation.

To inspect deployment environment variable configuration:

```bash
oc set env deployment/o4-ai-bot --list
```

To list available Secrets:

```bash
oc get secrets
```

## 9. Architecture Summary

ChitChat follows a multi-component architecture:

1. Users access ChitChat through a web browser.
2. The browser communicates with `o4-web` using HTTPS in production.
3. The `server.js` component inside `o4-web` communicates with `o4-server` using TCP on port 10000.
4. The AI bot communicates with `o4-server` using TCP on port 10000.
5. The AI bot also communicates with the external Groq API over HTTPS.
6. The backend is based on existing code from the O4-server GitHub repository.
7. All application workloads are deployed inside the CSC Rahti OpenShift environment.
8. Developers manage and debug the deployment through the OpenShift CLI and can establish temporary port-forwarding tunnels.

## 10. Route Configuration

The ChitChat web application (`o4-web`) is publicly accessible through an OpenShift Route.

The Route forwards incoming browser requests to the `o4-web` Service on port `8080`.

**Route configuration:**

```text
Route name:       o4-web
Hostname:         o4-web-sdx-assignment-juhanaku.2.rahtiapp.fi
Target service:   o4-web
Target port:      8080
TLS termination:  edge
Wildcard policy:  None
```

The Route uses edge TLS termination. This means HTTPS connections from users are terminated at the OpenShift Router, and requests are forwarded internally to the `o4-web` Service using HTTP.

The application can be accessed at:

https://o4-web-sdx-assignment-juhanaku.2.rahtiapp.fi


---

**Application name:** ChitChat  
**Backend code:** [O4-server GitHub repository](https://github.com/anttijuu/O4-server)  
**Platform:** CSC Rahti / Red Hat OpenShift  
**Architecture:** Multi-component containerized application  
**Internal service discovery:** OpenShift ClusterIP Services  
**Backend communication:** TCP  
**Web access:** HTTPS in production

---
---
---
---
---


# Original info about the TCP web server 

## Changes made to original server 

I added 
-  **username length < 20 char** 
- **channel name length < 15 char**
- **in-memory storage for public chat messages for 20 min**
- **new message type 5 List user messages**



# O4-server

This is a simple Java chat server implemented for Programming 4 course. The course teaches client side GUI programming.
Students can use this server to develop their own GUI clients.

A [sample console chat client](https://github.com/anttijuu/O4-client) can be used as a reference in GUI client
development.

Underlying protocol the server and clients use is TCP.

> Note that TLS is not used, so messages are passed over the network unencrypted.

## Messages

The messages between the client and server are passed as JSON. Each message has a type element (integer), specifying the
meaning and structure of the message.

Message types are the following:

| ID | Message Type          |
|----|-----------------------|
| -1 | Error message         |
| 0  | Status message        |
| 1  | Chat message          |
| 2  | Join channel message  |
| 3  | Change topic message  |
| 4  | List channels message |
| 5  | List users message    | ADDED FUNCTIONALITY

Java Message classes in `oy.tol.chat` package implement these message types. These classes can be used both in server
side and in client side.

A client **must**, after connecting to the server, send a Join channel message before sending chat or topic change
messages. No other messages must not be sent by the client before joining to a channel. The channel to join may be 
the "main" channel created by default the server, or any other channel (e.g. previous channel user was before exiting 
the client).

Converting Message objects to JSON text is implemented in `Message.toJSON()` methods. Parsing message objects from
JSONObjects is done in `MessageFactory.fromJSON(JSONObject)`.

Message contents in JSON are specified below.

> Note that the chat protocol requires that each individual message is encoded/decoded using UTF-8 and is terminated
> with newline `\n` character. The provided `Message` classes and the client side `ChatTCPClient` class as well as the
> server side `ChatServerSession` classes fulfill these requirements.

The JSON example strings below are formatted to several lines for convenient reading. The actual JSON messages sent
between the client and the server must be in one string with a single newline character `\n` only at the end of the 
JSON string. When implementing your own GUI client, if not using the message and protocol classes given to you, 
make sure your implementation follows this convention.

For an example, launch the server and the CLI client and then post a message and see the server log where 
the JSON  string is a one line string:

```console
DEBUG IN: {"id":"af91456f-acf3-4a3c-b23c-1fa7e6cb4c37","type":1,"message":"moro","user":"pena","sent":1779984913196}
Relaying msg to 1 clients
```

### Error message

Error messages are sent by the server only.

If the value of `clientshutdown` is different from zero (0), the error *requires* the clients to shut down the
connection with the server. This implies the server is either shutting down (initiated by the admin) or has had a
critical error and cannot continue.

```JSON
{
  "type": -1,
  "error": "Some error message here",
  "clientshutdown": 0
}
```

### Status message

Status messages are sent by the server only. They indicate some event on the server side clients or users may be
interested in.

```JSON
{
  "type": 0,
  "status": "Some status message here"
}
```

### Chat message

A client sends chat messages to the server, and server relays chat messages to other clients in the same *channel*.

A message sent by a client is *not* sent back to that same client by the server (echoed).

Below you can see a simple chat message, from user "telemakos".

The `sent` element is a UTC timestamp in unix time. Clients must convert the local time to UTC before sending the
`ChatMessage` to the server. Also, clients must convert the UTC time to client's local time before showing the time of
the incoming messages to the user.

The `id` element must be a valid UUID.

```JSON
{
  "type": 1,
  "id": "d4986bec-8026-462a-9a7a-f04eebcf7612",
  "message": "mutta lopettakaa te hurjistelunne ja vierailkaa",
  "user": "telemakos",
  "sent": 16782697319
}
```

A chat message can also be a **reply to** another chat message. In this case, the JSON contains an *optional* element
`inReplyTo`:

```JSON
{
  "type": 1,
  "id": "d4986bec-8026-462a-9a7a-f04eebcf7612",
  "inReplyTo": "d4986bec-8026-462b-8a7a-f04dfbcf1115",
  "message": "mutta lopettakaa te hurjistelunne ja vierailkaa",
  "user": "telemakos",
  "sent": 16782697319
}
```

The UUID in the `inReplyTo` field *must* be a valid chat message sent *before* the reply message in the same channel.

A *private message* has an optional field `directMessageTo`:

```JSON
{
  "type": 1,
  "id": "d4986bec-8026-462a-9a7a-f04eebcf7612",
  "message": "mutta lopettakaa te hurjistelunne ja vierailkaa",
  "user": "telemakos",
  "directMessageTo": "athene",
  "sent": 16782697319
}
```

Here telemakos is sending a private message to athene. They need not to be on a same channel to communicate.

Private message is relayed only to the chat user connected to the server using the provided nick / user name. It is
*not* relayed to other participants in any channel.

> Note that the server cannot relay private messages to a user unless the user has joined to any channel in the server.
> If no active user with the provided nick is found, the message is lost.
>
> Private messages are only relayed immediately and are not stored in server memory.

Public channel messages are retained temporarily in the server's memory. A channel's stored messages expire and are
automatically removed after 20 minutes. Expired messages are not replayed when a client joins or rejoins the channel.

### Join channel message

A join message **must** be sent by the client, immediately after connecting to the server. Client may join
the "main" channel which exists by default, or any other channel. If the channel is not already in the server, it is
created and opened. If client tries to send chat or topic change messages before joining a channel, server
sends an error message back to the client.

User can move between channels in the server using join channel messages. If a channel with the specified name does not
exist, server creates that channel.

Server will reply to the client with a join message with another join message having the new channel name for the 
client. Clients may use this reply as a confirmation of the channel change and update the user interface accordingly.

When the last user leaves the channel, it is closed. The channel "main" and bot channels are an exception. These are
always created when the server starts, and are never closed.

```JSON
{
  "type": 2,
  "channel": "ohjelmointi-4",
  "nick": "pena"
}
```

A channel name must contain 1-15 characters. If validation fails, the server sends an error message and does not join
or create the requested channel.

When a user leaves or joins a channel, a message is sent about this to other users in the channel. 

When joining a channel, server replies the client with:

1. Join message, confirming the client has joined the requested channel, and
2. the topic of the channel as a topic change message, as well as
3. a list of nicks currently on the channel a status message.

Clients should handle these messages accordingly.

### Change topic message

Change topic message changes the topic of the channel. Clients send this message, and server relays the topic to other
clients on this channel.

```JSON
{
  "type": 3,
  "topic": "ohjelmointi 4 -kurssiin liittyvää keskustelua"
}
```

The topic message is also send to client when it joins a channel.

### List channels message

Clients can send a list channels message to the server. Server then replies with the same type of a message listing the
currently open channels on the server.

The message sent by the client:

```JSON
{
  "type": 4
}
```

As you can see, the message sent by the client does not include any other data than the message type.

When the server receives this query, it will create a response with the same message type but this time, containing the
list of channels as a JSON string array:

```JSON
{
  "type": 4,
  "channels": [
    "odysseu (0)",
    "main (1)"
  ]
}
```

The numbers with each channel indicate the number of users currently on that channel.

Clients may use this list to show the user a possibility to change between channels.

### List users message ADDED FUNCTIONALITY

A client can request the list of active users. The server replies with the same message type and an array containing
the currently active usernames.

The request sent by the client:

```JSON
{
  "type": 5
}
```

The response sent by the server:

```JSON
{
  "type": 5,
  "users": [
    "Matti",
    "Pena"
  ]
}
```

Usernames are case-insensitively unique. A username is added to the active user list after successful validation and
is removed when the corresponding client session closes.
Can be used to show active users on the server. 

## Bot channel

Server may also host a *bot channel*. Bot channel loads messages from a text file. A channel gets it's name from the
file name (minus extension).

If a user joins the channel, the bot channel starts to send chat messages from the text file to that channel, from the
loaded text file. When the last user leaves the bot channel, no messages are sent, until a user again joins the channel.

Bot channels are never closed, similarily to "main" channel. Thus, when users list available channels on the server, the
bot channel (if configured) is also listed as an available channel.

To set up a bot channel, specify the file name (possibly with full path) in the `chatserver.properties` settings file:

```
botchannel=odysseu
```

The file `odysseu.txt` (note the compulsory file extension that is *not* mentioned in the config file!) contains an
example file. Some rules for the file structure:

* The bot channel name comes from the file name, so this file would create a channel named `odysseu`.
* Lines beginning with `#` are comment lines and are not handled.
* Lines beginning with `$` change the topic of the channel.
* Empty lines are skipped.
* Other lines are assumed to be chat message lines, where first `:` character found splits the line in two: text
  *before* `:` is the *nick* of the sender and text after `:` is the chat message to send to the client sessions in the
  channel.

If this setting does not exist or the file name is empty or invalid, no bot channel is created.

Currently server supports only one bot channel at a time.

## Building

The following are needed to build and run the server:

* JDK 20 or later.
* Maven for building and packaging the executable.
* JSON library (see details from pom.xml, Maven will download and install this when building).
* An IDE if you wish to view and/or edit the code (e.g. Visual Studio Code with Java extensions, IntelliJ IDEA or Eclipse).

Build the server (in the root directory of the project, where the `pom.xml` is located):

```console
mvn package
```

## Running

First review the settings in `chatserver.properties` if necessary. Settings file has the following items:

```
port=10000
botchannel=odysseu
```

* `port` is the TCP port number the server is listening to for client connections. Make sure the port is not used by
  other apps nor services in your system.
* `botchannel` indicates the bot channel name as well as the file name containing the messages server sends to the bot
  channel if any users are on that channel.

Then run (assuming the server has been built) the server:

```console
java -jar target/ChatServer-0.0.1-SNAPSHOT-jar-with-dependencies.jar chatserver.properties
```

Where the first parameter is the configuration file you wish to use to run the server.

Your operating system may ask for your permit so that the server can accept incoming connections. Obviously you should
allow this.

The `main` method launching the server can be found in class `ChatSocketServer`.

> Be aware of the security implications on open Wi-Fi connections. Close the server when you no longer test your client.
> Note also that your local network may have configurations or firewalls preventing traffic on certain ports or protocols.
> In this case the server and client cannot connect. If having issues like this, check out your router settings.

You can stop the server in a controlled way from the console with `/quit` command. An error message with shutdown
required flag is sent to all connected clients before the server shuts down.

You can use the command `/status` on the server console to print out the current channels and sessions on the server.

## More information

* (c) Antti Juustila 2020-2026, All rights reserved.
* MIT License (see LICENSE)
* INTERACT Research Unit, University of Oulu, Finland
