package oy.tol.chatserver;

import java.util.ArrayList;
import java.util.List;
import java.time.Instant;

import oy.tol.chat.ChangeTopicMessage;
import oy.tol.chat.ErrorMessage;
import oy.tol.chat.Message;
import oy.tol.chat.ChatMessage;

public class Channel {
	private String name = "";
	private String topic = "";
	private List<ChatServerSession> sessions;
	private boolean isPermanent = false;
	private final List<TimedChatMessage> chatHistory = new ArrayList<>();
	private static final long HISTORY_DURATION_SECONDS = 20 * 60;

	private static class TimedChatMessage {
		private final ChatMessage message;
		private final Instant storedAt;

		private TimedChatMessage(ChatMessage message) {
			this.message = message;
			this.storedAt = Instant.now();
		}
	}

	public Channel(String name) {
		this.name = name;
		topic = "No topic";
		sessions = new ArrayList<>();
	}

	public Channel(String name, boolean isPermanent) {
		this.name = name;
		topic = "No topic";
		this.isPermanent = isPermanent;
		sessions = new ArrayList<>();
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public synchronized String getTopic() {
		return topic;
	}

	public synchronized void setTopic(String topic) {
		this.topic = topic;
		ChangeTopicMessage topicChanged = new ChangeTopicMessage(topic);
		relayMessage(null, topicChanged);
	}

	public synchronized List<String> getUsers() {
		return sessions.stream().map(ChatServerSession::userName).toList();
	}

	public synchronized boolean hasUserName(String userName, ChatServerSession excludedSession) {
		for (ChatServerSession session : sessions) {
			if (session != excludedSession
					&& session.userName().equalsIgnoreCase(userName)) {
				return true;
			}
		}
		return false;
	}

	public boolean isPermanent() {
		return isPermanent;
	}
	
	public synchronized void add(ChatServerSession session) {
		sessions.add(session);
	}

	public synchronized void remove(ChatServerSession session) {
		sessions.remove(session);
	}

	public synchronized boolean hasSessions() {
		return !sessions.isEmpty();
	}

	public synchronized int sessionCount() {
		return sessions.size();
	}

	public synchronized void removeExpiredMessages() {
		Instant expiration = Instant.now().minusSeconds(HISTORY_DURATION_SECONDS);
		chatHistory.removeIf(item -> item.storedAt.isBefore(expiration));
	}

	public synchronized void replayChatHistory(ChatServerSession session) {
		removeExpiredMessages();
		for (TimedChatMessage item : chatHistory) {
			session.write(item.message);
		}
	}

	public synchronized void relayMessage(ChatServerSession fromSession, Message message) {
		System.out.println("Relaying msg to " + sessions.size() + " clients");
		if (message instanceof ChatMessage) {
			removeExpiredMessages();
			chatHistory.add(new TimedChatMessage((ChatMessage) message));
		}
		sessions.forEach( session -> {
			if (session != fromSession) {
				session.write(message);
			}
		});	
	}

	public boolean relayPrivateMessage(ChatServerSession fromSession, ChatMessage message) {
		for (ChatServerSession session : sessions) {
			if (session != fromSession && message.directMessageRecipient().equals(session.userName())) {
				session.write(message);
				return true;
			}
		}
		return false;
	}

	public synchronized void closeAllSessions(String message) {
		ErrorMessage msg = new ErrorMessage(message, true);
		sessions.forEach( session -> {			
			session.write(msg);
			session.setChannel(null);
			session.close();
		});
		sessions.clear();
	}

	@Override
	public String toString() {
		StringBuilder builder = new StringBuilder();
		builder.append("Channel: ");
		builder.append(name);
		builder.append(" with topic: \"");
		builder.append(topic);
		builder.append("\" has ");
		builder.append(sessions.size());
		builder.append(" users");
		return builder.toString();
	}

}
