import java.io.File;
import java.util.Scanner;
import java.util.Set;

public class Main {

    private static final Set<String> BUILTINS =
            Set.of("echo", "exit", "type");

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            System.out.print("$ ");

            String input = scanner.nextLine();

            if (input.isEmpty()) {
                continue;
            }

            String[] parts = input.split(" ", 2);
            String command = parts[0];
            String arguments = parts.length > 1 ? parts[1] : "";

            switch (command) {
                case "exit":
                    handleExit(arguments);
                    break;

                case "echo":
                    handleEcho(arguments);
                    break;

                case "type":
                    handleType(arguments);
                    break;

                default:
                    System.out.println(command + ": command not found");
            }
        }
    }

    private static void handleExit(String arguments) {
        if (arguments.equals("0")) {
            System.exit(0);
        }
    }

    private static void handleEcho(String arguments) {
        System.out.println(arguments);
    }

    private static void handleType(String command) {
        // Check builtins first
        if (BUILTINS.contains(command)) {
            System.out.println(command + " is a shell builtin");
            return;
        }

        // Search PATH for executables
        String executablePath = findExecutable(command);

        if (executablePath != null) {
            System.out.println(command + " is " + executablePath);
        } else {
            System.out.println(command + ": not found");
        }
    }

    private static String findExecutable(String command) {
        String path = System.getenv("PATH");

        if (path == null) {
            return null;
        }

        // CodeCrafters runs on Linux, so PATH is separated by ':'
        String[] directories = path.split(":");

        for (String directory : directories) {
            File file = new File(directory, command);

            if (file.exists() && file.canExecute()) {
                return file.getAbsolutePath();
            }
        }

        return null;
    }
}