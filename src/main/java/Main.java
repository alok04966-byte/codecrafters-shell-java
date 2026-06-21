import java.io.File;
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

            // Parse input handling single quotes, double quotes, and contextual backslashes
            List<String> argsList = parseArguments(input);
            if (argsList.isEmpty()) {
                continue;
            }

            String command = argsList.get(0);

            // 1. Handle the "exit" builtin command
            if (command.equals("exit")) {
                break;
            } 
            // 2. Handle the "echo" builtin command
            else if (command.equals("echo")) {
                StringBuilder sb = new StringBuilder();
                for (int i = 1; i < argsList.size(); i++) {
                    sb.append(argsList.get(i));
                    if (i < argsList.size() - 1) {
                        sb.append(" ");
                    }
                }
                System.out.println(sb.toString());
            } 
            // 3. Handle the "pwd" builtin command
            else if (command.equals("pwd")) {
                System.out.println(currentWorkingDirectory);
            }
            // 4. Handle the "cd" builtin command
            else if (command.equals("cd")) {
                if (argsList.size() > 1) {
                    String targetPathStr = argsList.get(1);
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
                        System.out.println("cd: " + targetPathStr + ": No such file or directory");
                    }
                }
            }
            // 5. Handle the "type" builtin command
            else if (command.equals("type")) {
                if (argsList.size() > 1) {
                    String commandToCheck = argsList.get(1);
                    if (commandToCheck.equals("echo") || commandToCheck.equals("exit") || 
                        commandToCheck.equals("type") || commandToCheck.equals("pwd") || commandToCheck.equals("cd")) {
                        System.out.println(commandToCheck + " is a shell builtin");
                    } else {
                        String executablePath = getExecutablePath(commandToCheck);
                        if (executablePath != null) {
                            System.out.println(commandToCheck + " is " + executablePath);
                        } else {
                            System.out.println(commandToCheck + ": not found");
                        }
                    }
                }
            }
            // 6. Handle External Programs (like cat)
            else {
                String executablePath = getExecutablePath(command);
                if (executablePath != null) {
                    ProcessBuilder processBuilder = new ProcessBuilder(argsList);
                    processBuilder.directory(new File(currentWorkingDirectory));
                    processBuilder.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                    processBuilder.redirectError(ProcessBuilder.Redirect.INHERIT);
                    
                    Process process = processBuilder.start();
                    process.waitFor();
                } else {
                    System.out.println(command + ": command not found");
                }
            }
        }
    }

    /**
     * Parses the command line input into separate arguments, respecting single quotes,
     * double quotes, and backslash rules inside and outside of double quotes.
     */
    private static List<String> parseArguments(String input) {
        List<String> result = new ArrayList<>();
        StringBuilder currentArg = new StringBuilder();
        boolean inSingleQuotes = false;
        boolean inDoubleQuotes = false;
        boolean hasContent = false; 

        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);

            // 1. Handle backslash outside of any quotes
            if (c == '\\' && !inSingleQuotes && !inDoubleQuotes) {
                if (i + 1 < input.length()) {
                    currentArg.append(input.charAt(++i)); // Append next character literally
                    hasContent = true;
                }
            } 
            // 2. Handle backslash inside double quotes
            else if (c == '\\' && inDoubleQuotes) {
                if (i + 1 < input.length()) {
                    char next = input.charAt(i + 1);
                    // Only escape if followed by ", \, $, or \n
                    if (next == '"' || next == '\\' || next == '$' || next == '\n') {
                        currentArg.append(next);
                        i++; // Consume the escaped character
                    } else {
                        currentArg.append(c); // Keep the backslash as a literal
                    }
                    hasContent = true;
                } else {
                    currentArg.append(c);
                    hasContent = true;
                }
            } 
            // 3. Handle quote context toggles
            else if (c == '\'' && !inDoubleQuotes) {
                inSingleQuotes = !inSingleQuotes;
                hasContent = true;
            } else if (c == '"' && !inSingleQuotes) {
                inDoubleQuotes = !inDoubleQuotes;
                hasContent = true;
            } 
            // 4. Handle argument separators
            else if (Character.isWhitespace(c) && !inSingleQuotes && !inDoubleQuotes) {
                if (hasContent) {
                    result.add(currentArg.toString());
                    currentArg.setLength(0);
                    hasContent = false;
                }
            } 
            // 5. Handle any standard literal characters
            else {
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