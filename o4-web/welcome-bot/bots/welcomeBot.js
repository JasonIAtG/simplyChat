
const net = require("net");
const crypto = require("crypto");

const HOST = process.env.O4_HOST || "localhost";
const PORT = Number(process.env.O4_PORT || 10000);

const BOT_NAME = "WelcomeBot";

function startWelcomeBot() {
    let socket;
    let buffer = "";
    let reconnectTimer;

    function connect() {
        console.log("[WelcomeBot] Connecting...");

        socket = net.createConnection({
            host: HOST,
            port: PORT
        });

        socket.setEncoding("utf8");

        socket.on("connect", () => {
            console.log("[WelcomeBot] Connected!");

            socket.write(JSON.stringify({
                type: 2,
                channel: "main",
                nick: BOT_NAME
            }) + "\n");
        });

        socket.on("data", (data) => {
            buffer += data;

            const lines = buffer.split("\n");
            buffer = lines.pop();

            for (const line of lines) {
                if (!line.trim()) continue;

                try {
                    const message = JSON.parse(line);

                    if (message.type !== 1) continue;

                    const user = message.user;
                    const text = message.message;

                    if (!user || user === BOT_NAME) continue;

                    // Only react to actual channel join announcements.
                    if (text !== `${user} joined the channel`) {
                        continue;
                    }

                    console.log(`[WelcomeBot] ${user} joined main`);

                    socket.write(JSON.stringify({
                        type: 1,
                        id: crypto.randomUUID(),
                        message: `Welcome to the main channel of ChitChat ${user}`,
                        user: BOT_NAME,
                        directMessageTo: user,
                        sent: Date.now()
                    }) + "\n");

                } catch (error) {
                    console.error("[WelcomeBot] Invalid message:", error.message);
                }
            }
        });

        socket.on("error", (error) => {
            console.error("[WelcomeBot] Error:", error.message);
        });

        socket.on("close", () => {
            console.log("[WelcomeBot] Disconnected. Reconnecting...");

            clearTimeout(reconnectTimer);
            reconnectTimer = setTimeout(connect, 5000);
        });
    }

    connect();
}

startWelcomeBot();
