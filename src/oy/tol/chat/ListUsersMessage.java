package oy.tol.chat;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

public class ListUsersMessage extends Message {

	private List<String> users;

	public ListUsersMessage() {
		super(Message.LIST_USERS);
		users = new ArrayList<>();
	}

	public List<String> getUsers() {
		return users;
	}

	public void addUser(String user) {
		users.add(user);
	}

	@Override
	public String toJSON() {
		JSONObject object = new JSONObject();
		object.put("type", getType());
		JSONArray array = new JSONArray();
		for (String user : users) {
			array.put(user);
		}
		object.put("users", array);
		return object.toString();
	}
}
