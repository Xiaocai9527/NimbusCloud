package space.xiaocai.util;

import java.io.*;
import java.util.concurrent.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class PythonScriptScheduler {
    private final ScheduledExecutorService scheduler;
    private final PythonScriptRunner scriptRunner;
    
    public PythonScriptScheduler() {
        this.scheduler = Executors.newScheduledThreadPool(1);
        this.scriptRunner = new PythonScriptRunner();
    }
    
    public void startScheduledExecution(String scriptPath, String... args) {
        // 每隔12小时（半天）执行一次
        scheduler.scheduleAtFixedRate(
            () -> executeScript(scriptPath, args),
            0,                    // 初始延迟：立即开始
            12,                   // 间隔时间：12小时
            TimeUnit.HOURS        // 时间单位：小时
        );
        
        LogUtil.logInfo("Python脚本调度器已启动，每12小时执行一次");
        LogUtil.logInfo("脚本路径: " + scriptPath);
        LogUtil.logInfo("参数: " + String.join(", ", args));
    }
    
    private void executeScript(String scriptPath, String... args) {
        String timestamp = LocalDateTime.now().format(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        );
        
        LogUtil.logInfo("\n=== 开始执行Python脚本 [" + timestamp + "] ===");
        
        try {
            PythonScriptResult result = scriptRunner.runScript(scriptPath, args);
            
            if (result.isSuccess()) {
                LogUtil.logInfo("✅ 脚本执行成功");
                LogUtil.logInfo("输出结果:%s" , result.getOutput());
            } else {
                LogUtil.logError("❌ 脚本执行失败");
                LogUtil.logError("错误信息:%s" , result.getError());
                LogUtil.logError("退出码: %s" , result.getExitCode());
            }
            
        } catch (Exception e) {
            LogUtil.logError("❌ 执行脚本时发生异常: %s", e.getMessage());
            e.printStackTrace();
        }
        
        LogUtil.logInfo("=== 脚本执行完成 ===\n");
    }
    
    public void shutdown() {
        LogUtil.logInfo("正在关闭调度器...");
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(60, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
        }
        System.out.println("调度器已关闭");
    }
    
    public static void main(String[] args) {
        PythonScriptScheduler scheduler = new PythonScriptScheduler();
        
        // 设置要执行的Python脚本路径和参数
        String scriptPath = "my_script.py";
        String[] scriptArgs = {"param1", "param2", "value3"};
        
        // 启动定时执行
        scheduler.startScheduledExecution(scriptPath, scriptArgs);
        
        // 添加关闭钩子，确保程序退出时正确关闭调度器
        Runtime.getRuntime().addShutdownHook(new Thread(scheduler::shutdown));
        
        // 保持主线程运行
        try {
            Thread.currentThread().join();
        } catch (InterruptedException e) {
            LogUtil.logInfo("主线程被中断");
        }
    }
}