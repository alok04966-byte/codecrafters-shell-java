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

            // 1. Handle the "exit" builtin command
            if (input.equals("exit") || input.equals("exit 0")) {
                break;
            } 
            // 2. Handle the "echo" builtin command
            else if (input.startsWith("echo ")) {
                String arguments = input.substring(5);
                System.out.println(arguments);
            } 
            // 3. Handle the "type" builtin command
            else if (input.startsWith("type ")) {
                String commandToCheck = input.substring(5).trim();
                
                // Check if the command is a recognized builtin
                if (commandToCheck.equals("echo") || 
                    commandToCheck.equals("exit") || 
                    commandToCheck.equals("type")) {
                    System.out.println(commandToCheck + " is a shell builtin");
                } else {
                    System.out.println(commandToCheck + ": not found");
                }
            }
            // 4. Fallback for invalid commands
            else {
                System.out.println(input + ": command not found");
            }
        }
    }
}