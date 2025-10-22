package server.command;

import server.CommandManager;
import common.Response;

import java.util.ArrayList;
import java.util.List;

public class History extends Command {

    private final CommandManager commandManager;

    public History(CommandManager commandManager) {
        super("history", "Shows 8 last executed commands.", 0);
        this.commandManager = commandManager;
    }

    @Override
    public Response execute(String[] args) {
        try {
            List<String> historyList = new ArrayList<>(commandManager.getHistory());
            
            if (historyList.isEmpty()) {
                return new Response(true, "No commands in history.");
            }
            
            // Get up to 8 most recent commands
            int maxItems = Math.min(8, historyList.size());
            List<String> recentCommands = historyList.subList(0, maxItems);
            
            StringBuilder output = new StringBuilder("Command history (most recent first):\n");
            for (int i = 0; i < recentCommands.size(); i++) {
                output.append(String.format("%d. %s\n", i + 1, recentCommands.get(i)));
            }
            
            return new Response(true, output.toString().trim());
        } catch (Exception e) {
            return new Response(false, "Error retrieving command history: " + e.getMessage());
        }
    }
}
