
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Scanner;
import java.util.Set;

public class Main {

    private static final Set<String> BUILTINS
            = Set.of("echo", "exit", "type", "pwd", "cd", "jobs");
    private static File currentDirectory = new File(System.getProperty("user.dir"));

    private static class Redirection {

        String stdoutFile;
        String stderrFile;

        boolean appendStdout;
        boolean appendStderr;
    }

    private static class Job {

        int id;
        Process process;
        String command;

        boolean doneReported = false;

        Job(int id,
                Process process,
                String command) {

            this.id = id;
            this.process = process;
            this.command = command;
        }
    }
    private static final List<Job> jobs = new ArrayList<>();

    private static int nextJobId = 1;

    private static void updateJobs() {

        Iterator<Job> iterator = jobs.iterator();

        while (iterator.hasNext()) {

            Job job = iterator.next();

            if (!job.process.isAlive()) {

                iterator.remove();
            }
        }

    }

    private static void reapCompletedJobs() {

        List<Job> jobsToRemove = new ArrayList<>();

        int n = jobs.size();

        for (int i = 0; i < n; i++) {

            Job job = jobs.get(i);

            if (!job.process.isAlive()) {

                char marker = ' ';

                if (i == n - 1) {

                    marker = '+';

                } else if (i == n - 2) {

                    marker = '-';
                }

                System.out.printf(
                        "[%d]%c  %-24s%s%n",
                        job.id,
                        marker,
                        "Done",
                        job.command
                );

                jobsToRemove.add(job);
            }
        }

        jobs.removeAll(jobsToRemove);
    }

    private static int getNextJobId() {
        int id = 1;
        while (true) {
            boolean isUsed = false;
            for (Job job : jobs) {
                if (job.id == id) {
                    isUsed = true;
                    break;
                }
            }

            if (!isUsed) {
                return id;
            }
            id++;
        }
    }

    private static char getMarker(Job job) {

        if (jobs.isEmpty()) {
            return ' ';
        }

        int largestId = -1;
        int secondLargestId = -1;

        for (Job j : jobs) {

            if (j.id > largestId) {

                secondLargestId = largestId;
                largestId = j.id;

            } else if (j.id > secondLargestId) {

                secondLargestId = j.id;
            }
        }

        if (job.id == largestId) {
            return '+';
        }

        if (job.id == secondLargestId) {
            return '-';
        }

        return ' ';
    }

    public static void main(String[] args) {

        Scanner scanner = new Scanner(System.in);

        while (true) {
            reapCompletedJobs();
            System.out.print("$ ");

            String input = scanner.nextLine();

            if (input.isEmpty()) {
                continue;
            }

            String[] parts = parseInput(input);
            // Extract background operator first
            boolean background = false;
            if (parts.length > 0 && parts[parts.length - 1].equals("&")) {
                background = true;
                parts = Arrays.copyOf(parts, parts.length - 1);
            }

            // --- NEW PIPELINE DETECTION LOGIC ---
            List<List<String>> pipelineStages = new ArrayList<>();
            List<String> currentStage = new ArrayList<>();

            for (String part : parts) {
                if (part.equals("|")) {
                    pipelineStages.add(currentStage);
                    currentStage = new ArrayList<>();
                } else {
                    currentStage.add(part);
                }
            }
            pipelineStages.add(currentStage);

            // If a pipe is detected, route to the pipeline handler
            if (pipelineStages.size() > 1) {
                runPipeline(pipelineStages, background);
                continue; // Skip the rest of the loop for single commands
            }
            // --- END NEW PIPELINE DETECTION LOGIC ---

            // ... your existing Redirection code starts here ...
            List<String> commandParts = new ArrayList<>();

            Redirection redirection = new Redirection();

            for (int i = 0; i < parts.length; i++) {

                switch (parts[i]) {

                    case ">":
                    case "1>":
                        redirection.stdoutFile = parts[++i];
                        redirection.appendStdout = false;
                        break;

                    case ">>":
                    case "1>>":
                        redirection.stdoutFile = parts[++i];
                        redirection.appendStdout = true;
                        break;

                    case "2>":
                        redirection.stderrFile = parts[++i];
                        redirection.appendStderr = false;
                        break;

                    case "2>>":
                        redirection.stderrFile = parts[++i];
                        redirection.appendStderr = true;
                        break;

                    default:
                        commandParts.add(parts[i]);
                }
            }

            parts = commandParts.toArray(new String[0]);

            if (parts.length > 0
                    && parts[parts.length - 1].equals("&")) {

                background = true;

                parts = Arrays.copyOf(
                        parts,
                        parts.length - 1
                );
            }

            try {

                if (redirection.stdoutFile != null) {

                    new FileOutputStream(
                            redirection.stdoutFile,
                            redirection.appendStdout
                    ).close();
                }

                if (redirection.stderrFile != null) {

                    new FileOutputStream(
                            redirection.stderrFile,
                            redirection.appendStderr
                    ).close();
                }

            } catch (IOException e) {

                e.printStackTrace();
            }

            String command = parts[0];
            String arguments = parts.length > 1
                    ? String.join(" ", Arrays.copyOfRange(parts, 1, parts.length))
                    : "";

            if (BUILTINS.contains(command)) {
                PrintStream targetOut = System.out;
                FileOutputStream fos = null;
                try {
                    if (redirection.stdoutFile != null) {
                        fos = new FileOutputStream(redirection.stdoutFile, redirection.appendStdout);
                        targetOut = new PrintStream(fos);
                    }
                    runBuiltin(command, arguments, targetOut);
                } catch (IOException e) {
                    e.printStackTrace();
                } finally {
                    if (fos != null) {
                        targetOut.flush();
                        try {
                            fos.close();
                        } catch (IOException e) {
                        }
                    }
                }
            } else {
                runExternalCommand(parts, redirection, background);
            }
        }
    }

    private static void handleExit(String arguments) {

        System.exit(0);

    }

    private static void handleEcho(
            String arguments,
            Redirection redirection) {

        try {

            if (redirection.stdoutFile == null) {

                System.out.println(arguments);

            } else {

                try (PrintStream ps
                        = new PrintStream(
                                new FileOutputStream(
                                        redirection.stdoutFile,
                                        redirection.appendStdout))) {

                    ps.println(arguments);
                }
            }

        } catch (IOException e) {

            e.printStackTrace();
        }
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

    private static void runExternalCommand(
            String[] parts,
            Redirection redirection,
            boolean background) {

        String executablePath = findExecutable(parts[0]);

        if (executablePath == null) {
            System.out.println(parts[0] + ": command not found");
            return;
        }

        try {

            ProcessBuilder processBuilder
                    = new ProcessBuilder(parts);

            processBuilder.directory(currentDirectory);

            Process process = processBuilder.start();

            if (!background) {

                // Existing stdout/stderr handling
                if (redirection.stdoutFile == null) {

                    process.getInputStream()
                            .transferTo(System.out);

                } else {

                    try (FileOutputStream fos
                            = new FileOutputStream(
                                    redirection.stdoutFile,
                                    redirection.appendStdout)) {

                        process.getInputStream()
                                .transferTo(fos);
                    }
                }

                if (redirection.stderrFile == null) {

                    process.getErrorStream()
                            .transferTo(System.err);

                } else {

                    try (FileOutputStream fos
                            = new FileOutputStream(
                                    redirection.stderrFile,
                                    redirection.appendStderr)) {

                        process.getErrorStream()
                                .transferTo(fos);
                    }
                }

                process.waitFor();

            } else {

                Job job = new Job(
                        getNextJobId(),
                        process,
                        String.join(" ", parts)
                );

                jobs.add(job);

                System.out.println(
                        "[" + job.id + "] "
                        + process.pid()
                );

                new Thread(() -> {
                    try {
                        process.getInputStream()
                                .transferTo(System.out);
                    } catch (IOException e) {
                    }
                }).start();

                new Thread(() -> {
                    try {
                        process.getErrorStream()
                                .transferTo(System.err);
                    } catch (IOException e) {
                    }
                }).start();
            }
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
        boolean escapingInDoubleQuotes = false;

        for (int i = 0; i < input.length(); i++) {

            char ch = input.charAt(i);

            // Handle escaped characters inside double quotes
            if (escapingInDoubleQuotes) {

                if (ch == '"' || ch == '\\') {

                    current.append(ch);

                } else {

                    // Backslash is literal for all other characters
                    current.append('\\');
                    current.append(ch);
                }

                escapingInDoubleQuotes = false;
                continue;
            }

            // Handle escaped characters outside quotes
            if (escaping) {

                current.append(ch);

                escaping = false;
                continue;
            }

            // Backslashes inside single quotes are literal
            if (inSingleQuotes) {

                if (ch == '\'') {

                    inSingleQuotes = false;

                } else {

                    current.append(ch);
                }

                continue;
            }

            // Handle backslashes inside double quotes
            if (inDoubleQuotes) {

                if (ch == '\\') {

                    escapingInDoubleQuotes = true;

                } else if (ch == '"') {

                    inDoubleQuotes = false;

                } else {

                    current.append(ch);
                }

                continue;
            }

            // Handle backslashes outside quotes
            if (ch == '\\') {

                escaping = true;
                continue;
            }

            // Enter single quote mode
            if (ch == '\'') {

                inSingleQuotes = true;
                continue;
            }

            // Enter double quote mode
            if (ch == '"') {

                inDoubleQuotes = true;
                continue;
            }

            // Split arguments on whitespace
            if (Character.isWhitespace(ch)) {

                if (current.length() > 0) {

                    tokens.add(current.toString());
                    current.setLength(0);
                }

                continue;
            }

            // Normal character
            current.append(ch);
        }

        // Handle trailing escape outside quotes
        if (escaping) {

            current.append('\\');
        }

        // Handle trailing backslash inside double quotes
        if (escapingInDoubleQuotes) {

            current.append('\\');
        }

        // Add the final token
        if (current.length() > 0) {

            tokens.add(current.toString());
        }

        return tokens.toArray(new String[0]);
    }

    private static void handleJobs() {
        for (Job job : jobs) {
            char marker = getMarker(job);

            if (job.process.isAlive()) {
                System.out.printf(
                        "[%d]%c  %-24s%s%n",
                        job.id,
                        marker,
                        "Running",
                        job.command + " &"
                );
            } else {
                // Note: Background jobs that are 'Done' do not typically append the '&' 
                System.out.printf(
                        "[%d]%c  %-24s%s%n",
                        job.id,
                        marker,
                        "Done",
                        job.command
                );
            }
        }

        // Remove completed jobs after printing so they aren't reaped again later
        jobs.removeIf(job -> !job.process.isAlive());
    }

    private static void runPipeline(List<List<String>> pipelineStages, boolean background) {
        boolean hasBuiltin = pipelineStages.stream()
                .anyMatch(stage -> BUILTINS.contains(stage.get(0)));

        if (!hasBuiltin) {
            // Original logic for purely external pipelines
            List<ProcessBuilder> builders = new ArrayList<>();
            for (List<String> stage : pipelineStages) {
                String executablePath = findExecutable(stage.get(0));
                if (executablePath == null) {
                    System.out.println(stage.get(0) + ": command not found");
                    return;
                }
                ProcessBuilder pb = new ProcessBuilder(stage);
                pb.directory(currentDirectory);
                builders.add(pb);
            }
            try {
                List<Process> processes = ProcessBuilder.startPipeline(builders);
                Process lastProcess = processes.get(processes.size() - 1);

                if (!background) {
                    lastProcess.getInputStream().transferTo(System.out);
                    lastProcess.waitFor();
                } else {
                    StringBuilder fullCommand = new StringBuilder();
                    for (int i = 0; i < pipelineStages.size(); i++) {
                        fullCommand.append(String.join(" ", pipelineStages.get(i)));
                        if (i < pipelineStages.size() - 1) {
                            fullCommand.append(" | ");
                        }
                    }
                    Job job = new Job(getNextJobId(), lastProcess, fullCommand.toString());
                    jobs.add(job);
                    System.out.println("[" + job.id + "] " + lastProcess.pid());
                    new Thread(() -> {
                        try {
                            lastProcess.getInputStream().transferTo(System.out);
                        } catch (IOException ignored) {
                        }
                    }).start();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            return;
        }

        // Manual I/O routing for pipelines containing built-ins
        try {
            InputStream currentInput = null;
            List<Process> externalProcesses = new ArrayList<>();

            for (int i = 0; i < pipelineStages.size(); i++) {
                List<String> stage = pipelineStages.get(i);
                String cmd = stage.get(0);
                String arguments = stage.size() > 1 ? String.join(" ", stage.subList(1, stage.size())) : "";
                boolean isLast = (i == pipelineStages.size() - 1);

                if (BUILTINS.contains(cmd)) {
                    // Drain and discard any input piped into built-ins (since they don't read stdin)
                    if (currentInput != null) {
                        InputStream toDrain = currentInput;
                        new Thread(() -> {
                            try {
                                byte[] buf = new byte[8192];
                                while (toDrain.read(buf) != -1) {
                                }
                            } catch (IOException ignored) {
                            }
                        }).start();
                    }

                    // Capture built-in output
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    PrintStream customOut = new PrintStream(baos);

                    runBuiltin(cmd, arguments, customOut);
                    customOut.flush();

                    if (!isLast) {
                        currentInput = new ByteArrayInputStream(baos.toByteArray());
                    } else {
                        System.out.print(baos.toString());
                    }
                } else {
                    // Start external process
                    String executablePath = findExecutable(cmd);
                    if (executablePath == null) {
                        System.out.println(cmd + ": command not found");
                        return;
                    }

                    ProcessBuilder pb = new ProcessBuilder(stage);
                    pb.directory(currentDirectory);
                    Process process = pb.start();
                    externalProcesses.add(process);

                    // Pipe preceding output into this process's stdin
                    if (currentInput != null) {
                        InputStream finalIn = currentInput;
                        OutputStream processStdIn = process.getOutputStream();
                        new Thread(() -> {
                            try {
                                finalIn.transferTo(processStdIn);
                                processStdIn.close();
                            } catch (IOException ignored) {
                            }
                        }).start();
                    } else {
                        process.getOutputStream().close();
                    }

                    if (!isLast) {
                        currentInput = process.getInputStream();
                    } else {
                        process.getInputStream().transferTo(System.out);
                    }
                }
            }

            // Await execution of external commands in the pipeline
            for (Process p : externalProcesses) {
                p.waitFor();
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void runBuiltin(String command, String arguments, PrintStream out) {
        switch (command) {
            case "exit":
                System.exit(0);
                break;
            case "echo":
                out.println(arguments);
                break;
            case "type":
                if (BUILTINS.contains(arguments)) {
                    out.println(arguments + " is a shell builtin");
                } else {
                    String executablePath = findExecutable(arguments);
                    if (executablePath != null) {
                        out.println(arguments + " is " + executablePath);
                    } else {
                        out.println(arguments + ": not found");
                    }
                }
                break;
            case "pwd":
                out.println(currentDirectory.getAbsolutePath());
                break;
            case "cd":
                File newDir;
                if (arguments.equals("~")) {
                    String home = System.getenv("HOME");
                    newDir = new File(home != null ? home : "");
                } else if (arguments.startsWith("/")) {
                    newDir = new File(arguments);
                } else {
                    newDir = new File(currentDirectory, arguments);
                }
                try {
                    newDir = newDir.getCanonicalFile();
                    if (!newDir.exists() || !newDir.isDirectory()) {
                        out.println("cd: " + arguments + ": No such file or directory");
                    } else {
                        currentDirectory = newDir;
                    }
                } catch (IOException e) {
                    out.println("cd: " + arguments + ": No such file or directory");
                }
                break;
            case "jobs":
                for (Job job : jobs) {
                    char marker = getMarker(job);
                    if (job.process.isAlive()) {
                        out.printf("[%d]%c  %-24s%s%n", job.id, marker, "Running", job.command + " &");
                    } else {
                        out.printf("[%d]%c  %-24s%s%n", job.id, marker, "Done", job.command);
                    }
                }
                jobs.removeIf(job -> !job.process.isAlive());
                break;
        }
    }
}
