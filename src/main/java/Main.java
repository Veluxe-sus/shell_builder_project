
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;
import java.util.Set;

public class Main {

    private static final Set<String> BUILTINS
            = Set.of("echo", "exit", "type", "pwd", "cd");
    private static File currentDirectory = new File(System.getProperty("user.dir"));

    public static void main(String[] args) {

        Scanner scanner = new Scanner(System.in);

        while (true) {
            System.out.print("$ ");

            String input = scanner.nextLine();

            if (input.isEmpty()) {
                continue;
            }

            String[] parts = parseInput(input);

            String command = parts[0];
            String arguments = parts.length > 1
                    ? String.join(" ", Arrays.copyOfRange(parts, 1, parts.length))
                    : "";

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

                case "pwd":
                    handlePwd(arguments);
                    break;
                case "cd":

                    handleCd(arguments);
                    break;
                default:
                    runExternalCommand(parts);
            }
        }
    }

    private static void handleExit(String arguments) {

        System.exit(0);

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

    private static void runExternalCommand(String[] parts) {

        String executablePath = findExecutable(parts[0]);

        if (executablePath == null) {
            System.out.println(parts[0] + ": command not found");
            return;
        }

        try {

            ProcessBuilder processBuilder
                    = new ProcessBuilder(parts);

            Process process = processBuilder.start();

            process.getInputStream()
                    .transferTo(System.out);

            process.getErrorStream()
                    .transferTo(System.err);

            process.waitFor();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void handlePwd(String arguments) {
        System.out.println(currentDirectory.getAbsolutePath());
    }

    private static void handleCd(String arguments) {

        File newDir;
        if (arguments.equals("~")) {

            String home = System.getenv("HOME");
            newDir = new File(home);
        } else if (arguments.startsWith("/")) {
            // Absolute path
            newDir = new File(arguments);
        } else {
            // Relative path
            newDir = new File(currentDirectory, arguments);
        }

        try {
            newDir = newDir.getCanonicalFile();

            if (!newDir.exists() || !newDir.isDirectory()) {
                System.out.println(
                        "cd: " + arguments
                        + ": No such file or directory"
                );
                return;
            }

            currentDirectory = newDir;

        } catch (IOException e) {
            System.out.println(
                    "cd: " + arguments
                    + ": No such file or directory"
            );
        }
    }

    private static String[] parseInput(String input) {

        List<String> tokens = new ArrayList<>();

        StringBuilder current = new StringBuilder();

        boolean inSingleQuotes = false;
        boolean inDoubleQuotes = false;
        boolean escaping = false;

        for (int i = 0; i < input.length(); i++) {

            char ch = input.charAt(i);

            if (escaping) {

                current.append(ch);

                escaping = false;

                continue;
            }

            if (ch == '\\'
                    && !inSingleQuotes
                    && !inDoubleQuotes) {

                escaping = true;

                continue;
            }

            if (ch == '\''
                    && !inDoubleQuotes) {

                inSingleQuotes = !inSingleQuotes;

            } else if (ch == '"'
                    && !inSingleQuotes) {

                inDoubleQuotes = !inDoubleQuotes;

            } else if (Character.isWhitespace(ch)
                    && !inSingleQuotes
                    && !inDoubleQuotes) {

                if (current.length() > 0) {

                    tokens.add(current.toString());

                    current.setLength(0);
                }

            } else {

                current.append(ch);
            }
        }

        if (current.length() > 0) {

            tokens.add(current.toString());
        }

        return tokens.toArray(new String[0]);
    }
}
