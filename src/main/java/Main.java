import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {
    private static String currentWorkingDirectory = System.getProperty("user.dir");

    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            System.out.print("$ ");
            System.out.flush();

            if (!scanner.hasNextLine()) {
                break;
            }

            String input = scanner.nextLine().trim();
            if (input.isEmpty()) {
                continue;
            }

            List<String> argsList = parseArguments(input);
            if (argsList.isEmpty()) {
                continue;
            }

            // --- Check for stdout redirection (> or 1>) ---
            String redirectFile = null;
            int redirectIndex = -1;

            for (int i = 0; i < argsList.size(); i++) {
                String arg = argsList.get(i);
                if (arg.equals(">") || arg.equals("1>")) {
                    if (i + 1 < argsList.size()) {
                        redirectFile = argsList.get(i + 1);
                        redirectIndex = i;
                        break;
                    }
                }
            }

            // If redirection is found, separate the command arguments from the file targeting
            List<String> commandArgs = argsList;
            if (redirectIndex != -1) {
                commandArgs = new ArrayList<>(argsList.subList(0, redirectIndex));
            }

            String command = commandArgs.get(0);

            // Set up our output stream target (Default to system console)
            PrintStream originalOut = System.out;
            PrintStream outStream = System.out;
            File fileTarget = null;

            if (redirectFile != null) {
                // Resolve relative path vs absolute path for the output destination
                if (redirectFile.startsWith("/")) {
                    fileTarget = new File(redirectFile);
                } else {
                    fileTarget = Paths.get(currentWorkingDirectory, redirectFile).toFile();
                }
                
                // Ensure parent directories exist
                if (fileTarget.getParentFile() != null) {
                    fileTarget.getParentFile().mkdirs();
                }
                
                // Create stream that overwrites the file
                outStream = new PrintStream(new FileOutputStream(fileTarget, false));
            }

            try {
                // 1. Handle the "exit" builtin command
                if (command.equals("exit")) {
                    break;
                } 
                // 2. Handle the "echo" builtin command
                else if (command.equals("echo")) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 1; i < commandArgs.size(); i++) {
                        sb.append(commandArgs.get(i));
                        if (i < commandArgs.size() - 1) {
                            sb.append(" ");
                        }
                    }
                    outStream.println(sb.toString());
                } 
                // 3. Handle the "pwd" builtin command
                else if (command.equals("pwd")) {
                    outStream.println(currentWorkingDirectory);
                }
                // 4. Handle the "cd" builtin command
                else if (command.equals("cd")) {
                    if (commandArgs.size() > 1) {
                        String targetPathStr = commandArgs.get(1);
                        Path targetPath;

                        if (targetPathStr.equals("~")) {
                            String homeDir = System.getenv("HOME");
                            targetPath = Paths.get(homeDir != null ? homeDir : System.getProperty("user.home"));
                        } else if (targetPathStr.startsWith("/")) {
                            targetPath = Paths.get(targetPathStr);
                        } else {
                            targetPath = Paths.get(currentWorkingDirectory, targetPathStr);
                        }

                        Path normalizedPath = targetPath.normalize();
                        File targetDir = normalizedPath.toFile();

                        if (targetDir.exists() && targetDir.isDirectory()) {
                            currentWorkingDirectory = targetDir.getAbsolutePath();
                        } else {
                            System.err.println("cd: " + targetPathStr + ": No such file or directory");
                        }
                    }
                }
                // 5. Handle the "type" builtin command
                else if (command.equals("type")) {
                    if (commandArgs.size() > 1) {
                        String commandToCheck = commandArgs.get(1);
                        if (commandToCheck.equals("echo") || commandToCheck.equals("exit") || 
                            commandToCheck.equals("type") || commandToCheck.equals("pwd") || commandToCheck.equals("cd")) {
                            outStream.println(commandToCheck + " is a shell builtin");
                        } else {
                            String executablePath = getExecutablePath(commandToCheck);
                            if (executablePath != null) {
                                outStream.println(commandToCheck + " is " + executablePath);
                            } else {
                                outStream.println(commandToCheck + ": not found");
                            }
                        }
                    }
                }
                // 6. Handle External Programs (like cat, ls)
                else {
                    String executablePath = getExecutablePath(command);
                    if (executablePath != null) {
                        ProcessBuilder processBuilder = new ProcessBuilder(commandArgs);
                        processBuilder.directory(new File(currentWorkingDirectory));
                        
                        // If output redirection is active, route ProcessBuilder to the file target
                        if (fileTarget != null) {
                            processBuilder.redirectOutput(fileTarget);
                        } else {
                            processBuilder.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        }
                        
                        // Error output ALWAYS inherits to standard terminal console stream
                        processBuilder.redirectError(ProcessBuilder.Redirect.INHERIT);
                        
                        Process process = processBuilder.start();
                        process.waitFor();
                    } else {
                        System.err.println(command + ": command not found");
                    }
                }
            } finally {
                // Ensure we cleanly close custom file streams and never leak standard system output
                if (redirectFile != null) {
                    outStream.close();
                }
            }
        }
    }

    private static List<String> parseArguments(String input) {
        List<String> result = new ArrayList<>();
        StringBuilder currentArg = new StringBuilder();
        boolean inSingleQuotes = false;
        boolean inDoubleQuotes = false;
        boolean hasContent = false; 

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);

            if (c == '\\' && !inSingleQuotes && !inDoubleQuotes) {
                if (i + 1 < input.length()) {
                    currentArg.append(input.charAt(++i));
                    hasContent = true;
                }
            } else if (c == '\\' && inDoubleQuotes) {
                if (i + 1 < input.length()) {
                    char next = input.charAt(i + 1);
                    if (next == '"' || next == '\\' || next == '$' || next == '\n') {
                        currentArg.append(next);
                        i++;
                    } else {
                        currentArg.append(c);
                    }
                    hasContent = true;
                } else {
                    currentArg.append(c);
                    hasContent = true;
                }
            } else if (c == '\'' && !inDoubleQuotes) {
                inSingleQuotes = !inSingleQuotes;
                hasContent = true;
            } else if (c == '"' && !inSingleQuotes) {
                inDoubleQuotes = !inDoubleQuotes;
                hasContent = true;
            } else if (Character.isWhitespace(c) && !inSingleQuotes && !inDoubleQuotes) {
                if (hasContent) {
                    result.add(currentArg.toString());
                    currentArg.setLength(0);
                    hasContent = false;
                }
            } else {
                currentArg.append(c);
                hasContent = true;
            }
        }

        if (hasContent) {
            result.add(currentArg.toString());
        }

        return result;
    }

    private static String getExecutablePath(String command) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            String[] directories = pathEnv.split(File.pathSeparator);
            for (String directory : directories) {
                File file = new File(directory, command);
                if (file.exists() && file.canExecute()) {
                    return file.getAbsolutePath();
                }
            }
        }
        return null;
    }
}