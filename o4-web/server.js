
const express = require("express");
const http = require("http");
const net = require("net");
const WebSocket = require("ws");

const app = express();
const server = http.createServer(app);
const wss = new WebSocket.Server({ server });

const PORT = process.env.PORT || 8080;
const O4_HOST = process.env.O4_HOST || "localhost";
const O4_PORT = Number(process.env.O4_PORT || 10000);

app.use(express.static("public"));

wss.on("connection", (ws) => {
    let tcp = null;
    let initialized = false;
    let username = "";

    

    function connectToChannel(channel) {
        if (tcp) {
            tcp.destroy();
            tcp = null;
        }

        let buffer = "";

        const connection = net.createConnection({
            host: O4_HOST,
            port: O4_PORT
        });

        tcp = connection;

        connection.on("connect", () => {
            connection.write(JSON.stringify({
                type: 2,
                channel: channel,
                nick: username
            }) + "\n");

            // Request the actual channel list from the O4 server.
            connection.write(JSON.stringify({
                type: 4
            }) + "\n");

            if (ws.readyState === WebSocket.OPEN) {
                ws.send(JSON.stringify({
                    type: "channelChanged",
                    channel: channel
                }));
            }
        });

        connection.on("data", (data) => {
            buffer += data.toString("utf8");

            const lines = buffer.split("\n");
            buffer = lines.pop();

            for (const line of lines) {
                if (!line.trim()) continue;

                let response;

                try {
                    response = JSON.parse(line);
                } catch {
                    console.log("Invalid O4 response:", line);
                    continue;
                }

                if (response.type === 4) {
                    console.log(
                        "O4 CHANNEL LIST RESPONSE:",
                        JSON.stringify(response)
                    );

                    if (ws.readyState === WebSocket.OPEN) {
                        ws.send(line);
                        ws.send(JSON.stringify({
                            type: "channels",
                            channels: response.channels || []
                        }));
                    }
                } else if (ws.readyState === WebSocket.OPEN) {
                    ws.send(line);
                }
            }
        });
        

        connection.on("error", (err) => {
            console.error("O4 TCP error:", err.message);

            if (tcp === connection && ws.readyState === WebSocket.OPEN) {
                ws.send(JSON.stringify({
                    type: -1,
                    message: "Could not connect to O4 server."
                }));
                ws.close();
            }
        });

        connection.on("close", () => {
            if (tcp === connection && ws.readyState === WebSocket.OPEN) {
                ws.close();
            }
        });
    }

    ws.on("message", (data) => {
        let message;

        try {
            message = JSON.parse(data.toString());
        } catch {
            return;
        }

        if (!initialized) {
            if (message.type !== "init") return;

            username = String(message.nick || "").trim();
            const channel = String(message.channel || "main").trim();

            if (username.length < 1 || username.length > 20 ||
                channel.length < 1 || channel.length > 15) {
                ws.send(JSON.stringify({
                    type: -1,
                    message: "Invalid username or channel."
                }));
                ws.close();
                return;
            }

            initialized = true;

            connectToChannel(channel);
            return;
        }

        // Switch to another channel without closing the browser connection.
        if (message.type === "switch") {
            const channel = String(message.channel || "").trim();

            if (channel.length < 1 || channel.length > 15) {
                ws.send(JSON.stringify({
                    type: -1,
                    message: "Invalid channel name."
                }));
                return;
            }
      
            connectToChannel(channel);
            return;
        }

        // Forward every supported O4 client protocol message to the TCP server.
        // -1 and 0 are server-only response types.
        const supportedProtocolTypes = new Set([1, 2, 3, 4, 5]);
        if (
            supportedProtocolTypes.has(message.type) &&
            tcp &&
            tcp.writable
        ) {
            tcp.write(JSON.stringify(message) + "\n");
        }
    });

    ws.on("close", () => {
        if (tcp) tcp.destroy();
    });
});

server.listen(PORT, "0.0.0.0", () => {
    console.log(`O4 Web bridge listening on port ${PORT}`);

});
