package oy.tol.chatserver;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.json.JSONException;
import org.json.JSONObject;

import oy.tol.chat.ChangeTopicMessage;
import oy.tol.chat.ChatMessage;
import oy.tol.chat.ErrorMessage;
import oy.tol.chat.JoinMessage;
import oy.tol.chat.ListChannelsMessage;
import oy.tol.chat.ListUsersMessage;
import oy.tol.chat.Message;
import oy.tol.chat.MessageFactory;
import oy.tol.chat.StatusMessage;

public class ChatServerSession implements Runnable {

	enum State {
		UNCONNECTED,
		CONNECTED
	}

	private Socket socket;
	private String nick;
	private State state = State.UNCONNECTED;
	private PrintWriter out;
	private BufferedReader in;
	private int sessionID;
	private boolean running = true;

	private Channel atChannel = null;

	public ChatServerSession(Socket socket, int sessionID) throws IOException {
		this.socket = socket;
		this.sessionID = sessionID;
		state = socket.isConnected() ? State.CONNECTED : State.UNCONNECTED;
		out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
		in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
		new Thread(this).start();
	}

	public void setChannel(Channel channel) {
		if (null != atChannel) {
			StatusMessage leaving = new StatusMessage("You left the channel " + atChannel.getName());
			write(leaving);
			if (!userName().isEmpty()) {
				atChannel.relayMessage(this, new ChatMessage(userName(), String.format("%s left the channel", userName())));
			}
		}
		atChannel = channel;
		if (atChannel != null) {
			JoinMessage arriving = new JoinMessage(atChannel.getName(), userName());
			write(arriving);
			ChangeTopicMessage topicMsg = new ChangeTopicMessage(atChannel.getTopic());
			write(topicMsg);
			List<String> users = atChannel.getUsers();
			StringBuilder builder = new StringBuilder("Currently at channel: ");
			int index = 0;
			for (final String user : users) {
				builder.append(user);
				if (index < users.size() - 1) {
					builder.append(", ");
					index++;
				}
			}
			StatusMessage userStatus = new StatusMessage(builder.toString());
			write(userStatus);
			if (!userName().isEmpty()) {
				atChannel.relayMessage(this, new ChatMessage(userName(), String.format("%s joined the channel", userName())));
			}
		}
	}

	public Channel getChannel() {
		return atChannel;
	}

	public String userName() {
		if (null != nick) {
			return nick;
		}
		return "";
	}

	void setUserName(String nick) {
		this.nick = nick;
	}

	public void close() {
		try {
			System.out.println("Closing a server side session with client");
			running = false;
			ChatChannels.getInstance().remove(this);
			state = State.UNCONNECTED;
			nick = null;
			if (null != socket) socket.close();
			if (null != in) in.close();
			if (null != out) out.close();
		} catch (IOException e) {
			System.out.println("Closing a session: " + e.getLocalizedMessage());
		} finally {
			socket = null;
			in = null;
			out = null;
		}
	}

	@Override
	public void run() {
		System.out.println("ServerSession thread started");
		while (running && null != socket) {
			// Read data from socket
			System.out.println("Receiving data...");
			try {
				String data;
				while ((data = in.readLine()) != null) {
					handleMessage(data);
				}
			} catch (EOFException e) {
				System.out.println("ChatSession: EOFException");
			} catch (IOException e) {
				System.out.println("ChatSession: IOException");
			} finally {
				System.out.println("In session finally...");
				close();
			}
		}
		System.out.println("Session run loop finished, client disconnected");
	}

	public void write(Message msg) {
		write(msg.toJSON());
	}

	private void write(String message) {
		if (state == State.CONNECTED) {
			// System.out.println("DEBUG OUT: " + message);
			out.write(message + "\n");
			out.flush();
		}
	}

	private void handleMessage(String data) throws IOException {
		System.out.println("DEBUG IN: " + data);
		try {
			JSONObject jsonObject = new JSONObject(data);
			Message msg = MessageFactory.fromJSON(jsonObject);
			if (null == msg) {
				ErrorMessage error = new ErrorMessage("Unknown message type from client");
				write(error);
				return;
			}
			int msgType = msg.getType();
			switch (msgType) {
				case Message.CHAT_MESSAGE:
					handleChatMessage((ChatMessage)msg);
					break;

				case Message.JOIN_CHANNEL:
					handleJoinChannelMessage((JoinMessage) msg);
					break;

				case Message.LIST_CHANNELS: 
					handleListChannelsMessage((ListChannelsMessage)msg);
					break;

				case Message.LIST_USERS:
					handleListUsersMessage((ListUsersMessage)msg);
					break;

				case Message.CHANGE_TOPIC:
					handleChangeChannelTopicMessage((ChangeTopicMessage) msg);
					break;

				default: // Clients cannot send other message types.
					ErrorMessage errorMsg = new ErrorMessage("Invalid message from client, not handled");
					write(errorMsg);
					break;
			}
		} catch (JSONException e) {
			e.printStackTrace();
			ErrorMessage errorMsg = new ErrorMessage("Invalid JSON message from client");
			write(errorMsg);
		}
	}

	private void handleListChannelsMessage(ListChannelsMessage msg) {
		List<String> channelNames = ChatChannels.getInstance().listChannels();
		ListChannelsMessage listMessage = new ListChannelsMessage();
		for (String name : channelNames) {
			listMessage.addChannel(name);
		}
		write(listMessage);
	}

	private void handleListUsersMessage(ListUsersMessage msg) {
		ListUsersMessage listMessage = new ListUsersMessage();
		for (String userName : ChatChannels.getInstance().listActiveUsers()) {
			listMessage.addUser(userName);
		}
		write(listMessage);
	}

	private void handleChangeChannelTopicMessage(ChangeTopicMessage msg) {
		if (atChannel == null) {
			ErrorMessage errorMsg = new ErrorMessage("Must not send topic change messages before joining a channel");
			write(errorMsg);
			return;
		}
		String newTopic = msg.getTopic();
		System.out.println("Received topic change msg to " + newTopic);
		ChatChannels.getInstance().changeTopic(this, newTopic);
	}

	private void handleJoinChannelMessage(JoinMessage msg) {
		String channel = msg.getChannel();
		String requestedNick = msg.getNick();
		if (channel == null || channel.isEmpty() || channel.length() > 15) {
			write(new ErrorMessage("Channel name must contain 1-15 characters"));
			return;
		}
		if (!ChatChannels.getInstance().trySetUserName(this, requestedNick)) {
			return;
		}
		System.out.println("Received channel change msg to " + channel);
		ChatChannels.getInstance().move(this, channel);
	}

	private void handleChatMessage(ChatMessage msg) {
		if (null != atChannel) {
			if (nick == null || !nick.equals(msg.getNick())) {
				if (!ChatChannels.getInstance().trySetUserName(this, msg.getNick())) {
					return;
				}
			}
			if (msg.isDirectMessage()) {
				ChatChannels.getInstance().relayPrivateMessage(this, msg);
			} else {
				atChannel.relayMessage(this, msg);
			}
		} else {
			ErrorMessage errorMsg = new ErrorMessage("Must not send chat messages before joining a channel");
			write(errorMsg);
			System.out.println("Channel for session is null so cannot relay messages to other sessions");
		}
	}
}
