import java.io.File;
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

            if (input.equals("exit") || input.equals("exit 0")) {
                break;
            } 
            else if (input.startsWith("echo ")) {
                String arguments = input.substring(5);
                System.out.println(arguments);
            } 
            else if (input.startsWith("type ")) {
                String commandToCheck = input.substring(5).trim();
                
                // 1. Check if it's a builtin
                if (commandToCheck.equals("echo") || 
                    commandToCheck.equals("exit") || 
                    commandToCheck.equals("type")) {
                    System.out.println(commandToCheck + " is a shell builtin");
                } else {
                    // 2. Search for the executable in the PATH directories
                    String pathEnv = System.getenv("PATH");
                    boolean found = false;

                    if (pathEnv != null) {
                        // File.pathSeparator handles ':' on Linux/macOS and ';' on Windows automatically
                        String[] directories = pathEnv.split(File.pathSeparator);
                        
                        for (String directory : directories) {
                            File file = new File(directory, commandToCheck);
                            // Check if the file exists and is executable
                            if (file.exists() && file.canExecute()) {
                                System.out.println(commandToCheck + " is " + file.getAbsolutePath());
                                found = true;
                                break;
                            }
                        }
                    }

                    // 3. Fallback if it's neither a builtin nor an executable in PATH
                    if (!found) {
                        System.out.println(commandToCheck + ": not found");
                    }
                }
            }
            else {
                System.out.println(input + ": command not found");
            }
        }
    }
}