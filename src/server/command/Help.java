package server.command;

import server.CommandManager;
import common.Response;

import java.util.Map;

public class Help extends Command {
    private final CommandManager commandManager;

    public Help(CommandManager commandManager) {
        super("help", "Shows information about the commands.", 0);
        this.commandManager = commandManager;
    }

    @Override
    public Response execute(String[] args) {
        try {
            Map<String, Command> registry = commandManager.getRegistry();
            
            if (registry.isEmpty()) {
                return new Response(true, "No commands are currently registered.");
            }

            int maxNameLength = registry.values().stream()
                    .map(Command::getDisplayedName)
                    .mapToInt(String::length)
                    .max()
                    .orElse(10);

            int maxDescLength = registry.values().stream()
                    .map(Command::getDescription)
                    .mapToInt(String::length)
                    .max().orElse(10);

            int argColumnWidth = Math.max("Args".length(), 4);

            String border =
                    "+" + "-".repeat(maxNameLength + 2) +
                            "+" + "-".repeat(maxDescLength + 2) +
                            "+" + "-".repeat(argColumnWidth + 2) +
                            "+";

            String header = String.format(
                    "| %-" + maxNameLength + "s | %-" + maxDescLength + "s | %-" + argColumnWidth + "s |",
                    "Command", "Description", "Args");
            
            StringBuilder output = new StringBuilder();
            output.append(border).append("\n");
            output.append(header).append("\n");
            output.append(border).append("\n");

            // Sort commands alphabetically for consistent output
            registry.values().stream()
                    .sorted((c1, c2) -> c1.getName().compareToIgnoreCase(c2.getName()))
                    .forEach(cmd -> {
                        output.append(String.format(
                                "| %-" + maxNameLength + "s | %-" + maxDescLength + "s | %-" + argColumnWidth + "d |\n",
                                cmd.getDisplayedName(),
                                cmd.getDescription(),
                                cmd.getVariableNumber()));
                    });
            
            output.append(border);

            return new Response(true, output.toString());
        } catch (Exception e) {
            return new Response(false, "Error generating help: " + e.getMessage());
        }
    }
}
