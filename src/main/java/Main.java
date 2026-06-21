import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {
    // Maintain the internal state of the shell's current working directory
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

            String[] inputParts = input.split("\\s+");
            String command = inputParts[0];

            // 1. Handle the "exit" builtin command
            if (command.equals("exit")) {
                break;
            } 
            // 2. Handle the "echo" builtin command
            else if (command.equals("echo")) {
                String arguments = input.substring(5);
                System.out.println(arguments);
            } 
            // 3. Handle the "pwd" builtin command
            else if (command.equals("pwd")) {
                System.out.println(currentWorkingDirectory);
            }
            // 4. Handle the "cd" builtin command (Absolute, Relative & Home Path Expansion)
            else if (command.equals("cd")) {
                if (inputParts.length > 1) {
                    String targetPathStr = inputParts[1];
                    Path targetPath;

                    // Check if the target is the home directory alias ~
                    if (targetPathStr.equals("~")) {
                        String homeDir = System.getenv("HOME");
                        if (homeDir != null) {
                            targetPath = Paths.get(homeDir);
                        } else {
                            // Fallback in case HOME isn't set (unlikely in the test environment)
                            targetPath = Paths.get(System.getProperty("user.home"));
                        }
                    } 
                    // Handle absolute paths
                    else if (targetPathStr.startsWith("/")) {
                        targetPath = Paths.get(targetPathStr);
                    } 
                    // Handle relative paths
                    else {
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
                String commandToCheck = inputParts[1];
                
                if (commandToCheck.equals("echo") || 
                    commandToCheck.equals("exit") || 
                    commandToCheck.equals("type") ||
                    commandToCheck.equals("pwd") ||
                    commandToCheck.equals("cd")) {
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
            // 6. Handle External Programs
            else {
                String executablePath = getExecutablePath(command);
                if (executablePath != null) {
                    List<String> commandList = new ArrayList<>();
                    commandList.add(command); 
                    for (int i = 1; i < inputParts.length; i++) {
                        commandList.add(inputParts[i]);
                    }

                    ProcessBuilder processBuilder = new ProcessBuilder(commandList);
                    processBuilder.directory(new File(currentWorkingDirectory));
                    
                    processBuilder.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                    processBuilder.redirectError(ProcessBuilder.Redirect.INHERIT);
                    
                    Process process = processBuilder.start();
                    process.waitFor();
                } else {
                    System.out.println(input + ": command not found");
                }
            }
        }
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