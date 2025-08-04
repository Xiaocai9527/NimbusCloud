package space.xiaocai.impl

import space.xiaocai.api.AutoScriptApi
import space.xiaocai.util.LogUtil
import space.xiaocai.util.PathUtil

class AutoScriptApiImpl : AutoScriptApi {

    override fun refreshNotes() {
        // 执行脚本, 为如下的 gitPath 路径下的目录 pull 最新代码, 分支 main
        val gitPath = "${PathUtil.getPath()}/notes/mynotes/"
        
        try {
            val processBuilder = ProcessBuilder("git", "pull", "origin", "main")
            processBuilder.directory(java.io.File(gitPath))
            val process = processBuilder.start()
            val exitCode = process.waitFor()
            
            if (exitCode == 0) {
                LogUtil.logInfo("Successfully pulled latest code from main branch")
            } else {
                LogUtil.logInfo("Failed to pull code, exit code: $exitCode")
            }
        } catch (e: Exception) {
            LogUtil.logError("Error executing git pull: ${e.message}")
        }
    }
}