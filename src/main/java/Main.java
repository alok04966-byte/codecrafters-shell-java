class Job {
    int id;
    int pid;
    String command;
    String status;

    public Job(int id, int pid, String command) {
        this.id = id;
        this.pid = pid;
        this.command = command;
        this.status = "Running"; // Default status for this stage
    }
}