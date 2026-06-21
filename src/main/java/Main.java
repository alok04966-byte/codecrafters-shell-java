import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class Main {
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

            // Split the input into command and arguments (handling multiple spaces)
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
            // 3. Handle the "type" builtin command
            else if (command.equals("type")) {
                String commandToCheck = inputParts[1];
                
                if (commandToCheck.equals("echo") || 
                    commandToCheck.equals("exit") || 
                    commandToCheck.equals("type")) {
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
            // 4. Handle External Programs
            else {
                String executablePath = getExecutablePath(command);
                if (executablePath != null) {
                    // Reconstruct the command line arguments list
                    List<String> commandList = new ArrayList<>();
                    // Per the CodeCrafters hint: Use the exact command name instead of full path 
                    // to match argument expectations (e.g., Arg #0 being the executable name)
                    commandList.add(command); 
                    for (int i = 1; i < inputParts.length; i++) {
                        commandList.add(inputParts[i]);
                    }

                    // Start the process
                    ProcessBuilder processBuilder = new ProcessBuilder(commandList);
                    
                    // Redirect errors and output so they stream directly to our shell's terminal
                    processBuilder.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                    processBuilder.redirectError(ProcessBuilder.Redirect.INHERIT);
                    
                    Process process = processBuilder.start();
                    process.waitFor(); // Wait for the external program to finish executing
                } else {
                    System.out.println(input + ": command not found");
                }
            }
        }
    }

    // Helper method to look up an executable in the PATH environment variable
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