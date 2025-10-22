package server;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import server.command.Command;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages command registration and execution history
 * Thread-safe implementation for multi-threaded server environment
 */
public class CommandManager {
    private static final Logger logger = LogManager.getLogger(CommandManager.class);
    private static final int MAX_HISTORY_SIZE = 8;
    
    private final Map<String, Command> registry = new ConcurrentHashMap<>();
    private final ArrayDeque<String> history = new ArrayDeque<>();
    private final Object historyLock = new Object();

    /**
     * Registers a command with validation and logging
     */
    public void register(Command command) {
        if (command == null) {
            logger.warn("Attempted to register null command");
            return;
        }
        
        String commandName = command.getName();
        if (commandName == null || commandName.trim().isEmpty()) {
            logger.warn("Attempted to register command with null or empty name");
            return;
        }
        
        commandName = commandName.trim().toLowerCase();
        
        if (registry.containsKey(commandName)) {
            logger.warn("Command '{}' is already registered, overwriting", commandName);
        }
        
        registry.put(commandName, command);
        logger.info("Registered command: {}", commandName);
    }

    /**
     * Gets command by name with case-insensitive lookup
     */
    public Command getCommand(String commandName) {
        if (commandName == null || commandName.trim().isEmpty()) {
            return null;
        }
        return registry.get(commandName.trim().toLowerCase());
    }

    /**
     * Returns unmodifiable view of the registry for safety
     */
    public Map<String, Command> getRegistry() {
        return Collections.unmodifiableMap(registry);
    }

    /**
     * Thread-safe access to command history
     */
    public ArrayDeque<String> getHistory() {
        synchronized (historyLock) {
            return new ArrayDeque<>(history);
        }
    }

    /**
     * Adds command to history with size limit and thread safety
     */
    public void addToHistory(String commandName) {
        if (commandName == null || commandName.trim().isEmpty()) {
            return;
        }
        
        synchronized (historyLock) {
            history.addFirst(commandName.trim());
            
            // Maintain history size limit
            if (history.size() > MAX_HISTORY_SIZE) {
                history.removeLast();
                logger.debug("History size limit reached, removed oldest entry");
            }
        }
        
        logger.debug("Added '{}' to command history", commandName);
    }

    /**
     * Checks if a command is registered
     */
    public boolean hasCommand(String commandName) {
        if (commandName == null || commandName.trim().isEmpty()) {
            return false;
        }
        return registry.containsKey(commandName.trim().toLowerCase());
    }

    /**
     * Gets the number of registered commands
     */
    public int getCommandCount() {
        return registry.size();
    }

    /**
     * Clears command history
     */
    public void clearHistory() {
        synchronized (historyLock) {
            history.clear();
        }
        logger.info("Command history cleared");
    }

    /**
     * Gets command statistics for monitoring
     */
    public String getStats() {
        synchronized (historyLock) {
            return String.format("Registered commands: %d, History entries: %d", 
                               registry.size(), history.size());
        }
    }
}
