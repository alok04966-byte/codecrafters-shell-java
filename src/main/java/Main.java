import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);

        // Run the Read-Eval-Print Loop indefinitely
        while (true) {
            // 1. Display the prompt
            System.out.print("$ ");
            
            // (Optional but recommended) Flush output to ensure the prompt appears immediately
            System.out.flush();

            // 2. Wait for user input
            String input = scanner.nextLine();

            // 3. Print the error message
            System.out.println(input + ": command not found");
        }
    }
}