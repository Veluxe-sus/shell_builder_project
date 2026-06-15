import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        
       Scanner scanner = new Scanner(System.in);

        while (true) {
            // Display prompt
            System.out.print("$ ");

            // Read user input
            String command = scanner.nextLine().trim();
            if(command.equals("exit")) {
                break; // Exit the loop if the user types "exit"
            }
            if(command.startsWith("echo ")) {
                // Handle echo command
                String message = command.substring(5); // Get the message after "echo "
                System.out.println(message);
            } else {
        
            
              

            // Print error message
            System.out.println(command + ": command not found");
            }
        }
    }
}
