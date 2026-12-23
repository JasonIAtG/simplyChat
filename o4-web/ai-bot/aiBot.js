
const net = require("net");
const crypto = require("crypto");

const HOST = process.env.O4_HOST || "localhost";
const PORT = Number(process.env.O4_PORT || 10000);

const GROQ_API_KEY = process.env.GROQ_API_KEY;
const GROQ_MODEL =
    process.env.GROQ_MODEL || "openai/gpt-oss-120b";

const BOT_NAME = "O4AIBot";
const CHANNEL = "AIBot";

if (!GROQ_API_KEY) {
    console.error("[AIBot] Missing GROQ_API_KEY environment variable.");
    process.exit(1);
}

let socket;
let reconnectTimer;
let reconnectDelay = 5000;
let buffer = "";
let processing = Promise.resolve();

const conversationHistory = [];

function systemPrompt(isPrivate) {
    return `
You are O4 Chat's AI assistant.
You are friendly, helpful, and concise.
${isPrivate ? "You are chatting privately with a user." : "You are chatting with users in the O4 Chat AIBot channel."}
Answer questions clearly and naturally.
`;
}

function isSystemMessage(message) {
    const text = message.message || "";
    const user = message.user || "";

    return (
        text === `${user} joined the channel` ||
        text === `${user} left the channel`
    );
}

async function askGroq(user, text, history, isPrivate) {
    history.push({
        role: "user",
        content: `${user}: ${text}`
    });

    // Keep the conversation history reasonably small.
    while (history.length > 20) {
        history.shift();
    }

    const response = await fetch(
        "https://api.groq.com/openai/v1/chat/completions",
        {
            method: "POST",
            headers: {
                "Authorization": `Bearer ${GROQ_API_KEY}`,
                "Content-Type": "application/json"
            },
            body: JSON.stringify({
                model: GROQ_MODEL,
                messages: [
                    { role: "system", content: systemPrompt(isPrivate) },
                    ...history
                ],
                temperature: 0.7,
                max_tokens: 500
            })
        }
    );

    if (!response.ok) {
        const errorText = await response.text();
        throw new Error(
            `Groq API error ${response.status}: ${errorText}`
        );
    }

    const data = await response.json();
    const answer = data.choices?.[0]?.message?.content?.trim();

    if (!answer) {
        throw new Error("Groq returned an empty response.");
    }

    history.push({
        role: "assistant",
        content: answer
    });

    return answer;
}

function sendMessage(text, recipient = null) {
    if (!socket || socket.destroyed) {
        console.error("[AIBot] Cannot send: not connected.");
        return;
    }

    const message = {
        type: 1,
        id: crypto.randomUUID(),
        message: text,
        user: BOT_NAME,
        sent: Date.now()
    };

    if (recipient) {
        message.directMessageTo = recipient;
    }

    socket.write(JSON.stringify(message) + "\n");
}

async function handleMessage(message) {
    if (message.type !== 1) return;

    const user = message.user;
    const text = message.message;
    const isPrivate = Boolean(message.directMessageTo);

    if (!user || !text) return;
    if (user === BOT_NAME) return;
    if (isPrivate && message.directMessageTo !== BOT_NAME) return;
    if (!isPrivate && isSystemMessage(message)) return;

    if (isPrivate) {
        console.log(`[AIBot] Private message from ${user}.`);
    } else {
        console.log(`[AIBot] ${user}: ${text}`);
    }

    try {
        const answer = await askGroq(user, text, isPrivate ? [] : conversationHistory, isPrivate);

        console.log("[AIBot] Sending AI response.");

        sendMessage(answer, isPrivate ? user : null);
    } catch (error) {
        console.error("[AIBot] AI error:", error.message);
        sendMessage(
            "Sorry, I couldn't generate a response right now. Please try again.",
            isPrivate ? user : null
        );
    }
}

function connect() {
    console.log(`[AIBot] Connecting to ${HOST}:${PORT}...`);

    buffer = "";

    socket = net.createConnection({
        host: HOST,
        port: PORT
    });

    socket.setEncoding("utf8");

    socket.on("connect", () => {
        console.log("[AIBot] Connected!");

        reconnectDelay = 5000;

        socket.write(JSON.stringify({
            type: 2,
            channel: CHANNEL,
            nick: BOT_NAME
        }) + "\n");

        console.log(`[AIBot] Joined channel ${CHANNEL}`);
    });

    socket.on("data", (data) => {
        buffer += data;

        const lines = buffer.split("\n");
        buffer = lines.pop();

        for (const line of lines) {
            if (!line.trim()) continue;

            try {
                const message = JSON.parse(line);

                // Process messages in order.
                processing = processing
                    .then(() => handleMessage(message))
                    .catch(error => {
                        console.error("[AIBot] Processing error:", error);
                    });

            } catch (error) {
                console.error("[AIBot] Invalid JSON:", error.message);
            }
        }
    });

    socket.on("error", (error) => {
        console.error("[AIBot] Connection error:", error.message);
    });

    socket.on("close", () => {
        console.log("[AIBot] Disconnected. Reconnecting...");

        clearTimeout(reconnectTimer);

        reconnectTimer = setTimeout(connect, reconnectDelay);

        reconnectDelay = Math.min(reconnectDelay * 2, 30000);
    });
}

connect();
