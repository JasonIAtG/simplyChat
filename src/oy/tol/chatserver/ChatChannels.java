package oy.tol.chatserver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import oy.tol.chat.ChatMessage;

public class ChatChannels {

	private 	Map<String, Channel> channels;
	private List<ChatServerSession> clientsInVoidChannel;
	private final Map<String, ChatServerSession> activeUsers;
	private final ScheduledExecutorService messageCleaner; // Executor for cleaning up expired messages from channels

	private static ChatChannels instance = null;
	
	public static synchronized ChatChannels getInstance() {
		if (null == instance) {
			instance = new ChatChannels();
		}
		return instance;
	}

	private ChatChannels() {
		channels = new HashMap<>();
		clientsInVoidChannel = new ArrayList<>();
		activeUsers = new HashMap<>();
		messageCleaner = Executors.newSingleThreadScheduledExecutor();
		messageCleaner.scheduleAtFixedRate(   //starts the cleanup task to remove expired messages from channels every minute
			this::removeExpiredChannelMessages,
			1,
			1,
			TimeUnit.MINUTES);
		Channel main = new Channel("main", true);
		main.setTopic("Everything under the sun and moon");
		channels.put(main.getName(), main);
	}

	public synchronized void addNewSessionToVoidChannel(ChatServerSession newSession) {
		newSession.setChannel(null);
		clientsInVoidChannel.add(newSession);
//		Channel main = channels.get("main");
//		main.add(newSession);
//		newSession.setChannel(main);
		System.out.println(this);
	}

	public synchronized void addNewSessionToChannel(ChatServerSession newSession, String toChannel) {
		Channel channel = channels.get(toChannel);
		if (null != channel) {
			channel.add(newSession);
			newSession.setChannel(channel);
			channel.replayChatHistory(newSession);
		} else {
			Channel newChannel = new Channel(toChannel);
			newChannel.add(newSession);
			newSession.setChannel(newChannel);
			channels.put(toChannel, newChannel);
			newChannel.replayChatHistory(newSession);
		}
		System.out.println(this);
	}

	public synchronized void addNewSessionToChannel(ChatServerSession newSession, String toChannel, String topic) {
		addNewSessionToChannel(newSession, toChannel);
		Channel channel = channels.get(toChannel);
		channel.setTopic(topic);
		System.out.println(this);
	}


	public synchronized void remove(ChatServerSession session) {
		removeActiveUser(session);
		clientsInVoidChannel.remove(session);
		Channel channel = session.getChannel();
		if (null != channel) {
			channel.remove(session);
			session.setChannel(null);
			if (!channel.hasSessions() && !channel.isPermanent()) {
				channels.remove(channel.getName());
				System.out.println("Last user left from channel so it was closed");
			}
		}
	}

	private void leaveChannel(ChatServerSession session) {
		clientsInVoidChannel.remove(session);
		Channel channel = session.getChannel();
		if (channel != null) {
			channel.remove(session);
			session.setChannel(null);
			if (!channel.hasSessions() && !channel.isPermanent()) {
				channels.remove(channel.getName());
				System.out.println("Last user left from channel so it was closed");
			}
		}
	}

	public synchronized void removeAndClose(ChatServerSession session) {
		removeActiveUser(session);
		clientsInVoidChannel.remove(session);
		Channel channel = session.getChannel();
		if (null != channel) {
			channel.remove(session);
			session.setChannel(null);
			session.close();
			if (!channel.hasSessions() && !channel.isPermanent()) {
				channels.remove(channel.getName());
				System.out.println("Last user left from channel so it was closed");
			}
		}
		System.out.println(this);
	}

	public synchronized void move(ChatServerSession session, String toChannel) {
		if (session.getChannel() != null) {
			if (session.getChannel().getName().equals(toChannel)) {
				return;
			}
			leaveChannel(session);
		} else {
			// Session is not yet on any channel, check out if it is in void channel
			// and move it to the specified channel
			for (ChatServerSession voidSession : clientsInVoidChannel) {
				if (voidSession.equals(session)) {
					clientsInVoidChannel.remove(session);
					break;
				}
			}
		}
		addNewSessionToChannel(session, toChannel);
		System.out.println(this);
	}

	public synchronized boolean trySetUserName(ChatServerSession session, String userName) {
		if (userName == null || userName.isEmpty() || userName.length() > 20) {
			session.write(new oy.tol.chat.ErrorMessage(
				"Username must contain 1-20 characters"));
			return false;
		}

		String normalizedUserName = userName.toLowerCase(Locale.ROOT);
		ChatServerSession existingSession = activeUsers.get(normalizedUserName);
		if (existingSession != null && existingSession != session) {
			session.write(new oy.tol.chat.ErrorMessage(
				"Username is already in use"));
			return false;
		}

		String oldUserName = session.userName();
		if (!oldUserName.isEmpty()) {
			activeUsers.remove(oldUserName.toLowerCase(Locale.ROOT));
		}
		session.setUserName(userName);
		activeUsers.put(normalizedUserName, session);
		return true;
	}

	private void removeActiveUser(ChatServerSession session) {
		String userName = session.userName();
		if (!userName.isEmpty()) {
			activeUsers.remove(userName.toLowerCase(Locale.ROOT));
		}
	}

	public synchronized List<String> listActiveUsers() {
		List<String> users = new ArrayList<>();
		for (ChatServerSession session : activeUsers.values()) {
			users.add(session.userName());
		}
		users.sort(String.CASE_INSENSITIVE_ORDER);
		return users;
	}

	public synchronized void changeTopic(ChatServerSession session, String topic) {
		Channel channel = session.getChannel();
		if (null != channel) {
			channel.setTopic(topic);
		}
	}

	public synchronized List<String> listChannels() {
		List<String> channelNames = new ArrayList<>();
		channels.forEach( (name, channel) -> {
			channelNames.add(name + " (" + channel.sessionCount() + ")");
		});
		return channelNames;
	}

	public synchronized void relayPrivateMessage(ChatServerSession session, ChatMessage message) {
		if (!message.isDirectMessage()) {
			return;
		}
		channels.forEach( (name, channel) -> {
			if (channel.relayPrivateMessage(session, message)) {
				return;
			}
		});
	}

	private synchronized void removeExpiredChannelMessages() {
		for (Channel channel : channels.values()) {
			channel.removeExpiredMessages();
		}
	}

	public synchronized void closeAll(String message) {
		channels.forEach( (name, channel) -> {
			channel.closeAllSessions(message);
		});
		clientsInVoidChannel.clear();
		activeUsers.clear();
		messageCleaner.shutdownNow();
	}

	@Override 
	public String toString() {
		StringBuilder builder = new StringBuilder();
		builder.append("---------------------\nServer has ");
		builder.append(channels.size());
		builder.append(" channels currently:\n");
		channels.forEach( (name, channel) -> {
			builder.append(channel.toString());
			builder.append("\n");
		});
		builder.append("Users not joined in any channel (in \"void\" channel):\n");
		clientsInVoidChannel.forEach( (session) -> {
			builder.append(session.userName());
			builder.append("\n");
		});
		builder.append("---------------------\n");
		return builder.toString();
	}

	public void createBotChannel(String botChannelName) {
		Channel channel = channels.get(botChannelName);
		if (null == channel) {
			Channel newChannel = new BotChannel(botChannelName);
			channels.put(botChannelName, newChannel);
		}
	}
}
