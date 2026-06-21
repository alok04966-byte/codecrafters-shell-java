import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.TimeUnit;

public class Main {
    private static String currentWorkingDirectory = System.getProperty("user.dir");
    
    private static class BackgroundJob {
        int jobNumber;
        Process process; 
        long pid;
        String commandString;
        String status; 

        public BackgroundJob(int jobNumber, Process process, long pid, String commandString) {
            this.jobNumber = jobNumber;
            this.process = process;
            this.pid = pid;
            this.commandString = commandString;
            this.status = "Running"; 
        }

        public boolean isAlive() {
            if (!this.process.isAlive()) {
                return false;
            }
            try {
                return !this.process.waitFor(10, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                return true;
            }
        }
    }

    private static class CommandGroup {
        boolean isBuiltin;
        List<String> builtinCmd;
        List<List<String>> externalCmds;
        
        CommandGroup(List<String> builtinCmd) {
            this.isBuiltin = true;
            this.builtinCmd = builtinCmd;
        }
        
        CommandGroup(List<List<String>> externalCmds) {
            this.isBuiltin = false;
            this.externalCmds = externalCmds;
        }
    }

    private static List<BackgroundJob> jobList = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        Scanner scanner = new Scanner(System.in);

        while (true) {
            List<BackgroundJob> autoReapedJobs = new ArrayList<>();
            int currentJobCount = jobList.size();
            
            for (int i = 0; i < currentJobCount; i++) {
                BackgroundJob job = jobList.get(i);
                
                if (!job.isAlive()) {
                    char marker = ' ';
                    if (i == currentJobCount - 1) marker = '+'; 
                    else if (i == currentJobCount - 2) marker = '-'; 
                    
                    job.status = "Done";
                    String displayCommand = job.commandString;
                    if (displayCommand.endsWith("&")) {
                        displayCommand = displayCommand.substring(0, displayCommand.length() - 1).trim();
                    }
                    
                    System.out.printf("[%d]%c  %-24s%s\n", job.jobNumber, marker, job.status, displayCommand);
                    autoReapedJobs.add(job);
                }
            }
            jobList.removeAll(autoReapedJobs);

            System.out.print("$ ");
            System.out.flush();

            if (!scanner.hasNextLine()) {
                break;
            }

            String input = scanner.nextLine().trim();
            if (input.isEmpty()) continue;

            String originalCommandString = input;
            List<String> argsList = parseArguments(input);
            if (argsList.isEmpty()) continue;

            boolean runInBackground = false;
            if (argsList.get(argsList.size() - 1).equals("&")) {
                runInBackground = true;
                argsList.remove(argsList.size() - 1);
            }
            if (argsList.isEmpty()) continue;

            List<List<String>> pipelines = new ArrayList<>();
            List<String> currentSegment = new ArrayList<>();
            for (String arg : argsList) {
                if (arg.equals("|")) {
                    pipelines.add(currentSegment);
                    currentSegment = new ArrayList<>();
                } else {
                    currentSegment.add(arg);
                }
            }
            pipelines.add(currentSegment);

            List<String> lastArgs = pipelines.get(pipelines.size() - 1);
            String stdoutRedirectFile = null;
            String stderrRedirectFile = null;
            boolean appendStdout = false;
            boolean appendStderr = false;
            int redirectIndex = -1;

            for (int i = 0; i < lastArgs.size(); i++) {
                String arg = lastArgs.get(i);
                if (arg.equals(">") || arg.equals("1>")) {
                    if (i + 1 < lastArgs.size()) {
                        stdoutRedirectFile = lastArgs.get(i + 1);
                        redirectIndex = i;
                        appendStdout = false;
                        break;
                    }
                } else if (arg.equals(">>") || arg.equals("1>>")) {
                    if (i + 1 < lastArgs.size()) {
                        stdoutRedirectFile = lastArgs.get(i + 1);
                        redirectIndex = i;
                        appendStdout = true;
                        break;
                    }
                } else if (arg.equals("2>")) {
                    if (i + 1 < lastArgs.size()) {
                        stderrRedirectFile = lastArgs.get(i + 1);
                        redirectIndex = i;
                        appendStderr = false;
                        break;
                    }
                } else if (arg.equals("2>>")) {
                    if (i + 1 < lastArgs.size()) {
                        stderrRedirectFile = lastArgs.get(i + 1);
                        redirectIndex = i;
                        appendStderr = true;
                        break;
                    }
                }
            }

            if (redirectIndex != -1) {
                pipelines.set(pipelines.size() - 1, new ArrayList<>(lastArgs.subList(0, redirectIndex)));
            }

            // Grouping logic: Chunk commands into continuous built-in execution or real Process-OS pipelines
            List<CommandGroup> groups = new ArrayList<>();
            List<List<String>> currentExternal = new ArrayList<>();
            
            for (List<String> segment : pipelines) {
                if (segment.isEmpty()) continue;
                if (isBuiltin(segment.get(0))) {
                    if (!currentExternal.isEmpty()) {
                        groups.add(new CommandGroup(new ArrayList<>(currentExternal)));
                        currentExternal.clear();
                    }
                    groups.add(new CommandGroup(segment));
                } else {
                    currentExternal.add(segment);
                }
            }
            if (!currentExternal.isEmpty()) {
                groups.add(new CommandGroup(currentExternal));
            }

            boolean exitShell = false;
            File inputForNextGroup = null;
            List<Process> allProcesses = new ArrayList<>();
            
            for (int pIndex = 0; pIndex < groups.size(); pIndex++) {
                CommandGroup group = groups.get(pIndex);
                boolean isLastGroup = (pIndex == groups.size() - 1);
                CommandGroup nextGroup = isLastGroup ? null : groups.get(pIndex + 1);
                
                if (group.isBuiltin) {
                    File outputForThisGroup = null;
                    if (!isLastGroup) {
                        outputForThisGroup = File.createTempFile("shell_pipe", ".tmp");
                        outputForThisGroup.deleteOnExit();
                    } else {
                        if (stdoutRedirectFile != null) {
                            outputForThisGroup = resolveFile(stdoutRedirectFile);
                        }
                    }

                    PrintStream outStream = System.out;
                    if (outputForThisGroup != null) {
                        outStream = new PrintStream(new FileOutputStream(outputForThisGroup, isLastGroup && appendStdout));
                    }
                    
                    PrintStream errStream = System.err;
                    if (isLastGroup && stderrRedirectFile != null) {
                        errStream = new PrintStream(new FileOutputStream(resolveFile(stderrRedirectFile), appendStderr));
                    }

                    boolean shouldExit = executeBuiltin(group.builtinCmd, outStream, errStream);
                    if (shouldExit) {
                        exitShell = true;
                    }
                    
                    if (outStream != System.out) outStream.close();
                    if (errStream != System.err) errStream.close();
                    
                    if (inputForNextGroup != null) inputForNextGroup.delete();
                    
                    inputForNextGroup = outputForThisGroup;
                    
                } else {
                    List<ProcessBuilder> pbs = new ArrayList<>();
                    boolean valid = true;
                    for (List<String> cmd : group.externalCmds) {
                        String exe = getExecutablePath(cmd.get(0));
                        if (exe == null) {
                            System.err.println(cmd.get(0) + ": command not found");
                            valid = false;
                            break;
                        }
                        ProcessBuilder pb = new ProcessBuilder(cmd);
                        pb.directory(new File(currentWorkingDirectory));
                        pbs.add(pb);
                    }
                    
                    if (!valid) {
                        inputForNextGroup = null;
                        continue; 
                    }

                    if (inputForNextGroup != null) {
                        pbs.get(0).redirectInput(inputForNextGroup);
                    } else {
                        pbs.get(0).redirectInput(ProcessBuilder.Redirect.INHERIT);
                    }
                    
                    ProcessBuilder lastPb = pbs.get(pbs.size() - 1);
                    boolean closeOutputPipe = false;
                    
                    if (isLastGroup) {
                        if (stdoutRedirectFile != null) {
                            File outFile = resolveFile(stdoutRedirectFile);
                            if (appendStdout) lastPb.redirectOutput(ProcessBuilder.Redirect.appendTo(outFile));
                            else lastPb.redirectOutput(outFile);
                        } else {
                            lastPb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        }
                    } else {
                        // Triggers SIGPIPE automatically when the next pipeline piece doesn't read the piped content
                        closeOutputPipe = true; 
                    }

                    for (int j = 0; j < pbs.size(); j++) {
                        if (isLastGroup && j == pbs.size() - 1 && stderrRedirectFile != null) {
                            File errFile = resolveFile(stderrRedirectFile);
                            if (appendStderr) pbs.get(j).redirectError(ProcessBuilder.Redirect.appendTo(errFile));
                            else pbs.get(j).redirectError(errFile);
                        } else {
                            pbs.get(j).redirectError(ProcessBuilder.Redirect.INHERIT);
                        }
                    }

                    try {
                        List<Process> started = ProcessBuilder.startPipeline(pbs);
                        if (closeOutputPipe) {
                            started.get(started.size() - 1).getInputStream().close();
                        }
                        
                        if (isLastGroup && runInBackground) {
                            Process lastProcess = started.get(started.size() - 1);
                            long pid = lastProcess.pid();
                            
                            int newJobNumber = 1;
                            if (!jobList.isEmpty()) {
                                int maxJobNumber = 0;
                                for (BackgroundJob j : jobList) {
                                    if (j.jobNumber > maxJobNumber) maxJobNumber = j.jobNumber;
                                }
                                newJobNumber = maxJobNumber + 1;
                            }
                            
                            System.out.println("[" + newJobNumber + "] " + pid);
                            System.out.flush();
                            
                            jobList.add(new BackgroundJob(newJobNumber, lastProcess, pid, originalCommandString));
                        } else {
                            allProcesses.addAll(started);
                        }
                    } catch (Exception e) {
                        System.err.println("Error: " + e.getMessage());
                    }
                    
                    inputForNextGroup = null; // Temp file handled cleanly
                }
            }
            
            if (!runInBackground) {
                for (Process p : allProcesses) {
                    try { p.waitFor(); } catch (InterruptedException e) { }
                }
            }

            if (exitShell) {
                break;
            }
        }
    }

    private static boolean executeBuiltin(List<String> commandArgs, PrintStream outStream, PrintStream errStream) {
        String command = commandArgs.get(0);
        if (command.equals("exit")) {
            return true;
        } 
        else if (command.equals("echo")) {
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i < commandArgs.size(); i++) {
                sb.append(commandArgs.get(i));
                if (i < commandArgs.size() - 1) sb.append(" ");
            }
            outStream.println(sb.toString());
        } 
        else if (command.equals("pwd")) {
            outStream.println(currentWorkingDirectory);
        }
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
                    errStream.println("cd: " + targetPathStr + ": No such file or directory");
                }
            }
        }
        else if (command.equals("jobs")) {
            List<BackgroundJob> toRemove = new ArrayList<>();
            int totalJobs = jobList.size();
            
            for (int i = 0; i < totalJobs; i++) {
                BackgroundJob job = jobList.get(i);
                char marker = ' ';
                if (i == totalJobs - 1) marker = '+';
                else if (i == totalJobs - 2) marker = '-'; 
                
                if (!job.isAlive()) {
                    job.status = "Done";
                    String displayCommand = job.commandString;
                    if (displayCommand.endsWith("&")) {
                        displayCommand = displayCommand.substring(0, displayCommand.length() - 1).trim();
                    }
                    outStream.printf("[%d]%c  %-24s%s\n", job.jobNumber, marker, job.status, displayCommand);
                    toRemove.add(job);
                } else {
                    outStream.printf("[%d]%c  %-24s%s\n", job.jobNumber, marker, job.status, job.commandString);
                }
            }
            jobList.removeAll(toRemove);
        }
        else if (command.equals("type")) {
            if (commandArgs.size() > 1) {
                String commandToCheck = commandArgs.get(1);
                if (isBuiltin(commandToCheck)) {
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
        return false;
    }

    private static boolean isBuiltin(String cmd) {
        return cmd.equals("echo") || cmd.equals("exit") || cmd.equals("pwd") || 
               cmd.equals("cd") || cmd.equals("type") || cmd.equals("jobs");
    }

    private static File resolveFile(String pathStr) {
        File file;
        if (pathStr.startsWith("/")) {
            file = new File(pathStr);
        } else {
            file = Paths.get(currentWorkingDirectory, pathStr).toFile();
        }
        if (file.getParentFile() != null) file.getParentFile().mkdirs();
        return file;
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
                if (file.exists() && file.canExecute()) return file.getAbsolutePath();
            }
        }
        return null;
    }
}