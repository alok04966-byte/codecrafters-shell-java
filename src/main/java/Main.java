import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);

        // Run the Read-Eval-Print Loop indefinitely
        while (true) {
            System.out.print("$ ");
            System.out.flush();

            // Exit the loop if the input stream is closed
            if (!scanner.hasNextLine()) {
                break;
            }

            String input = scanner.nextLine().trim();

            // 1. Handle the "exit" builtin command
            if (input.equals("exit") || input.equals("exit 0")) {
                break; // This breaks the loop, allowing the program to terminate naturally
                // Alternatively, you could use System.exit(0);
            }

            // 2. Fallback for invalid commands
            System.out.println(input + ": command not found");
        }
    }
}