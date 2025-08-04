package space.xiaocai.util;

import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CompletableFuture;

public class PythonScriptRunner {
    private String pythonCommand = "python3";
    private int timeoutMinutes = 30;
    
    public PythonScriptRunner() {}
    
    public PythonScriptRunner(String pythonCommand, int timeoutMinutes) {
        this.pythonCommand = pythonCommand;
        this.timeoutMinutes = timeoutMinutes;
    }
    
    public PythonScriptResult runScript(String scriptPath, String... args) {
        try {
            // 构建命令
            List<String> command = new ArrayList<>();
            command.add(pythonCommand);
            command.add(scriptPath);
            command.addAll(Arrays.asList(args));
            
            System.out.println("执行命令: " + String.join(" ", command));
            
            ProcessBuilder processBuilder = new ProcessBuilder(command);
            processBuilder.redirectErrorStream(false); // 分别处理标准输出和错误输出
            
            Process process = processBuilder.start();
            
            // 并行读取输出流，避免缓冲区阻塞
            CompletableFuture<String> outputFuture = CompletableFuture.supplyAsync(
                () -> readStream(process.getInputStream())
            );
            
            CompletableFuture<String> errorFuture = CompletableFuture.supplyAsync(
                () -> readStream(process.getErrorStream())
            );
            
            // 等待进程完成，设置超时
            boolean finished = process.waitFor(timeoutMinutes, TimeUnit.MINUTES);
            
            if (!finished) {
                process.destroyForcibly();
                return new PythonScriptResult("", "脚本执行超时", -1, false);
            }
            
            String output = outputFuture.get();
            String error = errorFuture.get();
            int exitCode = process.exitValue();
            
            return new PythonScriptResult(output, error, exitCode, true);
            
        } catch (Exception e) {
            return new PythonScriptResult("", "执行异常: " + e.getMessage(), -1, false);
        }
    }
    
    private String readStream(InputStream inputStream) {
        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(inputStream, "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line).append(System.lineSeparator());
            }
        } catch (IOException e) {
            result.append("读取流时发生错误: ").append(e.getMessage());
        }
        return result.toString();
    }
}

// 结果类
class PythonScriptResult {
    private final String output;
    private final String error;
    private final int exitCode;
    private final boolean completed;
    
    public PythonScriptResult(String output, String error, int exitCode, boolean completed) {
        this.output = output;
        this.error = error;
        this.exitCode = exitCode;
        this.completed = completed;
    }
    
    public String getOutput() { return output; }
    public String getError() { return error; }
    public int getExitCode() { return exitCode; }
    public boolean isCompleted() { return completed; }
    public boolean isSuccess() { return completed && exitCode == 0; }
    
    @Override
    public String toString() {
        return String.format("PythonScriptResult{completed=%s, exitCode=%d, output='%s', error='%s'}", 
                           completed, exitCode, output.trim(), error.trim());
    }
}