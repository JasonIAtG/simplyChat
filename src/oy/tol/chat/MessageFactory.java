package oy.tol.chat;

import java.util.UUID;

import org.json.JSONArray;
import org.json.JSONObject;

public class MessageFactory {

	private MessageFactory() {
		// Empty
	}

	public static Message fromJSON(JSONObject jsonObject) {
		Message message = null;
		int msgType = jsonObject.getInt("type");
		switch (msgType) {
			case Message.CHAT_MESSAGE: {
				String id = jsonObject.getString("id");
				UUID theID = UUID.fromString(id);
				String userName = jsonObject.getString("user");
				String msg = jsonObject.getString("message");
				Long date = jsonObject.getLong("sent");
				message = new ChatMessage(theID, date, userName, msg);
				if (jsonObject.has("inReplyTo")) {
					String replyID =jsonObject.getString("inReplyTo");
					((ChatMessage)message).setAsReplyTo(UUID.fromString(replyID));
				}
				if (jsonObject.has("directMessageTo")) {
					String recipientNick = jsonObject.getString("directMessageTo");
					((ChatMessage)message).setRecipient(recipientNick);
				}
				break; 
			}

			case Message.JOIN_CHANNEL: {
				String channel = jsonObject.getString("channel");
				String nick = jsonObject.getString("nick");
				message = new JoinMessage(channel, nick);
				break; 
			}

			case Message.LIST_CHANNELS: {
				message = new ListChannelsMessage();
				if (jsonObject.has("channels")) {
					JSONArray channels = jsonObject.getJSONArray("channels");
					for (int index = 0; index < channels.length(); index++) {
						String channel = channels.getString(index);
						((ListChannelsMessage)message).addChannel(channel);
					}	
				}
				break;
			}

			case Message.LIST_USERS: {
				message = new ListUsersMessage();
				if (jsonObject.has("users")) {
					JSONArray users = jsonObject.getJSONArray("users");
					for (int index = 0; index < users.length(); index++) {
						String user = users.getString(index);
						((ListUsersMessage)message).addUser(user);
					}
				}
				break;
			}

			case Message.CHANGE_TOPIC: {
				String topic = jsonObject.getString("topic");
				message = new ChangeTopicMessage(topic);
				break;
			}

			case Message.STATUS_MESSAGE: { 
				String msg = jsonObject.getString("status");
				message = new StatusMessage(msg);
				break; 
			}

			case Message.ERROR_MESSAGE: { 
				String msg = jsonObject.getString("error");
				int requiresClientShutdown = jsonObject.getInt("clientshutdown");
				message = new ErrorMessage(msg, requiresClientShutdown != 0 ? true : false);
				break; 
			}
		}
		return message;
	}

}
