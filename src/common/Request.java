package common;

import java.io.Serializable;

/**
 * Represents a command request that can be sent from client to server
 */
public class Request implements Serializable {
    private final String commandName;
    private final String[] arguments;
    private final Object data;
    private final String username;
    private final String password;

    public Request(String commandName, String[] arguments) {
        this.commandName = commandName;
        this.arguments = arguments;
        this.data = null;
        this.username = null;
        this.password = null;
    }

    public Request(String commandName, String[] arguments, Object data) {
        this.commandName = commandName;
        this.arguments = arguments;
        this.data = data;
        this.username = null;
        this.password = null;
    }

    public Request(String commandName, String[] arguments, Object data, String username, String password) {
        this.commandName = commandName;
        this.arguments = arguments;
        this.data = data;
        this.username = username;
        this.password = password;
    }

    public Request(String commandName, String[] arguments, String username, String password) {
        this.commandName = commandName;
        this.arguments = arguments;
        this.data = null;
        this.username = username;
        this.password = password;
    }

    public String getCommandName() {
        return commandName;
    }

    public String[] getArguments() {
        return arguments;
    }

    public Object getData() {
        return data;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    @Override
    public String toString() {
        return "Request{" +
                "commandName='" + commandName + '\'' +
                ", arguments=" + java.util.Arrays.toString(arguments) +
                ", data=" + data +
                ", username='" + username + '\'' +
                '}';
    }
}