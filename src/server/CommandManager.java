package server;

import server.command.Command;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;


public class CommandManager {
    private static final int MAX_HISTORY = 8;

    private final Map<String, Command> registry = new ConcurrentHashMap<>();
    private final Deque<String> history = new ArrayDeque<>();

    public void register(Command command) {
        registry.put(command.getName(), command);
    }

    public Command getCommand(String name) {
        return registry.get(name);
    }

    public Map<String, Command> getRegistry() {
        return registry;
    }

    public synchronized void addToHistory(String commandName) {
        history.addFirst(commandName);
        if (history.size() > MAX_HISTORY) {
            history.removeLast();
        }
    }

    public synchronized List<String> getHistory() {
        return new ArrayList<>(history);
    }

    public synchronized void clearHistory() {
        history.clear();
    }

    public int getCommandCount() {
        return registry.size();
    }
}
